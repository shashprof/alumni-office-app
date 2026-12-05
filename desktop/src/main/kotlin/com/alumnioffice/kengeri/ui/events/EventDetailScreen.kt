package com.alumnioffice.kengeri.ui.events

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import com.alumnioffice.kengeri.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.alumnioffice.kengeri.platform.collectAsStateWithLifecycle
import com.alumnioffice.kengeri.platform.NavHostController
import com.alumnioffice.kengeri.platform.AsyncImage
import com.alumnioffice.kengeri.comms.EmailSender
import com.alumnioffice.kengeri.comms.Messaging
import com.alumnioffice.kengeri.container
import com.alumnioffice.kengeri.data.*
import com.alumnioffice.kengeri.ui.common.*
import com.alumnioffice.kengeri.util.Csv
import com.alumnioffice.kengeri.util.prettyDate
import kotlinx.coroutines.launch
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.input.KeyboardType
import com.alumnioffice.kengeri.events.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

val RSVP_STATUSES = listOf("INVITED", "GOING", "MAYBE", "NOT GOING", "ATTENDED")

fun eventCaption(e: AlumniEvent, office: String) = buildString {
    append(e.title).append("\n")
    val when_ = listOf(prettyDate(e.date), e.time).filter { it.isNotBlank() }.joinToString(", ")
    if (when_.isNotBlank()) append("📅 ").append(when_).append("\n")
    if (e.venue.isNotBlank()) append("📍 ").append(e.venue).append("\n")
    if (e.description.isNotBlank()) append("\n").append(e.description).append("\n")
    if (e.registrationLink.isNotBlank()) append("\nRegister: ").append(e.registrationLink).append("\n")
    append("\n— ").append(office)
}

/** Everything an event tab needs. */
class Ev(
    val e: AlumniEvent, val items: List<EventItem>, val rsvps: List<Rsvp>, val alumni: List<Alumni>, val depts: List<Department>,
    val funds: List<EndowmentFund>, val contributions: List<Contribution>,
    val upsert: (EventItem) -> Unit, val upsertAll: (List<EventItem>) -> Unit, val saveEvent: (AlumniEvent) -> Unit,
) {
    val meta: EventItem = EventOps.meta(e.id, items)
    fun of(kind: String) = items.filter { it.kind == kind }
    val regs get() = of(K.REG)
    fun stats() = EventStats(e, items, rsvps, alumni, depts, contributions, funds)
    fun setMeta(vararg kv: Pair<String, String>) = upsert(meta.withData(*kv))
    fun delete(i: EventItem) = upsert(i.copy(deleted = true, updatedAt = now()))
}

val EVENT_TABS = listOf("Overview", "Attendees", "Communications", "Budget", "Resources", "Tasks", "Agenda", "Media", "Analytics")

@Composable
fun EventDetailScreen(nav: NavHostController, id: String) {
    val ctx = LocalContext.current
    val c = ctx.container
    val scope = rememberCoroutineScope()
    var event by remember { mutableStateOf<AlumniEvent?>(null) }
    val events by c.db.events().observeAll().collectAsStateWithLifecycle(emptyList())
    LaunchedEffect(events, id) { event = c.db.events().get(id) }
    val rsvps by remember(id) { c.db.events().observeRsvps(id) }.collectAsStateWithLifecycle(emptyList())
    val items by remember(id) { c.db.eventItems().observeFor(id) }.collectAsStateWithLifecycle(emptyList())
    val alumni by c.db.alumni().observeAll().collectAsStateWithLifecycle(emptyList())
    val depts by c.db.departments().observeAll().collectAsStateWithLifecycle(emptyList())
    val funds by c.db.funds().observeFunds().collectAsStateWithLifecycle(emptyList())
    val contributions by c.db.funds().observeContributions().collectAsStateWithLifecycle(emptyList())
    var tab by rememberSaveable(id) { mutableIntStateOf(0) }
    val e = event ?: return
    val ev = Ev(e, items, rsvps, alumni, depts, funds, contributions,
        upsert = { i -> scope.launch { c.db.eventItems().upsert(i) } },
        upsertAll = { l -> scope.launch { c.db.eventItems().upsertAll(l) } },
        saveEvent = { x -> scope.launch { c.db.events().upsert(x.copy(updatedAt = now())) } })

    ScreenScaffold(
        title = e.title,
        onBack = { nav.popBackStack() },
        actions = { IconButton(onClick = { nav.navigate("eventEdit/${e.id}") }) { Icon(Icons.Filled.Edit, "Edit") } },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            ScrollableTabRow(selectedTabIndex = tab, edgePadding = 8.dp) {
                EVENT_TABS.forEachIndexed { i, t -> Tab(selected = tab == i, onClick = { tab = i }, text = { Text(t) }) }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (tab) {
                    0 -> OverviewTab(nav, ev)
                    1 -> AttendeesTab(ev)
                    2 -> CommsTab(ev)
                    3 -> FinanceTab(ev)
                    4 -> ResourcesTab(ev)
                    5 -> TasksTab(ev)
                    6 -> AgendaTab(ev)
                    7 -> MediaTab(ev)
                    8 -> AnalyticsTab(ev)
                }
            }
        }
    }
}

@Composable
private fun OverviewTab(nav: NavHostController, ev: Ev) {
    val ctx = LocalContext.current
    val c = ctx.container
    val scope = rememberCoroutineScope()
    val e = ev.e
    val reports by c.db.reports().observeAll().collectAsStateWithLifecycle(emptyList())
    val report = reports.firstOrNull { it.eventId == e.id }
    val flyer = File(c.flyersDir, e.flyerFile)
    val hasFlyer = e.flyerFile.isNotBlank() && flyer.exists()
    val byId = ev.alumni.associateBy { it.id }
    val caption = eventCaption(e, c.settings.officeName)
    val st = ev.stats()
    var invite by remember { mutableStateOf(false) }
    var addPeople by remember { mutableStateOf(false) }
    var complete by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf<String?>(null) }
    val completed = ev.meta.flag(Meta.COMPLETED).isNotBlank()

    LazyColumn(contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 64.dp)) {
        item {
            if (hasFlyer) AsyncImage(flyer, "Flyer", contentScale = ContentScale.FillWidth, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)))
            Spacer(Modifier.height(12.dp))
            Text(caption, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(12.dp))
            StatRow(listOf("${st.active.size}" to "Registered", "${st.attended.size}" to "Checked in", "${st.progress}%" to "Tasks done",
                rs(st.spent) to "Spent", rs(st.revenue) to "Revenue"))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { if (hasFlyer) Messaging.shareImage(ctx, flyer, caption) else Messaging.shareText(ctx, caption, e.title) }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.Share, null); Spacer(Modifier.width(6.dp)); Text("Post flyer")
                }
                OutlinedButton(onClick = { invite = true }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.Campaign, null); Spacer(Modifier.width(6.dp)); Text("Invite alumni")
                }
            }
            Text("Post flyer opens the share sheet: pick WhatsApp (groups, status), Instagram, LinkedIn, Facebook or e-mail.",
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
            OutlinedButton(onClick = { nav.navigate(if (report != null) "report/${report.id}/-" else "report/new/${e.id}") }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Icon(Icons.Filled.Description, null); Spacer(Modifier.width(6.dp)); Text(if (report != null) "Open activity report" else "Create activity report")
            }
            if (e.registrationLink.isNotBlank()) TextButton(onClick = { Messaging.openUrl(ctx, e.registrationLink) }) { Text("Open registration form") }

            SectionTitle("Event settings")
            var cap by remember(ev.meta.id) { mutableStateOf(ev.meta.flag(Meta.CAPACITY)) }
            var fee by remember(ev.meta.id) { mutableStateOf(ev.meta.flag(Meta.FEE)) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field("Capacity (seats)", cap, { cap = it.filter { ch -> ch.isDigit() }; ev.setMeta(Meta.CAPACITY to cap) }, Modifier.weight(1f), keyboard = KeyboardType.Number)
                Field("Registration fee (₹)", fee, { fee = it.filter { ch -> ch.isDigit() || ch == '.' }; ev.setMeta(Meta.FEE to fee) }, Modifier.weight(1f), keyboard = KeyboardType.Decimal)
            }
            SelectField("Endowment fund raised at this event", ev.meta.flag(Meta.FUND), listOf("" to "None") + ev.funds.map { it.id to it.name }, { ev.setMeta(Meta.FUND to it) })
            SwitchRow("Automation for this event", ev.meta.flag(Meta.AUTO) != "off", { on -> ev.setMeta(Meta.AUTO to if (on) "" else "off") },
                sub = "Confirmations with QR tickets, reminders, volunteer and task notices, and after completion thank-yous, certificates and follow-ups (choose which in Settings). Needs e-mail (SMTP) set up.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(enabled = busy == null, onClick = {
                    busy = "Running automation…"
                    scope.launch {
                        val msg = try { withContext(Dispatchers.IO) { EventAutomation.run(c.db, c.settings, EventFiles.outDir(ctx), onlyEvent = e.id) } } catch (x: Exception) { "Failed: ${x.message}" }
                        busy = null
                        Messaging.toast(ctx, msg.ifBlank { if (c.settings.smtpConfigured) "Nothing to send right now" else "Set up e-mail (SMTP) in Settings to send messages" })
                    }
                }) { Icon(Icons.Filled.Bolt, null); Spacer(Modifier.width(6.dp)); Text("Run automation now") }
                Button(enabled = busy == null, onClick = { complete = true }) { Icon(Icons.Filled.TaskAlt, null); Spacer(Modifier.width(6.dp)); Text(if (completed) "Completed ✓" else "Complete event") }
            }
            busy?.let { LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 6.dp)); Text(it, style = MaterialTheme.typography.bodySmall) }

            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionTitle("Invited from the alumni database (${ev.rsvps.size})", Modifier.weight(1f))
                TextButton(onClick = { addPeople = true }) { Text("Add") }
                TextButton(onClick = {
                    val text = Csv.line(listOf("name", "department", "batch", "email", "phone", "status")) + "\n" +
                        ev.rsvps.joinToString("\n") { r ->
                            val a = byId[r.alumniId]
                            Csv.line(listOf(a?.name ?: "?", ev.depts.firstOrNull { it.id == a?.departmentId }?.name ?: "", a?.batchYear?.toString() ?: "", a?.email ?: "", a?.phone ?: "", r.status))
                        }
                    Messaging.shareText(ctx, text, "${e.title} invitees")
                }) { Text("Share list") }
            }
            Text("Registrations, tickets and check-in are in the Attendees tab. Use Register on someone here to give them a ticket.",
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items(ev.rsvps.sortedBy { byId[it.alumniId]?.name ?: "" }, key = { it.id }) { r ->
            val a = byId[r.alumniId]
            var menu by remember { mutableStateOf(false) }
            val registered = a != null && ev.regs.any { it.alumniId == a.id }
            ListItem(
                headlineContent = { Text(a?.name ?: "Unknown") },
                supportingContent = { Text(listOfNotNull(a?.batchYear?.let { "Batch $it" }, a?.organisation?.ifBlank { null }).joinToString(" · ")) },
                trailingContent = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (a != null && !registered) TextButton(onClick = {
                            ev.upsert(EventOps.newRegistration(e, ev.items, a.name, a.email, a.phone, "Alumni database", a.id))
                            scope.launch { c.db.events().upsertRsvp(r.copy(status = "GOING", updatedAt = now())) }
                        }) { Text("Register") }
                        Box {
                            AssistChip(onClick = { menu = true }, label = { Text(r.status.lowercase().replaceFirstChar { it.uppercase() }) })
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                RSVP_STATUSES.forEach { s ->
                                    DropdownMenuItem(text = { Text(s) }, onClick = { menu = false; scope.launch { c.db.events().upsertRsvp(r.copy(status = s, updatedAt = now())) } })
                                }
                                DropdownMenuItem(text = { Text("Remove") }, onClick = { menu = false; scope.launch { c.db.events().upsertRsvp(r.copy(deleted = true, updatedAt = now())) } })
                            }
                        }
                    }
                },
            )
        }
    }

    if (addPeople) PickAlumniDialog(ev.alumni, ev.rsvps.map { it.alumniId }.toSet(), onPick = { a ->
        scope.launch { c.db.events().upsertRsvp(Rsvp(eventId = e.id, alumniId = a.id, status = "GOING")) }
    }, onDismiss = { addPeople = false })

    if (invite) InviteDialog(e, ev.depts, ev.alumni, caption, if (hasFlyer) flyer else null, onInvited = { list ->
        scope.launch {
            val existing = ev.rsvps.map { it.alumniId }.toSet()
            c.db.events().upsertRsvps(list.filter { it.id !in existing }.map { Rsvp(eventId = e.id, alumniId = it.id, status = "INVITED") })
        }
    }, onDismiss = { invite = false })

    if (complete) CompleteEventDialog(ev, onReport = { nav.navigate(if (report != null) "report/${report.id}/-" else "report/new/${e.id}") }, onDismiss = { complete = false })
}

/** Event completion workflow: no-shows, thank-yous, certificates, follow-ups, activity report. */
@Composable
private fun CompleteEventDialog(ev: Ev, onReport: () -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val c = ctx.container
    val s = c.settings
    val scope = rememberCoroutineScope()
    val e = ev.e
    val regs = ev.regs
    val notIn = regs.filter { it.status in setOf(RegStatus.REGISTERED, RegStatus.CONFIRMED) }
    val attended = regs.filter { it.status == RegStatus.ATTENDED }
    val helpers = ev.of(K.SPEAKER).filter { it.status != "Declined" }.map { it to "Speaker" } + ev.of(K.VOLUNTEER).map { it to "Volunteer" }
    val smtp = s.smtpConfigured
    var noShow by remember { mutableStateOf(true) }
    var thanks by remember { mutableStateOf(smtp) }
    var certs by remember { mutableStateOf(smtp) }
    var appreciation by remember { mutableStateOf(smtp && helpers.isNotEmpty()) }
    var followUp by remember { mutableStateOf(smtp) }
    var report by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = { if (busy == null) onDismiss() },
        icon = { Icon(Icons.Filled.TaskAlt, null) },
        title = { Text("Complete event") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("${attended.size} checked in · ${notIn.size} registered but not checked in", fontWeight = FontWeight.SemiBold)
                SwitchRow("Mark the ${notIn.size} not checked in as no-show", noShow, { noShow = it })
                SwitchRow("Thank-you e-mail to attendees", thanks, { thanks = it }, if (!smtp) "Set up e-mail (SMTP) in Settings first" else null)
                SwitchRow("E-mail participation certificates (PDF)", certs, { certs = it })
                SwitchRow("E-mail appreciation certificates to speakers and volunteers (${helpers.size})", appreciation, { appreciation = it })
                SwitchRow("Follow-up with feedback request to all registrants", followUp, { followUp = it },
                    if (ev.meta.flag(Meta.FEEDBACK_URL).isBlank()) "Tip: add a feedback form link in Attendees › Google Form" else null)
                SwitchRow("Open the activity report afterwards", report, { report = it })
                Text("Each person gets each message once, even if you run this again.", style = MaterialTheme.typography.labelSmall)
                busy?.let { LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp)); Text(it, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(enabled = busy == null, onClick = {
                busy = "Working…"
                scope.launch {
                    val out = EventFiles.outDir(ctx)
                    val summary = mutableListOf<String>()
                    var list = regs
                    if (noShow && notIn.isNotEmpty()) {
                        val upd = notIn.map { it.copy(status = RegStatus.NO_SHOW, updatedAt = now()) }
                        c.db.eventItems().upsertAll(upd); summary += "${upd.size} marked no-show"
                        list = regs.map { r -> upd.firstOrNull { it.id == r.id } ?: r }
                    }
                    val today = java.time.LocalDate.now().toString()
                    c.db.eventItems().upsert(ev.meta.withData(Meta.COMPLETED to today))
                    suspend fun mail(people: List<EventItem>, flag: String, t: MsgTemplate, label: String, attach: (EventItem) -> File? = { null }) {
                        val todo = people.filter { it.email.contains('@') && it.flag(flag).isBlank() }
                        if (todo.isEmpty()) return
                        val (ok, fail) = withContext(Dispatchers.IO) {
                            EventMessages.email(s, todo.map { Recipient(it.title, it.email, it.phone, it) }, t.subject, t.body, e, ev.meta,
                                attach = { r -> r.item?.let(attach) },
                                onSent = { r -> r.item?.let { c.db.eventItems().upsert(it.withData(flag to today)) } },
                                onProgress = { i, n -> busy = "$label: $i of $n…" })
                        }
                        c.db.eventItems().upsert(EventMessages.log(e, "E-mail", label, "${todo.size} people", ok, fail))
                        summary += "$label: $ok sent" + if (fail > 0) ", $fail failed" else ""
                    }
                    try {
                        val att = list.filter { it.status == RegStatus.ATTENDED }
                        if (smtp && thanks) mail(att, "thanksSent", Templates.THANKS, "Thank-you e-mail")
                        if (smtp && certs) mail(att, "certSent", Templates.CERTIFICATE, "Participation certificate") {
                            EventOps.certificateFile(out, e, listOf(EventDocs.CertPerson(it.title, "")), s, "Certificate - ${it.title}")
                        }
                        if (smtp && appreciation) mail(helpers.map { it.first }, "certSent", Templates.CERTIFICATE, "Appreciation certificate") { h ->
                            EventOps.certificateFile(out, e, listOf(EventDocs.CertPerson(h.title, helpers.first { it.first.id == h.id }.second)), s, "Certificate - ${h.title}")
                        }
                        if (smtp && followUp) mail(list.filter { it.status != RegStatus.CANCELLED }, "followupSent", Templates.FOLLOW_UP, "Follow-up")
                    } catch (x: Exception) { summary += "Stopped: ${x.message}" }
                    busy = null
                    Messaging.toast(ctx, "Event completed. " + summary.joinToString("; "))
                    onDismiss()
                    if (report) onReport()
                }
            }) { Text("Complete") }
        },
        dismissButton = { TextButton(enabled = busy == null, onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
internal fun PickAlumniDialog(alumni: List<Alumni>, already: Set<String>, onPick: (Alumni) -> Unit, onDismiss: () -> Unit) {
    var q by remember { mutableStateOf("") }
    val matches = alumni.filter { it.id !in already && (q.isBlank() || it.name.contains(q, true) || it.registerNo.contains(q, true)) }.take(30)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add attendee") },
        text = {
            Column {
                OutlinedTextField(q, { q = it }, label = { Text("Search name or reg. no") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(matches, key = { it.id }) { a ->
                        ListItem(headlineContent = { Text(a.name) }, supportingContent = { Text(a.batchYear?.let { "Batch $it" } ?: "") },
                            modifier = Modifier.clickable { onPick(a) })
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

@Composable
internal fun InviteDialog(
    e: AlumniEvent, depts: List<Department>, alumni: List<Alumni>, caption: String, flyer: File?,
    onInvited: (List<Alumni>) -> Unit, onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val c = ctx.container
    val scope = rememberCoroutineScope()
    var dept by remember { mutableStateOf("") }
    var batch by remember { mutableStateOf(e.reunionBatch?.toString() ?: "") }
    var progress by remember { mutableStateOf<String?>(null) }
    val target = alumni.filter { (dept.isBlank() || it.departmentId == dept) && (batch.isBlank() || it.batchYear?.toString() == batch) }
    val emails = target.filter { it.email.isNotBlank() }

    AlertDialog(
        onDismissRequest = { if (progress == null) onDismiss() },
        title = { Text("Invite alumni") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SelectField("Department", dept, listOf("" to "All departments") + depts.map { it.id to it.name }, { dept = it })
                Field("Batch (graduation year, blank = all)", batch, { batch = it.filter { ch -> ch.isDigit() }.take(4) })
                Text("${target.size} alumni selected, ${emails.size} with e-mail", fontWeight = FontWeight.SemiBold)
                progress?.let { LinearProgressIndicator(Modifier.fillMaxWidth()); Text(it) }
                if (!c.settings.smtpConfigured) Text("Tip: add SMTP details in Settings to send personal invitations with the flyer attached directly from the app.",
                    style = MaterialTheme.typography.labelSmall)
            }
        },
        confirmButton = {
            Column {
                if (c.settings.smtpConfigured) TextButton(enabled = emails.isNotEmpty() && progress == null, onClick = {
                    scope.launch {
                        val (ok, fail) = EmailSender.sendEach(
                            c.settings,
                            emails.map { it.email to "Dear ${it.name},\n\nYou are warmly invited!\n\n$caption" },
                            subject = { "Invitation: ${e.title}" },
                            attachment = flyer,
                            onProgress = { i, n -> progress = "Sending $i of $n…" },
                        )
                        progress = null
                        onInvited(target)
                        Messaging.toast(ctx, "Invitations sent: $ok" + if (fail > 0) ", failed: $fail" else "")
                        onDismiss()
                    }
                }) { Text("Send personal e-mails") }
                TextButton(enabled = emails.isNotEmpty() && progress == null, onClick = {
                    Messaging.emailDraft(ctx, emails.map { it.email }, "Invitation: ${e.title}", caption, bcc = true)
                    onInvited(target); onDismiss()
                }) { Text("Open e-mail draft (BCC)") }
            }
        },
        dismissButton = { TextButton(enabled = progress == null, onClick = onDismiss) { Text("Cancel") } },
    )
}
