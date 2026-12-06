package com.alumnioffice.kengeri.ui.execom

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.alumnioffice.kengeri.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.alumnioffice.kengeri.platform.collectAsStateWithLifecycle
import com.alumnioffice.kengeri.platform.NavHostController
import com.alumnioffice.kengeri.comms.Messaging
import com.alumnioffice.kengeri.container
import com.alumnioffice.kengeri.data.*
import com.alumnioffice.kengeri.events.EventFiles
import com.alumnioffice.kengeri.events.Xlsx
import com.alumnioffice.kengeri.ui.alumni.AlumniAvatar
import com.alumnioffice.kengeri.ui.common.*
import com.alumnioffice.kengeri.ui.events.FileReadyDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate

/** Office bearers are stored as items of a fixed pseudo-event, so they sync through Drive like everything else. */
const val EXECOM_ID = "execom"
const val BEARER = "BEARER"

val ROLES = listOf("President", "Vice President", "Secretary", "Joint Secretary", "Treasurer", "Joint Treasurer", "Execom Member", "Patron", "Advisor", "Staff Coordinator")
fun roleRank(r: String) = ROLES.indexOf(r).let { if (it < 0) ROLES.size else it }

/** "2025–26" for a team that starts in 2025. */
fun termLabel(start: Int) = "%d–%02d".format(start, (start + 1) % 100)
private fun currentTerm(): Int = LocalDate.now().let { if (it.monthValue >= 6) it.year else it.year - 1 }

val EventItem.term: Int get() = code.toIntOrNull() ?: 0
val EventItem.course: String get() = flag("course")
val EventItem.branch: String get() = flag("branch")
val EventItem.passing: String get() = flag("passing")

@Composable
fun ExecomScreen(nav: NavHostController) {
    val ctx = LocalContext.current
    val c = ctx.container
    val scope = rememberCoroutineScope()
    val all by c.db.eventItems().observeFor(EXECOM_ID).collectAsStateWithLifecycle(emptyList())
    val alumni by c.db.alumni().observeAll().collectAsStateWithLifecycle(emptyList())
    val bearers = all.filter { it.kind == BEARER }
    val terms = (bearers.map { it.term } + currentTerm()).filter { it > 0 }.distinct().sortedDescending()
    var term by remember { mutableIntStateOf(0) }
    val shownTerm = if (term == 0) terms.firstOrNull { t -> bearers.any { it.term == t } } ?: currentTerm() else term
    val team = bearers.filter { it.term == shownTerm }.sortedWith(compareBy<EventItem>({ roleRank(it.category) }, { it.title.lowercase() }))
    var editing by remember { mutableStateOf<EventItem?>(null) }
    var newTerm by remember { mutableStateOf(false) }
    var made by remember { mutableStateOf<File?>(null) }
    val byId = alumni.associateBy { it.id }

    fun upsert(i: EventItem) = scope.launch { c.db.eventItems().upsert(i) }

    ScreenScaffold(
        title = "Office bearers",
        onBack = { nav.popBackStack() },
        actions = {
            IconButton(enabled = bearers.isNotEmpty(), onClick = {
                scope.launch {
                    made = withContext(Dispatchers.IO) {
                        val rows = bearers.sortedWith(compareByDescending<EventItem> { it.term }.thenBy { roleRank(it.category) }.thenBy { it.title.lowercase() })
                            .map { listOf(termLabel(it.term), it.category, it.title, it.course, it.branch, it.passing.toIntOrNull() ?: it.passing, it.email, it.phone) }
                        File(EventFiles.outDir(ctx), "Office bearers.xlsx").apply {
                            writeBytes(Xlsx.build(listOf(Xlsx.Sheet("Office bearers", listOf("Execom", "Role", "Name", "Course", "Branch", "Year of passing", "E-mail", "Phone"), rows))))
                        }
                    }
                }
            }) { Icon(Icons.Filled.TableChart, "Download Excel (all years)") }
        },
        fab = {
            ExtendedFloatingActionButton(onClick = { editing = EventItem(eventId = EXECOM_ID, kind = BEARER, code = shownTerm.toString(), category = ROLES.firstOrNull { r -> team.none { it.category == r } && r != "Execom Member" } ?: "Execom Member") },
                icon = { Icon(Icons.Filled.PersonAdd, null) }, text = { Text("Add office bearer") })
        },
    ) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp)) {
            item {
                Text("The alumni association's Execom changes every year. Pick the year to see or edit that team.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    terms.forEach { t ->
                        val n = bearers.count { it.term == t }
                        FilterChip(t == shownTerm, { term = t }, label = { Text("Execom ${termLabel(t)}" + if (n > 0) " ($n)" else "") })
                    }
                    AssistChip(onClick = { newTerm = true }, label = { Text("New year's team") }, leadingIcon = { Icon(Icons.Filled.Add, null) })
                }
                Text("Execom ${termLabel(shownTerm)}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                Text("${team.size} members", style = MaterialTheme.typography.bodySmall)
                if (team.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        Messaging.shareText(ctx, "Alumni Association Execom ${termLabel(shownTerm)}\n\n" + team.joinToString("\n\n") { b ->
                            listOf("${b.category}: ${b.title}", listOf(b.course, b.branch, b.passing.takeIf { it.isNotBlank() }?.let { "$it batch" } ?: "").filter { it.isNotBlank() }.joinToString(", "),
                                listOf(b.phone, b.email).filter { it.isNotBlank() }.joinToString(" · ")).filter { it.isNotBlank() }.joinToString("\n")
                        } + "\n\n— ${c.settings.officeName}", "Execom ${termLabel(shownTerm)}")
                    }) { Icon(Icons.Filled.Share, null); Spacer(Modifier.width(6.dp)); Text("Share list") }
                    OutlinedButton(enabled = team.any { it.email.contains('@') }, onClick = {
                        Messaging.emailDraft(ctx, team.mapNotNull { it.email.takeIf { e -> e.contains('@') } }, "Alumni Association Execom ${termLabel(shownTerm)}", "Dear Execom members,\n\n\n\nRegards,\n${c.settings.officeName}", bcc = true)
                    }) { Icon(Icons.Filled.Email, null); Spacer(Modifier.width(6.dp)); Text("E-mail the team") }
                }
                if (team.isEmpty()) EmptyState("No office bearers for ${termLabel(shownTerm)} yet. Tap Add office bearer, or New year's team to start from last year's members.")
            }
            items(team, key = { it.id }) { b ->
                val a = byId[b.alumniId]
                ListItem(
                    modifier = Modifier.clickable { editing = b },
                    leadingContent = { if (a != null) AlumniAvatar(a, 48.dp) else AlumniAvatar(Alumni(name = b.title, departmentId = ""), 48.dp) },
                    overlineContent = { Text(b.category.uppercase(), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold) },
                    headlineContent = { Text(b.title, fontWeight = FontWeight.SemiBold) },
                    supportingContent = {
                        Text(listOf(listOf(b.course, b.branch).filter { it.isNotBlank() }.joinToString(" · "), b.passing.takeIf { it.isNotBlank() }?.let { "Year of passing $it" } ?: "",
                            listOf(b.email, b.phone).filter { it.isNotBlank() }.joinToString(" · ")).filter { it.isNotBlank() }.joinToString("\n"))
                    },
                    trailingContent = {
                        Row {
                            if (b.phone.isNotBlank()) IconButton(onClick = { Messaging.whatsApp(ctx, b.phone, "Dear ${b.title}, ") }) { Icon(Icons.AutoMirrored.Filled.Chat, "WhatsApp") }
                            if (b.phone.isNotBlank()) IconButton(onClick = { Messaging.dial(ctx, b.phone) }) { Icon(Icons.Filled.Call, "Call") }
                            if (b.email.isNotBlank()) IconButton(onClick = { Messaging.emailDraft(ctx, listOf(b.email), "", "Dear ${b.title},\n\n") }) { Icon(Icons.Filled.Email, "E-mail") }
                        }
                    },
                )
                HorizontalDivider()
            }
        }
    }

    editing?.let { b -> BearerDialog(b, alumni, c.db.departments().observeAll().collectAsStateWithLifecycle(emptyList()).value,
        isNew = bearers.none { it.id == b.id }, onSave = { upsert(it); editing = null }, onDelete = { upsert(b.copy(deleted = true, updatedAt = now())); editing = null },
        onDismiss = { editing = null }) }

    if (newTerm) {
        val next = (terms.maxOrNull() ?: currentTerm()) + if (bearers.any { it.term == terms.maxOrNull() }) 1 else 0
        var start by remember { mutableStateOf(next.toString()) }
        val prev = bearers.filter { it.term == shownTerm }
        var copy by remember { mutableStateOf(prev.isNotEmpty()) }
        AlertDialog(
            onDismissRequest = { newTerm = false },
            title = { Text("New year's Execom") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Field("Starting year (e.g. $next for ${termLabel(next)})", start, { start = it.filter { ch -> ch.isDigit() }.take(4) }, keyboard = KeyboardType.Number)
                    if (prev.isNotEmpty()) SwitchRow("Start with the ${prev.size} members of ${termLabel(shownTerm)}", copy, { copy = it }, "Then edit roles or replace people. Last year's team stays as it was.")
                }
            },
            confirmButton = {
                TextButton(enabled = (start.toIntOrNull() ?: 0) in 1950..2100, onClick = {
                    val y = start.toInt()
                    if (copy) scope.launch { c.db.eventItems().upsertAll(prev.filter { p -> bearers.none { it.term == y && it.title == p.title } }.map { it.copy(id = newId(), code = y.toString(), updatedAt = now()) }) }
                    term = y; newTerm = false
                    if (!copy) editing = EventItem(eventId = EXECOM_ID, kind = BEARER, code = y.toString(), category = "President")
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { newTerm = false }) { Text("Cancel") } },
        )
    }
    made?.let { f -> FileReadyDialog(f, "Excel ready", "All years' office bearers, newest first.") { made = null } }
}

@Composable
private fun BearerDialog(b: EventItem, alumni: List<Alumni>, depts: List<Department>, isNew: Boolean, onSave: (EventItem) -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(b.title) }
    var role by remember { mutableStateOf(b.category.ifBlank { "Execom Member" }) }
    var otherRole by remember { mutableStateOf(if (b.category.isNotBlank() && b.category !in ROLES) b.category else "") }
    var email by remember { mutableStateOf(b.email) }
    var phone by remember { mutableStateOf(b.phone) }
    var passing by remember { mutableStateOf(b.passing) }
    var course by remember { mutableStateOf(b.course) }
    var branch by remember { mutableStateOf(b.branch) }
    var term by remember { mutableStateOf(b.code) }
    var alumniId by remember { mutableStateOf(b.alumniId) }
    var search by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    val matches = if (search.length < 2) emptyList() else alumni.filter { it.name.contains(search, true) || it.registerNo.contains(search, true) || it.email.contains(search, true) }.take(6)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "Add office bearer" else "Edit office bearer") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Field("Find in alumni database (fills the details)", search, { search = it })
                matches.forEach { a ->
                    ListItem(headlineContent = { Text(a.name) }, supportingContent = { Text(listOfNotNull(a.programme.ifBlank { null }, a.batchYear?.let { "Batch $it" }).joinToString(" · ")) },
                        modifier = Modifier.clickable {
                            name = a.name; email = a.email; phone = a.phone; passing = a.batchYear?.toString() ?: passing
                            course = a.programme.ifBlank { course }; branch = depts.firstOrNull { it.id == a.departmentId }?.name ?: branch; alumniId = a.id; search = ""
                        })
                }
                SelectField("Role", if (role in ROLES) role else "Other", (ROLES + "Other").map { it to it }, { role = it })
                if (role == "Other" || role !in ROLES) Field("Role name", otherRole, { otherRole = it })
                Field("Name *", name, { name = it })
                Field("E-mail", email, { email = it }, keyboard = KeyboardType.Email)
                Field("Phone / WhatsApp", phone, { phone = it }, keyboard = KeyboardType.Phone)
                Field("Year of passing", passing, { passing = it.filter { ch -> ch.isDigit() }.take(4) }, keyboard = KeyboardType.Number)
                Field("Course (B.Tech, MBA, B.Arch…)", course, { course = it })
                Field("Branch / department", branch, { branch = it })
                Field("Execom year (starting year)", term, { term = it.filter { ch -> ch.isDigit() }.take(4) }, keyboard = KeyboardType.Number)
                if ((term.toIntOrNull() ?: 0) > 1900) Text("Execom ${termLabel(term.toInt())}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                if (!isNew) TextButton(onClick = { confirm = true }) { Text("Remove from this Execom", color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank() && (term.toIntOrNull() ?: 0) > 1900, onClick = {
                val r = if (role == "Other" || role !in ROLES) otherRole.trim().ifBlank { "Execom Member" } else role
                onSave(b.copy(title = name.trim(), category = r, email = email.trim(), phone = phone.trim(), alumniId = alumniId, code = term, updatedAt = now())
                    .withData("course" to course.trim(), "branch" to branch.trim(), "passing" to passing.trim()))
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
    if (confirm) ConfirmDialog("Remove ${b.title}?", "They will be removed from Execom ${termLabel(b.term)}. Other years are not changed.", confirm = "Remove",
        onConfirm = { confirm = false; onDelete() }, onDismiss = { confirm = false })
}
