package com.alumnioffice.kengeri.ui.events

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import coil.compose.AsyncImage
import com.alumnioffice.kengeri.comms.Messaging
import com.alumnioffice.kengeri.container
import com.alumnioffice.kengeri.data.AlumniEvent
import com.alumnioffice.kengeri.data.newId
import com.alumnioffice.kengeri.data.now
import com.alumnioffice.kengeri.ui.common.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun EventEditScreen(nav: NavHostController, id: String) {
    val ctx = LocalContext.current
    val c = ctx.container
    val scope = rememberCoroutineScope()
    var e by remember { mutableStateOf(AlumniEvent(title = "")) }
    var isNew by remember { mutableStateOf(true) }
    var batchText by remember { mutableStateOf("") }
    var pickedUri by remember { mutableStateOf<Uri?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(id) {
        if (id != "new") c.db.events().get(id)?.let { e = it; isNew = false; batchText = it.reunionBatch?.toString() ?: "" }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) pickedUri = uri }

    fun save() = scope.launch {
        var flyer = e.flyerFile
        val src = pickedUri
        if (src != null) {
            flyer = "flyer_${newId().take(8)}.jpg"
            withContext(Dispatchers.IO) {
                ctx.contentResolver.openInputStream(src)!!.use { input ->
                    File(c.flyersDir, flyer).outputStream().use { input.copyTo(it) }
                }
            }
        }
        c.db.events().upsert(e.copy(title = e.title.trim(), flyerFile = flyer, reunionBatch = batchText.toIntOrNull(), updatedAt = now()))
        Messaging.toast(ctx, "Event saved")
        nav.popBackStack()
    }

    ScreenScaffold(
        title = if (isNew) "New event" else "Edit event",
        onBack = { nav.popBackStack() },
        actions = {
            if (!isNew) IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, "Delete") }
            IconButton(enabled = e.title.isNotBlank(), onClick = { save() }) { Icon(Icons.Filled.Check, "Save") }
        },
    ) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val existing = File(c.flyersDir, e.flyerFile)
            val model: Any? = pickedUri ?: if (e.flyerFile.isNotBlank() && existing.exists()) existing else null
            if (model != null) AsyncImage(model, "Flyer", contentScale = ContentScale.FillWidth,
                modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).clip(RoundedCornerShape(12.dp)))
            OutlinedButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Image, null); Spacer(Modifier.width(8.dp)); Text(if (model == null) "Choose flyer image" else "Change flyer")
            }
            Field("Event title *", e.title, { e = e.copy(title = it) })
            DateField("Date", e.date, { e = e.copy(date = it) })
            Field("Time (e.g. 5:30 PM)", e.time, { e = e.copy(time = it) })
            Field("Venue / online link", e.venue, { e = e.copy(venue = it) })
            Field("Registration link (Google Form etc.)", e.registrationLink, { e = e.copy(registrationLink = it) }, keyboard = KeyboardType.Uri)
            Field("Description / caption", e.description, { e = e.copy(description = it) }, singleLine = false, minLines = 4)
            SwitchRow("This is a reunion", e.isReunion, { e = e.copy(isReunion = it) }, "Invite a graduating batch from the event page")
            if (e.isReunion) Field("Reunion batch (graduation year)", batchText, { batchText = it.filter { ch -> ch.isDigit() }.take(4) }, keyboard = KeyboardType.Number)
            Button(enabled = e.title.isNotBlank(), onClick = { save() }, modifier = Modifier.fillMaxWidth()) { Text("Save event") }
        }
    }
    if (confirmDelete) ConfirmDialog("Delete event?", "The event and its flyer will be removed on all synced phones.",
        onConfirm = { scope.launch { c.db.events().upsert(e.copy(deleted = true, updatedAt = now())); nav.popBackStack(); nav.popBackStack() } },
        onDismiss = { confirmDelete = false })
}
