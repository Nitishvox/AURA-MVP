package com.aura.app

import com.aura.core.database.AuraRepository
import com.aura.core.network.ApiException
import com.aura.core.network.AuraApiClient
import com.aura.core.security.TokenStore

data class SyncOutcome(
    val message: String,
    val success: Boolean,
    val unauthorized: Boolean = false,
    val synced: Int = 0,
)

/** Pushes locally queued records to the authenticated user's backend records. */
class SyncManager(
    private val repository: AuraRepository,
    private val apiClient: AuraApiClient,
    private val tokenStore: TokenStore,
) {
    suspend fun syncNow(): SyncOutcome {
        tokenStore.getToken() ?: return SyncOutcome("Sign in to sync your records.", success = false, unauthorized = true)
        val profile = repository.currentProfile()
        apiClient.setBaseUrl(profile.serverUrl)
        val pending = repository.pendingSyncItems()
        if (pending.isEmpty()) {
            repository.updateProfile { it.copy(lastSyncAt = System.currentTimeMillis()) }
            return SyncOutcome("Everything is synced.", success = true)
        }
        return try {
            val result = apiClient.pushSync(pending)
            repository.markSynced(result.receipts)
            repository.updateProfile { it.copy(lastSyncAt = System.currentTimeMillis()) }
            val message = if (result.rejected > 0) {
                "Synced ${result.synced} item(s). ${result.rejected} item(s) were rejected by the server."
            } else {
                "Synced ${result.synced} item(s)."
            }
            SyncOutcome(message, success = true, synced = result.synced)
        } catch (error: ApiException) {
            if (error.statusCode == 401) {
                SyncOutcome("Session expired. Sign in again in Settings.", success = false, unauthorized = true)
            } else {
                SyncOutcome(error.message, success = false)
            }
        }
    }
}
