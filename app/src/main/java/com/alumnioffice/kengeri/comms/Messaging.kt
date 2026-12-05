package com.alumnioffice.kengeri.comms

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File

/** Hand-offs to WhatsApp, e-mail apps, UPI apps and the share sheet. */
object Messaging {

    /** Digits only; a 10-digit Indian mobile gets the 91 country code. */
    fun normalisePhone(raw: String): String {
        var d = raw.filter { it.isDigit() }
        if (d.startsWith("0") && d.length == 11) d = d.drop(1)
        if (d.length == 10) d = "91$d"
        return d
    }

    /** WhatsApp click-to-chat with a pre-filled message. The user taps Send in WhatsApp. */
    fun whatsApp(context: Context, phone: String, text: String) {
        val number = normalisePhone(phone)
        if (number.length < 11) { toast(context, "No valid WhatsApp number"); return }
        val uri = Uri.parse("https://wa.me/$number?text=" + Uri.encode(text))
        start(context, Intent(Intent.ACTION_VIEW, uri))
    }

    /** Opens the phone's mail app with a draft. */
    fun emailDraft(context: Context, to: List<String>, subject: String, body: String, bcc: Boolean = false) {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).apply {
            if (bcc) putExtra(Intent.EXTRA_BCC, to.toTypedArray()) else putExtra(Intent.EXTRA_EMAIL, to.toTypedArray())
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
        }
        start(context, Intent.createChooser(intent, "Send e-mail"))
    }

    fun shareText(context: Context, text: String, subject: String = "") {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            if (subject.isNotBlank()) putExtra(Intent.EXTRA_SUBJECT, subject)
        }
        start(context, Intent.createChooser(intent, "Share"))
    }

    /** Shares a flyer image with a caption to WhatsApp (groups/status), Instagram, LinkedIn, mail… */
    fun shareImage(context: Context, file: File, caption: String) {
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/*"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, caption)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        start(context, Intent.createChooser(intent, "Post flyer"))
    }

    fun shareFile(context: Context, file: File, mime: String, title: String) {
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        start(context, Intent.createChooser(intent, title))
    }

    /** UPI deep link that any UPI app (GPay, PhonePe, BHIM…) can open. */
    fun upiLink(upiId: String, payee: String, note: String, amount: Double? = null): String {
        val b = Uri.Builder().scheme("upi").authority("pay")
            .appendQueryParameter("pa", upiId)
            .appendQueryParameter("pn", payee)
            .appendQueryParameter("tn", note)
            .appendQueryParameter("cu", "INR")
        if (amount != null && amount > 0) b.appendQueryParameter("am", "%.2f".format(amount))
        return b.build().toString()
    }

    fun openUrl(context: Context, url: String) {
        if (url.isBlank()) return
        val u = if (url.startsWith("http") || url.contains(":")) url else "https://$url"
        start(context, Intent(Intent.ACTION_VIEW, Uri.parse(u)))
    }

    fun dial(context: Context, phone: String) = start(context, Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone")))

    private fun start(context: Context, intent: Intent) {
        try {
            if (context !is android.app.Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            toast(context, "No app found to handle this")
        }
    }

    fun toast(context: Context, msg: String) = Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
}
