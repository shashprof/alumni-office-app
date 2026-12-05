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
import com.alumnioffice.kengeri.data.now
import com.alumnioffice.kengeri.data.Disbursement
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
    val disbursements by c.db.funds().observeDisbursements().collectAsStateWithLifecycle(emptyList())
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
    var gift by remember { mutableStateOf<Contribution?>(null) }
    var payout by remember { mutableStateOf<Disbursement?>(null) }
    val defaultFundId = funds.firstOrNull()?.id ?: GENERAL_FUND.id
    /** Creates the general fund the first time something is entered without any fund set up. */
    suspend fun ensureFund(id: String) { if (id == GENERAL_FUND.id && funds.none { it.id == id }) c.db.funds().upsertFund(GENERAL_FUND.copy(startDate = com.alumnioffice.kengeri.util.today(), updatedAt = now())) }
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
                    Messaging.shareText(ctx, donationAppeal(c.settings, null))
                })
                DropdownMenuItem(text = { Text("Export contributions (CSV)") }, leadingIcon = { Icon(Icons.Filled.Download, null) }, onClick = {
                    menu = false; exporter.launch("endowment_contributions.csv")
                })
            }
        },
        fab = {
            ExtendedFloatingActionButton(
                onClick = { gift = Contribution(fundId = defaultFundId, donorName = "", amount = 0.0, date = "") },
                icon = { Icon(Icons.Filled.VolunteerActivism, null) }, text = { Text("Enter contribution") },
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
                Spacer(Modifier.height(12.dp))
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text("Manual entry", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text("Type in gifts received and payments made (scholarships, awards, other expenses), with date, mode and receipt number.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { gift = Contribution(fundId = defaultFundId, donorName = "", amount = 0.0, date = "") }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Filled.Add, null); Spacer(Modifier.width(4.dp)); Text("Contribution")
                            }
                            OutlinedButton(onClick = { payout = Disbursement(fundId = defaultFundId, beneficiary = "", amount = 0.0, date = "") }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Filled.Remove, null); Spacer(Modifier.width(4.dp)); Text("Disbursement")
                            }
                        }
                    }
                }
                SectionTitle("Contributions, last 12 months")
                OutlinedCard { MonthlyBars(chartLabels, chartValues, Modifier.padding(16.dp)) }
                SectionTitle("Funds")
                if (funds.isEmpty()) EmptyState("No funds yet. Create one from the ⋮ menu (e.g. a batch scholarship or a memorial award), or just enter a contribution: it goes to a General Alumni Fund.")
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
            if (contributions.isNotEmpty()) item { SectionTitle("Recent contributions (tap to edit)") }
            items(contributions.take(15), key = { "c" + it.id }) { x ->
                ListItem(
                    headlineContent = { Text(x.donorName) },
                    supportingContent = { Text(listOf(prettyDate(x.date), funds.firstOrNull { it.id == x.fundId }?.name ?: "", x.mode, x.reference).filter { it.isNotBlank() }.joinToString(" · ")) },
                    trailingContent = { Text(rupees(x.amount), fontWeight = FontWeight.SemiBold) },
                    modifier = Modifier.clickable { gift = x },
                )
            }
            if (disbursements.isNotEmpty()) item { SectionTitle("Recent disbursements (tap to edit)") }
            items(disbursements.take(15), key = { "d" + it.id }) { x ->
                ListItem(
                    headlineContent = { Text(x.beneficiary) },
                    supportingContent = { Text(listOf(prettyDate(x.date), funds.firstOrNull { it.id == x.fundId }?.name ?: "", x.purpose).filter { it.isNotBlank() }.joinToString(" · ")) },
                    trailingContent = { Text("− " + rupees(x.amount), fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.error) },
                    modifier = Modifier.clickable { payout = x },
                )
            }
        }
    }

    if (newFund) FundDialog(EndowmentFund(name = ""), depts, { f -> scope.launch { c.db.funds().upsertFund(f) } }, { newFund = false })
    gift?.let { g ->
        ContributionDialog(g, funds, alumni, { x -> scope.launch { ensureFund(x.fundId); c.db.funds().upsertContribution(x); Messaging.toast(ctx, "Contribution saved") } }, { gift = null },
            onDelete = if (g.amount > 0) ({ scope.launch { c.db.funds().upsertContribution(g.copy(deleted = true, updatedAt = now())) } }) else null)
    }
    payout?.let { p ->
        DisbursementDialog(p, { x -> scope.launch { ensureFund(x.fundId); c.db.funds().upsertDisbursement(x); Messaging.toast(ctx, "Disbursement saved") } }, { payout = null },
            funds = funds, onDelete = if (p.amount > 0) ({ scope.launch { c.db.funds().upsertDisbursement(p.copy(deleted = true, updatedAt = now())) } }) else null)
    }
}

fun donationAppeal(s: com.alumnioffice.kengeri.data.Settings, fund: EndowmentFund?): String =
    com.alumnioffice.kengeri.util.fillDonationAppeal(s.donationAppeal, s.officeName, s.donationUpiId, s.donationLink, fund?.name ?: "")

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
