package com.aura.core.network

import android.util.Base64
import com.aura.core.common.AuthUser
import com.aura.core.common.CredentialInfo
import com.aura.core.common.HydrationSettings
import com.aura.core.database.PendingSyncItem
import com.aura.core.database.SyncReceipt
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.time.Instant
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Small HTTP client built on HttpURLConnection. All calls run on Dispatchers.IO.
 * Tokens are read from the provided provider and sent only in the Authorization header.
 */
class AuraApiClient(
    private val tokenProvider: () -> String?,
    private val clientSecretProvider: () -> String? = { null },
) {
    @Volatile
    private var baseUrl: String = DEFAULT_BASE_URL

    fun setBaseUrl(raw: String) {
        baseUrl = normalizeUrl(raw) ?: DEFAULT_BASE_URL
    }

    private fun request(
        method: String,
        path: String,
        body: JSONObject? = null,
        auth: Boolean = true,
        readTimeoutMs: Int = 20_000,
    ): JSONObject {
        val url = try {
            URL("$baseUrl$path")
        } catch (_: Exception) {
            throw ApiException(0, "The server URL is not valid. Check Settings.")
        }
        val methodUpper = method.uppercase()
        val signedPath = url.path.ifBlank { "/" } + if (url.query != null) "?${url.query}" else ""
        val plaintext = body?.toString()?.toByteArray(Charsets.UTF_8) ?: ByteArray(0)
        val secret = clientSecretProvider()?.trim().orEmpty()
        val security = if (secret.isNotEmpty()) RequestSecurity(secret) else null
        val timestamp = System.currentTimeMillis() / 1000
        val nonce = security?.newNonce().orEmpty()
        val encrypted = security != null && body != null
        val payload: ByteArray = if (security != null && body != null) {
            security.encryptRequest(methodUpper, signedPath, timestamp, nonce, plaintext)
        } else {
            plaintext
        }
        val connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = methodUpper
            connectTimeout = 10_000
            readTimeout = readTimeoutMs
            setRequestProperty("Accept", "application/json")
            if (auth) {
                tokenProvider()?.let { setRequestProperty("Authorization", "Bearer $it") }
            }
            if (security != null) {
                // Signed requests prove this call came from the AURA app. The server rejects unsigned calls.
                setRequestProperty("X-Aura-Timestamp", timestamp.toString())
                setRequestProperty("X-Aura-Nonce", nonce)
                setRequestProperty(
                    "X-Aura-Signature",
                    security.signature(methodUpper, signedPath, timestamp, nonce, if (encrypted) payload else plaintext),
                )
                setRequestProperty("X-Aura-Accept-Encrypted", "1")
                if (encrypted) setRequestProperty("X-Aura-Encrypted", "1")
            }
            if (body != null) {
                doOutput = true
                setRequestProperty(
                    "Content-Type",
                    if (encrypted) "application/octet-stream" else "application/json; charset=utf-8",
                )
            }
        }
        try {
            if (body != null) {
                connection.outputStream.use { it.write(payload) }
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val rawBytes = stream?.use { it.readBytes() } ?: ByteArray(0)
            val text = if (connection.getHeaderField("X-Aura-Encrypted") == "1") {
                if (security == null) {
                    throw ApiException(code, "The server sent an encrypted reply. Add the server access key in Settings.")
                }
                try {
                    String(security.decryptResponse(methodUpper, signedPath, timestamp, nonce, rawBytes), Charsets.UTF_8)
                } catch (_: Exception) {
                    throw ApiException(0, "Could not decrypt the server reply. Check the server access key in Settings.")
                }
            } else {
                String(rawBytes, Charsets.UTF_8)
            }
            if (code !in 200..299) {
                throw ApiException(code, errorMessage(code, text))
            }
            if (text.isBlank()) return JSONObject()
            return try {
                JSONObject(text)
            } catch (_: Exception) {
                throw ApiException(code, "The server returned an unexpected response.")
            }
        } catch (exc: ApiException) {
            throw exc
        } catch (_: SocketTimeoutException) {
            throw ApiException(0, "The server took too long to answer. Your data is safe and can sync later.")
        } catch (_: IOException) {
            throw ApiException(0, "Could not reach the AURA server. Check the server URL and connection.")
        } finally {
            connection.disconnect()
        }
    }

    private fun errorMessage(code: Int, text: String): String {
        val fallback = when (code) {
            401 -> "Sign in is required or your session expired."
            429 -> "Too many requests. Wait a moment and try again."
            in 500..599 -> "The server had a problem. Try again shortly."
            else -> "Request failed (HTTP $code)."
        }
        return try {
            val json = JSONObject(text)
            when (val detail = json.opt("detail")) {
                is String -> detail
                is JSONObject -> detail.optString("message", fallback)
                is JSONArray -> detail.optString(0, fallback)
                else -> fallback
            }
        } catch (_: Exception) {
            fallback
        }
    }

    private fun parseSession(json: JSONObject): AuthSession {
        val user = json.getJSONObject("user")
        val expires = try {
            Instant.parse(json.getString("expires_at")).toEpochMilli()
        } catch (_: Exception) {
            System.currentTimeMillis() + 60 * 60 * 1000L
        }
        return AuthSession(
            token = json.getString("access_token"),
            expiresAt = expires,
            user = AuthUser(user.getString("id"), user.getString("email"), user.getString("name")),
        )
    }

    private fun parseCredential(json: JSONObject): CredentialInfo = CredentialInfo(
        slot = json.getInt("slot"),
        kind = json.optString("kind", "primary"),
        provider = json.optString("provider", "groq"),
        model = json.optNullableString("model"),
        label = json.optNullableString("label"),
        hint = json.optString("hint", "••••"),
        isActive = json.optBoolean("is_active", false),
        enabled = json.optBoolean("enabled", true),
        status = json.optString("status", "untested"),
        lastError = json.optNullableString("last_error"),
        lastTestedAt = json.optNullableString("last_tested_at"),
    )

    private fun jsonFromMap(map: Map<String, Any?>): JSONObject {
        val obj = JSONObject()
        map.forEach { (key, value) ->
            when (value) {
                null -> obj.put(key, JSONObject.NULL)
                is String, is Number, is Boolean -> obj.put(key, value)
                else -> obj.put(key, value.toString())
            }
        }
        return obj
    }

    suspend fun health(): Boolean = withContext(Dispatchers.IO) {
        try {
            request("GET", "/health", auth = false)
            true
        } catch (_: ApiException) {
            false
        }
    }

    suspend fun register(email: String, password: String, name: String): AuthSession = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("email", email.trim())
            .put("password", password)
            .put("name", name.trim())
            .put("timezone", TimeZone.getDefault().id)
        parseSession(request("POST", "/api/v1/auth/register", body, auth = false))
    }

    suspend fun login(email: String, password: String): AuthSession = withContext(Dispatchers.IO) {
        val body = JSONObject().put("email", email.trim()).put("password", password)
        parseSession(request("POST", "/api/v1/auth/login", body, auth = false))
    }

    private fun parseProfile(json: JSONObject): ProfileSnapshot = ProfileSnapshot(
        name = json.optString("name", ""),
        email = json.optString("email", ""),
        timezone = json.optString("timezone", "Asia/Kolkata"),
        theme = json.optString("theme", "dark"),
        onboarded = json.optBoolean("onboarded", false),
    )

    suspend fun getProfile(): ProfileSnapshot = withContext(Dispatchers.IO) {
        parseProfile(request("GET", "/api/v1/profile"))
    }

    suspend fun updateProfile(
        name: String? = null,
        theme: String? = null,
        onboarded: Boolean? = null,
    ): ProfileSnapshot = withContext(Dispatchers.IO) {
        val body = JSONObject()
        if (name != null) body.put("name", name)
        if (theme != null) body.put("theme", theme)
        if (onboarded != null) body.put("onboarded", onboarded)
        parseProfile(request("PUT", "/api/v1/profile", body))
    }

    suspend fun assistantMessage(message: String, sessionId: String?, idempotencyKey: String): AssistantResponse =
        withContext(Dispatchers.IO) {
            val body = JSONObject()
                .put("message", message)
                .put("idempotency_key", idempotencyKey)
            if (!sessionId.isNullOrBlank()) body.put("session_id", sessionId)
            val json = request("POST", "/api/v1/assistant/message", body, readTimeoutMs = 50_000)
            val actions = mutableListOf<AssistantAction>()
            val array = json.optJSONArray("actions") ?: JSONArray()
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                actions += AssistantAction(
                    tool = item.optString("tool"),
                    ok = item.optBoolean("ok", false),
                    message = item.optString("message"),
                    error = item.optNullableString("error"),
                    data = item.optJSONObject("data"),
                )
            }
            AssistantResponse(
                reply = json.optString("reply"),
                sessionId = json.optString("session_id"),
                mode = json.optString("mode", "local"),
                model = json.optNullableString("model"),
                notice = json.optNullableString("notice"),
                aiConfigured = json.optBoolean("ai_configured", false),
                actions = actions,
            )
        }

    suspend fun putWellnessPreferences(prefs: HydrationSettings) = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("daily_goal_ml", prefs.dailyGoalMl)
            .put("glass_ml", prefs.glassMl)
            .put("quiet_start", prefs.quietStart)
            .put("quiet_end", prefs.quietEnd)
            .put("reminders_enabled", prefs.remindersEnabled)
        if (prefs.fluidRestrictionMl != null) body.put("fluid_restriction_ml", prefs.fluidRestrictionMl) else body.put("fluid_restriction_ml", JSONObject.NULL)
        request("PUT", "/api/v1/wellness/preferences", body)
    }

    suspend fun listCredentials(): List<CredentialInfo> = withContext(Dispatchers.IO) {
        val json = request("GET", "/api/v1/credentials")
        val array = json.optJSONArray("credentials") ?: JSONArray()
        (0 until array.length()).mapNotNull { index -> array.optJSONObject(index)?.let(::parseCredential) }
    }

    suspend fun putCredential(
        slot: Int,
        provider: String,
        apiKey: String? = null,
        model: String? = null,
        label: String? = null,
        isActive: Boolean? = null,
        enabled: Boolean? = null,
    ): CredentialInfo = withContext(Dispatchers.IO) {
        val body = JSONObject().put("provider", provider)
        if (!apiKey.isNullOrBlank()) body.put("api_key", apiKey)
        if (model != null) body.put("model", model)
        if (label != null) body.put("label", label)
        if (isActive != null) body.put("is_active", isActive)
        if (enabled != null) body.put("enabled", enabled)
        parseCredential(request("PUT", "/api/v1/credentials/$slot", body))
    }

    suspend fun deleteCredential(slot: Int) {
        withContext(Dispatchers.IO) { request("DELETE", "/api/v1/credentials/$slot") }
    }

    suspend fun testCredential(slot: Int): CredentialInfo = withContext(Dispatchers.IO) {
        parseCredential(request("POST", "/api/v1/credentials/$slot/test", readTimeoutMs = 25_000))
    }

    /** Returns null when the server has no TTS key or the service fails, so the device voice can be used. */
    suspend fun synthesizeSpeech(text: String): TtsAudio? = withContext(Dispatchers.IO) {
        try {
            val json = request("POST", "/api/v1/voice/tts", JSONObject().put("text", text), readTimeoutMs = 25_000)
            val encoded = json.optString("audio_base64")
            if (encoded.isBlank()) return@withContext null
            val bytes = try {
                Base64.decode(encoded, Base64.DEFAULT)
            } catch (_: Exception) {
                return@withContext null
            }
            TtsAudio(bytes, json.optString("mime_type", "audio/mpeg"), json.optNullableString("model"))
        } catch (_: ApiException) {
            null
        }
    }

    suspend fun clearAssistantHistory() {
        withContext(Dispatchers.IO) { request("DELETE", "/api/v1/assistant/history") }
    }

    /** Returns records saved on the server for this user so a new or cleared device can restore them. */
    suspend fun pullSync(): List<PulledSyncItem> = withContext(Dispatchers.IO) {
        val json = request("GET", "/api/v1/sync/pull", readTimeoutMs = 30_000)
        val array = json.optJSONArray("items") ?: JSONArray()
        (0 until array.length()).mapNotNull { index ->
            val row = array.optJSONObject(index) ?: return@mapNotNull null
            val data = row.optJSONObject("data") ?: return@mapNotNull null
            val table = row.optString("table")
            val clientId = row.optString("client_id")
            if (table.isBlank() || clientId.isBlank()) null else PulledSyncItem(table, clientId, data)
        }
    }

    suspend fun pushSync(items: List<PendingSyncItem>): SyncPushResult = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext SyncPushResult(emptyList(), 0, 0)
        val array = JSONArray()
        items.forEach { item ->
            array.put(
                JSONObject()
                    .put("table", item.table)
                    .put("client_id", item.clientId)
                    .put("data", jsonFromMap(item.data))
            )
        }
        val json = request("POST", "/api/v1/sync/push", JSONObject().put("items", array), readTimeoutMs = 30_000)
        val receipts = mutableListOf<SyncReceipt>()
        val results = json.optJSONArray("results") ?: JSONArray()
        for (i in 0 until results.length()) {
            val row = results.optJSONObject(i) ?: continue
            receipts += SyncReceipt(
                table = row.optString("table"),
                clientId = row.optString("client_id"),
                synced = row.optString("status") == "synced",
            )
        }
        SyncPushResult(receipts, json.optInt("synced", 0), json.optInt("rejected", 0))
    }

    companion object {
        const val DEFAULT_BASE_URL = "http://10.0.2.2:8000"

        /** Accepts a bare host such as your-app.vercel.app and adds https://. Returns null when invalid. */
        fun normalizeUrl(raw: String): String? {
            var clean = raw.trim()
            if (clean.isEmpty() || clean.any { it.isWhitespace() }) return null
            if (!clean.startsWith("http://", ignoreCase = true) && !clean.startsWith("https://", ignoreCase = true)) {
                clean = "https://$clean"
            }
            clean = clean.trimEnd('/')
            return try {
                val uri = java.net.URI(clean)
                if (uri.scheme?.lowercase() !in setOf("http", "https") || uri.host.isNullOrBlank()) null else clean
            } catch (_: Exception) {
                null
            }
        }
    }
}

private fun JSONObject.optNullableString(key: String): String? =
    if (!has(key) || isNull(key)) null else optString(key).takeIf { it.isNotBlank() }
