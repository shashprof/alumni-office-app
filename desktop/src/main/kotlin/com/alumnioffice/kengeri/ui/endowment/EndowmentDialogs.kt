package com.alumnioffice.kengeri.ui.endowment

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.alumnioffice.kengeri.data.*
import com.alumnioffice.kengeri.ui.common.DateField
import com.alumnioffice.kengeri.ui.common.Field
import com.alumnioffice.kengeri.ui.common.SelectField
import com.alumnioffice.kengeri.util.today

private fun amountText(v: Double) = if (v == 0.0) "" else if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()

@Composable
fun FundDialog(fund: EndowmentFund, departments: List<Department>, onSave: (EndowmentFund) -> Unit, onDismiss: () -> Unit) {
    var f by remember { mutableStateOf(fund) }
    var target by remember { mutableStateOf(amountText(fund.targetAmount)) }
    var opening by remember { mutableStateOf(amountText(fund.openingCorpus)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (fund.name.isEmpty()) "New endowment fund" else "Edit fund") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Field("Fund name *", f.name, { f = f.copy(name = it) })
                Field("Purpose (scholarship, award, chair…)", f.purpose, { f = f.copy(purpose = it) }, singleLine = false)
                SelectField("Department (optional)", f.departmentId, listOf("" to "Campus-wide") + departments.map { it.id to it.name }, { f = f.copy(departmentId = it) })
                Field("Target amount (₹)", target, { target = it.filter { c -> c.isDigit() || c == '.' } }, keyboard = KeyboardType.Decimal)
                Field("Opening corpus (₹)", opening, { opening = it.filter { c -> c.isDigit() || c == '.' } }, keyboard = KeyboardType.Decimal)
                DateField("Start date", f.startDate, { f = f.copy(startDate = it) })
            }
        },
        confirmButton = {
            TextButton(enabled = f.name.isNotBlank(), onClick = {
                onSave(f.copy(name = f.name.trim(), targetAmount = target.toDoubleOrNull() ?: 0.0, openingCorpus = opening.toDoubleOrNull() ?: 0.0, updatedAt = now()))
                onDismiss()
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Used when a gift or payout is entered before any fund has been set up. Fixed id so devices don't create duplicates. */
val GENERAL_FUND = EndowmentFund(id = "fund-general", name = "General Alumni Fund", purpose = "Contributions not tied to a specific fund", updatedAt = 0)

val PAYMENT_MODES = listOf("Bank transfer", "UPI", "Cheque", "Cash", "Online gateway", "Other")

@Composable
fun ContributionDialog(
    initial: Contribution,
    funds: List<EndowmentFund>,
    alumni: List<Alumni>,
    onSave: (Contribution) -> Unit,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    var x by remember { mutableStateOf(initial.copy(date = initial.date.ifBlank { today() })) }
    var amount by remember { mutableStateOf(amountText(initial.amount)) }
    val suggestions = remember(x.donorName, x.alumniId) {
        val q = x.donorName.trim().lowercase()
        if (q.length < 2 || x.alumniId.isNotEmpty()) emptyList() else alumni.filter { it.name.lowercase().contains(q) }.take(5)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (onDelete != null) "Edit contribution" else "Enter contribution") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SelectField("Fund", x.fundId, funds.ifEmpty { listOf(GENERAL_FUND) }.map { it.id to it.name }, { x = x.copy(fundId = it) })
                Text("Type any donor: alumni, parent, company or well-wisher. Pick a suggestion to link an alumni record.", style = MaterialTheme.typography.labelSmall)
                Field("Donor name *", x.donorName, { x = x.copy(donorName = it, alumniId = "") })
                if (x.alumniId.isNotEmpty()) Text("Linked to alumni record ✓", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                if (suggestions.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    suggestions.forEach { a ->
                        AssistChip(onClick = { x = x.copy(donorName = a.name, alumniId = a.id) }, label = { Text(a.name + (a.batchYear?.let { " '${it % 100}" } ?: "")) })
                    }
                }
                Field("Amount (₹) *", amount, { amount = it.filter { c -> c.isDigit() || c == '.' } }, keyboard = KeyboardType.Decimal)
                DateField("Date", x.date, { x = x.copy(date = it) })
                SelectField("Mode", x.mode, PAYMENT_MODES.map { it to it }, { x = x.copy(mode = it) })
                Field("Receipt / UTR / cheque no.", x.reference, { x = x.copy(reference = it) })
            }
        },
        confirmButton = {
            val amt = amount.toDoubleOrNull() ?: 0.0
            TextButton(enabled = x.donorName.isNotBlank() && amt > 0 && x.fundId.isNotBlank() && x.date.isNotBlank(), onClick = {
                onSave(x.copy(donorName = x.donorName.trim(), amount = amt, updatedAt = now())); onDismiss()
            }) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (onDelete != null) TextButton(onClick = { onDelete(); onDismiss() }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

@Composable
fun DisbursementDialog(
    initial: Disbursement,
    onSave: (Disbursement) -> Unit,
    onDismiss: () -> Unit,
    funds: List<EndowmentFund> = emptyList(),
    onDelete: (() -> Unit)? = null,
) {
    var x by remember { mutableStateOf(initial.copy(date = initial.date.ifBlank { today() })) }
    var amount by remember { mutableStateOf(amountText(initial.amount)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (onDelete != null) "Edit disbursement" else "Enter disbursement") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (funds.size > 1 || (funds.isEmpty() && x.fundId == GENERAL_FUND.id)) SelectField("Paid from fund", x.fundId, funds.ifEmpty { listOf(GENERAL_FUND) }.map { it.id to it.name }, { x = x.copy(fundId = it) })
                Field("Beneficiary (student / award winner) *", x.beneficiary, { x = x.copy(beneficiary = it) })
                Field("Amount (₹) *", amount, { amount = it.filter { c -> c.isDigit() || c == '.' } }, keyboard = KeyboardType.Decimal)
                DateField("Date", x.date, { x = x.copy(date = it) })
                Field("Purpose", x.purpose, { x = x.copy(purpose = it) }, singleLine = false)
            }
        },
        confirmButton = {
            val amt = amount.toDoubleOrNull() ?: 0.0
            TextButton(enabled = x.beneficiary.isNotBlank() && amt > 0, onClick = {
                onSave(x.copy(beneficiary = x.beneficiary.trim(), amount = amt, updatedAt = now())); onDismiss()
            }) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (onDelete != null) TextButton(onClick = { onDelete(); onDismiss() }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}
