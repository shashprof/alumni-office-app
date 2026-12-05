package com.alumnioffice.kengeri.ui.alumni

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.alumnioffice.kengeri.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.alumnioffice.kengeri.platform.collectAsStateWithLifecycle
import com.alumnioffice.kengeri.platform.NavHostController
import com.alumnioffice.kengeri.comms.Messaging
import com.alumnioffice.kengeri.container
import com.alumnioffice.kengeri.data.Alumni
import com.alumnioffice.kengeri.data.now
import com.alumnioffice.kengeri.ui.common.*
import kotlinx.coroutines.launch

@Composable
fun AlumniEditScreen(nav: NavHostController, id: String, deptArg: String) {
    val ctx = LocalContext.current
    val c = ctx.container
    val scope = rememberCoroutineScope()
    val depts by c.db.departments().observeAll().collectAsStateWithLifecycle(emptyList())
    var original by remember { mutableStateOf<Alumni?>(null) }
    var loaded by remember { mutableStateOf(id == "new") }
    var a by remember { mutableStateOf(Alumni(name = "", departmentId = if (deptArg == "-") "" else deptArg)) }
    var batchText by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(id) {
        if (id != "new") c.db.alumni().get(id)?.let { original = it; a = it; batchText = it.batchYear?.toString() ?: "" }
        loaded = true
    }
    if (!loaded) return

    fun save() {
        val toSave = a.copy(
            name = a.name.trim(), email = a.email.trim(), phone = a.phone.trim(),
            batchYear = batchText.trim().toIntOrNull(), updatedAt = now(),
        )
        scope.launch { c.db.alumni().upsert(toSave); nav.popBackStack() }
    }

    ScreenScaffold(
        title = if (original == null) "Add alumnus" else a.name.ifBlank { "Edit alumnus" },
        onBack = { nav.popBackStack() },
        actions = {
            if (original != null) {
                if (a.phone.isNotBlank()) IconButton(onClick = { Messaging.whatsApp(ctx, a.phone, "Dear ${a.name}, ") }) { Icon(Icons.AutoMirrored.Filled.Chat, "WhatsApp") }
                if (a.phone.isNotBlank()) IconButton(onClick = { Messaging.dial(ctx, a.phone) }) { Icon(Icons.Filled.Call, "Call") }
                IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, "Delete") }
            }
            IconButton(enabled = a.name.isNotBlank(), onClick = { save() }) { Icon(Icons.Filled.Check, "Save") }
        },
    ) { pad ->
        Column(
            Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AlumniPhotoEditor(a) { a = a.copy(photo = it) }
            SectionTitle("Academic")
            Field("Full name *", a.name, { a = a.copy(name = it) })
            Field("Register number", a.registerNo, { a = a.copy(registerNo = it) })
            SelectField("Department", a.departmentId, depts.map { it.id to it.name }, { a = a.copy(departmentId = it) })
            Field("Programme (B.Tech, MBA, B.Arch…)", a.programme, { a = a.copy(programme = it) })
            Field("Graduation year (batch)", batchText, { batchText = it.filter { ch -> ch.isDigit() }.take(4) }, keyboard = KeyboardType.Number)

            SectionTitle("Contact")
            Field("E-mail", a.email, { a = a.copy(email = it) }, keyboard = KeyboardType.Email)
            Field("Mobile / WhatsApp (with country code if outside India)", a.phone, { a = a.copy(phone = it) }, keyboard = KeyboardType.Phone)
            DateField("Date of birth", a.dob ?: "", { a = a.copy(dob = it.ifBlank { null }) })
            Field("LinkedIn profile", a.linkedin, { a = a.copy(linkedin = it) }, keyboard = KeyboardType.Uri)

            SectionTitle("Career")
            Field("Current organisation", a.organisation, { a = a.copy(organisation = it) })
            Field("Designation", a.designation, { a = a.copy(designation = it) })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field("City", a.city, { a = a.copy(city = it) }, Modifier.weight(1f))
                Field("Country", a.country, { a = a.copy(country = it) }, Modifier.weight(1f))
            }

            SectionTitle("Engagement with the campus")
            SwitchRow("Willing to mentor students", a.willingToMentor, { a = a.copy(willingToMentor = it) })
            SwitchRow("Available for guest lectures", a.guestLecture, { a = a.copy(guestLecture = it) })
            SwitchRow("Can help with placements / internships", a.placementHelp, { a = a.copy(placementHelp = it) })
            Field("Areas of expertise", a.expertise, { a = a.copy(expertise = it) })
            Field("Notes", a.notes, { a = a.copy(notes = it) }, singleLine = false, minLines = 3)

            Spacer(Modifier.height(8.dp))
            Button(enabled = a.name.isNotBlank(), onClick = { save() }, modifier = Modifier.fillMaxWidth()) { Text("Save") }
            if (a.linkedin.isNotBlank()) OutlinedButton(onClick = { Messaging.openUrl(ctx, a.linkedin) }, modifier = Modifier.fillMaxWidth()) { Text("Open LinkedIn") }
            Spacer(Modifier.height(48.dp))
        }
    }
    if (confirmDelete) ConfirmDialog(
        "Delete ${a.name}?", "This removes the record from the directory on every synced phone.",
        onConfirm = { scope.launch { c.db.alumni().upsert(a.copy(deleted = true, updatedAt = now())); nav.popBackStack() } },
        onDismiss = { confirmDelete = false },
    )
}
