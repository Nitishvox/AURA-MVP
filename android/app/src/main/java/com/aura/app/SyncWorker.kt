package com.aura.app

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

class SyncWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as? AuraApp ?: return Result.success()
        return try {
            app.container.syncManager.syncNow()
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }
}
