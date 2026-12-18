package com.aura.app

import android.content.Context
import com.aura.core.database.AuraDatabase
import com.aura.core.database.AuraRepository
import com.aura.core.network.AuraApiClient
import com.aura.core.security.TokenStore

class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val database: AuraDatabase = AuraDatabase.get(context)
    val repository: AuraRepository = AuraRepository(database)
    val tokenStore: TokenStore = TokenStore(context)
    val apiClient: AuraApiClient = AuraApiClient(
        tokenProvider = { tokenStore.getToken() },
        clientSecretProvider = { tokenStore.getServerKey() },
    )
    val syncManager: SyncManager = SyncManager(repository, apiClient, tokenStore)
}
