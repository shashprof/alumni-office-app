package com.alumnioffice.kengeri.ui.reports

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import com.alumnioffice.kengeri.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.alumnioffice.kengeri.platform.collectAsStateWithLifecycle
import com.alumnioffice.kengeri.platform.NavHostController
import com.alumnioffice.kengeri.platform.AsyncImage
import com.alumnioffice.kengeri.comms.Messaging
import com.alumnioffice.kengeri.container
import com.alumnioffice.kengeri.data.*
import com.alumnioffice.kengeri.reports.*
import com.alumnioffice.kengeri.ui.common.*
import com.alumnioffice.kengeri.util.prettyDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.time.YearMonth
import java.time.format.DateTimeFormatter

private fun stamp(ms: Long) = SimpleDateFormat("d MMM yyyy, h:mm a", Locale.getDefault()).format(Date(ms))

/** Turns a parsed .docx into a report: photos are stored, [keep] supplies id and Drive link. */
private fun fromDocx(bytes: ByteArray, keep: ActivityReport?, savePhoto: (ByteArray) -> String): ActivityReport {
    val (parsed, images) = ReportDocx.parse(bytes)
    val names = images.mapNotNull { b -> try { savePhoto(b) } catch (e: Exception) { null } }
    val base = if (keep == null) parsed else parsed.copy(id = keep.id, eventId = keep.eventId, driveFileId = keep.driveFileId, driveSavedAt = keep.driveSavedAt)
    return base.withPhotos(names).copy(updatedAt = now(), deleted = false)
}

/** Builds a .pptx deck of [reports] on the office slide design and returns the file. */
private fun buildSlides(
    ctx: Any, reports: List<ActivityReport>, office: String, template: ByteArray, loadPhotos: (List<String>) -> List<ReportDocx.Photo>, dir: File,
    month: YearMonth? = null,
): File {
    val items = reports.map { ReportPptx.Item(it, loadPhotos(it.photoList)) }
    val monthName = month?.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH))
    val title = when { monthName != null -> "Alumni Activities – $monthName"; reports.size == 1 -> reports[0].title.ifBlank { "Activity" }; else -> "Alumni Activities" }
    val n = reports.size
    val subtitle = "$n ${if (n == 1) "activity" else "activities"}  ·  prepared ${prettyDate(com.alumnioffice.kengeri.util.today())}"
    val bytes = ReportPptx.build(template, items, title, subtitle, office, overview = month != null)
    val base = when { month != null -> "Alumni Activities $month"; n == 1 -> ReportDrive.fileName(reports[0]).removeSuffix(".docx"); else -> "Alumni Activities ${com.alumnioffice.kengeri.util.today()}" }
    return File(dir, "$base - slides.pptx").apply { writeBytes(bytes) }
}

private val MONTHS = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")

/** The month a report belongs to: read from its Date/s text, else its event's date, else when it was last edited. */
fun reportMonth(r: ActivityReport, eventDate: String?): YearMonth {
    val d = r.dates.lowercase()
    val year = Regex("\\b(19|20)\\d{2}\\b").find(d)?.value?.toInt()
    if (year != null) {
        Regex("[a-z]+").findAll(d).map { it.value }.firstOrNull { w -> w.length >= 3 && MONTHS.any { w.startsWith(it) } }
            ?.let { w -> return YearMonth.of(year, MONTHS.indexOfFirst { w.startsWith(it) } + 1) }
        Regex("\\b(\\d{4})[-/.](\\d{1,2})[-/.]\\d{1,2}\\b").find(d)?.let { m -> m.groupValues[2].toInt().takeIf { it in 1..12 }?.let { return YearMonth.of(m.groupValues[1].toInt(), it) } }
        Regex("\\b\\d{1,2}[-/.](\\d{1,2})[-/.](\\d{4})\\b").find(d)?.let { m -> m.groupValues[1].toInt().takeIf { it in 1..12 }?.let { return YearMonth.of(m.groupValues[2].toInt(), it) } }
    }
    eventDate?.takeIf { it.length >= 7 }?.let { e -> try { return YearMonth.parse(e.take(7)) } catch (ex: Exception) { } }
    return YearMonth.from(java.time.Instant.ofEpochMilli(r.updatedAt).atZone(java.time.ZoneId.systemDefault()))
}

/** Lists the months that have reports; picking one makes that month's deck. */
@Composable
private fun MonthSlidesDialog(byMonth: List<Pair<YearMonth, List<ActivityReport>>>, onPick: (YearMonth, List<ActivityReport>) -> Unit, onDismiss: () -> Unit) {
    val fmt = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.CalendarMonth, null) },
        title = { Text("Month-wise slides") },
        text = {
            Column {
                Text("Pick a month. The deck opens with that month's totals and a chart, then each activity with its photos.",
                    style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
                LazyColumn(Modifier.heightIn(max = 380.dp)) {
                    items(byMonth, key = { it.first.toString() }) { (m, list) ->
                        ListItem(
                            leadingContent = { Icon(Icons.Filled.Slideshow, null, tint = MaterialTheme.colorScheme.primary) },
                            headlineContent = { Text(m.format(fmt), fontWeight = FontWeight.SemiBold) },
                            supportingContent = { Text("${list.size} ${if (list.size == 1) "activity" else "activities"}: " + list.joinToString(", ") { it.title.ifBlank { "Untitled" } }, maxLines = 2) },
                            modifier = Modifier.clickable { onPick(m, list) },
                        )
                    }
                }
                Text("The month comes from each report's Date/s field (e.g. 12 March 2026), or from its event.",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

/** What to do with a finished slide deck. */
@Composable
private fun SlidesReadyDialog(file: File, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = { if (busy == null) onDismiss() },
        icon = { Icon(Icons.Filled.Slideshow, null) },
        title = { Text("Slides ready") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(file.name, fontWeight = FontWeight.SemiBold)
                Text("PowerPoint (.pptx) on the office slide design, with the photos and statistics of the activities. Open it to edit, download a copy, or save it to Google Drive.",
                    style = MaterialTheme.typography.bodySmall)
                busy?.let { LinearProgressIndicator(Modifier.fillMaxWidth()); Text(it, style = MaterialTheme.typography.bodySmall) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    OutlinedButton(onClick = { ReportFiles.open(ctx, file, ReportFiles.PPTX_MIME) }) { Text("Open") }
                    OutlinedButton(onClick = {
                        scope.launch {
                            val msg = try { withContext(Dispatchers.IO) { ReportFiles.download(ctx, file, ReportFiles.PPTX_MIME) } } catch (e: Exception) { "Could not save: ${e.message}" }
                            Messaging.toast(ctx, msg)
                        }
                    }) { Text("Save a copy…") }
                    OutlinedButton(onClick = { ReportFiles.share(ctx, file, ReportFiles.PPTX_MIME) }) { Text("Show file") }
                }
                Button(enabled = busy == null, modifier = Modifier.fillMaxWidth(), onClick = {
                    scope.launch {
                        busy = "Saving to Google Drive…"
                        try {
                            val token = ReportFiles.driveToken(ctx)
                            if (token == null) Messaging.toast(ctx, "Google sign-in did not finish. Try again or check Settings")
                            else {
                                val id = ReportDrive.saveFile(token, file.name, file.readBytes(), ReportFiles.PPTX_MIME)
                                Messaging.toast(ctx, "Saved to Google Drive › ${ReportDrive.FOLDER}")
                                Messaging.openUrl(ctx, ReportDrive.link(id))
                            }
                        } catch (e: Exception) { Messaging.toast(ctx, "Failed: ${e.message}") }
                        busy = null
                    }
                }) { Icon(Icons.Filled.CloudUpload, null); Spacer(Modifier.width(8.dp)); Text("Save to Google Drive") }
            }
        },
        confirmButton = { TextButton(enabled = busy == null, onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
fun ReportsScreen(nav: NavHostController) {
    val ctx = LocalContext.current
    val c = ctx.container
    val scope = rememberCoroutineScope()
    val reports by c.db.reports().observeAll().collectAsStateWithLifecycle(emptyList())
    val events by c.db.events().observeAll().collectAsStateWithLifecycle(emptyList())
    var monthPicker by remember { mutableStateOf(false) }
    var q by remember { mutableStateOf("") }
    var selecting by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var slides by remember { mutableStateOf<File?>(null) }
    var making by remember { mutableStateOf(false) }
    val eventDate = events.associate { it.id to it.date }
    val byMonth = reports.groupBy { reportMonth(it, eventDate[it.eventId]) }.toList().sortedByDescending { it.first }
    val importDocx = rememberDocxPicker { bytes ->
        scope.launch {
            try {
                val r = withContext(Dispatchers.IO) { fromDocx(bytes, null) { ReportFiles.savePhoto(ctx, it) } }
                c.db.reports().upsert(r)
                Messaging.toast(ctx, "Report imported")
                nav.navigate("report/${r.id}/-")
            } catch (e: Exception) { Messaging.toast(ctx, "Could not read that file: ${e.message}") }
        }
    }
    val shown = reports.filter { q.isBlank() || it.title.contains(q, true) || it.activityType.contains(q, true) || it.dates.contains(q, true) }

    ScreenScaffold(
        title = if (selecting) "${selected.size} selected for slides" else "Activity reports",
        onBack = { if (selecting) { selecting = false; selected = emptySet() } else nav.popBackStack() },
        actions = {
            if (selecting) {
                TextButton(onClick = { selected = if (selected.size == shown.size) emptySet() else shown.map { it.id }.toSet() },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onPrimary)) { Text(if (selected.size == shown.size && shown.isNotEmpty()) "Clear" else "Select all") }
            } else {
                IconButton(onClick = { nav.navigate("annual-report") }) { Icon(Icons.Filled.Summarize, "Annual alumni report") }
                IconButton(enabled = reports.isNotEmpty(), onClick = { monthPicker = true }) { Icon(Icons.Filled.CalendarMonth, "Month-wise slides") }
                IconButton(enabled = reports.isNotEmpty(), onClick = { selecting = true; selected = shown.map { it.id }.toSet() }) { Icon(Icons.Filled.Slideshow, "Make slides of several activities") }
                IconButton(onClick = importDocx) { Icon(Icons.Filled.FileOpen, "Import a .docx report") }
            }
        },
        fab = {
            if (selecting) ExtendedFloatingActionButton(
                onClick = {
                    if (selected.isEmpty() || making) return@ExtendedFloatingActionButton
                    making = true
                    scope.launch {
                        try {
                            val chosen = reports.filter { it.id in selected }.reversed() // oldest first
                            slides = withContext(Dispatchers.IO) {
                                buildSlides(ctx, chosen, c.settings.officeName, ReportFiles.slidesTemplate(ctx), { ReportFiles.loadPhotos(ctx, it) }, ReportFiles.docsDir(ctx))
                            }
                            selecting = false; selected = emptySet()
                        } catch (e: Exception) { Messaging.toast(ctx, "Could not make slides: ${e.message}") }
                        making = false
                    }
                },
                icon = { if (making) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) else Icon(Icons.Filled.Slideshow, null) },
                text = { Text("Make slides (${selected.size})") },
            ) else ExtendedFloatingActionButton(onClick = { nav.navigate("report/new/-") }, icon = { Icon(Icons.Filled.Add, null) }, text = { Text("New report") })
        },
    ) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp)) {
            item {
                if (making) LinearProgressIndicator(Modifier.fillMaxWidth().padding(bottom = 8.dp))
                Text("Reports follow the office's Activity Report format and are saved to Google Drive as Word (.docx) files in the \"${ReportDrive.FOLDER}\" folder.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(q, { q = it }, label = { Text("Search reports") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    leadingIcon = { Icon(Icons.Filled.Search, null) })
                Spacer(Modifier.height(8.dp))
                if (selecting) Text("Tick the activities to include. The deck gets an overview slide with totals and a chart, then slides with the details and photos of each activity.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(bottom = 8.dp))
                if (reports.isEmpty()) EmptyState("No reports yet. Tap New report, open an event and choose Create activity report, or import an existing .docx.")
            }
            items(shown, key = { it.id }) { r ->
                ListItem(
                    leadingContent = { Icon(Icons.Filled.Description, null, tint = MaterialTheme.colorScheme.primary) },
                    headlineContent = { Text(r.title.ifBlank { "Untitled report" }, fontWeight = FontWeight.SemiBold) },
                    supportingContent = {
                        Text(listOf(r.activityType, r.dates, if (r.driveFileId.isNotBlank()) "On Drive" else "Not on Drive yet")
                            .filter { it.isNotBlank() }.joinToString(" · "))
                    },
                    trailingContent = { if (selecting) Checkbox(checked = r.id in selected, onCheckedChange = null) },
                    modifier = Modifier.clickable {
                        if (selecting) selected = if (r.id in selected) selected - r.id else selected + r.id
                        else nav.navigate("report/${r.id}/-")
                    },
                )
                HorizontalDivider()
            }
        }
    }
    SlidesDialogHost(slides) { slides = null }
    if (monthPicker) MonthSlidesDialog(byMonth, onPick = { m, list ->
        monthPicker = false
        making = true
        scope.launch {
            try {
                val ordered = list.sortedBy { it.dates.filter { ch -> ch.isDigit() }.take(2).toIntOrNull() ?: 0 }
                slides = withContext(Dispatchers.IO) {
                    buildSlides(ctx, ordered, c.settings.officeName, ReportFiles.slidesTemplate(ctx), { ReportFiles.loadPhotos(ctx, it) }, ReportFiles.docsDir(ctx), month = m)
                }
            } catch (e: Exception) { Messaging.toast(ctx, "Could not make slides: ${e.message}") }
            making = false
        }
    }, onDismiss = { monthPicker = false })
}

@Composable
private fun SlidesDialogHost(file: File?, onDismiss: () -> Unit) { if (file != null) SlidesReadyDialog(file, onDismiss) }

@Composable
fun ReportEditScreen(nav: NavHostController, id: String, eventId: String) {
    val ctx = LocalContext.current
    val c = ctx.container
    val scope = rememberCoroutineScope()
    var r by remember { mutableStateOf<ActivityReport?>(null) }
    var isNew by remember { mutableStateOf(id == "new") }
    var busy by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmReload by remember { mutableStateOf(false) }
    var slides by remember { mutableStateOf<File?>(null) }

    LaunchedEffect(id, eventId) {
        if (id != "new") { r = c.db.reports().get(id); isNew = false; return@LaunchedEffect }
        val last = c.db.reports().latest()
        var n = ActivityReport(
            institution = last?.institution ?: "CHRIST (Deemed to be University), Bangalore",
            school = last?.school ?: "School of Engineering and Technology",
            department = last?.department ?: "Office of Alumni Relations",
            organiserName = last?.organiserName ?: "",
            organiserDesignation = last?.organiserDesignation ?: "",
            participantType = "Alumni",
        )
        if (eventId != "-") c.db.events().get(eventId)?.let { e ->
            val rsvps = c.db.events().observeRsvps(e.id).first()
            val attended = rsvps.count { it.status == "ATTENDED" }.takeIf { it > 0 } ?: rsvps.count { it.status == "GOING" }
            n = n.copy(
                eventId = e.id, title = e.title, dates = prettyDate(e.date), time = e.time, venue = e.venue,
                activityType = if (e.isReunion) "Alumni Reunion" + (e.reunionBatch?.let { " (Batch $it)" } ?: "") else "Alumni Event",
                summary = e.description,
                participantCount = if (attended > 0) attended.toString() else "",
                attendanceTitle = e.title,
            ).withAttendance(if (attended > 0) listOf(AttendanceRow("Alumni", attended.toString())) else emptyList())
        }
        r = n
    }

    suspend fun persist(x: ActivityReport): ActivityReport {
        val y = x.copy(updatedAt = now())
        c.db.reports().upsert(y); r = y; isNew = false
        return y
    }

    /** Builds the .docx from the saved form and returns the local file. */
    suspend fun buildFile(x: ActivityReport): File = withContext(Dispatchers.IO) {
        val bytes = ReportDocx.build(ReportFiles.template(ctx), x, ReportFiles.loadPhotos(ctx, x.photoList))
        File(ReportFiles.docsDir(ctx), ReportDrive.fileName(x)).apply { writeBytes(bytes) }
    }

    fun task(label: String, block: suspend () -> Unit) = scope.launch {
        busy = label
        try { block() } catch (e: Exception) { Messaging.toast(ctx, "Failed: ${e.message ?: e.javaClass.simpleName}") }
        busy = null
    }

    val photoPicker = rememberReportPhotoPicker { names -> if (names.isNotEmpty()) r = r?.let { it.withPhotos(it.photoList + names) } }
    val docxPicker = rememberDocxPicker { bytes ->
        val cur = r ?: return@rememberDocxPicker
        task("Reading the .docx…") {
            persist(withContext(Dispatchers.IO) { fromDocx(bytes, cur) { ReportFiles.savePhoto(ctx, it) } })
            Messaging.toast(ctx, "Report updated from the .docx file")
        }
    }

    val rep = r ?: return
    fun set(f: (ActivityReport) -> ActivityReport) { r = f(rep) }

    ScreenScaffold(
        title = if (isNew) "New activity report" else "Activity report",
        onBack = { nav.popBackStack() },
        actions = {
            if (!isNew) IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, "Delete") }
            IconButton(onClick = { task("Saving…") { persist(rep); Messaging.toast(ctx, "Report saved") } }) { Icon(Icons.Filled.Check, "Save") }
        },
    ) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            busy?.let { LinearProgressIndicator(Modifier.fillMaxWidth()); Text(it, style = MaterialTheme.typography.bodySmall) }

            // Word / Drive actions
            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(enabled = busy == null, modifier = Modifier.fillMaxWidth(), onClick = {
                        task("Saving to Google Drive…") {
                            val saved = persist(rep)
                            val file = buildFile(saved)
                            val token = ReportFiles.driveToken(ctx)
                            if (token == null) { Messaging.toast(ctx, "Google sign-in did not finish. Try again or check Settings"); return@task }
                            val fid = ReportDrive.save(token, saved, file.readBytes())
                            persist(saved.copy(driveFileId = fid, driveSavedAt = now()))
                            Messaging.toast(ctx, "Saved to Google Drive › ${ReportDrive.FOLDER} › ${file.name}")
                        }
                    }) { Icon(Icons.Filled.CloudUpload, null); Spacer(Modifier.width(8.dp)); Text("Save .docx to Google Drive") }
                    if (rep.driveFileId.isNotBlank()) {
                        Text("On Drive since ${stamp(rep.driveSavedAt)}. Saving again updates the same file.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                        OutlinedButton(enabled = busy == null, onClick = {
                            task("Preparing the .docx…") { ReportFiles.open(ctx, buildFile(persist(rep))) }
                        }) { Icon(Icons.Filled.Edit, null); Spacer(Modifier.width(6.dp)); Text("Open in Word") }
                        OutlinedButton(enabled = busy == null, onClick = {
                            task("Preparing the .docx…") { ReportFiles.share(ctx, buildFile(persist(rep))) }
                        }) { Icon(Icons.Filled.FolderOpen, null); Spacer(Modifier.width(6.dp)); Text("Show file") }
                        OutlinedButton(enabled = busy == null, onClick = {
                            task("Making slides…") {
                                val saved = persist(rep)
                                slides = withContext(Dispatchers.IO) {
                                    buildSlides(ctx, listOf(saved), c.settings.officeName, ReportFiles.slidesTemplate(ctx), { ReportFiles.loadPhotos(ctx, it) }, ReportFiles.docsDir(ctx))
                                }
                            }
                        }) { Icon(Icons.Filled.Slideshow, null); Spacer(Modifier.width(6.dp)); Text("Slides (.pptx)") }
                        if (rep.driveFileId.isNotBlank()) OutlinedButton(onClick = { Messaging.openUrl(ctx, ReportDrive.link(rep.driveFileId)) }) {
                            Icon(Icons.Filled.OpenInNew, null); Spacer(Modifier.width(6.dp)); Text("Open in Drive")
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                        TextButton(enabled = busy == null, onClick = docxPicker) { Icon(Icons.Filled.FileOpen, null); Spacer(Modifier.width(6.dp)); Text("Load edits from a .docx") }
                        if (rep.driveFileId.isNotBlank()) TextButton(enabled = busy == null, onClick = { confirmReload = true }) {
                            Icon(Icons.Filled.CloudDownload, null); Spacer(Modifier.width(6.dp)); Text("Load edits from Drive copy")
                        }
                    }
                    Text("Edited the report in Word or Google Docs? Load the edited file back here so the app and Drive copy stay the same.",
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            SectionTitle("Heading")
            Field("Institution", rep.institution, { v -> set { it.copy(institution = v) } })
            Field("School", rep.school, { v -> set { it.copy(school = v) } })
            Field("Department / office", rep.department, { v -> set { it.copy(department = v) } })

            SectionTitle("General information")
            Field("Type of activity", rep.activityType, { v -> set { it.copy(activityType = v) } })
            Field("Title of the activity", rep.title, { v -> set { it.copy(title = v) } }, singleLine = false)
            Field("Date/s", rep.dates, { v -> set { it.copy(dates = v) } })
            Field("Time", rep.time, { v -> set { it.copy(time = v) } })
            Field("Venue", rep.venue, { v -> set { it.copy(venue = v) } })
            Field("Collaboration / sponsor (if any)", rep.collaboration, { v -> set { it.copy(collaboration = v) } })

            SectionTitle("Speaker / guest / presenter details")
            val speakers = rep.speakers.ifEmpty { listOf(Speaker()) }
            speakers.forEachIndexed { i, sp ->
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Speaker ${i + 1}", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            if (speakers.size > 1) IconButton(onClick = { set { it.withSpeakers(speakers.filterIndexed { j, _ -> j != i }) } }) { Icon(Icons.Filled.Close, "Remove speaker") }
                        }
                        fun upd(s: Speaker) = set { it.withSpeakers(speakers.toMutableList().also { l -> l[i] = s }) }
                        Field("Name", sp.name, { upd(sp.copy(name = it)) })
                        Field("Title / position", sp.position, { upd(sp.copy(position = it)) })
                        Field("Organisation", sp.organisation, { upd(sp.copy(organisation = it)) })
                        Field("Title of presentation", sp.topic, { upd(sp.copy(topic = it)) }, singleLine = false)
                    }
                }
            }
            TextButton(onClick = { set { it.withSpeakers(speakers + Speaker()) } }) { Icon(Icons.Filled.Add, null); Text("Add speaker") }

            SectionTitle("Participants profile")
            Field("Type of participants", rep.participantType, { v -> set { it.copy(participantType = v) } })
            Field("No. of participants", rep.participantCount, { v -> set { it.copy(participantCount = v) } }, keyboard = KeyboardType.Number)

            SectionTitle("Synopsis")
            Field("Highlights of the activity", rep.highlights, { v -> set { it.copy(highlights = v) } }, singleLine = false, minLines = 3)
            Field("Key takeaways", rep.takeaways, { v -> set { it.copy(takeaways = v) } }, singleLine = false, minLines = 3)
            Field("Summary of the activity", rep.summary, { v -> set { it.copy(summary = v) } }, singleLine = false, minLines = 5)
            Field("Follow-up plan", rep.followUp, { v -> set { it.copy(followUp = v) } }, singleLine = false, minLines = 2)

            SectionTitle("Report prepared by")
            Field("Name of the organiser", rep.organiserName, { v -> set { it.copy(organiserName = v) } })
            Field("Designation / title", rep.organiserDesignation, { v -> set { it.copy(organiserDesignation = v) } })

            SectionTitle("Photos (${rep.photoList.size})")
            rep.photoList.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { name ->
                        Box(Modifier.weight(1f)) {
                            AsyncImage(ReportFiles.photoFile(ctx, name), "Photo", contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxWidth().height(140.dp).clip(RoundedCornerShape(10.dp)))
                            FilledTonalIconButton(onClick = { set { it.withPhotos(it.photoList - name) } }, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp)) {
                                Icon(Icons.Filled.Close, "Remove photo")
                            }
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            OutlinedButton(onClick = photoPicker, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.AddPhotoAlternate, null); Spacer(Modifier.width(8.dp)); Text("Add photos")
            }
            Text("Photos go under \"Activity photographs\", centred, in the order shown. Two to four photos fit best.",
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            SectionTitle("Attendance list of participants")
            Field("Heading under the attendance title (e.g. event name)", rep.attendanceTitle, { v -> set { it.copy(attendanceTitle = v) } })
            val rows = rep.attendance
            rows.forEachIndexed { i, a ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${i + 1}.", modifier = Modifier.width(24.dp))
                    fun upd(x: AttendanceRow) = set { it.withAttendance(rows.toMutableList().also { l -> l[i] = x }) }
                    Field("Category", a.category, { upd(a.copy(category = it)) }, modifier = Modifier.weight(2f))
                    Field("Number", a.number, { upd(a.copy(number = it)) }, modifier = Modifier.weight(1f), keyboard = KeyboardType.Number)
                    IconButton(onClick = { set { it.withAttendance(rows.filterIndexed { j, _ -> j != i }) } }) { Icon(Icons.Filled.Close, "Remove row") }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { set { it.withAttendance(rows + AttendanceRow()) } }) { Icon(Icons.Filled.Add, null); Text("Add row") }
                Spacer(Modifier.weight(1f))
                if (rows.isNotEmpty()) Text("Total: ${rows.sumOf { it.number.filter { ch -> ch.isDigit() }.toIntOrNull() ?: 0 }}", fontWeight = FontWeight.SemiBold)
            }

            Spacer(Modifier.height(8.dp))
            Button(enabled = busy == null, onClick = { task("Saving…") { persist(rep); Messaging.toast(ctx, "Report saved") } }, modifier = Modifier.fillMaxWidth()) { Text("Save report") }
            Spacer(Modifier.height(48.dp))
        }
    }

    SlidesDialogHost(slides) { slides = null }
    if (confirmDelete) ConfirmDialog("Delete report?", "The report is removed from the app on all synced devices. Its copy on Google Drive is kept.",
        onConfirm = { scope.launch { c.db.reports().upsert(rep.copy(deleted = true, updatedAt = now())); nav.popBackStack() } },
        onDismiss = { confirmDelete = false })
    if (confirmReload) ConfirmDialog("Load edits from Drive?", "The form is replaced with the content of the Drive copy (for example after editing it in Google Docs or Word).",
        confirm = "Load",
        onConfirm = {
            task("Downloading from Drive…") {
                val token = ReportFiles.driveToken(ctx)
                if (token == null) { Messaging.toast(ctx, "Google sign-in did not finish. Try again or check Settings"); return@task }
                val bytes = ReportDrive.download(token, rep.driveFileId)
                persist(withContext(Dispatchers.IO) { fromDocx(bytes, rep) { ReportFiles.savePhoto(ctx, it) } })
                Messaging.toast(ctx, "Report updated from the Drive copy")
            }
        },
        onDismiss = { confirmReload = false })
}
