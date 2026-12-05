package com.alumnioffice.kengeri.ui.endowment

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.alumnioffice.kengeri.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.alumnioffice.kengeri.platform.collectAsStateWithLifecycle
import com.alumnioffice.kengeri.platform.NavHostController
import com.alumnioffice.kengeri.comms.Messaging
import com.alumnioffice.kengeri.container
import com.alumnioffice.kengeri.data.Alumni
import com.alumnioffice.kengeri.data.Contribution
import com.alumnioffice.kengeri.data.Disbursement
import com.alumnioffice.kengeri.data.now
import com.alumnioffice.kengeri.ui.common.ConfirmDialog
import com.alumnioffice.kengeri.ui.common.ScreenScaffold
import com.alumnioffice.kengeri.ui.common.SectionTitle
import com.alumnioffice.kengeri.util.prettyDate
import com.alumnioffice.kengeri.util.rupees
import com.alumnioffice.kengeri.util.rupeesShort
import kotlinx.coroutines.launch

@Composable
fun FundDetailScreen(nav: NavHostController, fundId: String) {
    val ctx = LocalContext.current
    val c = ctx.container
    val scope = rememberCoroutineScope()
    val fund by remember(fundId) { c.db.funds().observeFund(fundId) }.collectAsStateWithLifecycle(null)
    val funds by c.db.funds().observeFunds().collectAsStateWithLifecycle(emptyList())
    val gifts by remember(fundId) { c.db.funds().observeContributionsFor(fundId) }.collectAsStateWithLifecycle(emptyList())
    val outs by remember(fundId) { c.db.funds().observeDisbursementsFor(fundId) }.collectAsStateWithLifecycle(emptyList())
    val alumni by c.db.alumni().observeAll().collectAsStateWithLifecycle(emptyList())
    val depts by c.db.departments().observeAll().collectAsStateWithLifecycle(emptyList())
    val f = fund ?: return

    var editFund by remember { mutableStateOf(false) }
    var deleteFund by remember { mutableStateOf(false) }
    var gift by remember { mutableStateOf<Contribution?>(null) }
    var payout by remember { mutableStateOf<Disbursement?>(null) }
    var thank by remember { mutableStateOf<Contribution?>(null) }

    val raised = gifts.sumOf { it.amount }
    val spent = outs.sumOf { it.amount }

    ScreenScaffold(
        title = f.name,
        onBack = { nav.popBackStack() },
        actions = {
            IconButton(onClick = {
                Messaging.shareText(ctx, donationAppeal(c.settings, f))
            }) { Icon(Icons.Filled.Share, "Share appeal") }
            IconButton(onClick = { editFund = true }) { Icon(Icons.Filled.Edit, "Edit") }
            IconButton(onClick = { deleteFund = true }) { Icon(Icons.Filled.Delete, "Delete") }
        },
    ) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 64.dp)) {
            item {
                if (f.purpose.isNotBlank()) Text(f.purpose, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Kpi("Balance", rupeesShort(f.openingCorpus + raised - spent), Modifier.weight(1f), highlight = true)
                    Kpi("Raised", rupeesShort(raised), Modifier.weight(1f))
                    Kpi("Disbursed", rupeesShort(spent), Modifier.weight(1f))
                }
                Text("Opening corpus ${rupees(f.openingCorpus)}" + (if (f.targetAmount > 0) " · Target ${rupees(f.targetAmount)}" else ""),
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { gift = Contribution(fundId = f.id, donorName = "", amount = 0.0, date = "") }) { Text("Add gift") }
                    OutlinedButton(onClick = { payout = Disbursement(fundId = f.id, beneficiary = "", amount = 0.0, date = "") }) { Text("Add disbursement") }
                }
                SectionTitle("Contributions (${gifts.size})")
            }
            items(gifts, key = { it.id }) { x ->
                ListItem(
                    headlineContent = { Text(x.donorName) },
                    supportingContent = { Text("${prettyDate(x.date)} · ${x.mode}${if (x.reference.isNotBlank()) " · ${x.reference}" else ""}") },
                    trailingContent = {
                        Row {
                            Text(rupees(x.amount), fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp))
                            IconButton(onClick = { thank = x }) { Icon(Icons.Filled.Favorite, "Thank donor") }
                            IconButton(onClick = { gift = x }) { Icon(Icons.Filled.Edit, "Edit") }
                        }
                    },
                )
            }
            item { SectionTitle("Disbursements (${outs.size})") }
            items(outs, key = { it.id }) { x ->
                ListItem(
                    headlineContent = { Text(x.beneficiary) },
                    supportingContent = { Text("${prettyDate(x.date)}${if (x.purpose.isNotBlank()) " · ${x.purpose}" else ""}") },
                    trailingContent = {
                        Row {
                            Text(rupees(x.amount), fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp))
                            IconButton(onClick = { payout = x }) { Icon(Icons.Filled.Edit, "Edit") }
                        }
                    },
                )
            }
        }
    }

    if (editFund) FundDialog(f, depts, { u -> scope.launch { c.db.funds().upsertFund(u) } }, { editFund = false })
    if (deleteFund) ConfirmDialog("Delete ${f.name}?", "The fund and its records will be hidden on all synced phones.",
        onConfirm = { scope.launch { c.db.funds().upsertFund(f.copy(deleted = true, updatedAt = now())); nav.popBackStack() } },
        onDismiss = { deleteFund = false })
    gift?.let { g ->
        ContributionDialog(g, funds, alumni, { x -> scope.launch { c.db.funds().upsertContribution(x) } }, { gift = null },
            onDelete = if (g.amount > 0) ({ scope.launch { c.db.funds().upsertContribution(g.copy(deleted = true, updatedAt = now())) } }) else null)
    }
    payout?.let { p -> DisbursementDialog(p, { x -> scope.launch { c.db.funds().upsertDisbursement(x) } }, { payout = null },
        funds = funds, onDelete = if (p.amount > 0) ({ scope.launch { c.db.funds().upsertDisbursement(p.copy(deleted = true, updatedAt = now())) } }) else null) }
    thank?.let { x ->
        val donor: Alumni? = alumni.firstOrNull { it.id == x.alumniId }
        val msg = "Dear ${x.donorName},\n\nThank you for your generous contribution of ${rupees(x.amount)} to the ${f.name} " +
            "on ${prettyDate(x.date)}${if (x.reference.isNotBlank()) " (ref. ${x.reference})" else ""}. " +
            "Your support makes a real difference to our students.\n\nWith gratitude,\n${c.settings.officeName}"
        AlertDialog(
            onDismissRequest = { thank = null },
            title = { Text("Thank ${x.donorName}") },
            text = { Text(if (donor == null) "This gift isn't linked to an alumni record, so use Share to pick a contact.\n\n$msg" else msg) },
            confirmButton = {
                Row {
                    if (donor != null && donor.phone.isNotBlank()) TextButton(onClick = { Messaging.whatsApp(ctx, donor.phone, msg); thank = null }) { Text("WhatsApp") }
                    if (donor != null && donor.email.isNotBlank()) TextButton(onClick = {
                        Messaging.emailDraft(ctx, listOf(donor.email), "Thank you for your gift to the ${f.name}", msg); thank = null
                    }) { Text("E-mail") }
                    TextButton(onClick = { Messaging.shareText(ctx, msg); thank = null }) { Text("Share") }
                }
            },
            dismissButton = { TextButton(onClick = { thank = null }) { Text("Close") } },
        )
    }
}
