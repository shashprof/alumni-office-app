package com.alumnioffice.kengeri.ui.events

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.alumnioffice.kengeri.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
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

@Composable
fun AttendeesTab(ev: Ev) {
    val ctx = LocalContext.current
    val c = ctx.container
    val scope = rememberCoroutineScope()
    val e = ev.e
    val st = ev.stats()
    var q by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("") }
    var register by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<EventItem?>(null) }
    var ticketFor by remember { mutableStateOf<EventItem?>(null) }
    var checkMsg by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf<String?>(null) }
    var made by remember { mutableStateOf<File?>(null) }
    var showForm by remember { mutableStateOf(false) }
    var showGoogle by remember { mutableStateOf(false) }

    fun doCheckIn(text: String) {
        val r = EventOps.checkIn(ev.regs, text)
        checkMsg = when {
            r == null -> "✗ No ticket matches \"${Qr.codeFrom(text)}\""
            ev.regs.first { it.id == r.id }.status == RegStatus.ATTENDED -> "Already checked in: ${r.title} at ${r.time}"
            else -> { ev.upsert(r); "✓ ${r.title} checked in at ${r.time}" + if (r.status == RegStatus.CANCELLED) " (was cancelled)" else "" }
        }
        code = ""
    }
    val scan = rememberQrScanner { doCheckIn(it) }
    val csvPicker = rememberAnyFilePicker(arrayOf("text/*", "text/csv", "text/comma-separated-values", "application/vnd.ms-excel")) { _, bytes ->
        val added = EventOps.registrationsFromCsv(bytes.decodeToString(), e, ev.items, ev.alumni, "Imported file")
        ev.upsertAll(added)
        Messaging.toast(ctx, "${added.size} registrations imported (duplicates skipped)")
    }

    val shown = ev.regs.filter { (filter.isBlank() || it.status == filter) && (q.isBlank() || it.title.contains(q, true) || it.email.contains(q, true) || it.code.contains(q, true) || it.phone.contains(q)) }
        .sortedWith(compareBy<EventItem> { it.status == RegStatus.CANCELLED }.thenBy { it.title.lowercase() })

    LazyColumn(contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 96.dp)) {
        item {
            StatRow(listOf(
                "${st.active.size}" + (if (st.capacity > 0) "/${st.capacity}" else "") to "Registered",
                "${st.attended.size}" to "Checked in",
                "%.0f%%".format(st.attendanceRate) to "Attendance",
                "${st.waitlisted}" to "Waitlisted",
                "${st.cancelled}" to "Cancelled",
            ))
            // ---- check-in
            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("QR code attendance", fontWeight = FontWeight.SemiBold)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(code, { v -> if (v.endsWith("\n")) doCheckIn(v.trim()) else code = v }, Modifier.weight(1f), singleLine = true,
                            label = { Text("Ticket code or scanner input") },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { if (code.isNotBlank()) doCheckIn(code) }))
                        Button(enabled = code.isNotBlank(), onClick = { doCheckIn(code) }) { Text("Check in") }
                    }
                    OutlinedButton(onClick = scan, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.QrCodeScanner, null); Spacer(Modifier.width(6.dp))
                        Text(if (EventFiles.CAN_SCAN_CAMERA) "Scan ticket with camera" else "Read QR from a picture")
                    }
                    if (!EventFiles.CAN_SCAN_CAMERA) Text("A USB QR scanner types into the code box and checks in automatically.", style = MaterialTheme.typography.labelSmall)
                    if (checkMsg.isNotBlank()) Text(checkMsg, fontWeight = FontWeight.SemiBold,
                        color = if (checkMsg.startsWith("✗")) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { register = true }) { Icon(Icons.Filled.PersonAdd, null); Spacer(Modifier.width(6.dp)); Text("Register") }
                OutlinedButton(onClick = { showGoogle = !showGoogle }) { Icon(Icons.Filled.CloudDownload, null); Spacer(Modifier.width(6.dp)); Text("Google Form") }
                OutlinedButton(onClick = { showForm = !showForm }) { Icon(Icons.Filled.EditNote, null); Spacer(Modifier.width(6.dp)); Text("Form builder") }
                OutlinedButton(onClick = csvPicker) { Text("Import CSV") }
                OutlinedButton(enabled = ev.regs.isNotEmpty() && busy == null, onClick = {
                    busy = "Making tickets…"
                    scope.launch {
                        made = withContext(Dispatchers.IO) {
                            File(EventFiles.outDir(ctx), "Tickets - ${EventOps.safe(e.title)}.pdf").apply {
                                writeBytes(EventDocs.tickets(e, ev.regs.filter { it.status != RegStatus.CANCELLED }.sortedBy { it.title.lowercase() }, c.settings.officeName))
                            }
                        }
                        busy = null
                    }
                }) { Icon(Icons.Filled.ConfirmationNumber, null); Spacer(Modifier.width(6.dp)); Text("All tickets (PDF)") }
            }
            busy?.let { LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 6.dp)) }
            if (showGoogle) GoogleFormCard(ev)
            if (showForm) {
                Spacer(Modifier.height(8.dp))
                ElevatedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text("Dynamic form builder", fontWeight = FontWeight.SemiBold)
                        Text("Name, e-mail, phone, batch and department are always asked. Add the event's own questions here: they appear in the Register form, are matched to Google Form columns of the same name, and go into the Excel export.",
                            style = MaterialTheme.typography.bodySmall)
                        KindSection(K.FIELD, ev.items, e.id, ev.upsert, new = { EventItem(eventId = e.id, kind = K.FIELD, category = "Text", status = "Optional", sortOrder = ev.of(K.FIELD).size) })
                        if (ev.of(K.FIELD).isNotEmpty()) TextButton(onClick = {
                            EventFiles.copy(ctx, (listOf("Full name", "E-mail", "Phone / WhatsApp", "Batch (year of graduation)", "Department") + ev.of(K.FIELD).map { f ->
                                f.title + (if (f.status == "Required") " *" else "") + " (" + f.category + (if (f.notes.isNotBlank()) ": ${f.notes}" else "") + ")"
                            }).joinToString("\n"))
                        }) { Text("Copy the questions to build the Google Form") }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(q, { q = it }, label = { Text("Search name, e-mail, phone or ticket") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                leadingIcon = { Icon(Icons.Filled.Search, null) })
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(filter.isBlank(), { filter = "" }, label = { Text("All ${ev.regs.size}") })
                RegStatus.all.forEach { s -> val n = ev.regs.count { it.status == s }; if (n > 0) FilterChip(filter == s, { filter = if (filter == s) "" else s }, label = { Text("$s $n") }) }
            }
            if (ev.regs.isEmpty()) EmptyState("No registrations yet. Register people here, import Google Form responses, or use Register on invited alumni in Overview.")
        }
        items(shown, key = { it.id }) { r ->
            var menu by remember { mutableStateOf(false) }
            ListItem(
                modifier = Modifier.clickable { editing = r },
                headlineContent = { Text(r.title, fontWeight = FontWeight.SemiBold) },
                supportingContent = {
                    Text(listOf(r.code, st.deptOf(r).takeIf { it != "Not linked" } ?: "", st.batchOf(r).takeIf { it != "Not given" }?.let { "Batch $it" } ?: "",
                        r.category, if (r.time.isNotBlank() && r.status == RegStatus.ATTENDED) "in ${r.time}" else "").filter { it.isNotBlank() }.joinToString(" · "))
                },
                trailingContent = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { ticketFor = r }) { Icon(Icons.Filled.QrCode2, "Ticket") }
                        Box {
                            StatusChip(r.status, r.status == RegStatus.ATTENDED) { menu = true }
                            DropdownMenu(menu, { menu = false }) {
                                RegStatus.all.forEach { s -> DropdownMenuItem(text = { Text(s) }, onClick = {
                                    menu = false
                                    ev.upsert(r.copy(status = s, time = if (s == RegStatus.ATTENDED && r.time.isBlank()) java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")) else r.time, updatedAt = now()))
                                }) }
                            }
                        }
                    }
                },
            )
            HorizontalDivider()
        }
    }

    if (register) RegistrationDialog(ev, null, onDismiss = { register = false })
    editing?.let { r -> RegistrationDialog(ev, r, onDismiss = { editing = null }) }
    ticketFor?.let { r -> TicketDialog(ev, r) { ticketFor = null } }
    made?.let { f -> FileReadyDialog(f, "Tickets ready", "One A5 page per person with the QR code. Print them or share the PDF.") { made = null } }
}

@Composable
private fun GoogleFormCard(ev: Ev) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val e = ev.e
    var link by remember(e.id) { mutableStateOf(e.registrationLink) }
    var csv by remember(ev.meta.id) { mutableStateOf(ev.meta.flag(Meta.RESPONSES_CSV)) }
    var fb by remember(ev.meta.id) { mutableStateOf(ev.meta.flag(Meta.FEEDBACK_URL)) }
    var fbCsv by remember(ev.meta.id) { mutableStateOf(ev.meta.flag(Meta.FEEDBACK_CSV)) }
    var msg by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    Spacer(Modifier.height(8.dp))
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Online registration with Google Forms", fontWeight = FontWeight.SemiBold)
            Text("1. Make the registration form in Google Forms and paste its link below. It goes into invitations, the flyer caption and the brochure QR code.\n" +
                "2. In the form's Responses tab, link it to a sheet, then in the sheet choose File › Share › Publish to web › Comma-separated values (.csv) and paste that link.\n" +
                "3. New responses become registrations with QR tickets (checked daily when automation is on, or tap Import now).",
                style = MaterialTheme.typography.bodySmall)
            Field("Registration form link (shared with alumni)", link, { link = it }, keyboard = KeyboardType.Uri)
            Field("Responses sheet, published CSV link", csv, { csv = it }, keyboard = KeyboardType.Uri)
            Field("Feedback form link (sent in follow-ups)", fb, { fb = it }, keyboard = KeyboardType.Uri)
            Field("Feedback responses, published CSV link (optional)", fbCsv, { fbCsv = it }, keyboard = KeyboardType.Uri)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    if (link != e.registrationLink) ev.saveEvent(e.copy(registrationLink = link.trim()))
                    ev.setMeta(Meta.RESPONSES_CSV to csv.trim(), Meta.FEEDBACK_URL to fb.trim(), Meta.FEEDBACK_CSV to fbCsv.trim())
                    msg = "Saved"
                }) { Text("Save links") }
                Button(enabled = !busy && (csv.isNotBlank() || fbCsv.isNotBlank()), onClick = {
                    if (link != e.registrationLink) ev.saveEvent(e.copy(registrationLink = link.trim()))
                    ev.setMeta(Meta.RESPONSES_CSV to csv.trim(), Meta.FEEDBACK_URL to fb.trim(), Meta.FEEDBACK_CSV to fbCsv.trim())
                    busy = true; msg = "Importing…"
                    scope.launch {
                        msg = try {
                            val parts = mutableListOf<String>()
                            if (csv.isNotBlank()) {
                                val added = EventOps.registrationsFromCsv(EventOps.fetchText(csv), e, ev.items, ev.alumni)
                                ev.upsertAll(added); parts += "${added.size} new registrations"
                            }
                            if (fbCsv.isNotBlank()) {
                                val added = EventOps.feedbackFromCsv(EventOps.fetchText(fbCsv), e, ev.items)
                                ev.upsertAll(added); parts += "${added.size} new feedback responses"
                            }
                            parts.joinToString(", ")
                        } catch (x: Exception) { "Import failed: ${x.message}" }
                        busy = false
                    }
                }) { Text("Import now") }
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (msg.isNotBlank()) Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        }
    }
}

/** In-app registration form (or edit), with the event's own questions. */
@Composable
private fun RegistrationDialog(ev: Ev, existing: EventItem?, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val c = ctx.container
    val scope = rememberCoroutineScope()
    val e = ev.e
    val fields = ev.of(K.FIELD).sortedBy { it.sortOrder }
    var name by remember { mutableStateOf(existing?.title ?: "") }
    var email by remember { mutableStateOf(existing?.email ?: "") }
    var phone by remember { mutableStateOf(existing?.phone ?: "") }
    var alumniId by remember { mutableStateOf(existing?.alumniId ?: "") }
    var batch by remember { mutableStateOf(existing?.flag("batch") ?: "") }
    var dept by remember { mutableStateOf(existing?.flag("department") ?: "") }
    var source by remember { mutableStateOf(existing?.category ?: "On-spot") }
    var paid by remember { mutableStateOf(existing?.amount?.takeIf { it > 0 }?.toLong()?.toString() ?: "") }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    val answers = remember { mutableStateMapOf<String, String>().apply { existing?.dataMap?.filterKeys { it.startsWith("q:") }?.let { putAll(it) } } }
    var search by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf(false) }
    val matches = if (search.length < 2) emptyList() else ev.alumni.filter { it.name.contains(search, true) || it.registerNo.contains(search, true) || it.email.contains(search, true) }.take(6)
    val missing = fields.filter { it.status == "Required" && answers["q:${it.title}"].isNullOrBlank() }
    val st = ev.stats()
    val full = existing == null && st.capacity > 0 && st.active.count { it.status != RegStatus.WAITLISTED } >= st.capacity

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Register for ${e.title}" else "Registration") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (full) Text("The event is full (${st.capacity} seats). This person will be waitlisted.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                if (existing == null) {
                    Field("Find in alumni database (name, reg. no, e-mail)", search, { search = it })
                    matches.forEach { a ->
                        ListItem(headlineContent = { Text(a.name) }, supportingContent = { Text(listOfNotNull(a.batchYear?.let { "Batch $it" }, a.email.ifBlank { null }).joinToString(" · ")) },
                            modifier = Modifier.clickable {
                                name = a.name; email = a.email; phone = a.phone; alumniId = a.id; batch = a.batchYear?.toString() ?: ""
                                dept = ev.depts.firstOrNull { it.id == a.departmentId }?.name ?: ""; search = ""
                            })
                    }
                }
                if (alumniId.isNotBlank()) Text("Linked to the alumni database", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                Field("Full name *", name, { name = it })
                Field("E-mail", email, { email = it }, keyboard = KeyboardType.Email)
                Field("Phone / WhatsApp", phone, { phone = it }, keyboard = KeyboardType.Phone)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Field("Batch", batch, { batch = it.filter { ch -> ch.isDigit() }.take(4) }, Modifier.weight(1f), keyboard = KeyboardType.Number)
                    Field("Department", dept, { dept = it }, Modifier.weight(2f))
                }
                fields.forEach { f ->
                    val k = "q:${f.title}"
                    val label = f.title + if (f.status == "Required") " *" else ""
                    when (f.category) {
                        "Choice" -> SelectField(label, answers[k] ?: "", listOf("" to "—") + f.notes.split(',').map { it.trim() }.filter { it.isNotEmpty() }.map { it to it }, { answers[k] = it })
                        "Yes / No" -> SelectField(label, answers[k] ?: "", listOf("" to "—", "Yes" to "Yes", "No" to "No"), { answers[k] = it })
                        "Date" -> DateField(label, answers[k] ?: "", { answers[k] = it })
                        "Number" -> Field(label, answers[k] ?: "", { answers[k] = it }, keyboard = KeyboardType.Number)
                        "E-mail" -> Field(label, answers[k] ?: "", { answers[k] = it }, keyboard = KeyboardType.Email)
                        "Phone" -> Field(label, answers[k] ?: "", { answers[k] = it }, keyboard = KeyboardType.Phone)
                        else -> Field(label, answers[k] ?: "", { answers[k] = it })
                    }
                }
                SelectField("Source", source, listOf("On-spot", "In-app", "Phone call", "E-mail", "WhatsApp", "Google Form", "Alumni database", "Imported file").let { l -> if (source in l) l else l + source }.map { it to it }, { source = it })
                if (ev.meta.flag(Meta.FEE).isNotBlank() || paid.isNotBlank()) Field("Fee paid (₹)", paid, { paid = it.filter { ch -> ch.isDigit() || ch == '.' } }, keyboard = KeyboardType.Decimal)
                Field("Notes", notes, { notes = it }, singleLine = false)
                if (existing != null) TextButton(onClick = { confirmDelete = true }) { Text("Delete registration", color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank() && missing.isEmpty(), onClick = {
                val data = (existing?.dataMap ?: emptyMap()).filterKeys { !it.startsWith("q:") } + answers.filterValues { it.isNotBlank() } +
                    listOf("batch" to batch, "department" to dept).filter { it.second.isNotBlank() }
                if (existing == null && EventOps.isDuplicate(ev.regs, email, phone)) { Messaging.toast(ctx, "Already registered with this e-mail or phone"); return@TextButton }
                val base = existing ?: EventOps.newRegistration(e, ev.items, name, email, phone, source, alumniId, waitlist = full)
                val r = base.copy(title = name.trim(), email = email.trim(), phone = phone.trim(), alumniId = alumniId, category = source,
                    amount = paid.toDoubleOrNull() ?: 0.0, notes = notes).withDataMap(data)
                ev.upsert(r)
                if (existing == null && r.status != RegStatus.WAITLISTED && c.settings.autoConfirm && c.settings.smtpConfigured && r.email.contains('@') && ev.meta.flag(Meta.AUTO) != "off") {
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) {
                                val t = Templates.CONFIRMATION
                                EventMessages.email(c.settings, listOf(Recipient(r.title, r.email, r.phone, r)), t.subject, t.body, e, ev.meta,
                                    attach = { EventOps.ticketFile(EventFiles.outDir(ctx), e, r, c.settings.officeName) })
                            }
                            c.db.eventItems().upsert(r.copy(status = RegStatus.CONFIRMED).withData("confirmSent" to java.time.LocalDate.now().toString()))
                            Messaging.toast(ctx, "Registered. Confirmation with QR ticket e-mailed to ${r.email}")
                        } catch (x: Exception) { Messaging.toast(ctx, "Registered, but the confirmation e-mail failed: ${x.message}") }
                    }
                } else Messaging.toast(ctx, if (existing == null) "Registered · ticket ${r.code}" else "Saved")
                onDismiss()
            }) { Text(if (existing == null) "Register" else "Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
    if (confirmDelete && existing != null) ConfirmDialog("Delete registration?", "${existing.title} will be removed from this event.",
        onConfirm = { ev.delete(existing); confirmDelete = false; onDismiss() }, onDismiss = { confirmDelete = false })
}

@Composable
private fun TicketDialog(ev: Ev, r: EventItem, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val c = ctx.container
    val scope = rememberCoroutineScope()
    val e = ev.e
    var busy by remember { mutableStateOf<String?>(null) }
    var file by remember { mutableStateOf<File?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ticket · ${r.title}") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                QrImage(Qr.ticketPayload(e.id, r.code), Modifier.size(220.dp))
                Text(r.code, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(r.status, style = MaterialTheme.typography.bodySmall)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        scope.launch { file = withContext(Dispatchers.IO) { EventOps.ticketFile(EventFiles.outDir(ctx), e, r, c.settings.officeName) } }
                    }) { Text("Ticket PDF") }
                    if (r.phone.isNotBlank()) OutlinedButton(onClick = {
                        Messaging.whatsApp(ctx, r.phone, EventMessages.fill(Templates.CONFIRMATION.body.replace("Your QR ticket is attached; please show it at the registration desk.", "Please show this code at the registration desk."),
                            EventMessages.values(e, ev.meta, c.settings.officeName, Recipient(r.title, r.email, r.phone, r))))
                    }) { Text("WhatsApp") }
                    if (c.settings.smtpConfigured && r.email.contains('@')) OutlinedButton(enabled = busy == null, onClick = {
                        busy = "Sending…"
                        scope.launch {
                            try {
                                withContext(Dispatchers.IO) {
                                    val t = Templates.CONFIRMATION
                                    EventMessages.email(c.settings, listOf(Recipient(r.title, r.email, r.phone, r)), t.subject, t.body, e, ev.meta,
                                        attach = { EventOps.ticketFile(EventFiles.outDir(ctx), e, r, c.settings.officeName) })
                                }
                                c.db.eventItems().upsert(r.withData("confirmSent" to java.time.LocalDate.now().toString()))
                                Messaging.toast(ctx, "Ticket e-mailed to ${r.email}")
                            } catch (x: Exception) { Messaging.toast(ctx, "Failed: ${x.message}") }
                            busy = null
                        }
                    }) { Text("E-mail ticket") }
                }
                busy?.let { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                if (r.flag("confirmSent").isNotBlank()) Text("Confirmation e-mailed on ${EventStats.pretty(r.flag("confirmSent"))}", style = MaterialTheme.typography.labelSmall)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
    file?.let { f -> FileReadyDialog(f, "Ticket ready", "") { file = null } }
}
