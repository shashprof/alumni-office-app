package com.alumnioffice.kengeri.ui.alumni

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.alumnioffice.kengeri.comms.Messaging
import com.alumnioffice.kengeri.container
import com.alumnioffice.kengeri.data.Alumni
import com.alumnioffice.kengeri.data.AlumniCsv
import com.alumnioffice.kengeri.ui.common.EmptyState
import com.alumnioffice.kengeri.ui.common.ScreenScaffold
import kotlinx.coroutines.launch

@Composable
fun AlumniListScreen(nav: NavHostController, deptId: String) {
    val ctx = LocalContext.current
    val c = ctx.container
    val scope = rememberCoroutineScope()
    val all = deptId == "all"
    val flow = remember(deptId) { if (all) c.db.alumni().observeAll() else c.db.alumni().observeByDepartment(deptId) }
    val list by flow.collectAsStateWithLifecycle(emptyList())
    val depts by c.db.departments().observeAll().collectAsStateWithLifecycle(emptyList())
    val deptName = depts.associate { it.id to it.name }
    val title = if (all) "All alumni" else deptName[deptId] ?: "Department"

    var query by rememberSaveable { mutableStateOf("") }
    var batch by rememberSaveable { mutableStateOf<Int?>(null) }
    var mentorOnly by rememberSaveable { mutableStateOf(false) }
    var lectureOnly by rememberSaveable { mutableStateOf(false) }
    var placementOnly by rememberSaveable { mutableStateOf(false) }
    var batchMenu by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }

    val q = query.trim().lowercase()
    val filtered = list.filter { a ->
        (q.isEmpty() || listOf(a.name, a.registerNo, a.email, a.phone, a.organisation, a.designation, a.city, a.country, a.expertise, a.programme)
            .any { it.lowercase().contains(q) }) &&
            (batch == null || a.batchYear == batch) &&
            (!mentorOnly || a.willingToMentor) && (!lectureOnly || a.guestLecture) && (!placementOnly || a.placementHelp)
    }
    val batches = list.mapNotNull { it.batchYear }.distinct().sortedDescending()

    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            try {
                val r = AlumniCsv.import(ctx, uri, if (all) null else deptId)
                Messaging.toast(ctx, "Imported: ${r.added} new, ${r.updated} updated, ${r.skipped} skipped")
            } catch (e: Exception) { Messaging.toast(ctx, "Import failed: ${e.message}") }
        }
    }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri: Uri? ->
        if (uri != null) scope.launch { AlumniCsv.export(ctx, uri, filtered); Messaging.toast(ctx, "Exported ${filtered.size} alumni") }
    }

    ScreenScaffold(
        title = title,
        onBack = { nav.popBackStack() },
        actions = {
            IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More") }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Import CSV here") }, onClick = { menu = false; importer.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel")) })
                DropdownMenuItem(text = { Text("Export this list as CSV") }, onClick = { menu = false; exporter.launch("alumni_${title.take(20).replace(' ', '_')}.csv") })
                DropdownMenuItem(text = { Text("E-mail this list (BCC)") }, onClick = {
                    menu = false
                    Messaging.emailDraft(ctx, filtered.map { it.email }.filter { it.isNotBlank() }, "", "", bcc = true)
                })
            }
        },
        fab = {
            FloatingActionButton(onClick = { nav.navigate("alumniEdit/new/${if (all) "-" else deptId}") }) { Icon(Icons.Filled.PersonAdd, "Add") }
        },
    ) { pad ->
        Column(Modifier.padding(pad)) {
            OutlinedTextField(
                value = query, onValueChange = { query = it },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                placeholder = { Text("Name, reg. no, company, city, skill…") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            )
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box {
                    FilterChip(selected = batch != null, onClick = { batchMenu = true }, label = { Text(batch?.let { "Batch $it" } ?: "Batch") })
                    DropdownMenu(expanded = batchMenu, onDismissRequest = { batchMenu = false }) {
                        DropdownMenuItem(text = { Text("Any batch") }, onClick = { batch = null; batchMenu = false })
                        batches.forEach { y -> DropdownMenuItem(text = { Text("$y") }, onClick = { batch = y; batchMenu = false }) }
                    }
                }
                FilterChip(selected = mentorOnly, onClick = { mentorOnly = !mentorOnly }, label = { Text("Mentors") })
                FilterChip(selected = lectureOnly, onClick = { lectureOnly = !lectureOnly }, label = { Text("Guest lecture") })
                FilterChip(selected = placementOnly, onClick = { placementOnly = !placementOnly }, label = { Text("Placement help") })
            }
            Text("${filtered.size} of ${list.size}", style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            if (filtered.isEmpty()) EmptyState(if (list.isEmpty()) "No alumni yet. Tap + to add, or import a CSV from the ⋮ menu." else "No matches")
            LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
                items(filtered, key = { it.id }) { a ->
                    AlumniRow(a, if (all) deptName[a.departmentId] else null) { nav.navigate("alumniEdit/${a.id}/-") }
                }
            }
        }
    }
}

@Composable
fun AlumniRow(a: Alumni, dept: String?, onClick: () -> Unit) {
    val ctx = LocalContext.current
    ListItem(
        headlineContent = { Text(a.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = {
            val line1 = listOfNotNull(dept, a.programme.ifBlank { null }, a.batchYear?.let { "Batch $it" }).joinToString(" · ")
            val line2 = listOf(a.designation, a.organisation, a.city).filter { it.isNotBlank() }.joinToString(", ")
            Text(listOf(line1, line2).filter { it.isNotBlank() }.joinToString("\n"), maxLines = 2, overflow = TextOverflow.Ellipsis)
        },
        trailingContent = {
            Row {
                if (a.phone.isNotBlank()) IconButton(onClick = { Messaging.whatsApp(ctx, a.phone, "Dear ${a.name}, ") }) {
                    Icon(Icons.AutoMirrored.Filled.Chat, "WhatsApp")
                }
                if (a.email.isNotBlank()) IconButton(onClick = { Messaging.emailDraft(ctx, listOf(a.email), "", "Dear ${a.name},\n\n") }) {
                    Icon(Icons.Filled.Email, "E-mail")
                }
            }
        },
        modifier = Modifier.clickable(onClick = onClick),
    )
}
