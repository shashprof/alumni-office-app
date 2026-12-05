package com.alumnioffice.kengeri.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.alumnioffice.kengeri.container
import com.alumnioffice.kengeri.drive.BackupManager
import com.alumnioffice.kengeri.drive.DriveAuth

/** Background two-way sync with Google Drive (only after the user has connected Drive once). */
class DriveSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val c = applicationContext.container
        if (!c.settings.driveConnected) return Result.success()
        val token = DriveAuth.silentToken(applicationContext) ?: return Result.success()
        return try {
            BackupManager(applicationContext).sync(token)
            Result.success()
        } catch (e: Exception) {
            c.settings.lastSyncMessage = "Background sync failed: ${e.message}"
            if (runAttemptCount < 3) Result.retry() else Result.success()
        }
    }
}
