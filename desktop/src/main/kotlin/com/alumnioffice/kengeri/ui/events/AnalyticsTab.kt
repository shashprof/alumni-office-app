package com.alumnioffice.kengeri.ui.events

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.alumnioffice.kengeri.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alumnioffice.kengeri.platform.collectAsStateWithLifecycle
import com.alumnioffice.kengeri.platform.NavHostController
import com.alumnioffice.kengeri.container
import com.alumnioffice.kengeri.data.*
import com.alumnioffice.kengeri.events.*
import com.alumnioffice.kengeri.ui.common.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
private fun DownloadRow(pdfName: String, xlsxName: String, pdf: () -> ByteArray, xlsx: () -> ByteArray) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var made by remember { mutableStateOf<File?>(null) }
    var busy by remember { mutableStateOf(false) }
    fun go(name: String, b: () -> ByteArray) {
        busy = true
        scope.launch {
            made = try { withContext(Dispatchers.IO) { File(EventFiles.outDir(ctx), EventOps.safe(name)).apply { writeBytes(b()) } } } catch (e: Exception) { null }
            busy = false
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(enabled = !busy, onClick = { go("$pdfName.pdf", pdf) }) { Icon(Icons.Filled.PictureAsPdf, null); Spacer(Modifier.width(6.dp)); Text("Download PDF") }
        OutlinedButton(enabled = !busy, onClick = { go("$xlsxName.xlsx", xlsx) }) { Icon(Icons.Filled.TableChart, null); Spacer(Modifier.width(6.dp)); Text("Download Excel") }
    }
    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 4.dp))
    made?.let { f -> FileReadyDialog(f, "Report ready", if (f.name.endsWith(".xlsx")) "Opens in Excel, Google Sheets or WPS." else "") { made = null } }
}

@Composable
fun AnalyticsTab(ev: Ev) {
    val ctx = LocalContext.current
    val c = ctx.container
    val st = ev.stats()
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp, 12.dp, 16.dp, 96.dp)) {
        Text("Event performance", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        DownloadRow("Event report - ${ev.e.title}", "Event data - ${ev.e.title}", { EventDocs.eventReportPdf(st, c.settings.officeName) }, { EventDocs.eventXlsx(st, ev.of(K.FIELD)) })
        Spacer(Modifier.height(8.dp))
        StatRow(listOf("${st.active.size}" to "Registered", "${st.attended.size}" to "Attended", "%.0f%%".format(st.attendanceRate) to "Attendance rate",
            (if (st.capacity > 0) "%.0f%%".format(st.active.size * 100.0 / st.capacity) else "—") to "Capacity filled",
            (if (st.rated.isEmpty()) "—" else "%.1f ★".format(st.avgRating)) to "Rating", rs(st.net) to "Net"))

        SectionTitle("Registration trends")
        if (st.cumulative.isNotEmpty()) { Text("Total registrations by date", style = MaterialTheme.typography.labelLarge); BarList(st.cumulative.takeLast(20).map { EventStats.pretty(it.first) to it.second.toDouble() }) }
        Text("New registrations per day", style = MaterialTheme.typography.labelLarge); BarList(st.byDay.takeLast(20).map { EventStats.pretty(it.first) to it.second.toDouble() })
        Text("By status", style = MaterialTheme.typography.labelLarge); BarList(st.byStatus.map { it.first to it.second.toDouble() })
        Text("By source", style = MaterialTheme.typography.labelLarge); BarList(st.bySource.map { it.first to it.second.toDouble() })

        SectionTitle("Attendance analytics")
        Text("Checked in by department", style = MaterialTheme.typography.labelLarge); BarList(st.attendedByDept.take(10).map { it.first to it.second.toDouble() }, color = MaterialTheme.colorScheme.tertiary)
        Text("Check-ins by hour", style = MaterialTheme.typography.labelLarge); BarList(st.checkInByHour.map { it.first to it.second.toDouble() }, color = MaterialTheme.colorScheme.tertiary)
        Text("Registered by batch", style = MaterialTheme.typography.labelLarge); BarList(st.byBatch.take(12).map { it.first to it.second.toDouble() })

        SectionTitle("Alumni engagement")
        val invitedIds = ev.rsvps.map { it.alumniId }.toSet()
        val converted = st.active.count { it.alumniId in invitedIds }
        StatRow(listOf("${st.invited}" to "Invited", "$converted" to "Invited → registered",
            (if (st.invited > 0) "%.0f%%".format(converted * 100.0 / st.invited) else "—") to "Conversion",
            "${st.alumniRegistered}" to "From database", "${st.volunteers}" to "Volunteers", "${st.speakers}" to "Speakers", "${st.messagesSent}" to "Messages sent"),
            MaterialTheme.colorScheme.secondaryContainer)

        SectionTitle("Financial summary")
        BarList(listOf("Budget" to st.planned, "Spent" to st.spent, "Revenue" to st.revenue), { rs(it) })

        SectionTitle("Feedback analysis")
        if (st.rated.isNotEmpty()) {
            Text("%.1f out of 5 from %d ratings".format(st.avgRating, st.rated.size), fontWeight = FontWeight.SemiBold)
            BarList(st.ratingDist.map { it.first to it.second.toDouble() }, color = MaterialTheme.colorScheme.tertiary)
        }
        val words = remember(st.comments) { topWords(st.comments) }
        if (words.isNotEmpty()) Text("Common words: " + words.joinToString(", ") { "${it.first} (${it.second})" }, style = MaterialTheme.typography.bodySmall)
        KindSection(K.FEEDBACK, ev.items, ev.e.id, ev.upsert, new = { EventItem(eventId = ev.e.id, kind = K.FEEDBACK, category = "Alumni", date = java.time.LocalDate.now().toString()) })
        Text("Import feedback from a Google Form in Attendees › Google Form.", style = MaterialTheme.typography.labelSmall)
    }
}

private val STOP = setOf("the", "and", "was", "were", "for", "with", "that", "this", "very", "are", "you", "our", "but", "not", "have", "had", "has", "its", "it's",
    "all", "more", "can", "could", "would", "should", "from", "they", "them", "event", "also", "will", "been", "there", "their", "which", "about", "into", "what", "when", "some")

fun topWords(comments: List<String>): List<Pair<String, Int>> =
    comments.flatMap { it.lowercase().split(Regex("[^a-z]+")) }.filter { it.length > 3 && it !in STOP }
        .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(8).map { it.key to it.value }

/** All events: registrations, attendance, engagement and money. */
@Composable
fun EventsDashboardScreen(nav: NavHostController) {
    val ctx = LocalContext.current
    val c = ctx.container
    val events by c.db.events().observeAll().collectAsStateWithLifecycle(emptyList())
    val items by c.db.eventItems().observeLive().collectAsStateWithLifecycle(emptyList())
    val alumni by c.db.alumni().observeAll().collectAsStateWithLifecycle(emptyList())
    val depts by c.db.departments().observeAll().collectAsStateWithLifecycle(emptyList())
    val funds by c.db.funds().observeFunds().collectAsStateWithLifecycle(emptyList())
    val contributions by c.db.funds().observeContributions().collectAsStateWithLifecycle(emptyList())
    var rsvps by remember { mutableStateOf(emptyList<Rsvp>()) }
    LaunchedEffect(events) { rsvps = c.db.events().allRsvps().filter { !it.deleted } }
    val years = events.mapNotNull { it.date.take(4).toIntOrNull() }.distinct().sortedDescending()
    var year by remember { mutableStateOf(0) }
    val chosen = events.filter { year == 0 || it.date.startsWith("$year") }
    val byEvent = items.groupBy { it.eventId }
    val rsvpBy = rsvps.groupBy { it.eventId }
    val stats = chosen.map { e -> EventStats(e, byEvent[e.id] ?: emptyList(), rsvpBy[e.id] ?: emptyList(), alumni, depts, contributions, funds) }
    val o = EventsOverview(stats)
    val title = "Events dashboard " + if (year == 0) "(all years)" else "$year"

    ScreenScaffold(title = "Events dashboard", onBack = { nav.popBackStack() }) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp, 12.dp, 16.dp, 64.dp)) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(year == 0, { year = 0 }, label = { Text("All years") })
                years.forEach { y -> FilterChip(year == y, { year = y }, label = { Text("$y") }) }
            }
            Spacer(Modifier.height(8.dp))
            DownloadRow(title, title, { EventDocs.dashboardPdf(o, c.settings.officeName, title) }, { EventDocs.dashboardXlsx(o) })
            Spacer(Modifier.height(8.dp))
            StatRow(listOf("${o.events}" to "Events", "${o.registrations}" to "Registrations", "${o.attended}" to "Attended", "%.0f%%".format(o.rate) to "Attendance rate",
                (if (o.avgRating > 0) "%.1f ★".format(o.avgRating) else "—") to "Avg. rating"))
            StatRow(listOf(rs(o.revenue) to "Revenue", rs(o.spent) to "Spent", rs(o.revenue - o.spent) to "Net",
                "${o.uniqueAttendees}" to "Unique attendees", "${o.repeatAttendees}" to "Came to 2+ events"), MaterialTheme.colorScheme.secondaryContainer)
            SectionTitle("Registrations by month"); BarList(o.byMonth.map { it.first to it.second.toDouble() })
            SectionTitle("Attendance by department"); BarList(o.attendedByDept.take(12).map { it.first to it.second.toDouble() }, color = MaterialTheme.colorScheme.tertiary)
            SectionTitle("Events")
            stats.sortedByDescending { it.event.date }.forEach { s ->
                ListItem(
                    modifier = Modifier.clickable { nav.navigate("event/${s.event.id}") },
                    headlineContent = { Text(s.event.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = { Text("${EventStats.pretty(s.event.date)} · ${s.active.size} registered · ${s.attended.size} attended (${"%.0f".format(s.attendanceRate)}%) · net ${rs(s.net)}" +
                        if (s.rated.isNotEmpty()) " · ${"%.1f".format(s.avgRating)} ★" else "") },
                )
                HorizontalDivider()
            }
        }
    }
}
