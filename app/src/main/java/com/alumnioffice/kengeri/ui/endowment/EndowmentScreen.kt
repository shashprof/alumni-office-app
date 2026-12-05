package com.alumnioffice.kengeri.ui.endowment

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
import com.alumnioffice.kengeri.data.Contribution
import com.alumnioffice.kengeri.data.EndowmentFund
import com.alumnioffice.kengeri.ui.common.EmptyState
import com.alumnioffice.kengeri.ui.common.ScreenScaffold
import com.alumnioffice.kengeri.ui.common.SectionTitle
import com.alumnioffice.kengeri.util.Csv
import com.alumnioffice.kengeri.util.prettyDate
import com.alumnioffice.kengeri.util.rupees
import com.alumnioffice.kengeri.util.rupeesShort
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Indian financial year start (1 April) for a date. */
fun fyStart(d: LocalDate = LocalDate.now()): LocalDate =
    if (d.monthValue >= 4) LocalDate.of(d.year, 4, 1) else LocalDate.of(d.year - 1, 4, 1)

@Composable
fun EndowmentScreen(nav: NavHostController) {
    val ctx = LocalContext.current
    val c = ctx.container
    val scope = rememberCoroutineScope()
    val funds by c.db.funds().observeFunds().collectAsStateWithLifecycle(emptyList())
    val ins by c.db.funds().observeContributionTotals().collectAsStateWithLifecycle(emptyList())
    val outs by c.db.funds().observeDisbursementTotals().collectAsStateWithLifecycle(emptyList())
    val contributions by c.db.funds().observeContributions().collectAsStateWithLifecycle(emptyList())
    val donors by c.db.funds().observeTopDonors(5).collectAsStateWithLifecycle(emptyList())
    val alumni by c.db.alumni().observeAll().collectAsStateWithLifecycle(emptyList())
    val depts by c.db.departments().observeAll().collectAsStateWithLifecycle(emptyList())

    val inMap = ins.associate { it.key to it.total }
    val outMap = outs.associate { it.key to it.total }
    val opening = funds.sumOf { it.openingCorpus }
    val raised = funds.sumOf { inMap[it.id] ?: 0.0 }
    val disbursed = funds.sumOf { outMap[it.id] ?: 0.0 }
    val fy = fyStart().toString()
    val raisedFy = contributions.filter { it.date >= fy }.sumOf { it.amount }
    val donorCount = contributions.map { it.alumniId.ifBlank { it.donorName.lowercase() } }.distinct().size

    // Last 12 months for the chart
    val months = (11 downTo 0).map { LocalDate.now().withDayOfMonth(1).minusMonths(it.toLong()) }
    val monthKey = DateTimeFormatter.ofPattern("yyyy-MM")
    val byMonth = contributions.groupBy { it.date.take(7) }.mapValues { e -> e.value.sumOf { it.amount } }
    val chartValues = months.map { byMonth[it.format(monthKey)] ?: 0.0 }
    val chartLabels = months.map { it.format(DateTimeFormatter.ofPattern("MMM yy")) }

    var newFund by remember { mutableStateOf(false) }
    var newContribution by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }

    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri: Uri? ->
        if (uri != null) scope.launch {
            val fundName = funds.associate { it.id to it.name }
            withContext(Dispatchers.IO) {
                ctx.contentResolver.openOutputStream(uri)!!.bufferedWriter().use { w ->
                    w.write("﻿" + Csv.line(listOf("date", "fund", "donor", "amount", "mode", "reference")) + "\r\n")
                    contributions.forEach { x ->
                        w.write(Csv.line(listOf(x.date, fundName[x.fundId] ?: "", x.donorName, "%.2f".format(x.amount), x.mode, x.reference)) + "\r\n")
                    }
                }
            }
            Messaging.toast(ctx, "Exported ${contributions.size} contributions")
        }
    }

    ScreenScaffold(
        title = "Endowment fund dashboard",
        actions = {
            IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More") }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("New fund") }, leadingIcon = { Icon(Icons.Filled.Add, null) }, onClick = { menu = false; newFund = true })
                DropdownMenuItem(text = { Text("Share donation appeal") }, leadingIcon = { Icon(Icons.Filled.Share, null) }, onClick = {
                    menu = false
                    Messaging.shareText(ctx, donationAppeal(c.settings.officeName, c.settings.donationUpiId, c.settings.donationLink, null))
                })
                DropdownMenuItem(text = { Text("Export contributions (CSV)") }, leadingIcon = { Icon(Icons.Filled.Download, null) }, onClick = {
                    menu = false; exporter.launch("endowment_contributions.csv")
                })
            }
        },
        fab = {
            if (funds.isNotEmpty()) ExtendedFloatingActionButton(
                onClick = { newContribution = true },
                icon = { Icon(Icons.Filled.VolunteerActivism, null) }, text = { Text("Record gift") },
            )
        },
    ) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 96.dp)) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Kpi("Corpus balance", rupeesShort(opening + raised - disbursed), Modifier.weight(1f), highlight = true)
                    Kpi("Raised this FY", rupeesShort(raisedFy), Modifier.weight(1f))
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Kpi("Total raised", rupeesShort(raised), Modifier.weight(1f))
                    Kpi("Disbursed", rupeesShort(disbursed), Modifier.weight(1f))
                    Kpi("Donors", "$donorCount", Modifier.weight(1f))
                }
                SectionTitle("Contributions, last 12 months")
                OutlinedCard { MonthlyBars(chartLabels, chartValues, Modifier.padding(16.dp)) }
                SectionTitle("Funds")
                if (funds.isEmpty()) EmptyState("No funds yet. Create one from the ⋮ menu, e.g. a batch scholarship or a memorial award.")
            }
            items(funds, key = { it.id }) { f ->
                FundCard(f, inMap[f.id] ?: 0.0, outMap[f.id] ?: 0.0, depts.firstOrNull { it.id == f.departmentId }?.name) { nav.navigate("fund/${f.id}") }
                Spacer(Modifier.height(10.dp))
            }
            if (donors.isNotEmpty()) item {
                SectionTitle("Top donors")
                donors.forEachIndexed { i, d ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Text("${i + 1}. ${d.key}", Modifier.weight(1f))
                        Text(rupees(d.total), fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            if (contributions.isNotEmpty()) item { SectionTitle("Recent contributions") }
            items(contributions.take(10), key = { "c" + it.id }) { x ->
                ListItem(
                    headlineContent = { Text(x.donorName) },
                    supportingContent = { Text("${prettyDate(x.date)} · ${funds.firstOrNull { it.id == x.fundId }?.name ?: ""} · ${x.mode}") },
                    trailingContent = { Text(rupees(x.amount), fontWeight = FontWeight.SemiBold) },
                )
            }
        }
    }

    if (newFund) FundDialog(EndowmentFund(name = ""), depts, { f -> scope.launch { c.db.funds().upsertFund(f) } }, { newFund = false })
    if (newContribution) ContributionDialog(
        Contribution(fundId = funds.first().id, donorName = "", amount = 0.0, date = ""), funds, alumni,
        { x -> scope.launch { c.db.funds().upsertContribution(x) } }, { newContribution = false },
    )
}

fun donationAppeal(office: String, upi: String, link: String, fund: EndowmentFund?): String = buildString {
    append("Dear alumni,\n\n")
    if (fund != null) append("Support the ${fund.name}${if (fund.purpose.isNotBlank()) " – ${fund.purpose}" else ""}.\n\n")
    else append("Your contribution to our endowment funds supports scholarships, awards and student initiatives.\n\n")
    if (link.isNotBlank()) append("Give online: $link\n")
    if (upi.isNotBlank()) append("UPI ID: $upi\n")
    append("\nThank you for staying connected.\n$office")
}

@Composable
fun Kpi(label: String, value: String, modifier: Modifier = Modifier, highlight: Boolean = false) {
    ElevatedCard(modifier, colors = if (highlight) CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.primaryContainer) else CardDefaults.elevatedCardColors()) {
        Column(Modifier.padding(12.dp)) {
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun FundCard(f: EndowmentFund, raised: Double, disbursed: Double, dept: String?, onClick: () -> Unit) {
    val corpus = f.openingCorpus + raised
    OutlinedCard(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(f.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text(rupeesShort(corpus - disbursed), style = MaterialTheme.typography.titleSmall)
            }
            if (dept != null) Text(dept, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (f.targetAmount > 0) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { (corpus / f.targetAmount).toFloat().coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(6.dp),
                    color = MaterialTheme.colorScheme.secondary,
                )
                Spacer(Modifier.height(4.dp))
                Text("${rupeesShort(corpus)} of ${rupeesShort(f.targetAmount)} target (${(corpus * 100 / f.targetAmount).toInt()}%)",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
