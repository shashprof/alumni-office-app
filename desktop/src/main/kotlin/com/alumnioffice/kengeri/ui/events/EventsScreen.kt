package com.alumnioffice.kengeri.ui.events

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.unit.dp
import com.alumnioffice.kengeri.platform.collectAsStateWithLifecycle
import com.alumnioffice.kengeri.platform.NavHostController
import com.alumnioffice.kengeri.platform.AsyncImage
import com.alumnioffice.kengeri.container
import com.alumnioffice.kengeri.data.AlumniEvent
import com.alumnioffice.kengeri.ui.common.EmptyState
import com.alumnioffice.kengeri.ui.common.ScreenScaffold
import com.alumnioffice.kengeri.ui.common.SectionTitle
import com.alumnioffice.kengeri.util.prettyDate
import com.alumnioffice.kengeri.util.today
import java.io.File

@Composable
fun EventsScreen(nav: NavHostController) {
    val c = LocalContext.current.container
    val events by c.db.events().observeAll().collectAsStateWithLifecycle(emptyList())
    val counts by c.db.events().observeRsvpCounts().collectAsStateWithLifecycle(emptyList())
    val countMap = counts.associate { it.key to it.cnt }
    val t = today()
    val upcoming = events.filter { it.date >= t || it.date.isBlank() }.sortedBy { it.date }
    val past = events.filter { it.date.isNotBlank() && it.date < t }

    ScreenScaffold(
        title = "Events & flyers",
        actions = { IconButton(onClick = { nav.navigate("eventsDashboard") }) { Icon(Icons.Filled.Insights, "Events dashboard and reports") } },
        fab = {
            ExtendedFloatingActionButton(onClick = { nav.navigate("eventEdit/new") },
                icon = { Icon(Icons.Filled.AddPhotoAlternate, null) }, text = { Text("New event") })
        },
    ) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp)) {
            item { SectionTitle("Upcoming") }
            if (upcoming.isEmpty()) item { EmptyState("No upcoming events. Tap New event to post a flyer.") }
            items(upcoming, key = { it.id }) { e -> EventCard(e, File(c.flyersDir, e.flyerFile), countMap[e.id] ?: 0) { nav.navigate("event/${e.id}") } }
            if (past.isNotEmpty()) item { SectionTitle("Past events") }
            items(past, key = { it.id }) { e -> EventCard(e, File(c.flyersDir, e.flyerFile), countMap[e.id] ?: 0) { nav.navigate("event/${e.id}") } }
        }
    }
}

@Composable
private fun EventCard(e: AlumniEvent, flyer: File, rsvps: Int, onClick: () -> Unit) {
    ElevatedCard(Modifier.fillMaxWidth().padding(vertical = 6.dp).clickable(onClick = onClick)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (e.flyerFile.isNotBlank() && flyer.exists()) {
                AsyncImage(model = flyer, contentDescription = "Flyer", contentScale = ContentScale.Crop,
                    modifier = Modifier.size(72.dp).clip(RoundedCornerShape(8.dp)))
            } else {
                Box(Modifier.size(72.dp), contentAlignment = Alignment.Center) { Icon(Icons.Filled.Event, null, Modifier.size(36.dp), tint = MaterialTheme.colorScheme.secondary) }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(e.title, fontWeight = FontWeight.SemiBold)
                Text(listOf(prettyDate(e.date), e.time, e.venue).filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (e.isReunion) Text("Reunion${e.reunionBatch?.let { " · Batch $it" } ?: ""}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                    if (rsvps > 0) Text("$rsvps RSVPs", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}
