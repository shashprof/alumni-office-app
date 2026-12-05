package com.alumnioffice.kengeri.ui.alumni

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alumnioffice.kengeri.platform.AsyncImage
import com.alumnioffice.kengeri.comms.Messaging
import com.alumnioffice.kengeri.data.Alumni
import com.alumnioffice.kengeri.events.rememberAnyFilePicker
import com.alumnioffice.kengeri.ui.common.Field
import kotlinx.coroutines.launch

/** Round photo, or initials when there is none. */
@Composable
fun AlumniAvatar(a: Alumni, size: Dp = 40.dp) {
    val ctx = LocalContext.current
    val f = remember(a.photo) { AlumniPhotos.file(ctx, a.photo) }
    if (f != null) AsyncImage(f, a.name, contentScale = ContentScale.Crop, modifier = Modifier.size(size).clip(CircleShape))
    else Box(Modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
        val initials = a.name.split(' ').filter { it.isNotBlank() && it.first().isLetter() }.take(2).joinToString("") { it.first().uppercase() }
        Text(initials.ifBlank { "?" }, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.36f).sp, color = MaterialTheme.colorScheme.onPrimaryContainer)
    }
}

/** Photo block for the alumni form: choose a picture, paste an image link, or open LinkedIn to copy the photo. */
@Composable
fun AlumniPhotoEditor(a: Alumni, onPhoto: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var linkDialog by remember { mutableStateOf(false) }
    val pick = rememberAnyFilePicker(arrayOf("image/*")) { _, bytes ->
        try { onPhoto(AlumniPhotos.save(ctx, bytes)) } catch (e: Exception) { Messaging.toast(ctx, "Not a picture: ${e.message}") }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        AlumniAvatar(a, 96.dp)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = pick) { Icon(Icons.Filled.AddAPhoto, null); Spacer(Modifier.width(4.dp)); Text("Choose photo") }
                OutlinedButton(onClick = { linkDialog = true }) { Icon(Icons.Filled.Link, null); Spacer(Modifier.width(4.dp)); Text("Photo from link") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (a.linkedin.isNotBlank()) TextButton(onClick = { Messaging.openUrl(ctx, a.linkedin) }) { Text("Open LinkedIn") }
                if (a.photo.isNotBlank()) TextButton(onClick = { onPhoto("") }) { Text("Remove photo", color = MaterialTheme.colorScheme.error) }
            }
        }
    }
    if (linkDialog) {
        var url by remember { mutableStateOf("") }
        var busy by remember { mutableStateOf(false) }
        var err by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { if (!busy) linkDialog = false },
            title = { Text("Photo from an image link") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("LinkedIn does not let apps fetch profile photos, so copy it yourself: open the profile" +
                        (if (a.linkedin.isNotBlank()) " (button below)" else "") + ", right-click or long-press the photo, choose \"Copy image address\", and paste it here. Any other image link works too.",
                        style = MaterialTheme.typography.bodySmall)
                    if (a.linkedin.isNotBlank()) OutlinedButton(onClick = { Messaging.openUrl(ctx, a.linkedin) }) { Text("Open LinkedIn profile") }
                    Field("Image address (https://…)", url, { url = it; err = "" }, keyboard = KeyboardType.Uri)
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (err.isNotBlank()) Text(err, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(enabled = url.startsWith("http") && !busy, onClick = {
                    busy = true
                    scope.launch {
                        try { onPhoto(AlumniPhotos.fromUrl(ctx, url)); linkDialog = false } catch (e: Exception) { err = e.message ?: "Could not download the picture" }
                        busy = false
                    }
                }) { Text("Use this photo") }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = { linkDialog = false }) { Text("Cancel") } },
        )
    }
}
