package com.aura.core.network

import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * AURA1 request protection shared with the backend:
 *  - HMAC-SHA256 request signing stops tampering and replay.
 *  - AES-256-GCM encrypts JSON request bodies and server replies.
 * Both 256-bit keys come from the one server access key entered in Settings.
 */
internal class RequestSecurity(secret: String) {
    private val encKey: ByteArray
    private val macKey: ByteArray
    private val random = SecureRandom()

    init {
        val raw = secret.toByteArray(Charsets.UTF_8)
        encKey = hmacSha256(raw, "AURA-v1-enc".toByteArray(Charsets.UTF_8))
        macKey = hmacSha256(raw, "AURA-v1-mac".toByteArray(Charsets.UTF_8))
    }

    fun newNonce(): String {
        val bytes = ByteArray(16)
        random.nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.NO_WRAP or Base64.URL_SAFE or Base64.NO_PADDING)
    }

    fun signature(method: String, path: String, timestamp: Long, nonce: String, body: ByteArray): String {
        val canonical = "AURA1\n${method.uppercase()}\n$path\n$timestamp\n$nonce\n${sha256Hex(body)}"
        return hmacSha256(macKey, canonical.toByteArray(Charsets.UTF_8)).toHex()
    }

    fun encryptRequest(method: String, path: String, timestamp: Long, nonce: String, plaintext: ByteArray): ByteArray {
        val iv = ByteArray(12)
        random.nextBytes(iv)
        val aad = "AURA1Q\n${method.uppercase()}\n$path\n$timestamp\n$nonce".toByteArray(Charsets.UTF_8)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(encKey, "AES"), GCMParameterSpec(128, iv))
        cipher.updateAAD(aad)
        return iv + cipher.doFinal(plaintext)
    }

    fun decryptResponse(method: String, path: String, timestamp: Long, nonce: String, envelope: ByteArray): ByteArray {
        require(envelope.size > 12 + 16) { "Encrypted reply is too short." }
        val iv = envelope.copyOfRange(0, 12)
        val body = envelope.copyOfRange(12, envelope.size)
        val aad = "AURA1R\n${method.uppercase()}\n$path\n$timestamp\n$nonce".toByteArray(Charsets.UTF_8)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(encKey, "AES"), GCMParameterSpec(128, iv))
        cipher.updateAAD(aad)
        return cipher.doFinal(body)
    }

    private fun sha256Hex(data: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(data).toHex()

    private fun hmacSha256(key: ByteArray, data: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal(data)
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
}
