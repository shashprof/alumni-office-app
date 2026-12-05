package com.alumnioffice.kengeri.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.time.Duration
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

object Scheduler {
    private const val BIRTHDAY = "daily-birthdays"
    private const val SYNC = "drive-sync"

    fun scheduleBirthdays(context: Context, hour: Int, replace: Boolean) {
        val nowDt = LocalDateTime.now()
        var next = nowDt.withHour(hour).withMinute(0).withSecond(0).withNano(0)
        if (!next.isAfter(nowDt)) next = next.plusDays(1)
        val delay = Duration.between(nowDt, next).toMinutes()
        val req = PeriodicWorkRequestBuilder<BirthdayWorker>(1, TimeUnit.DAYS)
            .setInitialDelay(delay, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            BIRTHDAY,
            if (replace) ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE else ExistingPeriodicWorkPolicy.KEEP,
            req,
        )
    }

    fun runBirthdaysNow(context: Context) {
        WorkManager.getInstance(context).enqueue(OneTimeWorkRequestBuilder<BirthdayWorker>().build())
    }

    fun scheduleDriveSync(context: Context, enabled: Boolean) {
        val wm = WorkManager.getInstance(context)
        if (!enabled) { wm.cancelUniqueWork(SYNC); return }
        val req = PeriodicWorkRequestBuilder<DriveSyncWorker>(12, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        wm.enqueueUniquePeriodicWork(SYNC, ExistingPeriodicWorkPolicy.KEEP, req)
    }
}
