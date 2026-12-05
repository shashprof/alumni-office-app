package com.alumnioffice.kengeri.data

import java.io.File
import java.util.Properties

/** Settings kept in %APPDATA%\AlumniOffice\settings.properties (only this Windows user can read it). */
class Settings(dir: File) {
    private val file = File(dir, "settings.properties")
    private val p = Properties().apply { if (file.exists()) file.inputStream().use { load(it) } }

    @Synchronized private fun save() { file.outputStream().use { p.store(it, "Alumni Office settings") } }
    private fun str(k: String, def: String) = p.getProperty(k, def)
    private fun put(k: String, v: String) { p.setProperty(k, v); save() }
    private fun bool(k: String, def: Boolean) = p.getProperty(k)?.toBoolean() ?: def
    private fun long(k: String) = p.getProperty(k)?.toLongOrNull() ?: 0L

    var officeName: String get() = str("officeName", "Alumni Office, Kengeri Campus"); set(v) = put("officeName", v)

    var smtpHost: String get() = str("smtpHost", "smtp.gmail.com"); set(v) = put("smtpHost", v)
    var smtpPort: String get() = str("smtpPort", "587"); set(v) = put("smtpPort", v)
    var smtpUser: String get() = str("smtpUser", ""); set(v) = put("smtpUser", v)
    var smtpPassword: String get() = str("smtpPassword", ""); set(v) = put("smtpPassword", v)
    val smtpConfigured: Boolean get() = smtpHost.isNotBlank() && smtpUser.isNotBlank() && smtpPassword.isNotBlank()

    var birthdaySubject: String get() = str("bdSubject", "Happy Birthday, {first_name}!"); set(v) = put("bdSubject", v)
    var birthdayEmailBody: String
        get() = str(
            "bdBody",
            "Dear {name},\n\nWarm birthday wishes from all of us at the {office}! " +
                "We are proud of you and of everything you have achieved since graduating from " +
                "{department} (batch of {batch}).\n\nMay the year ahead bring you joy, good health and success.\n\n" +
                "With best wishes,\n{office}"
        )
        set(v) = put("bdBody", v)
    var birthdayWhatsApp: String
        get() = str("bdWa", "Dear {first_name}, warm birthday wishes from the {office}! 🎉 Have a wonderful year ahead.")
        set(v) = put("bdWa", v)
    var autoEmailBirthdays: Boolean get() = bool("autoEmail", false); set(v) = put("autoEmail", v.toString())
    var birthdayHour: Int get() = str("bdHour", "8").toIntOrNull() ?: 8; set(v) = put("bdHour", v.toString())
    var lastBirthdayRun: String get() = str("lastBdRun", ""); set(v) = put("lastBdRun", v)

    var donationUpiId: String get() = str("upiId", ""); set(v) = put("upiId", v)
    var donationLink: String get() = str("donationLink", "https://feebook.southindianbank.com/FeeBookUser/org?id=655"); set(v) = put("donationLink", v)
    var donationAppeal: String get() = str("donationAppeal", com.alumnioffice.kengeri.util.DEFAULT_DONATION_APPEAL); set(v) = put("donationAppeal", v)

    // ---- Claude (writes annual report text) ----
    var claudeApiKey: String get() = str("claudeApiKey", ""); set(v) = put("claudeApiKey", v.trim())

    // Google Drive (desktop OAuth client)
    var driveClientId: String get() = str("driveClientId", ""); set(v) = put("driveClientId", v)
    var driveClientSecret: String get() = str("driveClientSecret", ""); set(v) = put("driveClientSecret", v)
    var driveAccount: String get() = str("driveAccount", ""); set(v) = put("driveAccount", v)
    var driveRefreshToken: String get() = str("driveRefresh", ""); set(v) = put("driveRefresh", v)
    val driveConnected: Boolean get() = driveRefreshToken.isNotBlank()
    var driveAutoSync: Boolean get() = bool("driveAutoSync", false); set(v) = put("driveAutoSync", v.toString())
    var lastSync: Long get() = long("lastSync"); set(v) = put("lastSync", v.toString())
    var lastSyncMessage: String get() = str("lastSyncMsg", ""); set(v) = put("lastSyncMsg", v)

    var keepInTray: Boolean get() = bool("keepInTray", true); set(v) = put("keepInTray", v.toString())
}
