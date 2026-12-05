package com.alumnioffice.kengeri.ui.alumni

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.alumnioffice.kengeri.comms.Messaging
import com.alumnioffice.kengeri.container
import com.alumnioffice.kengeri.data.AlumniCsv
import com.alumnioffice.kengeri.data.Department
import com.alumnioffice.kengeri.data.now
import com.alumnioffice.kengeri.ui.common.ConfirmDialog
import com.alumnioffice.kengeri.ui.common.Field
import com.alumnioffice.kengeri.ui.common.ScreenScaffold
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun DepartmentsScreen(nav: NavHostController) {
    val ctx = LocalContext.current
    val c = ctx.container
    val scope = rememberCoroutineScope()
    val depts by c.db.departments().observeAll().collectAsStateWithLifecycle(emptyList())
    val counts by c.db.alumni().observeDepartmentCounts().collectAsStateWithLifecycle(emptyList())
    val total by c.db.alumni().observeCount().collectAsStateWithLifecycle(0)
    val countMap = counts.associate { it.key to it.cnt }
    var editing by remember { mutableStateOf<Department?>(null) }
    var deleting by remember { mutableStateOf<Department?>(null) }
    var menu by remember { mutableStateOf(false) }

    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            try {
                val r = AlumniCsv.import(ctx, uri, null)
                Messaging.toast(ctx, "Imported: ${r.added} new, ${r.updated} updated, ${r.skipped} skipped, ${r.newDepartments} new departments")
            } catch (e: Exception) { Messaging.toast(ctx, "Import failed: ${e.message}") }
        }
    }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri: Uri? ->
        if (uri != null) scope.launch {
            AlumniCsv.export(ctx, uri, c.db.alumni().active()); Messaging.toast(ctx, "Exported")
        }
    }

    ScreenScaffold(
        title = "Alumni by department",
        actions = {
            IconButton(onClick = { nav.navigate("dept/all") }) { Icon(Icons.Filled.Search, "Search all alumni") }
            IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More") }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Import CSV") }, leadingIcon = { Icon(Icons.Filled.UploadFile, null) },
                    onClick = { menu = false; importer.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel")) })
                DropdownMenuItem(text = { Text("Export all as CSV") }, leadingIcon = { Icon(Icons.Filled.Download, null) },
                    onClick = { menu = false; exporter.launch("alumni_all.csv") })
                DropdownMenuItem(text = { Text("Share CSV template") }, leadingIcon = { Icon(Icons.Filled.Description, null) },
                    onClick = {
                        menu = false
                        val f = File(ctx.cacheDir, "alumni_import_template.csv").apply { writeText(AlumniCsv.template()) }
                        Messaging.shareFile(ctx, f, "text/csv", "Share template")
                    })
                DropdownMenuItem(text = { Text("Add department") }, leadingIcon = { Icon(Icons.Filled.Add, null) },
                    onClick = { menu = false; editing = Department(name = "") })
            }
        },
        fab = {
            ExtendedFloatingActionButton(
                onClick = { nav.navigate("alumniEdit/new/-") },
                icon = { Icon(Icons.Filled.PersonAdd, null) }, text = { Text("Add alumnus") },
            )
        },
    ) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(bottom = 96.dp)) {
            item {
                ListItem(
                    headlineContent = { Text("All alumni", fontWeight = FontWeight.SemiBold) },
                    supportingContent = { Text("Search by name, batch, company, city, skills") },
                    trailingContent = { Text("$total", style = MaterialTheme.typography.titleMedium) },
                    leadingContent = { Icon(Icons.Filled.Groups, null) },
                    modifier = Modifier.clickable { nav.navigate("dept/all") },
                )
                HorizontalDivider()
            }
            items(depts, key = { it.id }) { d ->
                ListItem(
                    headlineContent = { Text(d.name) },
                    supportingContent = { if (d.school.isNotBlank()) Text(d.school) },
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${countMap[d.id] ?: 0}", style = MaterialTheme.typography.titleMedium)
                            IconButton(onClick = { editing = d }) { Icon(Icons.Filled.Edit, "Edit department") }
                        }
                    },
                    modifier = Modifier.clickable { nav.navigate("dept/${d.id}") },
                )
            }
        }
    }

    editing?.let { d ->
        var name by remember(d.id) { mutableStateOf(d.name) }
        var school by remember(d.id) { mutableStateOf(d.school) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(if (d.name.isEmpty()) "Add department" else "Edit department") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Field("Department name", name, { name = it })
                    Field("School (optional)", school, { school = it })
                }
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = {
                    scope.launch { c.db.departments().upsert(d.copy(name = name.trim(), school = school.trim(), updatedAt = now())) }
                    editing = null
                }) { Text("Save") }
            },
            dismissButton = {
                Row {
                    if (d.name.isNotEmpty()) TextButton(onClick = { deleting = d; editing = null }) { Text("Delete") }
                    TextButton(onClick = { editing = null }) { Text("Cancel") }
                }
            },
        )
    }
    deleting?.let { d ->
        ConfirmDialog(
            "Delete ${d.name}?",
            "Alumni in this department stay in the database and appear under All alumni. You can move them to another department.",
            onConfirm = { scope.launch { c.db.departments().upsert(d.copy(deleted = true, updatedAt = now())) } },
            onDismiss = { deleting = null },
        )
    }
}
