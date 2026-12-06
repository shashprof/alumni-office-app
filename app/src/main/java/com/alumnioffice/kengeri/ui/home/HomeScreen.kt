package com.alumnioffice.kengeri.ui.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.alumnioffice.kengeri.R
import com.alumnioffice.kengeri.container
import com.alumnioffice.kengeri.ui.common.ScreenScaffold
import com.alumnioffice.kengeri.ui.goTab
import com.alumnioffice.kengeri.util.rupeesShort
import com.alumnioffice.kengeri.util.today
import java.time.LocalDate

@Composable
fun HomeScreen(nav: NavHostController) {
    val c = LocalContext.current.container
    val alumniCount by c.db.alumni().observeCount().collectAsStateWithLifecycle(0)
    val withDob by c.db.alumni().observeWithDob().collectAsStateWithLifecycle(emptyList())
    val funds by c.db.funds().observeFunds().collectAsStateWithLifecycle(emptyList())
    val inTotals by c.db.funds().observeContributionTotals().collectAsStateWithLifecycle(emptyList())
    val outTotals by c.db.funds().observeDisbursementTotals().collectAsStateWithLifecycle(emptyList())
    val events by c.db.events().observeAll().collectAsStateWithLifecycle(emptyList())
    val jobs by c.db.community().observeOpportunities().collectAsStateWithLifecycle(emptyList())

    val md = LocalDate.now().toString().substring(5)
    val birthdaysToday = withDob.count { a -> (a.dob ?: "").let { d -> d.length == 10 && d.substring(5) == md } }
    val corpus = funds.sumOf { it.openingCorpus } + inTotals.sumOf { it.total } - outTotals.sumOf { it.total }
    val upcoming = events.count { it.date >= today() }

    ScreenScaffold(
        title = c.settings.officeName,
        actions = { IconButton(onClick = { nav.navigate("settings") }) { Icon(Icons.Filled.Settings, "Settings") } },
    ) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Placeholder artwork: swap res/drawable/logo_placeholder.xml for your approved logo.
                Image(
                    painterResource(R.drawable.logo_placeholder), contentDescription = null,
                    colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.size(56.dp),
                )
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("Welcome", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("Today: ${LocalDate.now().dayOfWeek.name.lowercase().replaceFirstChar { it.uppercase() }}, ${com.alumnioffice.kengeri.util.prettyDate(today())}",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Stat("Alumni", alumniCount.toString(), Modifier.weight(1f)) { nav.goTab("alumni") }
                Stat("Endowment balance", rupeesShort(corpus), Modifier.weight(1f)) { nav.goTab("endowment") }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Stat("Birthdays today", birthdaysToday.toString(), Modifier.weight(1f)) { nav.goTab("birthdays") }
                Stat("Upcoming events", upcoming.toString(), Modifier.weight(1f)) { nav.goTab("events") }
            }
            Spacer(Modifier.height(20.dp))
            Text("Office tools", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            val tiles = listOf(
                Triple("Alumni directory", Icons.Filled.Groups) { nav.goTab("alumni") },
                Triple("Endowment funds", Icons.Filled.AccountBalance) { nav.goTab("endowment") },
                Triple("Birthday wishes", Icons.Filled.Cake) { nav.goTab("birthdays") },
                Triple("Events & flyers", Icons.Filled.Event) { nav.goTab("events") },
                Triple("Activity reports", Icons.Filled.Description) { nav.navigate("reports") },
                Triple("Annual alumni report", Icons.Filled.Summarize) { nav.navigate("annual-report") },
                Triple("Office bearers (Execom)", Icons.Filled.Groups) { nav.navigate("execom") },
                Triple("Jobs board (${jobs.size})", Icons.Filled.Work) { nav.navigate("jobs") },
                Triple("News & achievements", Icons.Filled.Newspaper) { nav.navigate("news") },
                Triple("Mentor register", Icons.Filled.School) { nav.navigate("mentors") },
                Triple("Drive backup & settings", Icons.Filled.CloudSync) { nav.navigate("settings") },
            )
            tiles.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(bottom = 12.dp)) {
                    row.forEach { (label, icon, go) -> Tile(label, icon, Modifier.weight(1f), go) }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier, onClick: () -> Unit) {
    ElevatedCard(modifier.clickable(onClick = onClick)) {
        Column(Modifier.padding(16.dp)) {
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Tile(label: String, icon: ImageVector, modifier: Modifier, onClick: () -> Unit) {
    OutlinedCard(modifier.clickable(onClick = onClick)) {
        Row(Modifier.padding(14.dp).heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.secondary)
            Spacer(Modifier.width(10.dp))
            Text(label, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
