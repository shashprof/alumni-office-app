package com.alumnioffice.kengeri.ui.events

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import com.alumnioffice.kengeri.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alumnioffice.kengeri.data.EventItem
import com.alumnioffice.kengeri.data.now
import com.alumnioffice.kengeri.events.*
import com.alumnioffice.kengeri.ui.common.*

fun rs(v: Double) = EventStats.rupees(v)

@Composable
fun QrImage(text: String, modifier: Modifier = Modifier) {
    val m = remember(text) { try { Qr.modules(text) } catch (e: Exception) { emptyArray() } }
    Canvas(modifier.background(Color.White).padding(8.dp)) {
        val n = m.size
        if (n == 0) return@Canvas
        val cell = minOf(size.width, size.height) / n
        for (r in 0 until n) for (c in 0 until n) if (m[r][c]) drawRect(Color.Black, Offset(c * cell, r * cell), Size(cell + 0.5f, cell + 0.5f))
    }
}

@Composable
fun StatRow(items: List<Pair<String, String>>, color: Color = MaterialTheme.colorScheme.primaryContainer) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { (v, l) ->
            Column(Modifier.clip(RoundedCornerShape(10.dp)).background(color).padding(horizontal = 14.dp, vertical = 10.dp).widthIn(min = 92.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text(v, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(l, style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
        }
    }
    Spacer(Modifier.height(8.dp))
}

/** Horizontal bars, labelled with the value. */
@Composable
fun BarList(data: List<Pair<String, Double>>, format: (Double) -> String = { it.toLong().toString() }, color: Color = MaterialTheme.colorScheme.primary) {
    if (data.isEmpty()) { Text("No data yet", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant); return }
    val max = data.maxOf { it.second }.takeIf { it > 0 } ?: 1.0
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        data.forEach { (label, v) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.width(130.dp), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Box(Modifier.weight(1f).height(14.dp)) {
                    Box(Modifier.fillMaxWidth((v / max).toFloat().coerceIn(0.01f, 1f)).fillMaxHeight().clip(RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp)).background(color))
                }
                Text(format(v), Modifier.width(76.dp).padding(start = 6.dp), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            }
        }
    }
    Spacer(Modifier.height(8.dp))
}

@Composable
fun ProgressLine(label: String, done: Int, total: Int) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row { Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge); Text("$done / $total", style = MaterialTheme.typography.labelLarge) }
        LinearProgressIndicator(progress = { if (total == 0) 0f else done.toFloat() / total }, modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)))
    }
}

@Composable
fun StatusChip(status: String, done: Boolean, onClick: (() -> Unit)? = null) {
    val col = when {
        done -> Color(0xFFD3EEDC)
        status in setOf("Blocked", "Declined", "Cancelled", "Unpaid", RegStatus.NO_SHOW) -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.secondaryContainer
    }
    Text(status.ifBlank { "—" }, color = if (done) Color(0xFF14532D) else Color.Unspecified, modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(col).let { if (onClick != null) it.clickable(onClick = onClick) else it }
        .padding(horizontal = 8.dp, vertical = 3.dp), style = MaterialTheme.typography.labelMedium)
}

/** One line of a list of items of any kind. */
@Composable
fun ItemRow(i: EventItem, onClick: () -> Unit, onStatus: ((String) -> Unit)? = null, trailing: @Composable (() -> Unit)? = null) {
    val spec = Kinds.specs[i.kind]
    var menu by remember { mutableStateOf(false) }
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        headlineContent = { Text(i.title.ifBlank { "(no name)" }, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        supportingContent = {
            val bits = buildList {
                if (i.category.isNotBlank()) add(i.category)
                if (i.person.isNotBlank()) add(i.person)
                if (i.date.isNotBlank()) add(EventStats.pretty(i.date))
                if (i.time.isNotBlank()) add(listOf(i.time, i.endTime).filter { it.isNotBlank() }.joinToString("–"))
                when (i.kind) {
                    K.SPONSOR -> add("${rs(i.amount)} committed · ${rs(i.amount2)} received")
                    K.VENDOR -> add("${rs(i.amount)} · paid ${rs(i.amount2)}")
                    K.VENUE -> { if (i.amount > 0) add("${i.amount.toInt()} seats"); if (i.amount2 > 0) add(rs(i.amount2)) }
                    K.EQUIPMENT -> if (i.amount > 0) add("Qty ${i.amount.toInt()}")
                    K.SESSION -> if (i.amount > 0) add("${i.amount.toInt()} min")
                    K.FEEDBACK -> if (i.amount > 0) add("★".repeat(i.amount.toInt()))
                    K.BUDGET, K.EXPENSE, K.INCOME -> add(rs(i.amount))
                    K.SPEAKER -> if (i.amount > 0) add("Honorarium ${rs(i.amount)}")
                }
            }
            Column {
                if (bits.isNotEmpty()) Text(bits.joinToString(" · "), maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (i.kind == K.FEEDBACK && i.notes.isNotBlank()) Text(i.notes, maxLines = 3, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
            }
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                trailing?.invoke()
                if (spec != null && spec.statuses.isNotEmpty()) Box {
                    StatusChip(i.status.ifBlank { spec.statuses.first() }, Kinds.isDone(i), onClick = if (onStatus != null) ({ menu = true }) else null)
                    DropdownMenu(menu, { menu = false }) { spec.statuses.forEach { st -> DropdownMenuItem(text = { Text(st) }, onClick = { menu = false; onStatus?.invoke(st) }) } }
                }
            }
        },
    )
    HorizontalDivider()
}

/** Add / edit dialog for any item kind, driven by its [KindSpec]. */
@Composable
fun ItemEditor(item: EventItem, onSave: (EventItem) -> Unit, onDelete: (() -> Unit)?, onDismiss: () -> Unit, extra: @Composable ColumnScope.((EventItem) -> Unit, EventItem) -> Unit = { _, _ -> }) {
    val spec = Kinds.spec(item.kind)
    var x by remember(item.id) { mutableStateOf(if (item.status.isBlank() && spec.statuses.isNotEmpty()) item.copy(status = spec.statuses.first()) else item) }
    var confirmDelete by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text((if (onDelete == null) "Add " else "Edit ") + spec.singular) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (spec.help.isNotBlank()) Text(spec.help, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                spec.fields.forEach { f ->
                    val v = Kinds.get(x, f.key)
                    val set = { s: String -> x = Kinds.set(x, f.key, s) }
                    when (f.type) {
                        FT.CHOICE -> SelectField(f.label, v, (listOf("" to "—") + (f.options + listOfNotNull(v.takeIf { it.isNotBlank() && it !in f.options })).map { it to it }), { set(it) })
                        FT.DATE -> DateField(f.label, v, { set(it) })
                        FT.MULTI -> Field(f.label, v, { set(it) }, singleLine = false, minLines = 2)
                        FT.MONEY, FT.NUMBER -> Field(f.label, v, { set(it.filter { c -> c.isDigit() || c == '.' }) }, keyboard = KeyboardType.Decimal)
                        FT.EMAIL -> Field(f.label, v, { set(it) }, keyboard = KeyboardType.Email)
                        FT.PHONE -> Field(f.label, v, { set(it) }, keyboard = KeyboardType.Phone)
                        FT.TIME -> Field(f.label + " (e.g. 5:30 PM)", v, { set(it) })
                        FT.TEXT -> Field(f.label, v, { set(it) })
                    }
                }
                if (spec.statuses.isNotEmpty()) SelectField("Status", x.status, spec.statuses.map { it to it }, { x = x.copy(status = it) })
                extra({ x = it }, x)
            }
        },
        confirmButton = { TextButton(enabled = x.title.isNotBlank(), onClick = { onSave(x.copy(updatedAt = now())) }) { Text("Save") } },
        dismissButton = {
            Row {
                if (onDelete != null) TextButton(onClick = { confirmDelete = true }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
    if (confirmDelete && onDelete != null) ConfirmDialog("Delete ${spec.singular}?", "\"${x.title}\" will be removed from this event.", onConfirm = { confirmDelete = false; onDelete() }, onDismiss = { confirmDelete = false })
}

/** A titled list of one kind with an Add button. */
@Composable
fun KindSection(
    kind: String, items: List<EventItem>, eventId: String, upsert: (EventItem) -> Unit,
    header: @Composable () -> Unit = {}, new: () -> EventItem = { EventItem(eventId = eventId, kind = kind) },
) {
    val spec = Kinds.spec(kind)
    var editing by remember { mutableStateOf<EventItem?>(null) }
    var isNew by remember { mutableStateOf(false) }
    val list = items.filter { it.kind == kind }
    Row(verticalAlignment = Alignment.CenterVertically) {
        SectionTitle("${spec.label} (${list.size})", Modifier.weight(1f))
        TextButton(onClick = { editing = new(); isNew = true }) { Icon(Icons.Filled.Add, null); Text("Add") }
    }
    header()
    if (list.isEmpty()) Text("Nothing added yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    list.forEach { i -> ItemRow(i, onClick = { editing = i; isNew = false }, onStatus = { st -> upsert(i.copy(status = st, updatedAt = now())) }) }
    editing?.let { e ->
        ItemEditor(e, onSave = { upsert(it); editing = null }, onDelete = if (isNew) null else ({ upsert(e.copy(deleted = true, updatedAt = now())); editing = null }), onDismiss = { editing = null })
    }
}

@Composable
fun FileButtons(file: java.io.File, onDone: (String) -> Unit) {
    val ctx = LocalContext.current
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
        OutlinedButton(onClick = { EventFiles.open(ctx, file) }) { Text("Open") }
        OutlinedButton(onClick = { onDone(try { EventFiles.saveCopy(ctx, file) } catch (e: Exception) { "Could not save: ${e.message}" }) }) { Text("Save a copy…") }
        OutlinedButton(onClick = { EventFiles.share(ctx, file) }) { Text("Show file") }
    }
}

/** Shows a made file with Open / Download / Share. */
@Composable
fun FileReadyDialog(file: java.io.File, title: String, note: String, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.CheckCircle, null) },
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(file.name, fontWeight = FontWeight.SemiBold)
                if (note.isNotBlank()) Text(note, style = MaterialTheme.typography.bodySmall)
                FileButtons(file) { com.alumnioffice.kengeri.comms.Messaging.toast(ctx, it) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}
