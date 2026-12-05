package com.alumnioffice.kengeri.ui.settings

import android.accounts.AccountManager
import android.app.Activity
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.alumnioffice.kengeri.comms.EmailSender
import com.alumnioffice.kengeri.comms.Messaging
import com.alumnioffice.kengeri.container
import com.alumnioffice.kengeri.drive.BackupManager
import com.alumnioffice.kengeri.drive.DriveAuth
import com.alumnioffice.kengeri.ui.common.*
import com.alumnioffice.kengeri.work.Scheduler
import com.google.android.gms.auth.api.identity.Identity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

@Composable
fun SettingsScreen(nav: NavHostController) {
    val ctx = LocalContext.current
    val c = ctx.container
    val s = c.settings
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf<String?>(null) }

    var office by remember { mutableStateOf(s.officeName) }
    var host by remember { mutableStateOf(s.smtpHost) }
    var port by remember { mutableStateOf(s.smtpPort) }
    var user by remember { mutableStateOf(s.smtpUser) }
    var pass by remember { mutableStateOf(s.smtpPassword) }
    var subject by remember { mutableStateOf(s.birthdaySubject) }
    var body by remember { mutableStateOf(s.birthdayEmailBody) }
    var wa by remember { mutableStateOf(s.birthdayWhatsApp) }
    var auto by remember { mutableStateOf(s.autoEmailBirthdays) }
    var hour by remember { mutableStateOf(s.birthdayHour) }
    var upi by remember { mutableStateOf(s.donationUpiId) }
    var link by remember { mutableStateOf(s.donationLink) }
    var appeal by remember { mutableStateOf(s.donationAppeal) }
    var claudeKey by remember { mutableStateOf(s.claudeApiKey) }
    var driveOn by remember { mutableStateOf(s.driveConnected) }
    var account by remember { mutableStateOf(s.driveAccount) }
    var chosen by remember { mutableStateOf(0) }
    var autoSync by remember { mutableStateOf(s.driveAutoSync) }
    var lastSync by remember { mutableStateOf(s.lastSync to s.lastSyncMessage) }

    val backup = remember { BackupManager(ctx) }

    fun runDrive(token: String, action: String) = scope.launch {
        busy = "Google Drive: working…"
        try {
            val msg = when (action) {
                "backup" -> backup.backup(token)
                "restore" -> backup.restore(token)
                "sync" -> backup.sync(token)
                else -> "Google Drive connected"
            }
            Messaging.toast(ctx, msg)
        } catch (e: Exception) {
            Messaging.toast(ctx, "Drive error: ${e.message}")
        }
        lastSync = s.lastSync to s.lastSyncMessage
        busy = null
    }

    var pending by remember { mutableStateOf("connect") }
    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            try {
                val r = Identity.getAuthorizationClient(ctx).getAuthorizationResultFromIntent(res.data)
                s.driveConnected = true; driveOn = true
                r.accessToken?.let { runDrive(it, pending) }
            } catch (e: Exception) { Messaging.toast(ctx, "Google authorization failed: ${e.message}") }
        } else Messaging.toast(ctx, "Google Drive access was not granted")
    }

    // Lets the office pick (or change) the Google account used for Drive sync.
    val chooser = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val name = res.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)
        if (res.resultCode == Activity.RESULT_OK && !name.isNullOrBlank()) {
            if (name != s.driveAccount) { s.driveConnected = false; driveOn = false }
            s.driveAccount = name; account = name
            chosen++
        }
    }
    fun chooseAccount() = chooser.launch(
        AccountManager.newChooseAccountIntent(null, null, arrayOf("com.google"), null, null, null, null)
    )

    fun drive(action: String) {
        pending = action
        if (s.driveAccount.isBlank()) { chooseAccount(); return }
        scope.launch {
            try {
                val r = DriveAuth.authorize(ctx)
                if (r.hasResolution()) {
                    consent.launch(IntentSenderRequest.Builder(r.pendingIntent!!.intentSender).build())
                } else {
                    s.driveConnected = true; driveOn = true
                    r.accessToken?.let { runDrive(it, action) }
                }
            } catch (e: Exception) {
                Messaging.toast(ctx, "Google sign-in failed: ${e.message}. Check the OAuth client setup (docs/SETUP.md).")
            }
        }
    }

    LaunchedEffect(chosen) { if (chosen > 0) drive(pending) }

    val exportFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri: Uri? ->
        if (uri != null) scope.launch {
            val bytes = backup.toZip(backup.exportData())
            withContext(Dispatchers.IO) { ctx.contentResolver.openOutputStream(uri)!!.use { it.write(bytes) } }
            Messaging.toast(ctx, "Backup file saved")
        }
    }
    val importFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            try {
                val bytes = withContext(Dispatchers.IO) { ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes() } }
                val n = backup.merge(backup.fromZip(bytes))
                Messaging.toast(ctx, "Backup merged: $n records updated")
            } catch (e: Exception) { Messaging.toast(ctx, "Could not read backup: ${e.message}") }
        }
    }

    ScreenScaffold(title = "Settings & backup", onBack = { nav.popBackStack() }) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            busy?.let { LinearProgressIndicator(Modifier.fillMaxWidth()); Text(it) }

            SectionTitle("Google Drive backup & sync")
            Text(
                if (driveOn) "Connected. Backups go to the \"${BackupManager.FOLDER}\" folder in your Drive."
                else "Sign in with the office Google account to back up the database and flyers. Phones signed in to the same account stay in sync.",
                style = MaterialTheme.typography.bodySmall,
            )
            if (account.isNotBlank()) Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text("Google account: $account", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                TextButton(enabled = busy == null, onClick = { pending = "sync"; chooseAccount() }) { Text("Change account") }
            }
            if (lastSync.first > 0) Text("Last: ${DateFormat.getDateTimeInstance().format(Date(lastSync.first))} — ${lastSync.second}", style = MaterialTheme.typography.labelSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(enabled = busy == null, onClick = { drive("sync") }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.CloudSync, null); Spacer(Modifier.width(6.dp)); Text(if (driveOn) "Sync now" else "Connect & sync")
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(enabled = busy == null, onClick = { drive("backup") }, modifier = Modifier.weight(1f)) { Text("Back up") }
                OutlinedButton(enabled = busy == null, onClick = { drive("restore") }, modifier = Modifier.weight(1f)) { Text("Restore") }
            }
            SwitchRow("Automatic sync every 12 hours", autoSync, {
                autoSync = it; s.driveAutoSync = it; Scheduler.scheduleDriveSync(ctx, it)
            }, "Runs in the background on Wi-Fi or mobile data once Drive is connected")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { exportFile.launch("alumni_office_backup.zip") }) { Text("Save backup file") }
                TextButton(onClick = { importFile.launch(arrayOf("application/zip", "application/octet-stream")) }) { Text("Load backup file") }
            }

            SectionTitle("Office")
            Field("Office name (used in messages)", office, { office = it; s.officeName = it })

            SectionTitle("E-mail sending (SMTP)")
            Text("For Gmail / Google Workspace: host smtp.gmail.com, port 587, your full address, and an App Password " +
                "(Google Account › Security › 2-Step Verification › App passwords).", style = MaterialTheme.typography.bodySmall)
            Field("SMTP host", host, { host = it; s.smtpHost = it })
            Field("Port (587 TLS or 465 SSL)", port, { port = it; s.smtpPort = it }, keyboard = KeyboardType.Number)
            Field("Sender e-mail / username", user, { user = it; s.smtpUser = it }, keyboard = KeyboardType.Email)
            OutlinedTextField(pass, { pass = it; s.smtpPassword = it }, label = { Text("App password") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
            OutlinedButton(enabled = busy == null && user.isNotBlank() && pass.isNotBlank(), onClick = {
                scope.launch {
                    busy = "Sending test e-mail…"
                    try {
                        EmailSender.send(s, user, "Test from ${s.officeName} app", "SMTP is working. Birthday wishes and invitations can now be sent from the app.")
                        Messaging.toast(ctx, "Test e-mail sent to $user")
                    } catch (e: Exception) { Messaging.toast(ctx, "SMTP failed: ${e.message}") }
                    busy = null
                }
            }) { Text("Send test e-mail to myself") }

            SectionTitle("Birthday wishes")
            Text("Placeholders: {name} {first_name} {department} {batch} {organisation} {office}", style = MaterialTheme.typography.labelSmall)
            Field("E-mail subject", subject, { subject = it; s.birthdaySubject = it })
            Field("E-mail message", body, { body = it; s.birthdayEmailBody = it }, singleLine = false, minLines = 5)
            Field("WhatsApp message", wa, { wa = it; s.birthdayWhatsApp = it }, singleLine = false, minLines = 3)
            SwitchRow("Send e-mail wishes automatically", auto, { auto = it; s.autoEmailBirthdays = it },
                "Every morning the app e-mails each alumnus with a birthday (needs SMTP). WhatsApp wishes stay one tap each.")
            SelectField("Daily check time", hour, (5..22).map { it to "%02d:00".format(it) }, {
                hour = it; s.birthdayHour = it; Scheduler.scheduleBirthdays(ctx, it, replace = true)
            })
            TextButton(onClick = { Scheduler.runBirthdaysNow(ctx); Messaging.toast(ctx, "Birthday check started") }) { Text("Run today's birthday check now") }

            SectionTitle("Donations")
            Field("UPI ID for donations (optional)", upi, { upi = it; s.donationUpiId = it })
            Field("Online donation page link (optional)", link, { link = it; s.donationLink = it }, keyboard = KeyboardType.Uri)
            Field("Donation appeal message", appeal, { appeal = it; s.donationAppeal = it }, singleLine = false, minLines = 8)
            Text("Shared from Endowment › Share donation appeal and from each fund. Placeholders: {link} (donation page), {upi}, {fund}, {office}. A line whose placeholder is empty is left out, so set the donation link above.",
                style = MaterialTheme.typography.labelSmall)
            TextButton(onClick = { appeal = com.alumnioffice.kengeri.util.DEFAULT_DONATION_APPEAL; s.donationAppeal = appeal }) { Text("Reset appeal to the standard text") }

            SectionTitle("Events: automation, messaging & certificates")
            var evInst by remember { mutableStateOf(s.institutionName) }
            var evSig by remember { mutableStateOf(s.certSignatory) }
            var evDes by remember { mutableStateOf(s.certDesignation) }
            var evSms by remember { mutableStateOf(s.smsGatewayUrl) }
            var evWa by remember { mutableStateOf(s.whatsAppGatewayUrl) }
            var evRem by remember { mutableStateOf(s.reminderDays) }
            var evFollow by remember { mutableStateOf(s.followUpDays.toString()) }
            var evConfirm by remember { mutableStateOf(s.autoConfirm) }
            var evForm by remember { mutableStateOf(s.autoFormSync) }
            var evVol by remember { mutableStateOf(s.autoVolunteerNotify) }
            var evTask by remember { mutableStateOf(s.autoTaskReminders) }
            var evThanks by remember { mutableStateOf(s.autoThanks) }
            var evCerts by remember { mutableStateOf(s.autoCertificates) }
            Text("Runs every morning (and from an event's Overview › Run automation now). E-mails need the SMTP settings above. Each person gets each message once.",
                style = MaterialTheme.typography.labelSmall)
            SwitchRow("Import new Google Form registrations", evForm, { evForm = it; s.autoFormSync = it })
            SwitchRow("Registration confirmation with QR ticket", evConfirm, { evConfirm = it; s.autoConfirm = it })
            Field("Reminder e-mails, days before the event (e.g. 7,1)", evRem, { evRem = it; s.reminderDays = it })
            SwitchRow("Notify volunteers of their role", evVol, { evVol = it; s.autoVolunteerNotify = it })
            SwitchRow("Remind task owners a day before the deadline", evTask, { evTask = it; s.autoTaskReminders = it })
            SwitchRow("After completion: thank-you e-mail to attendees", evThanks, { evThanks = it; s.autoThanks = it })
            SwitchRow("After completion: e-mail participation certificates", evCerts, { evCerts = it; s.autoCertificates = it })
            Field("Follow-up / feedback request, days after completion (0 = off)", evFollow, { evFollow = it.filter { ch -> ch.isDigit() }.take(2); s.followUpDays = evFollow.toIntOrNull() ?: 0 }, keyboard = KeyboardType.Number)
            Field("Institution name on certificates", evInst, { evInst = it; s.institutionName = it })
            Field("Certificate signatory (name)", evSig, { evSig = it; s.certSignatory = it })
            Field("Signatory designation", evDes, { evDes = it; s.certDesignation = it })
            Field("SMS gateway URL (optional)", evSms, { evSms = it; s.smsGatewayUrl = it }, keyboard = KeyboardType.Uri)
            Field("WhatsApp Business API URL (optional)", evWa, { evWa = it; s.whatsAppGatewayUrl = it }, keyboard = KeyboardType.Uri)
            Text("Gateways: paste your provider's HTTP API link with {phone} and {message} where the number (91XXXXXXXXXX) and text go, for example https://api.provider.in/send?apikey=KEY&to={phone}&text={message}. Leave blank to use the phone's SMS app and WhatsApp chats.",
                style = MaterialTheme.typography.labelSmall)

            SectionTitle("Claude (AI writing for the annual report)")
            OutlinedTextField(claudeKey, { claudeKey = it; s.claudeApiKey = it }, label = { Text("Claude API key") }, singleLine = true,
                placeholder = { Text("sk-ant-…") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
            Text("Optional. With a key, Claude writes the descriptions, summaries and photo captions of the Annual Alumni Report. Get a key at console.anthropic.com › API keys; each report costs a small amount, billed to that account. Only totals, the activity-report text and the activity photos are sent, never alumni names, phone numbers or e-mails. Without a key the report uses standard text.",
                style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.height(48.dp))
        }
    }
}
