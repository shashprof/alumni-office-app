package com.alumnioffice.kengeri

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import com.alumnioffice.kengeri.data.AppDatabase
import com.alumnioffice.kengeri.data.SEED_DEPARTMENTS
import com.alumnioffice.kengeri.data.Settings
import com.alumnioffice.kengeri.work.Scheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

class AppContainer(context: Context) {
    val db: AppDatabase = AppDatabase.build(context)
    val settings = Settings(context)
    val flyersDir: File = File(context.filesDir, "flyers").apply { mkdirs() }
    val reportPhotosDir: File = File(context.filesDir, "report_photos").apply { mkdirs() }
    val alumniPhotosDir: File = File(context.filesDir, "alumni_photos").apply { mkdirs() }
    /** Event documents, photos, brochures and certificates (videos over 25 MB are not put in the Drive backup). */
    val eventFilesDir: File = File(context.filesDir, "event_files").apply { mkdirs() }
}

class AlumniApp : Application() {
    lateinit var container: AppContainer
        private set
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        createChannels()
        appScope.launch {
            if (container.db.departments().count() == 0) container.db.departments().upsertAll(SEED_DEPARTMENTS)
        }
        Scheduler.scheduleBirthdays(this, container.settings.birthdayHour, replace = false)
        if (container.settings.driveAutoSync) Scheduler.scheduleDriveSync(this, true)
    }

    private fun createChannels() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_BIRTHDAY, "Birthday reminders", NotificationManager.IMPORTANCE_DEFAULT))
        nm.createNotificationChannel(NotificationChannel(CH_SYNC, "Google Drive sync", NotificationManager.IMPORTANCE_LOW))
    }

    companion object {
        const val CH_BIRTHDAY = "birthdays"
        const val CH_SYNC = "sync"
    }
}

val Context.container: AppContainer get() = (applicationContext as AlumniApp).container
