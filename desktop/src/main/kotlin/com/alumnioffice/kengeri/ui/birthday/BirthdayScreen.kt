package com.alumnioffice.kengeri.ui.birthday

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.alumnioffice.kengeri.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.alumnioffice.kengeri.platform.collectAsStateWithLifecycle
import com.alumnioffice.kengeri.platform.NavHostController
import com.alumnioffice.kengeri.comms.EmailSender
import com.alumnioffice.kengeri.comms.Messaging
import com.alumnioffice.kengeri.container
import com.alumnioffice.kengeri.data.Alumni
import com.alumnioffice.kengeri.data.WishLog
import com.alumnioffice.kengeri.ui.common.EmptyState
import com.alumnioffice.kengeri.ui.common.ScreenScaffold
import com.alumnioffice.kengeri.ui.common.SectionTitle
import com.alumnioffice.kengeri.util.fillTemplate
import com.alumnioffice.kengeri.util.parseIso
import com.alumnioffice.kengeri.util.today
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.MonthDay
import java.time.format.DateTimeFormatter

/** Next occurrence of a birthday on or after [from]; 29 Feb falls on 28 Feb in common years. */
fun nextBirthday(dob: LocalDate, from: LocalDate): LocalDate {
    fun inYear(y: Int): LocalDate {
        val md = MonthDay.of(dob.month, dob.dayOfMonth)
        return if (md.isValidYear(y)) md.atYear(y) else LocalDate.of(y, 2, 28)
    }
    val thisYear = inYear(from.year)
    return if (thisYear.isBefore(from)) inYear(from.year + 1) else thisYear
}

@Composable
fun BirthdayScreen(nav: NavHostController) {
    val ctx = LocalContext.current
    val c = ctx.container
    val s = c.settings
    val scope = rememberCoroutineScope()
    val withDob by c.db.alumni().observeWithDob().collectAsStateWithLifecycle(emptyList())
    val depts by c.db.departments().observeAll().collectAsStateWithLifecycle(emptyList())
    val todayStr = today()
    val sent by remember(todayStr) { c.db.wishes().observeSentOn(todayStr) }.collectAsStateWithLifecycle(emptyList())
    val deptName = depts.associate { it.id to it.name }
    var busy by remember { mutableStateOf<String?>(null) }

    val now = LocalDate.now()
    val withNext = withDob.mapNotNull { a -> parseIso(a.dob)?.let { a to nextBirthday(it, now) } }
    val todays = withNext.filter { it.second == now }.map { it.first }
    val upcoming = withNext.filter { it.second.isAfter(now) && !it.second.isAfter(now.plusDays(30)) }.sortedBy { it.second }

    fun waText(a: Alumni) = fillTemplate(s.birthdayWhatsApp, a.name, deptName[a.departmentId] ?: "", a.batchYear, s.officeName, a.organisation)
    fun subject(a: Alumni) = fillTemplate(s.birthdaySubject, a.name, deptName[a.departmentId] ?: "", a.batchYear, s.officeName)
    fun body(a: Alumni) = fillTemplate(s.birthdayEmailBody, a.name, deptName[a.departmentId] ?: "", a.batchYear, s.officeName, a.organisation)

    fun sendEmail(a: Alumni) {
        if (!s.smtpConfigured) {
            Messaging.emailDraft(ctx, listOf(a.email), subject(a), body(a))
            scope.launch { c.db.wishes().upsert(WishLog(alumniId = a.id, date = todayStr, channel = "EMAIL")) }
            return
        }
        scope.launch {
            busy = "Sending to ${a.name}…"
            try {
                EmailSender.send(s, a.email, subject(a), body(a))
                c.db.wishes().upsert(WishLog(alumniId = a.id, date = todayStr, channel = "EMAIL"))
                Messaging.toast(ctx, "Sent to ${a.email}")
            } catch (e: Exception) {
                Messaging.toast(ctx, "E-mail failed: ${e.message}")
            }
            busy = null
        }
    }

    ScreenScaffold(
        title = "Birthday wishes",
        actions = { IconButton(onClick = { nav.navigate("settings") }) { Icon(Icons.Filled.EditNote, "Edit templates") } },
    ) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 64.dp)) {
            item {
                AssistChip(
                    onClick = { nav.navigate("settings") },
                    label = {
                        Text(
                            if (s.autoEmailBirthdays && s.smtpConfigured) "Automatic e-mail wishes ON at ${s.birthdayHour}:00"
                            else if (s.smtpConfigured) "Automatic e-mail wishes are off (Settings)"
                            else "Set up SMTP in Settings to send e-mail wishes automatically"
                        )
                    },
                    leadingIcon = { Icon(Icons.Filled.Schedule, null) },
                )
                busy?.let { LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 8.dp)); Text(it) }
                SectionTitle("Today · ${now.format(DateTimeFormatter.ofPattern("d MMMM"))}")
                if (todays.isEmpty()) EmptyState("No birthdays today")
                else if (todays.any { it.email.isNotBlank() } && s.smtpConfigured) {
                    Button(
                        onClick = {
                            scope.launch {
                                var ok = 0; var fail = 0
                                for (a in todays.filter { it.email.isNotBlank() && "${it.id}:EMAIL" !in sent }) {
                                    busy = "Sending to ${a.name}…"
                                    try {
                                        EmailSender.send(s, a.email, subject(a), body(a))
                                        c.db.wishes().upsert(WishLog(alumniId = a.id, date = todayStr, channel = "EMAIL")); ok++
                                    } catch (e: Exception) { fail++ }
                                }
                                busy = null
                                Messaging.toast(ctx, "E-mailed $ok" + if (fail > 0) ", $fail failed" else "")
                            }
                        },
                        enabled = busy == null,
                    ) { Icon(Icons.Filled.Send, null); Spacer(Modifier.width(8.dp)); Text("E-mail everyone not yet wished") }
                }
            }
            items(todays, key = { "t" + it.id }) { a ->
                val emailed = "${a.id}:EMAIL" in sent
                val whatsapped = "${a.id}:WHATSAPP" in sent
                ElevatedCard(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Cake, null, tint = MaterialTheme.colorScheme.secondary)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(a.name, fontWeight = FontWeight.SemiBold)
                            val age = parseIso(a.dob)?.let { now.year - it.year }
                            Text(listOfNotNull(deptName[a.departmentId], a.batchYear?.let { "Batch $it" }, age?.let { "turns $it" }).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            val status = listOfNotNull(if (emailed) "e-mailed ✓" else null, if (whatsapped) "WhatsApp ✓" else null).joinToString("  ")
                            if (status.isNotEmpty()) Text(status, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                        if (a.phone.isNotBlank()) FilledTonalIconButton(onClick = {
                            Messaging.whatsApp(ctx, a.phone, waText(a))
                            scope.launch { c.db.wishes().upsert(WishLog(alumniId = a.id, date = todayStr, channel = "WHATSAPP")) }
                        }) { Icon(Icons.AutoMirrored.Filled.Chat, "WhatsApp") }
                        if (a.email.isNotBlank()) FilledTonalIconButton(onClick = { sendEmail(a) }, enabled = busy == null) {
                            Icon(Icons.Filled.Email, "E-mail")
                        }
                    }
                }
            }
            item { SectionTitle("Next 30 days") }
            if (upcoming.isEmpty()) item { EmptyState("No birthdays in the next 30 days") }
            items(upcoming, key = { "u" + it.first.id }) { (a, d) ->
                ListItem(
                    headlineContent = { Text(a.name) },
                    supportingContent = { Text(listOfNotNull(deptName[a.departmentId], a.batchYear?.let { "Batch $it" }).joinToString(" · ")) },
                    trailingContent = { Text(d.format(DateTimeFormatter.ofPattern("EEE, d MMM"))) },
                )
            }
        }
    }
}
