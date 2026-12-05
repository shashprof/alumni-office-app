package com.alumnioffice.kengeri.ui.reports

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.alumnioffice.kengeri.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.alumnioffice.kengeri.platform.NavHostController
import com.alumnioffice.kengeri.comms.Messaging
import com.alumnioffice.kengeri.container
import com.alumnioffice.kengeri.drive.BackupManager
import com.alumnioffice.kengeri.reports.*
import com.alumnioffice.kengeri.ui.common.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Annual Alumni Report: statistics, photos and descriptions for one academic, financial or calendar year, as a Word file. */
@Composable
fun AnnualReportScreen(nav: NavHostController) {
    val ctx = LocalContext.current
    val c = ctx.container
    val scope = rememberCoroutineScope()
    var kind by remember { mutableStateOf(PeriodKind.ACADEMIC) }
    var year by remember { mutableStateOf(ReportPeriod.containing(PeriodKind.ACADEMIC).startYear) }
    val hasKey = c.settings.claudeApiKey.isNotBlank()
    var useClaude by remember { mutableStateOf(hasKey) }
    var busy by remember { mutableStateOf<String?>(null) }
    var file by remember { mutableStateOf<File?>(null) }
    var note by remember { mutableStateOf("") }
    val period = ReportPeriod(kind, year)

    fun generate() {
        busy = "Collecting the year's statistics…"; file = null; note = ""
        scope.launch {
            try {
                val out = withContext(Dispatchers.IO) {
                    val d = BackupManager(ctx).exportData()
                    val s = AnnualReport.stats(period, c.settings.officeName, d.departments, d.alumni, d.funds, d.contributions,
                        d.disbursements, d.events, d.rsvps, d.opportunities, d.news, d.wishLogs, d.reports)
                    val std = AnnualReport.standardTexts(s)
                    var texts = std
                    var msg = "Standard text was used. Add a Claude API key in Settings to have Claude write the descriptions."
                    if (useClaude && hasKey) {
                        msg = try {
                            val (ai, why) = AnnualReport.claudeTexts(c.settings.claudeApiKey, s,
                                { n -> ReportFiles.photoFile(ctx, n).takeIf { it.exists() }?.readBytes() },
                                { step -> scope.launch { busy = step } })
                            if (ai != null) texts = AnnualReport.merge(ai, std)
                            why
                        } catch (e: Exception) {
                            "Claude could not be reached (${e.message?.take(120)}), so standard text was used. Check the API key in Settings."
                        }
                    }
                    scope.launch { busy = "Building the Word report…" }
                    val bytes = AnnualReport.buildDocx(ReportFiles.template(ctx), s, texts,
                        { n -> ReportFiles.loadPhotos(ctx, listOf(n)).firstOrNull() }, if (texts === std) "" else "Descriptions drafted with the help of Claude (AI).")
                    File(ReportFiles.docsDir(ctx), "Annual Alumni Report ${period.label}.docx").apply { writeBytes(bytes) } to msg
                }
                file = out.first; note = out.second
            } catch (e: Exception) { Messaging.toast(ctx, "Could not make the report: ${e.message}") }
            busy = null
        }
    }

    ScreenScaffold(title = "Annual alumni report", onBack = { nav.popBackStack() }) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("A Word (.docx) report on the office template with the year's statistics, charts, every activity report with its photos, the endowment summary and alumni engagement.",
                style = MaterialTheme.typography.bodyMedium)

            SectionTitle("Year")
            PeriodKind.values().forEach { k ->
                Row(Modifier.fillMaxWidth().selectable(selected = kind == k, onClick = {
                    kind = k; year = ReportPeriod.containing(k).startYear; file = null
                }), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = kind == k, onClick = null)
                    Spacer(Modifier.width(8.dp)); Text(k.label)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth()) {
                IconButton(onClick = { year--; file = null }) { Icon(Icons.Filled.ChevronLeft, "Previous year") }
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.widthIn(min = 200.dp)) {
                    Text(period.label, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Text(period.range, style = MaterialTheme.typography.bodySmall)
                }
                IconButton(onClick = { year++; file = null }) { Icon(Icons.Filled.ChevronRight, "Next year") }
            }

            SectionTitle("Descriptions")
            Row(Modifier.fillMaxWidth().clickable(enabled = hasKey) { useClaude = !useClaude }, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Write descriptions with Claude", fontWeight = FontWeight.SemiBold)
                    Text(if (hasKey) "Claude reads the statistics, activity reports and photos, then writes the foreword, summaries, activity descriptions and photo captions. Alumni names, phone numbers and e-mails are not sent."
                        else "Add a Claude API key in Settings to turn this on. Without it the report uses standard text built from the figures.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = useClaude && hasKey, enabled = hasKey, onCheckedChange = { useClaude = it })
            }
            if (!hasKey) TextButton(onClick = { nav.navigate("settings") }) { Text("Open Settings") }

            Button(enabled = busy == null, modifier = Modifier.fillMaxWidth(), onClick = { generate() }) {
                Icon(Icons.Filled.Description, null); Spacer(Modifier.width(8.dp)); Text("Make annual report ${period.label}")
            }
            busy?.let { LinearProgressIndicator(Modifier.fillMaxWidth()); Text(it, style = MaterialTheme.typography.bodySmall) }

            file?.let { f ->
                ElevatedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.CheckCircle, null, tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(8.dp))
                            Text("Report ready", fontWeight = FontWeight.SemiBold)
                        }
                        Text(f.name)
                        Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Open it in Word to read it through and edit anything before you send it out.", style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                            OutlinedButton(onClick = { ReportFiles.open(ctx, f) }) { Text("Open in Word") }
                            OutlinedButton(onClick = {
                                scope.launch {
                                    val m = try { withContext(Dispatchers.IO) { ReportFiles.download(ctx, f, ReportFiles.DOCX_MIME) } } catch (e: Exception) { "Could not save: ${e.message}" }
                                    Messaging.toast(ctx, m)
                                }
                            }) { Text("Save a copy…") }
                            OutlinedButton(onClick = { ReportFiles.share(ctx, f) }) { Text("Show file") }
                        }
                        Button(enabled = busy == null, modifier = Modifier.fillMaxWidth(), onClick = {
                            scope.launch {
                                busy = "Saving to Google Drive…"
                                try {
                                    val token = ReportFiles.driveToken(ctx)
                                    if (token == null) Messaging.toast(ctx, "Google sign-in did not finish. Try again or check Settings")
                                    else {
                                        val id = withContext(Dispatchers.IO) { ReportDrive.saveFile(token, f.name, f.readBytes(), ReportFiles.DOCX_MIME) }
                                        Messaging.toast(ctx, "Saved to Google Drive › ${ReportDrive.FOLDER}")
                                        Messaging.openUrl(ctx, ReportDrive.link(id))
                                    }
                                } catch (e: Exception) { Messaging.toast(ctx, "Failed: ${e.message}") }
                                busy = null
                            }
                        }) { Icon(Icons.Filled.CloudUpload, null); Spacer(Modifier.width(8.dp)); Text("Save to Google Drive") }
                    }
                }
            }
            Spacer(Modifier.height(48.dp))
        }
    }
}
