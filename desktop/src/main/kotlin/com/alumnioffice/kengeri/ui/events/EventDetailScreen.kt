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

@Composable
fun EventDetailScreen(nav: NavHostController, id: String) {
    val ctx = LocalContext.current
    val c = ctx.container
    val scope = rememberCoroutineScope()
    var event by remember { mutableStateOf<AlumniEvent?>(null) }
    val events by c.db.events().observeAll().collectAsStateWithLifecycle(emptyList())
    LaunchedEffect(events, id) { event = c.db.events().get(id) }
    val rsvps by remember(id) { c.db.events().observeRsvps(id) }.collectAsStateWithLifecycle(emptyList())
    val alumni by c.db.alumni().observeAll().collectAsStateWithLifecycle(emptyList())
    val depts by c.db.departments().observeAll().collectAsStateWithLifecycle(emptyList())
    val reports by c.db.reports().observeAll().collectAsStateWithLifecycle(emptyList())
    val e = event ?: return
    val report = reports.firstOrNull { it.eventId == e.id }
    val flyer = File(c.flyersDir, e.flyerFile)
    val hasFlyer = e.flyerFile.isNotBlank() && flyer.exists()
    val byId = alumni.associateBy { it.id }
    val caption = eventCaption(e, c.settings.officeName)

    var invite by remember { mutableStateOf(false) }
    var addPeople by remember { mutableStateOf(false) }

    ScreenScaffold(
        title = e.title,
        onBack = { nav.popBackStack() },
        actions = { IconButton(onClick = { nav.navigate("eventEdit/${e.id}") }) { Icon(Icons.Filled.Edit, "Edit") } },
    ) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 64.dp)) {
            item {
                if (hasFlyer) AsyncImage(flyer, "Flyer", contentScale = ContentScale.FillWidth,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)))
                Spacer(Modifier.height(12.dp))
                Text(caption, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { if (hasFlyer) Messaging.shareImage(ctx, flyer, caption) else Messaging.shareText(ctx, caption, e.title) }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.Share, null); Spacer(Modifier.width(6.dp)); Text("Post flyer")
                    }
                    OutlinedButton(onClick = { invite = true }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.Campaign, null); Spacer(Modifier.width(6.dp)); Text("Invite alumni")
                    }
                }
                Text("Post flyer copies the flyer image: paste it (Ctrl+V) into WhatsApp Desktop or Web, LinkedIn or Facebook, then use Copy caption.",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                OutlinedButton(onClick = { nav.navigate(if (report != null) "report/${report.id}/-" else "report/new/${e.id}") }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    Icon(Icons.Filled.Description, null); Spacer(Modifier.width(6.dp)); Text(if (report != null) "Open activity report" else "Create activity report")
                }
                if (e.registrationLink.isNotBlank()) TextButton(onClick = { Messaging.openUrl(ctx, e.registrationLink) }) { Text("Open registration form") }
                Row {
                    SectionTitle("RSVPs & attendance (${rsvps.count { it.status != "INVITED" }})", Modifier.weight(1f))
                    TextButton(onClick = { addPeople = true }) { Text("Add") }
                    TextButton(onClick = {
                        val text = Csv.line(listOf("name", "department", "batch", "email", "phone", "status")) + "\n" +
                            rsvps.joinToString("\n") { r ->
                                val a = byId[r.alumniId]
                                Csv.line(listOf(a?.name ?: "?", depts.firstOrNull { it.id == a?.departmentId }?.name ?: "", a?.batchYear?.toString() ?: "", a?.email ?: "", a?.phone ?: "", r.status))
                            }
                        Messaging.shareText(ctx, text, "${e.title} attendees")
                    }) { Text("Share list") }
                }
            }
            items(rsvps.sortedBy { byId[it.alumniId]?.name ?: "" }, key = { it.id }) { r ->
                val a = byId[r.alumniId]
                var menu by remember { mutableStateOf(false) }
                ListItem(
                    headlineContent = { Text(a?.name ?: "Unknown") },
                    supportingContent = { Text(listOfNotNull(a?.batchYear?.let { "Batch $it" }, a?.organisation?.ifBlank { null }).joinToString(" · ")) },
                    trailingContent = {
                        Box {
                            AssistChip(onClick = { menu = true }, label = { Text(r.status.lowercase().replaceFirstChar { it.uppercase() }) })
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                RSVP_STATUSES.forEach { st ->
                                    DropdownMenuItem(text = { Text(st) }, onClick = { menu = false; scope.launch { c.db.events().upsertRsvp(r.copy(status = st, updatedAt = now())) } })
                                }
                                DropdownMenuItem(text = { Text("Remove") }, onClick = { menu = false; scope.launch { c.db.events().upsertRsvp(r.copy(deleted = true, updatedAt = now())) } })
                            }
                        }
                    },
                )
            }
        }
    }

    if (addPeople) PickAlumniDialog(alumni, rsvps.map { it.alumniId }.toSet(), onPick = { a ->
        scope.launch { c.db.events().upsertRsvp(Rsvp(eventId = e.id, alumniId = a.id, status = "GOING")) }
    }, onDismiss = { addPeople = false })

    if (invite) InviteDialog(e, depts, alumni, caption, if (hasFlyer) flyer else null, onInvited = { list ->
        scope.launch {
            val existing = rsvps.map { it.alumniId }.toSet()
            c.db.events().upsertRsvps(list.filter { it.id !in existing }.map { Rsvp(eventId = e.id, alumniId = it.id, status = "INVITED") })
        }
    }, onDismiss = { invite = false })
}

@Composable
private fun PickAlumniDialog(alumni: List<Alumni>, already: Set<String>, onPick: (Alumni) -> Unit, onDismiss: () -> Unit) {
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
private fun InviteDialog(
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
