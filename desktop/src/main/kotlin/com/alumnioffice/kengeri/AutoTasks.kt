package com.alumnioffice.kengeri

import com.alumnioffice.kengeri.comms.EmailSender
import com.alumnioffice.kengeri.data.Alumni
import com.alumnioffice.kengeri.data.WishLog
import com.alumnioffice.kengeri.drive.BackupManager
import com.alumnioffice.kengeri.drive.DesktopAuth
import com.alumnioffice.kengeri.util.fillTemplate
import com.alumnioffice.kengeri.util.today
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** Daily birthday job and periodic Drive sync, run while the app is open (or in the tray). */
object AutoTasks {
    suspend fun birthdaysToday(): List<Alumni> {
        val d = LocalDate.now()
        val md = d.format(DateTimeFormatter.ofPattern("MM-dd"))
        val keys = if (!d.isLeapYear && md == "02-28") listOf(md, "02-29") else listOf(md)
        return App.db.alumni().birthdaysOn(keys)
    }

    /** Sends today's e-mail wishes not yet sent. Returns (people today, e-mailed, failed). */
    suspend fun runBirthdays(): Triple<Int, Int, Int> {
        val s = App.settings
        val list = birthdaysToday()
        var ok = 0; var fail = 0
        if (s.autoEmailBirthdays && s.smtpConfigured) {
            val depts = App.db.departments().all().associateBy { it.id }
            val date = today()
            for (a in list) {
                if (a.email.isBlank() || App.db.wishes().count(a.id, date, "EMAIL") > 0) continue
                val dept = depts[a.departmentId]?.name ?: ""
                try {
                    EmailSender.send(
                        s, a.email,
                        fillTemplate(s.birthdaySubject, a.name, dept, a.batchYear, s.officeName),
                        fillTemplate(s.birthdayEmailBody, a.name, dept, a.batchYear, s.officeName, a.organisation),
                    )
                    App.db.wishes().upsert(WishLog(alumniId = a.id, date = date, channel = "EMAIL")); ok++
                } catch (e: Exception) { fail++ }
            }
        }
        s.lastBirthdayRun = today()
        return Triple(list.size, ok, fail)
    }

    fun start(scope: CoroutineScope, notify: (title: String, text: String) -> Unit) {
        scope.launch {
            delay(5_000)
            while (true) {
                val s = App.settings
                try {
                    if (s.lastBirthdayRun != today() && LocalTime.now().hour >= s.birthdayHour) {
                        val (n, ok, fail) = runBirthdays()
                        if (n > 0) notify(
                            "$n alumni birthday${if (n > 1) "s" else ""} today",
                            buildString {
                                if (ok > 0) append("E-mailed automatically: $ok. ")
                                if (fail > 0) append("E-mail failed: $fail. ")
                                append("Open Birthdays to send WhatsApp wishes.")
                            },
                        )
                    }
                } catch (_: Exception) {}
                try {
                    if (s.lastEventAutomation != today() && LocalTime.now().hour >= s.birthdayHour) {
                        val summary = com.alumnioffice.kengeri.events.EventAutomation.run(App.db, s, com.alumnioffice.kengeri.reports.ReportFiles.docsDir(null))
                        if (summary.isNotBlank()) notify("Event automation", summary.lines().take(4).joinToString("\n"))
                    }
                } catch (_: Exception) {}
                try {
                    if (s.driveAutoSync && s.driveConnected && System.currentTimeMillis() - s.lastSync > 12 * 3600_000L) {
                        DesktopAuth.token()?.let { BackupManager().sync(it) }
                    }
                } catch (e: Exception) { s.lastSyncMessage = "Background sync failed: ${e.message}" }
                delay(15 * 60_000L)
            }
        }
    }
}
