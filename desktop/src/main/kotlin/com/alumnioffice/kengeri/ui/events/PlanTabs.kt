package com.alumnioffice.kengeri.ui.events

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.alumnioffice.kengeri.data.*
import com.alumnioffice.kengeri.events.*
import com.alumnioffice.kengeri.ui.common.*
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/* ------------------------------------------------------------------ resources */

private val RESOURCE_KINDS = listOf(K.VENUE, K.VENDOR, K.SPEAKER, K.VOLUNTEER, K.EQUIPMENT, K.LOGISTICS)

@Composable
fun ResourcesTab(ev: Ev) {
    var kind by remember { mutableStateOf(K.VENUE) }
    var pick by remember { mutableStateOf(false) }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp, 12.dp, 16.dp, 96.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            RESOURCE_KINDS.forEach { k ->
                FilterChip(kind == k, { kind = k }, label = { Text("${Kinds.spec(k).label} (${ev.of(k).size})") })
            }
        }
        if (kind == K.VOLUNTEER || kind == K.SPEAKER) OutlinedButton(onClick = { pick = true }, modifier = Modifier.padding(top = 6.dp)) {
            Icon(Icons.Filled.PersonSearch, null); Spacer(Modifier.width(6.dp)); Text("Add from alumni database")
        }
        if (kind == K.VENUE) {
            val cap = ev.meta.flag(Meta.CAPACITY).toIntOrNull() ?: 0
            val booked = ev.of(K.VENUE).filter { it.status == "Booked" }
            if (booked.isNotEmpty()) Text("Booked: " + booked.joinToString { it.title + if (it.amount > 0) " (${it.amount.toInt()} seats)" else "" } +
                (if (cap > 0) " · event capacity $cap" else ""), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        }
        val defaults = mapOf(K.VENUE to "Enquired", K.VENDOR to "Enquired", K.SPEAKER to "Invited", K.VOLUNTEER to "Assigned", K.EQUIPMENT to "Needed", K.LOGISTICS to "Planned")
        KindSection(kind, ev.items, ev.e.id, ev.upsert, new = { EventItem(eventId = ev.e.id, kind = kind, status = defaults[kind] ?: "", date = if (kind == K.VOLUNTEER) ev.e.date else "") })
    }
    if (pick) PickAlumniDialog(ev.alumni, ev.of(kind).map { it.alumniId }.filter { it.isNotBlank() }.toSet(), onPick = { a ->
        ev.upsert(EventItem(eventId = ev.e.id, kind = kind, title = a.name, email = a.email, phone = a.phone, alumniId = a.id,
            category = if (kind == K.SPEAKER) listOf(a.designation, a.organisation).filter { it.isNotBlank() }.joinToString(", ") else "",
            status = if (kind == K.SPEAKER) "Invited" else "Assigned", date = if (kind == K.VOLUNTEER) ev.e.date else ""))
    }, onDismiss = { pick = false })
}

/* ------------------------------------------------------------------ tasks */

@Composable
fun TasksTab(ev: Ev) {
    val st = ev.stats()
    val today = java.time.LocalDate.now().toString()
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp, 12.dp, 16.dp, 96.dp)) {
        Text("Progress", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        ProgressLine("All tasks, milestones and checklist", st.tasksDone, st.tasks.size)
        listOf(K.TASK, K.MILESTONE, K.CHECK).forEach { k -> val l = ev.of(k); if (l.isNotEmpty()) ProgressLine(Kinds.spec(k).label, l.count { Kinds.isDone(it) }, l.size) }
        val people = ev.of(K.TASK).filter { it.person.isNotBlank() }.groupBy { it.person }
        if (people.isNotEmpty()) {
            SectionTitle("Responsibilities")
            people.forEach { (p, l) -> ProgressLine(p, l.count { Kinds.isDone(it) }, l.size) }
        }
        if (st.overdue.isNotEmpty()) {
            SectionTitle("Overdue (${st.overdue.size})")
            st.overdue.forEach { Text("• ${it.title} · due ${EventStats.pretty(it.date)}" + (if (it.person.isNotBlank()) " · ${it.person}" else ""), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
        }
        val soon = ev.of(K.TASK).filter { !Kinds.isDone(it) && it.date >= today }.sortedBy { it.date }.take(5)
        if (soon.isNotEmpty()) {
            SectionTitle("Coming up")
            soon.forEach { Text("• ${EventStats.pretty(it.date)}: ${it.title}" + (if (it.person.isNotBlank()) " (${it.person})" else ""), style = MaterialTheme.typography.bodyMedium) }
        }
        KindSection(K.TASK, ev.items, ev.e.id, ev.upsert, new = { EventItem(eventId = ev.e.id, kind = K.TASK, category = "Normal", status = "To do") })
        KindSection(K.MILESTONE, ev.items, ev.e.id, ev.upsert)
        KindSection(K.CHECK, ev.items, ev.e.id, ev.upsert, header = {
            if (ev.of(K.CHECK).isEmpty()) OutlinedButton(onClick = {
                ev.upsertAll(STANDARD_CHECKLIST.mapIndexed { i, (stage, t) -> EventItem(eventId = ev.e.id, kind = K.CHECK, title = t, category = stage, status = "Open", sortOrder = i) })
            }) { Icon(Icons.Filled.Checklist, null); Spacer(Modifier.width(6.dp)); Text("Add the standard event checklist (${STANDARD_CHECKLIST.size} items)") }
        }, new = { EventItem(eventId = ev.e.id, kind = K.CHECK, category = "Before the event", status = "Open", sortOrder = ev.of(K.CHECK).size) })
    }
}

/* ------------------------------------------------------------------ agenda */

private val TF = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

fun parseTime(s: String): LocalTime? {
    val t = s.trim().uppercase().replace(".", ":")
    if (t.isBlank()) return null
    val m = Regex("(\\d{1,2})(?::(\\d{2}))?\\s*(AM|PM)?").find(t) ?: return null
    var h = m.groupValues[1].toInt(); val min = m.groupValues[2].ifBlank { "0" }.toInt()
    when (m.groupValues[3]) { "PM" -> if (h < 12) h += 12; "AM" -> if (h == 12) h = 0 }
    return if (h in 0..23 && min in 0..59) LocalTime.of(h, min) else null
}

@Composable
fun AgendaTab(ev: Ev) {
    val sessions = ev.of(K.SESSION).sortedBy { it.sortOrder }
    var timeline by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<EventItem?>(null) }
    var isNew by remember { mutableStateOf(false) }
    val key = sessions.joinToString { it.id + it.updatedAt }
    var list by remember(key) { mutableStateOf(sessions) }
    var dragId by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableStateOf(0f) }
    val rowH = 76.dp
    val rowPx = with(LocalDensity.current) { rowH.toPx() }

    fun persist(l: List<EventItem>) = ev.upsertAll(l.mapIndexedNotNull { i, s -> if (s.sortOrder != i) s.copy(sortOrder = i, updatedAt = now()) else null })
    fun recalc() {
        var t = parseTime(list.firstOrNull()?.time ?: "") ?: parseTime(ev.e.time) ?: LocalTime.of(10, 0)
        val upd = list.mapIndexed { i, s ->
            val start = t; val dur = s.amount.toLong().takeIf { it > 0 } ?: 30L
            t = t.plusMinutes(dur)
            s.copy(time = start.format(TF), endTime = t.format(TF), sortOrder = i, updatedAt = now())
        }
        ev.upsertAll(upd)
    }
    fun add(type: String, title: String, minutes: Int) {
        editing = EventItem(eventId = ev.e.id, kind = K.SESSION, title = title, category = type, amount = minutes.toDouble(), sortOrder = list.size); isNew = true
    }

    Column(Modifier.verticalScroll(rememberScrollState(), enabled = dragId == null).padding(16.dp, 12.dp, 16.dp, 96.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Programme (${list.size} sessions)", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            FilterChip(!timeline, { timeline = false }, label = { Text("Builder") })
            Spacer(Modifier.width(6.dp))
            FilterChip(timeline, { timeline = true }, label = { Text("Timeline") })
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AssistChip(onClick = { add("Speaker session", "", 45) }, label = { Text("+ Speaker session") })
            AssistChip(onClick = { add("Networking", "Networking", 30) }, label = { Text("+ Networking") })
            AssistChip(onClick = { add("Break", "Tea break", 15) }, label = { Text("+ Break") })
            AssistChip(onClick = { add("Lunch / dinner", "Dinner", 60) }, label = { Text("+ Meal") })
            AssistChip(onClick = { add("Welcome / inauguration", "Welcome address", 15) }, label = { Text("+ Welcome") })
            AssistChip(onClick = { add("Vote of thanks", "Vote of thanks", 10) }, label = { Text("+ Vote of thanks") })
            AssistChip(onClick = { add("Other", "", 30) }, label = { Text("+ Other") })
        }
        if (list.isEmpty()) EmptyState("Build the programme: add sessions, breaks and networking slots, then drag them into order.")
        else if (!timeline) {
            Text("Drag ⠿ to reorder. Set each duration, then Recalculate times to fill start and end times from ${list.first().time.ifBlank { ev.e.time.ifBlank { "10:00 AM" } }}.",
                style = MaterialTheme.typography.labelSmall)
            OutlinedButton(onClick = { recalc() }, modifier = Modifier.padding(vertical = 4.dp)) { Icon(Icons.Filled.Schedule, null); Spacer(Modifier.width(6.dp)); Text("Recalculate times") }
            list.forEach { s ->
                val dragging = dragId == s.id
                Row(
                    Modifier.fillMaxWidth().height(rowH).zIndex(if (dragging) 1f else 0f)
                        .graphicsLayer { translationY = if (dragging) dragOffset else 0f }
                        .then(if (dragging) Modifier.shadow(6.dp, RoundedCornerShape(10.dp)) else Modifier)
                        .padding(vertical = 3.dp).clip(RoundedCornerShape(10.dp)).background(sessionColor(s.category))
                        .clickable { editing = s; isNew = false }.padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.DragIndicator, "Drag to reorder", Modifier.size(32.dp).pointerInput(s.id) {
                        detectDragGestures(
                            onDragStart = { dragId = s.id; dragOffset = 0f },
                            onDrag = { change, amount ->
                                change.consume()
                                dragOffset += amount.y
                                val from = list.indexOfFirst { it.id == s.id }
                                val to = (from + (dragOffset / rowPx).roundToInt()).coerceIn(0, list.lastIndex)
                                if (from >= 0 && to != from) {
                                    list = list.toMutableList().apply { add(to, removeAt(from)) }
                                    dragOffset -= (to - from) * rowPx
                                }
                            },
                            onDragEnd = { dragId = null; dragOffset = 0f; persist(list) },
                            onDragCancel = { dragId = null; dragOffset = 0f; persist(list) },
                        )
                    })
                    Column(Modifier.width(78.dp)) {
                        Text(s.time.ifBlank { "—" }, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        Text(if (s.amount > 0) "${s.amount.toInt()} min" else "", style = MaterialTheme.typography.labelSmall)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(s.title.ifBlank { s.category }, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(listOf(s.category, s.person, s.code).filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    val i = list.indexOf(s)
                    IconButton(enabled = i > 0, onClick = { list = list.toMutableList().apply { add(i - 1, removeAt(i)) }; persist(list) }) { Icon(Icons.Filled.KeyboardArrowUp, "Move up") }
                    IconButton(enabled = i < list.lastIndex, onClick = { list = list.toMutableList().apply { add(i + 1, removeAt(i)) }; persist(list) }) { Icon(Icons.Filled.KeyboardArrowDown, "Move down") }
                }
            }
        } else Timeline(list) { editing = it; isNew = false }
        val speakers = ev.of(K.SPEAKER).filter { it.status != "Declined" }
        val unscheduled = speakers.filter { sp -> list.none { it.person.contains(sp.title, true) } }
        if (unscheduled.isNotEmpty()) {
            SectionTitle("Speakers without a session")
            unscheduled.forEach { sp ->
                ListItem(headlineContent = { Text(sp.title) }, supportingContent = { Text(listOf(sp.category, sp.notes.take(60)).filter { it.isNotBlank() }.joinToString(" · ")) },
                    trailingContent = { TextButton(onClick = {
                        editing = EventItem(eventId = ev.e.id, kind = K.SESSION, title = sp.notes.lineSequence().firstOrNull()?.take(80) ?: "", category = "Speaker session",
                            person = sp.title, amount = 45.0, sortOrder = list.size); isNew = true
                    }) { Text("Add session") } })
            }
        }
    }
    editing?.let { e ->
        ItemEditor(e, onSave = { ev.upsert(it); editing = null }, onDelete = if (isNew) null else ({ ev.delete(e); editing = null }), onDismiss = { editing = null })
    }
}

@Composable
private fun sessionColor(type: String): Color = when (type) {
    "Break", "Lunch / dinner" -> MaterialTheme.colorScheme.surfaceVariant
    "Networking" -> MaterialTheme.colorScheme.tertiaryContainer
    "Keynote", "Speaker session", "Panel discussion" -> MaterialTheme.colorScheme.primaryContainer
    else -> MaterialTheme.colorScheme.secondaryContainer
}

@Composable
private fun Timeline(list: List<EventItem>, onClick: (EventItem) -> Unit) {
    Column(Modifier.padding(top = 8.dp)) {
        list.forEachIndexed { i, s ->
            Row(Modifier.height(IntrinsicSize.Min).clickable { onClick(s) }) {
                Column(Modifier.width(74.dp), horizontalAlignment = Alignment.End) {
                    Text(s.time.ifBlank { "—" }, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    if (s.endTime.isNotBlank()) Text(s.endTime, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Box(Modifier.width(28.dp).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                    if (i < list.lastIndex) Box(Modifier.padding(top = 14.dp).width(2.dp).fillMaxHeight().background(MaterialTheme.colorScheme.outlineVariant))
                    Box(Modifier.padding(top = 4.dp).size(12.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
                }
                Column(Modifier.weight(1f).padding(bottom = 14.dp).clip(RoundedCornerShape(10.dp)).background(sessionColor(s.category)).padding(10.dp)) {
                    Text(s.title.ifBlank { s.category }, fontWeight = FontWeight.SemiBold)
                    Text(listOf(s.category, if (s.amount > 0) "${s.amount.toInt()} min" else "", s.code).filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.labelSmall)
                    if (s.person.isNotBlank()) Text("🎤 ${s.person}", style = MaterialTheme.typography.bodySmall)
                    if (s.notes.isNotBlank()) Text(s.notes, style = MaterialTheme.typography.bodySmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
