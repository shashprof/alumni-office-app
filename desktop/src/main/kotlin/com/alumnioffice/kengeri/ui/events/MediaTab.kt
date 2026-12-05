package com.alumnioffice.kengeri.ui.events

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alumnioffice.kengeri.platform.AsyncImage
import com.alumnioffice.kengeri.comms.Messaging
import com.alumnioffice.kengeri.container
import com.alumnioffice.kengeri.data.*
import com.alumnioffice.kengeri.events.*
import com.alumnioffice.kengeri.reports.ReportDocx
import com.alumnioffice.kengeri.ui.common.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun MediaTab(ev: Ev) {
    val ctx = LocalContext.current
    val c = ctx.container
    val s = c.settings
    val scope = rememberCoroutineScope()
    val e = ev.e
    var type by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<EventItem?>(null) }
    var isNew by remember { mutableStateOf(false) }
    var made by remember { mutableStateOf<Pair<File, String>?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    val docs = ev.of(K.DOC)
    val dir = EventFiles.dir(ctx)

    fun store(name: String, bytes: ByteArray, category: String? = null) {
        val ext = name.substringAfterLast('.', "bin").lowercase().take(5)
        val fileName = "ev_${newId().take(12)}.$ext"
        File(dir, fileName).writeBytes(bytes)
        val cat = category ?: when { EventFiles.isImage(name) -> "Photo"; EventFiles.isVideo(name) -> "Video"; else -> if (type.isNotBlank() && type != "Photo" && type != "Video") type else "Document" }
        ev.upsert(EventItem(eventId = e.id, kind = K.DOC, title = name.substringBeforeLast('.'), category = cat, file = fileName, date = java.time.LocalDate.now().toString()))
    }
    fun keep(f: File, cat: String) {
        store(f.name, f.readBytes(), cat)
    }
    val picker = rememberAnyFilePicker(when (type) { "Photo" -> arrayOf("image/*"); "Video" -> arrayOf("video/*"); else -> arrayOf("*/*") }) { name, bytes ->
        if (bytes.size > 300L * 1024 * 1024) Messaging.toast(ctx, "That file is over 300 MB. Add a link to it instead.")
        else { store(name, bytes); Messaging.toast(ctx, if (bytes.size > 25L * 1024 * 1024) "Added. Files over 25 MB stay on this device and are not synced; add a Drive or YouTube link for others." else "Added") }
    }

    fun make(label: String, cat: String, name: String, build: () -> ByteArray) {
        busy = "Making $label…"
        scope.launch {
            try {
                val f = withContext(Dispatchers.IO) { File(EventFiles.outDir(ctx), EventOps.safe(name) + ".pdf").apply { writeBytes(build()) } }
                keep(f, cat)
                made = f to "Also saved in this event's documents."
            } catch (x: Exception) { Messaging.toast(ctx, "Could not make $label: ${x.message}") }
            busy = null
        }
    }
    val attended = ev.regs.filter { it.status == RegStatus.ATTENDED }
    val helpers = ev.of(K.SPEAKER).filter { it.status != "Declined" }.map { EventDocs.CertPerson(it.title, "Speaker") } +
        ev.of(K.VOLUNTEER).map { EventDocs.CertPerson(it.title, "Volunteer") }

    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp, 12.dp, 16.dp, 96.dp)) {
        Text("Make", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(enabled = busy == null, onClick = {
                make("brochure", "Brochure", "Brochure - ${e.title}") {
                    val flyer = File(c.flyersDir, e.flyerFile).takeIf { e.flyerFile.isNotBlank() && it.exists() }?.readBytes()
                        ?.takeIf { it.size > 3 && it[0] == 0xFF.toByte() && it[1] == 0xD8.toByte() }
                    EventDocs.brochure(e, ev.items, s.officeName, flyer?.let { b -> b to ReportDocx.jpegSize(b) })
                }
            }) { Icon(Icons.Filled.MenuBook, null); Spacer(Modifier.width(6.dp)); Text("Event brochure") }
            OutlinedButton(enabled = busy == null && attended.isNotEmpty(), onClick = {
                make("certificates", "Certificate", "Participation certificates - ${e.title}") {
                    EventDocs.certificates(e, attended.sortedBy { it.title.lowercase() }.map { EventDocs.CertPerson(it.title, "") }, s.officeName, s.institutionName, s.certSignatory, s.certDesignation)
                }
            }) { Icon(Icons.Filled.WorkspacePremium, null); Spacer(Modifier.width(6.dp)); Text("Participation certificates (${attended.size})") }
            OutlinedButton(enabled = busy == null && helpers.isNotEmpty(), onClick = {
                make("certificates", "Certificate", "Appreciation certificates - ${e.title}") {
                    EventDocs.certificates(e, helpers, s.officeName, s.institutionName, s.certSignatory, s.certDesignation)
                }
            }) { Text("Appreciation certificates (${helpers.size})") }
        }
        Text("Certificates are signed by ${s.certSignatory.ifBlank { "the signatory set in Settings › Events" }}. Attendees are those checked in. To e-mail them, use Complete event in Overview, or turn on automatic certificates in Settings.",
            style = MaterialTheme.typography.labelSmall)
        busy?.let { LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 6.dp)) }

        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 12.dp)) {
            Text("Documents & media (${docs.size})", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(type.isBlank(), { type = "" }, label = { Text("All") })
            DOC_TYPES.forEach { t -> val n = docs.count { it.category == t }; FilterChip(type == t, { type = t }, label = { Text(if (n > 0) "$t $n" else t) }) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = picker) { Icon(Icons.Filled.UploadFile, null); Spacer(Modifier.width(6.dp)); Text(when (type) { "Photo" -> "Add photos"; "Video" -> "Add video"; else -> "Add file" }) }
            OutlinedButton(onClick = {
                editing = EventItem(eventId = e.id, kind = K.DOC, category = type.ifBlank { "Document" }, date = java.time.LocalDate.now().toString()); isNew = true
            }) { Text(if (type == "Invitation template") "New template" else "Add link or text") }
        }
        if (type == "Invitation template") Text("Templates appear in Communications › Message template. Use {name}, {event}, {date}, {venue}, {link}.", style = MaterialTheme.typography.labelSmall)
        val shown = docs.filter { type.isBlank() || it.category == type }.sortedByDescending { it.date }
        val photos = shown.filter { it.file.isNotBlank() && EventFiles.isImage(it.file) && File(dir, it.file).exists() }
        if (photos.isNotEmpty()) {
            SectionTitle("Photos (${photos.size})")
            photos.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 6.dp)) {
                    row.forEach { p ->
                        AsyncImage(File(dir, p.file), p.title, contentScale = ContentScale.Crop,
                            modifier = Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(8.dp)).clickable { editing = p; isNew = false })
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        val rest = shown - photos.toSet()
        if (rest.isEmpty() && photos.isEmpty()) EmptyState("No files yet. Add documents, photos, videos (or links to them), brochures and invitation templates.")
        rest.forEach { d ->
            val f = d.file.takeIf { it.isNotBlank() }?.let { File(dir, it) }?.takeIf { it.exists() }
            ListItem(
                modifier = Modifier.clickable { editing = d; isNew = false },
                leadingContent = { Icon(when (d.category) { "Video" -> Icons.Filled.Movie; "Photo" -> Icons.Filled.Image; "Brochure" -> Icons.Filled.MenuBook
                    "Certificate" -> Icons.Filled.WorkspacePremium; "Invitation template" -> Icons.Filled.MailOutline; else -> Icons.Filled.Description }, null) },
                headlineContent = { Text(d.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                supportingContent = { Text(listOf(d.category, EventStats.pretty(d.date), f?.let { "%.1f MB".format(it.length() / 1048576.0) } ?: d.notes.take(60)).filter { it.isNotBlank() }.joinToString(" · "), maxLines = 1) },
                trailingContent = {
                    Row {
                        if (f != null) { IconButton(onClick = { EventFiles.open(ctx, f) }) { Icon(Icons.Filled.OpenInNew, "Open") }; IconButton(onClick = { EventFiles.share(ctx, f) }) { Icon(Icons.Filled.Share, "Share") } }
                        else if (d.notes.startsWith("http")) IconButton(onClick = { Messaging.openUrl(ctx, d.notes.trim()) }) { Icon(Icons.Filled.OpenInNew, "Open link") }
                    }
                },
            )
            HorizontalDivider()
        }
    }
    editing?.let { d ->
        ItemEditor(d, onSave = { ev.upsert(it); editing = null }, onDelete = if (isNew) null else ({ ev.delete(d); editing = null }), onDismiss = { editing = null },
            extra = { _, x ->
                val f = x.file.takeIf { it.isNotBlank() }?.let { File(dir, it) }?.takeIf { it.exists() }
                if (f != null) {
                    if (EventFiles.isImage(f.name)) AsyncImage(f, x.title, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp))
                    FileButtons(f) { Messaging.toast(ctx, it) }
                }
            })
    }
    made?.let { (f, note) -> FileReadyDialog(f, "Ready", note) { made = null } }
}
