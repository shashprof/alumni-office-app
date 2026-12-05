package com.alumnioffice.kengeri.ui.events

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.alumnioffice.kengeri.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.alumnioffice.kengeri.comms.Messaging
import com.alumnioffice.kengeri.container
import com.alumnioffice.kengeri.data.*
import com.alumnioffice.kengeri.events.*
import com.alumnioffice.kengeri.ui.common.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun FinanceTab(ev: Ev) {
    val ctx = LocalContext.current
    val c = ctx.container
    val scope = rememberCoroutineScope()
    val st = ev.stats()
    var gift by remember { mutableStateOf(false) }
    var made by remember { mutableStateOf<File?>(null) }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp, 12.dp, 16.dp, 96.dp)) {
        Text("Financial dashboard", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        StatRow(listOf(rs(st.planned) to "Budget", rs(st.spent) to "Spent", rs(st.planned - st.spent) to "Budget left",
            rs(st.revenue) to "Revenue", rs(st.net) to "Net (revenue − spent)"))
        StatRow(listOf(rs(st.sponsorCommitted) to "Sponsorship committed", rs(st.sponsorReceived) to "Sponsorship received",
            rs(st.otherIncome) to "Alumni contributions", rs(st.fees) to "Registration fees", rs(st.unpaid + st.vendorDue) to "Still to pay"),
            MaterialTheme.colorScheme.secondaryContainer)
        if (st.planned > 0) ProgressLine("Budget used", Math.round(st.spent).toInt(), Math.round(st.planned).toInt())
        if (st.byCategory.isNotEmpty()) {
            SectionTitle("Budget vs spent by category")
            st.byCategory.forEach { (cat, plan, spent) ->
                Text(cat, style = MaterialTheme.typography.labelLarge)
                BarList(listOf("Budget" to plan, "Spent" to spent), { rs(it) }, if (spent > plan && plan > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            }
        }
        if (st.revenueSources.isNotEmpty()) { SectionTitle("Revenue by source"); BarList(st.revenueSources, { rs(it) }, MaterialTheme.colorScheme.tertiary) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                scope.launch { made = withContext(Dispatchers.IO) { File(EventFiles.outDir(ctx), "Event report - ${EventOps.safe(ev.e.title)}.pdf").apply { writeBytes(EventDocs.eventReportPdf(st, c.settings.officeName)) } } }
            }) { Icon(Icons.Filled.PictureAsPdf, null); Spacer(Modifier.width(6.dp)); Text("Revenue report (PDF)") }
            OutlinedButton(onClick = {
                scope.launch { made = withContext(Dispatchers.IO) { File(EventFiles.outDir(ctx), "Event accounts - ${EventOps.safe(ev.e.title)}.xlsx").apply { writeBytes(EventDocs.eventXlsx(st, ev.of(K.FIELD))) } } }
            }) { Icon(Icons.Filled.TableChart, null); Spacer(Modifier.width(6.dp)); Text("Excel") }
        }

        KindSection(K.BUDGET, ev.items, ev.e.id, ev.upsert)
        KindSection(K.EXPENSE, ev.items, ev.e.id, ev.upsert, new = { EventItem(eventId = ev.e.id, kind = K.EXPENSE, date = java.time.LocalDate.now().toString(), status = "Unpaid") })
        KindSection(K.SPONSOR, ev.items, ev.e.id, ev.upsert)
        KindSection(K.INCOME, ev.items, ev.e.id, ev.upsert, new = { EventItem(eventId = ev.e.id, kind = K.INCOME, category = "Alumni contribution", date = java.time.LocalDate.now().toString()) })

        SectionTitle("Endowment fund tracking")
        val fund = st.fund
        if (fund == null) Text("Link an endowment fund in Overview › Event settings to track gifts raised at this event (gifts dated within 45 days of the event).",
            style = MaterialTheme.typography.bodySmall)
        else {
            Text("${fund.name}: ${rs(st.fundRaised)} from ${st.fundGifts.size} gifts around this event", fontWeight = FontWeight.SemiBold)
            st.fundGifts.sortedByDescending { it.date }.forEach { g ->
                ListItem(headlineContent = { Text(g.donorName) }, supportingContent = { Text("${EventStats.pretty(g.date)} · ${g.mode}") }, trailingContent = { Text(rs(g.amount), fontWeight = FontWeight.SemiBold) })
            }
            OutlinedButton(onClick = { gift = true }) { Icon(Icons.Filled.Add, null); Text("Record a gift to ${fund.name}") }
        }
    }
    if (gift && st.fund != null) FundGiftDialog(st.fund, ev) { gift = false }
    made?.let { f -> FileReadyDialog(f, "Report ready", "") { made = null } }
}

@Composable
private fun FundGiftDialog(fund: EndowmentFund, ev: Ev, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val c = ctx.container
    val scope = rememberCoroutineScope()
    var donor by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(ev.e.date.ifBlank { java.time.LocalDate.now().toString() }) }
    var ref by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf("Bank transfer") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Gift to ${fund.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Field("Donor name", donor, { donor = it })
                Field("Amount (₹)", amount, { amount = it.filter { ch -> ch.isDigit() || ch == '.' } }, keyboard = KeyboardType.Decimal)
                DateField("Date", date, { date = it })
                SelectField("Mode", mode, listOf("Bank transfer", "UPI", "Online (fee portal)", "Cheque", "Cash", "Other").map { it to it }, { mode = it })
                Field("Receipt / UTR", ref, { ref = it })
                Text("Saved in Endowment as a contribution, with the event named in the reference.", style = MaterialTheme.typography.labelSmall)
            }
        },
        confirmButton = {
            TextButton(enabled = donor.isNotBlank() && (amount.toDoubleOrNull() ?: 0.0) > 0, onClick = {
                val a = EventOps.matchAlumni(ev.alumni, "", "")
                scope.launch {
                    c.db.funds().upsertContribution(Contribution(fundId = fund.id, alumniId = a?.id ?: "", donorName = donor.trim(), amount = amount.toDouble(), date = date,
                        mode = mode, reference = listOf(ref, "Event: ${ev.e.title}").filter { it.isNotBlank() }.joinToString(" · ")))
                    Messaging.toast(ctx, "Gift recorded")
                }
                onDismiss()
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
