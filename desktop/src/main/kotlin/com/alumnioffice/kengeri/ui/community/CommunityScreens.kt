package com.alumnioffice.kengeri.ui.community

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.alumnioffice.kengeri.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alumnioffice.kengeri.platform.collectAsStateWithLifecycle
import com.alumnioffice.kengeri.platform.NavHostController
import com.alumnioffice.kengeri.comms.Messaging
import com.alumnioffice.kengeri.container
import com.alumnioffice.kengeri.data.NewsPost
import com.alumnioffice.kengeri.data.Opportunity
import com.alumnioffice.kengeri.data.now
import com.alumnioffice.kengeri.ui.alumni.AlumniRow
import com.alumnioffice.kengeri.ui.common.*
import com.alumnioffice.kengeri.util.prettyDate
import com.alumnioffice.kengeri.util.today
import kotlinx.coroutines.launch

/* Jobs board: openings shared by alumni, forwarded to students and other alumni. */
@Composable
fun OpportunitiesScreen(nav: NavHostController) {
    val ctx = LocalContext.current
    val c = ctx.container
    val scope = rememberCoroutineScope()
    val openings by c.db.community().observeOpportunities().collectAsStateWithLifecycle(emptyList())
    val alumni by c.db.alumni().observeAll().collectAsStateWithLifecycle(emptyList())
    var editing by remember { mutableStateOf<Opportunity?>(null) }
    var kind by remember { mutableStateOf("All") }
    val shown = openings.filter { kind == "All" || it.kind == kind }

    ScreenScaffold(
        title = "Jobs & opportunities",
        onBack = { nav.popBackStack() },
        fab = { FloatingActionButton(onClick = { editing = Opportunity(title = "") }) { Icon(Icons.Filled.Add, "Add") } },
    ) { pad ->
        Column(Modifier.padding(pad)) {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (listOf("All") + KINDS).forEach { k -> FilterChip(selected = kind == k, onClick = { kind = k }, label = { Text(k) }) }
            }
            if (shown.isEmpty()) EmptyState("No openings yet. Record jobs and internships that alumni share with the office.")
            LazyColumn(contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 96.dp)) {
                items(shown, key = { it.id }) { o ->
                    val poster = alumni.firstOrNull { it.id == o.postedByAlumniId }
                    val text = buildString {
                        append("${o.kind}: ${o.title}")
                        if (o.company.isNotBlank()) append(" at ${o.company}")
                        if (o.location.isNotBlank()) append(" (${o.location})")
                        append("\n")
                        if (o.description.isNotBlank()) append("\n${o.description}\n")
                        if (o.lastDate.isNotBlank()) append("\nApply by ${prettyDate(o.lastDate)}")
                        if (o.link.isNotBlank()) append("\nApply: ${o.link}")
                        if (o.contact.isNotBlank()) append("\nContact: ${o.contact}")
                        if (poster != null) append("\nShared by alumnus ${poster.name}${poster.batchYear?.let { " ($it)" } ?: ""}")
                        append("\n\n— ${c.settings.officeName}")
                    }
                    ElevatedCard(Modifier.fillMaxWidth().padding(vertical = 6.dp).clickable { editing = o }) {
                        Column(Modifier.padding(14.dp)) {
                            Text(o.title, fontWeight = FontWeight.SemiBold)
                            Text(listOf(o.kind, o.company, o.location).filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                            if (o.lastDate.isNotBlank()) Text("Apply by ${prettyDate(o.lastDate)}", style = MaterialTheme.typography.labelSmall,
                                color = if (o.lastDate < today()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                            if (poster != null) Text("Shared by ${poster.name}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row {
                                TextButton(onClick = { Messaging.shareText(ctx, text, o.title) }) { Icon(Icons.Filled.Share, null); Spacer(Modifier.width(4.dp)); Text("Share") }
                                if (o.link.isNotBlank()) TextButton(onClick = { Messaging.openUrl(ctx, o.link) }) { Text("Open link") }
                            }
                        }
                    }
                }
            }
        }
    }
    editing?.let { o ->
        var x by remember(o.id) { mutableStateOf(o) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(if (o.title.isEmpty()) "New opening" else "Edit opening") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Field("Role / title *", x.title, { x = x.copy(title = it) })
                    SelectField("Type", x.kind, KINDS.map { it to it }, { x = x.copy(kind = it) })
                    Field("Company", x.company, { x = x.copy(company = it) })
                    Field("Location", x.location, { x = x.copy(location = it) })
                    Field("Details", x.description, { x = x.copy(description = it) }, singleLine = false, minLines = 3)
                    Field("Application link", x.link, { x = x.copy(link = it) }, keyboard = KeyboardType.Uri)
                    Field("Contact (e-mail / phone)", x.contact, { x = x.copy(contact = it) })
                    DateField("Last date to apply", x.lastDate, { x = x.copy(lastDate = it) })
                    SelectField("Shared by alumnus", x.postedByAlumniId, listOf("" to "—") + alumni.map { it.id to it.name }, { x = x.copy(postedByAlumniId = it) })
                }
            },
            confirmButton = {
                TextButton(enabled = x.title.isNotBlank(), onClick = {
                    scope.launch { c.db.community().upsertOpportunity(x.copy(updatedAt = now())) }; editing = null
                }) { Text("Save") }
            },
            dismissButton = {
                Row {
                    if (o.title.isNotEmpty()) TextButton(onClick = {
                        scope.launch { c.db.community().upsertOpportunity(o.copy(deleted = true, updatedAt = now())) }; editing = null
                    }) { Text("Delete") }
                    TextButton(onClick = { editing = null }) { Text("Cancel") }
                }
            },
        )
    }
}

private val KINDS = listOf("Job", "Internship", "Project", "Other")
private val NEWS_KINDS = listOf("News", "Achievement", "Newsletter", "Notice")

/* News & alumni achievements: a feed the office can broadcast on WhatsApp/e-mail and social media. */
@Composable
fun NewsScreen(nav: NavHostController) {
    val ctx = LocalContext.current
    val c = ctx.container
    val scope = rememberCoroutineScope()
    val posts by c.db.community().observeNews().collectAsStateWithLifecycle(emptyList())
    val alumni by c.db.alumni().observeAll().collectAsStateWithLifecycle(emptyList())
    var editing by remember { mutableStateOf<NewsPost?>(null) }

    ScreenScaffold(
        title = "News & achievements",
        onBack = { nav.popBackStack() },
        fab = { FloatingActionButton(onClick = { editing = NewsPost(title = "", date = today()) }) { Icon(Icons.Filled.Add, "Add") } },
    ) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp)) {
            if (posts.isEmpty()) item { EmptyState("Post alumni achievements, campus news and newsletters here, then share them.") }
            items(posts, key = { it.id }) { p ->
                val who = alumni.firstOrNull { it.id == p.alumniId }
                ElevatedCard(Modifier.fillMaxWidth().padding(vertical = 6.dp).clickable { editing = p }) {
                    Column(Modifier.padding(14.dp)) {
                        Text("${p.category} · ${prettyDate(p.date)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                        Text(p.title, fontWeight = FontWeight.SemiBold)
                        if (who != null) Text(who.name + (who.batchYear?.let { ", batch of $it" } ?: ""), style = MaterialTheme.typography.labelMedium)
                        if (p.body.isNotBlank()) Text(p.body, maxLines = 4, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = {
                            Messaging.shareText(ctx, "${p.title}\n\n${p.body}\n\n— ${c.settings.officeName}", p.title)
                        }) { Icon(Icons.Filled.Share, null); Spacer(Modifier.width(4.dp)); Text("Share") }
                    }
                }
            }
        }
    }
    editing?.let { p ->
        var x by remember(p.id) { mutableStateOf(p) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(if (p.title.isEmpty()) "New post" else "Edit post") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SelectField("Category", x.category, NEWS_KINDS.map { it to it }, { x = x.copy(category = it) })
                    Field("Headline *", x.title, { x = x.copy(title = it) })
                    Field("Story", x.body, { x = x.copy(body = it) }, singleLine = false, minLines = 4)
                    DateField("Date", x.date, { x = x.copy(date = it) })
                    SelectField("About alumnus (optional)", x.alumniId, listOf("" to "—") + alumni.map { it.id to it.name }, { x = x.copy(alumniId = it) })
                }
            },
            confirmButton = {
                TextButton(enabled = x.title.isNotBlank(), onClick = { scope.launch { c.db.community().upsertNews(x.copy(updatedAt = now())) }; editing = null }) { Text("Save") }
            },
            dismissButton = {
                Row {
                    if (p.title.isNotEmpty()) TextButton(onClick = { scope.launch { c.db.community().upsertNews(p.copy(deleted = true, updatedAt = now())) }; editing = null }) { Text("Delete") }
                    TextButton(onClick = { editing = null }) { Text("Cancel") }
                }
            },
        )
    }
}

/* Mentor register: alumni who volunteered to mentor, searchable by expertise. */
@Composable
fun MentorsScreen(nav: NavHostController) {
    val c = LocalContext.current.container
    val mentors by c.db.alumni().observeMentors().collectAsStateWithLifecycle(emptyList())
    val depts by c.db.departments().observeAll().collectAsStateWithLifecycle(emptyList())
    val deptName = depts.associate { it.id to it.name }
    var q by remember { mutableStateOf("") }
    val shown = mentors.filter { q.isBlank() || listOf(it.expertise, it.organisation, it.designation, it.name, it.city).any { f -> f.contains(q, true) } }

    ScreenScaffold(title = "Mentor register", onBack = { nav.popBackStack() }) { pad ->
        Column(Modifier.padding(pad)) {
            OutlinedTextField(q, { q = it }, placeholder = { Text("Search expertise, company, city…") }, singleLine = true,
                leadingIcon = { Icon(Icons.Filled.Search, null) }, modifier = Modifier.fillMaxWidth().padding(12.dp))
            Text("Mark an alumnus as \"Willing to mentor\" on their profile to list them here.", style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp))
            if (shown.isEmpty()) EmptyState("No mentors yet")
            LazyColumn(contentPadding = PaddingValues(bottom = 48.dp)) {
                items(shown, key = { it.id }) { a ->
                    AlumniRow(a.copy(designation = listOf(a.designation, a.expertise).filter { it.isNotBlank() }.joinToString(" · ")), deptName[a.departmentId]) {
                        nav.navigate("alumniEdit/${a.id}/-")
                    }
                }
            }
        }
    }
}
