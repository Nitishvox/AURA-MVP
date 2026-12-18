package com.aura.core.network

import org.json.JSONObject

class ApiException(val statusCode: Int, override val message: String) : Exception(message)

data class AuthSession(
    val token: String,
    val expiresAt: Long,
    val user: com.aura.core.common.AuthUser,
)

data class AssistantAction(
    val tool: String,
    val ok: Boolean,
    val message: String,
    val error: String?,
    val data: JSONObject?,
)

data class AssistantResponse(
    val reply: String,
    val sessionId: String,
    val mode: String,
    val model: String?,
    val notice: String?,
    val aiConfigured: Boolean,
    val actions: List<AssistantAction>,
)

data class TtsAudio(val bytes: ByteArray, val mimeType: String, val model: String?)

data class ProfileSnapshot(
    val name: String,
    val email: String,
    val timezone: String,
    val theme: String,
    val onboarded: Boolean,
)

data class PulledSyncItem(
    val table: String,
    val clientId: String,
    val data: JSONObject,
)

data class SyncPushResult(
    val receipts: List<com.aura.core.database.SyncReceipt>,
    val synced: Int,
    val rejected: Int,
)
