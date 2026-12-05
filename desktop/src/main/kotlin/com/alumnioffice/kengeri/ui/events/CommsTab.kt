package com.alumnioffice.kengeri.ui.events

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.alumnioffice.kengeri.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.alumnioffice.kengeri.comms.Messaging
import com.alumnioffice.kengeri.container
import com.alumnioffice.kengeri.data.*
import com.alumnioffice.kengeri.events.*
import com.alumnioffice.kengeri.ui.common.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class Aud(val label: String) {
    REGISTERED("Everyone registered (not cancelled)"),
    NOT_IN("Registered, not yet checked in"),
    ATTENDED("Attended"),
    NO_SHOW("Registered but did not attend"),
    WAITLIST("Waitlisted"),
    INVITED("Invited alumni (Overview list)"),
    ALUMNI("Alumni database (choose department / batch)"),
    SPEAKERS("Speakers & guests"),
    VOLUNTEERS("Alumni volunteers"),
    SPONSORS("Sponsors"),
}

enum class Channel(val label: String) { EMAIL("E-mail"), WHATSAPP("WhatsApp"), SMS("SMS") }

/** Quick presets: template + audience. */
private val PRESETS = listOf(
    Triple("Invitation", Templates.INVITATION, Aud.ALUMNI),
    Triple("Announcement", Templates.ANNOUNCEMENT, Aud.ALUMNI),
    Triple("Reminder", Templates.REMINDER, Aud.NOT_IN),
    Triple("Thank you", Templates.THANKS, Aud.ATTENDED),
    Triple("Follow-up", Templates.FOLLOW_UP, Aud.REGISTERED),
    Triple("Volunteers", Templates.VOLUNTEER, Aud.VOLUNTEERS),
)

@Composable
fun CommsTab(ev: Ev) {
    val ctx = LocalContext.current
    val c = ctx.container
    val s = c.settings
    val scope = rememberCoroutineScope()
    val e = ev.e
    val customTemplates = ev.of(K.DOC).filter { it.category == "Invitation template" && it.notes.isNotBlank() }
    var templateName by remember { mutableStateOf(Templates.INVITATION.name) }
    var subject by remember { mutableStateOf(Templates.INVITATION.subject) }
    var body by remember { mutableStateOf(Templates.INVITATION.body) }
    var aud by remember { mutableStateOf(Aud.ALUMNI) }
    var channel by remember { mutableStateOf(Channel.EMAIL) }
    var dept by remember { mutableStateOf("") }
    var batch by remember { mutableStateOf(e.reunionBatch?.toString() ?: "") }
    var attachTickets by remember { mutableStateOf(false) }
    var attachFlyer by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf<String?>(null) }
    var manual by remember { mutableStateOf<List<Recipient>?>(null) }
    val flyer = File(c.flyersDir, e.flyerFile).takeIf { e.flyerFile.isNotBlank() && it.exists() }

    fun pick(t: MsgTemplate) { templateName = t.name; subject = t.subject; body = t.body }

    fun recipients(): List<Recipient> {
        fun regs(f: (EventItem) -> Boolean) = ev.regs.filter(f).map { Recipient(it.title, it.email, it.phone, it) }
        val byId = ev.alumni.associateBy { it.id }
        return when (aud) {
            Aud.REGISTERED -> regs { it.status != RegStatus.CANCELLED }
            Aud.NOT_IN -> regs { it.status == RegStatus.REGISTERED || it.status == RegStatus.CONFIRMED }
            Aud.ATTENDED -> regs { it.status == RegStatus.ATTENDED }
            Aud.NO_SHOW -> regs { it.status == RegStatus.NO_SHOW || ((it.status == RegStatus.REGISTERED || it.status == RegStatus.CONFIRMED) && ev.meta.flag(Meta.COMPLETED).isNotBlank()) }
            Aud.WAITLIST -> regs { it.status == RegStatus.WAITLISTED }
            Aud.INVITED -> ev.rsvps.mapNotNull { byId[it.alumniId] }.map { Recipient(it.name, it.email, it.phone) }
            Aud.ALUMNI -> ev.alumni.filter { !it.deleted && (dept.isBlank() || it.departmentId == dept) && (batch.isBlank() || it.batchYear?.toString() == batch) }
                .map { Recipient(it.name, it.email, it.phone) }
            Aud.SPEAKERS -> ev.of(K.SPEAKER).filter { it.status != "Declined" }.map { Recipient(it.title, it.email, it.phone, it) }
            Aud.VOLUNTEERS -> ev.of(K.VOLUNTEER).map { v -> Recipient(v.title, v.email, v.phone, v, mapOf("role" to v.category, "duties" to v.notes,
                "shift" to listOf(EventStats.pretty(v.date), listOf(v.time, v.endTime).filter { it.isNotBlank() }.joinToString("–")).filter { it.isNotBlank() }.joinToString(", "))) }
            Aud.SPONSORS -> ev.of(K.SPONSOR).map { Recipient(it.person.ifBlank { it.title }, it.email, it.phone, it) }
        }
    }
    val rec = recipients()
    val reachable = when (channel) { Channel.EMAIL -> rec.count { it.email.contains('@') }; else -> rec.count { EventMessages.normalisePhone(it.phone).length >= 11 } }
    val isRegAudience = aud in setOf(Aud.REGISTERED, Aud.NOT_IN, Aud.ATTENDED, Aud.WAITLIST)

    LazyColumn(contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 96.dp)) {
        item {
            Text("Quick start", style = MaterialTheme.typography.labelLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PRESETS.forEach { (label, t, a) -> AssistChip(onClick = { pick(t); aud = a; attachTickets = t == Templates.REMINDER }, label = { Text(label) }) }
            }
            SelectField("Message template", templateName,
                (Templates.all.map { it.name to it.name } + customTemplates.map { "doc:${it.id}" to "Template: ${it.title}" }), { n ->
                    Templates.all.firstOrNull { it.name == n }?.let { pick(it) }
                        ?: customTemplates.firstOrNull { "doc:${it.id}" == n }?.let { d -> templateName = n; subject = "{event}"; body = d.notes }
                })
            Field("Subject (e-mail)", subject, { subject = it })
            Field("Message", body, { body = it }, singleLine = false, minLines = 6)
            Text("Placeholders: {name} {event} {date} {time} {venue} {link} {code} (ticket) {feedback} {office}; for volunteers {role} {shift} {duties}. A line whose placeholders are all empty is left out.",
                style = MaterialTheme.typography.labelSmall)
            SectionTitle("Send to")
            SelectField("Audience", aud, Aud.values().map { it to it.label }, { aud = it })
            if (aud == Aud.ALUMNI) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SelectField("Department", dept, listOf("" to "All departments") + ev.depts.map { it.id to it.name }, { dept = it }, Modifier.weight(2f))
                Field("Batch", batch, { batch = it.filter { ch -> ch.isDigit() }.take(4) }, Modifier.weight(1f))
            }
            Row(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Channel.values().forEach { ch -> FilterChip(channel == ch, { channel = ch }, label = { Text(ch.label) },
                    leadingIcon = { Icon(when (ch) { Channel.EMAIL -> Icons.Filled.Email; Channel.WHATSAPP -> Icons.Filled.Chat; Channel.SMS -> Icons.Filled.Sms }, null) }) }
            }
            Text("${rec.size} people · $reachable reachable by ${channel.label}", fontWeight = FontWeight.SemiBold)
            when (channel) {
                Channel.EMAIL -> {
                    if (isRegAudience) SwitchRow("Attach each person's QR ticket (PDF)", attachTickets, { attachTickets = it })
                    if (flyer != null) SwitchRow("Attach the event flyer", attachFlyer && !attachTickets, { attachFlyer = it }, if (attachTickets) "Only one attachment per e-mail: the ticket is used" else null)
                    if (!s.smtpConfigured) Text("Set up e-mail (SMTP) in Settings to send personal e-mails from the app. Without it, a BCC draft opens in your mail app.", style = MaterialTheme.typography.labelSmall)
                }
                Channel.WHATSAPP -> Text(if (s.whatsAppGatewayUrl.isNotBlank()) "Sent automatically through the WhatsApp Business API gateway set in Settings."
                    else "WhatsApp opens a chat for each person with the message filled in; tap Send in WhatsApp. To send automatically, add a WhatsApp Business API gateway in Settings.", style = MaterialTheme.typography.labelSmall)
                Channel.SMS -> Text(if (s.smtpConfigured && s.smsGatewayUrl.isNotBlank()) "Sent through the SMS gateway set in Settings, personalised for each person."
                    else if (s.smsGatewayUrl.isNotBlank()) "Sent through the SMS gateway set in Settings."
                    else if (EventFiles.CAN_SCAN_CAMERA) "Opens the phone's SMS app with all numbers and the message (not personalised). Add an SMS gateway in Settings to send personalised SMS automatically."
                    else "Copies the numbers and the message for your SMS provider. Add an SMS gateway in Settings to send directly.", style = MaterialTheme.typography.labelSmall)
            }
            Spacer(Modifier.height(8.dp))
            Button(enabled = reachable > 0 && busy == null, modifier = Modifier.fillMaxWidth(), onClick = {
                val list = rec
                when (channel) {
                    Channel.EMAIL -> if (!s.smtpConfigured) {
                        Messaging.emailDraft(ctx, list.mapNotNull { it.email.takeIf { m -> m.contains('@') } }, EventMessages.fill(subject, EventMessages.values(e, ev.meta, s.officeName, null)),
                            EventMessages.fill(body, EventMessages.values(e, ev.meta, s.officeName, null).filterKeys { it != "name" }), bcc = true)
                        ev.upsert(EventMessages.log(e, "E-mail draft", subject, aud.label, list.count { it.email.contains('@') }, 0))
                    } else {
                        busy = "Sending…"
                        scope.launch {
                            val out = EventFiles.outDir(ctx)
                            val (ok, fail) = withContext(Dispatchers.IO) {
                                EventMessages.email(s, list, subject, body, e, ev.meta, attach = { r ->
                                    when {
                                        attachTickets && r.item?.kind == K.REG -> EventOps.ticketFile(out, e, r.item, s.officeName)
                                        attachFlyer && flyer != null -> flyer
                                        else -> null
                                    }
                                }, onProgress = { i, n -> busy = "Sending $i of $n…" })
                            }
                            ev.upsert(EventMessages.log(e, "E-mail", EventMessages.fill(subject, EventMessages.values(e, ev.meta, s.officeName, null)), aud.label, ok, fail))
                            busy = null
                            Messaging.toast(ctx, "Sent: $ok" + if (fail > 0) ", failed: $fail" else "")
                        }
                    }
                    Channel.WHATSAPP -> if (s.whatsAppGatewayUrl.isBlank()) manual = list.filter { EventMessages.normalisePhone(it.phone).length >= 11 }
                        else gatewaySend(ev, s.whatsAppGatewayUrl, "WhatsApp (API)", list, body, aud.label, { busy = it }, scope, s.officeName) { Messaging.toast(ctx, it) }
                    Channel.SMS -> if (s.smsGatewayUrl.isBlank()) {
                        EventFiles.sms(ctx, list.map { it.phone }, EventMessages.fill(body, EventMessages.values(e, ev.meta, s.officeName, null)))
                        ev.upsert(EventMessages.log(e, "SMS (device)", templateName, aud.label, reachable, 0))
                    } else gatewaySend(ev, s.smsGatewayUrl, "SMS (gateway)", list, body, aud.label, { busy = it }, scope, s.officeName) { Messaging.toast(ctx, it) }
                }
            }) { Icon(Icons.Filled.Send, null); Spacer(Modifier.width(8.dp)); Text("Send ${channel.label} to $reachable") }
            busy?.let { LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 6.dp)); Text(it, style = MaterialTheme.typography.bodySmall) }
            SectionTitle("Messages sent (${ev.of(K.MSG).size})")
        }
        items(ev.of(K.MSG).sortedByDescending { it.date + it.time }, key = { it.id }) { m ->
            ListItem(headlineContent = { Text(m.title) },
                supportingContent = { Text("${EventStats.pretty(m.date)} ${m.time} · ${m.category} · ${m.notes}") },
                trailingContent = { Text("${m.amount.toInt()} sent" + if (m.amount2 > 0) "\n${m.amount2.toInt()} failed" else "", style = MaterialTheme.typography.labelMedium) })
            HorizontalDivider()
        }
    }

    manual?.let { list ->
        var sent by remember { mutableStateOf(setOf<String>()) }
        AlertDialog(
            onDismissRequest = { manual = null },
            title = { Text("WhatsApp: ${list.size} people") },
            text = {
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(list) { r ->
                        val key = r.phone + r.name
                        ListItem(headlineContent = { Text(r.name) }, supportingContent = { Text(r.phone) },
                            trailingContent = {
                                if (key in sent) Icon(Icons.Filled.Check, "Sent", tint = MaterialTheme.colorScheme.primary)
                                else Button(onClick = {
                                    Messaging.whatsApp(ctx, r.phone, EventMessages.fill(body, EventMessages.values(e, ev.meta, s.officeName, r))); sent = sent + key
                                }) { Text("Send") }
                            })
                    }
                }
            },
            confirmButton = { TextButton(onClick = { ev.upsert(EventMessages.log(e, "WhatsApp", templateName, aud.label, sent.size, 0)); manual = null }) { Text("Done") } },
        )
    }
}

private fun gatewaySend(ev: Ev, url: String, label: String, list: List<Recipient>, body: String, audience: String, busy: (String?) -> Unit,
                        scope: kotlinx.coroutines.CoroutineScope, office: String, toast: (String) -> Unit) {
    busy("Sending…")
    scope.launch {
        var ok = 0; var fail = 0
        val targets = list.filter { EventMessages.normalisePhone(it.phone).length >= 11 }
        targets.forEachIndexed { i, r ->
            try { if (EventMessages.gateway(url, r.phone, EventMessages.fill(body, EventMessages.values(ev.e, ev.meta, office, r)))) ok++ else fail++ } catch (x: Exception) { fail++ }
            busy("Sending ${i + 1} of ${targets.size}…")
        }
        ev.upsert(EventMessages.log(ev.e, label, body.lineSequence().firstOrNull { it.isNotBlank() } ?: label, audience, ok, fail))
        busy(null)
        toast("$label: $ok sent" + if (fail > 0) ", $fail failed" else "")
    }
}
