package com.alumnioffice.kengeri.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKeys

/** App settings. Stored encrypted on the device because they hold the SMTP app password. */
class Settings(context: Context) {
    private val prefs: SharedPreferences = try {
        EncryptedSharedPreferences.create(
            "settings_secure",
            MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SPEC),
            context,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    } catch (e: Exception) {
        // Very old or unusual keystores: fall back to private, unencrypted prefs.
        context.getSharedPreferences("settings_plain", Context.MODE_PRIVATE)
    }

    private fun str(key: String, def: String) = prefs.getString(key, def) ?: def
    private fun put(key: String, v: String) = prefs.edit().putString(key, v).apply()

    var officeName: String
        get() = str("officeName", "Alumni Office, Kengeri Campus")
        set(v) = put("officeName", v)

    // ---- SMTP (e.g. Gmail with an App Password) ----
    var smtpHost: String
        get() = str("smtpHost", "smtp.gmail.com"); set(v) = put("smtpHost", v)
    var smtpPort: String
        get() = str("smtpPort", "587"); set(v) = put("smtpPort", v)
    var smtpUser: String
        get() = str("smtpUser", ""); set(v) = put("smtpUser", v)
    var smtpPassword: String
        get() = str("smtpPassword", ""); set(v) = put("smtpPassword", v)
    val smtpConfigured: Boolean get() = smtpHost.isNotBlank() && smtpUser.isNotBlank() && smtpPassword.isNotBlank()

    // ---- Birthday wishes ----
    var birthdaySubject: String
        get() = str("bdSubject", "Happy Birthday, {first_name}!")
        set(v) = put("bdSubject", v)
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
    var autoEmailBirthdays: Boolean
        get() = prefs.getBoolean("autoEmail", false)
        set(v) = prefs.edit().putBoolean("autoEmail", v).apply()
    var birthdayHour: Int
        get() = prefs.getInt("bdHour", 8)
        set(v) = prefs.edit().putInt("bdHour", v).apply()

    // ---- Donations ----
    var donationUpiId: String
        get() = str("upiId", ""); set(v) = put("upiId", v)
    var donationLink: String
        get() = str("donationLink", "https://feebook.southindianbank.com/FeeBookUser/org?id=655"); set(v) = put("donationLink", v)
    var donationAppeal: String
        get() = str("donationAppeal", com.alumnioffice.kengeri.util.DEFAULT_DONATION_APPEAL); set(v) = put("donationAppeal", v)

    // ---- Events: certificates, gateways and automation ----
    var institutionName: String get() = str("institutionName", "CHRIST (Deemed to be University), Bangalore"); set(v) = put("institutionName", v)
    var certSignatory: String get() = str("certSignatory", ""); set(v) = put("certSignatory", v)
    var certDesignation: String get() = str("certDesignation", ""); set(v) = put("certDesignation", v)
    /** SMS gateway URL with {phone} and {message}, e.g. from an SMS provider's HTTP API. Blank = use the phone's SMS app. */
    var smsGatewayUrl: String get() = str("smsGatewayUrl", ""); set(v) = put("smsGatewayUrl", v.trim())
    /** WhatsApp Business API URL with {phone} and {message}. Blank = open WhatsApp chats one by one. */
    var whatsAppGatewayUrl: String get() = str("waGatewayUrl", ""); set(v) = put("waGatewayUrl", v.trim())
    var autoConfirm: Boolean get() = str("evAutoConfirm", "true") == "true"; set(v) = put("evAutoConfirm", v.toString())
    var autoFormSync: Boolean get() = str("evAutoFormSync", "true") == "true"; set(v) = put("evAutoFormSync", v.toString())
    /** Days before the event to send reminders, e.g. "7,1". Blank = no reminders. */
    var reminderDays: String get() = str("evReminderDays", "7,1"); set(v) = put("evReminderDays", v)
    var autoVolunteerNotify: Boolean get() = str("evAutoVolunteer", "true") == "true"; set(v) = put("evAutoVolunteer", v.toString())
    var autoTaskReminders: Boolean get() = str("evAutoTasks", "true") == "true"; set(v) = put("evAutoTasks", v.toString())
    var autoThanks: Boolean get() = str("evAutoThanks", "false") == "true"; set(v) = put("evAutoThanks", v.toString())
    var autoCertificates: Boolean get() = str("evAutoCerts", "false") == "true"; set(v) = put("evAutoCerts", v.toString())
    /** Days after the event to send the follow-up (feedback request); 0 = off. */
    var followUpDays: Int get() = str("evFollowUpDays", "2").toIntOrNull() ?: 2; set(v) = put("evFollowUpDays", v.toString())
    var lastEventAutomation: String get() = str("evLastRun", ""); set(v) = put("evLastRun", v)

    // ---- Claude (writes annual report text) ----
    var claudeApiKey: String get() = str("claudeApiKey", ""); set(v) = put("claudeApiKey", v.trim())

    // ---- Google Drive ----
    /** Google account used for Drive sync (chosen in Settings). */
    var driveAccount: String
        get() = str("driveAccount", ""); set(v) = put("driveAccount", v)
    var driveConnected: Boolean
        get() = prefs.getBoolean("driveConnected", false)
        set(v) = prefs.edit().putBoolean("driveConnected", v).apply()
    var driveAutoSync: Boolean
        get() = prefs.getBoolean("driveAutoSync", false)
        set(v) = prefs.edit().putBoolean("driveAutoSync", v).apply()
    var lastSync: Long
        get() = prefs.getLong("lastSync", 0L)
        set(v) = prefs.edit().putLong("lastSync", v).apply()
    var lastSyncMessage: String
        get() = str("lastSyncMsg", ""); set(v) = put("lastSyncMsg", v)
}
