package com.alumnioffice.kengeri.work

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.alumnioffice.kengeri.AlumniApp
import com.alumnioffice.kengeri.MainActivity
import com.alumnioffice.kengeri.R
import com.alumnioffice.kengeri.comms.EmailSender
import com.alumnioffice.kengeri.container
import com.alumnioffice.kengeri.data.Alumni
import com.alumnioffice.kengeri.data.AppDatabase
import com.alumnioffice.kengeri.data.WishLog
import com.alumnioffice.kengeri.util.fillTemplate
import com.alumnioffice.kengeri.util.today
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Runs every morning: finds today's birthdays, optionally e-mails them, and posts a reminder. */
class BirthdayWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val c = applicationContext.container
        // Event automation: form imports, confirmations, reminders, volunteer/task notices, post-event mails.
        try {
            if (c.settings.lastEventAutomation != com.alumnioffice.kengeri.util.today())
                com.alumnioffice.kengeri.events.EventAutomation.run(c.db, c.settings, java.io.File(applicationContext.filesDir, "reports").apply { mkdirs() })
        } catch (e: Exception) { }
        val list = birthdaysToday(c.db)
        if (list.isEmpty()) return Result.success()

        val s = c.settings
        var emailed = 0
        var failed = 0
        if (s.autoEmailBirthdays && s.smtpConfigured) {
            val depts = c.db.departments().all().associateBy { it.id }
            val date = today()
            for (a in list) {
                if (a.email.isBlank() || c.db.wishes().count(a.id, date, "EMAIL") > 0) continue
                val dept = depts[a.departmentId]?.name ?: ""
                try {
                    EmailSender.send(
                        s, a.email,
                        fillTemplate(s.birthdaySubject, a.name, dept, a.batchYear, s.officeName),
                        fillTemplate(s.birthdayEmailBody, a.name, dept, a.batchYear, s.officeName, a.organisation),
                    )
                    c.db.wishes().upsert(WishLog(alumniId = a.id, date = date, channel = "EMAIL"))
                    emailed++
                } catch (e: Exception) {
                    failed++
                }
            }
        }
        notify(list, emailed, failed)
        return Result.success()
    }

    private fun notify(list: List<Alumni>, emailed: Int, failed: Int) {
        if (ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
            android.os.Build.VERSION.SDK_INT >= 33
        ) return
        val open = PendingIntent.getActivity(
            applicationContext, 1,
            Intent(applicationContext, MainActivity::class.java).putExtra(MainActivity.EXTRA_TAB, "birthdays"),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val names = list.take(5).joinToString(", ") { it.name } + if (list.size > 5) " and ${list.size - 5} more" else ""
        val extra = buildString {
            if (emailed > 0) append("\nE-mailed automatically: $emailed")
            if (failed > 0) append("\nE-mail failed: $failed (check SMTP settings)")
            append("\nTap to send WhatsApp wishes.")
        }
        val n = NotificationCompat.Builder(applicationContext, AlumniApp.CH_BIRTHDAY)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("${list.size} alumni birthday${if (list.size > 1) "s" else ""} today")
            .setContentText(names)
            .setStyle(NotificationCompat.BigTextStyle().bigText(names + extra))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try { NotificationManagerCompat.from(applicationContext).notify(1001, n) } catch (_: SecurityException) {}
    }

    companion object {
        /** Today's birthdays; people born on 29 Feb are wished on 28 Feb in non-leap years. */
        suspend fun birthdaysToday(db: AppDatabase): List<Alumni> {
            val d = LocalDate.now()
            val md = d.format(DateTimeFormatter.ofPattern("MM-dd"))
            val keys = if (!d.isLeapYear && md == "02-28") listOf(md, "02-29") else listOf(md)
            return db.alumni().birthdaysOn(keys)
        }
    }
}
