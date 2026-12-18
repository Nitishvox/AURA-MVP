package com.aura.core.database

/** One local record waiting to be pushed to the backend. `clientId` is the local row id. */
data class PendingSyncItem(
    val table: String,
    val clientId: String,
    val data: Map<String, Any?>,
)

/** Result for one pushed item. Only `synced == true` records are marked clean. */
data class SyncReceipt(
    val table: String,
    val clientId: String,
    val synced: Boolean,
)
