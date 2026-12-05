package com.alumnioffice.kengeri.comms

import com.alumnioffice.kengeri.data.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Properties
import javax.activation.DataHandler
import javax.activation.FileDataSource
import javax.mail.Authenticator
import javax.mail.Message
import javax.mail.PasswordAuthentication
import javax.mail.Session
import javax.mail.Transport
import javax.mail.internet.InternetAddress
import javax.mail.internet.MimeBodyPart
import javax.mail.internet.MimeMessage
import javax.mail.internet.MimeMultipart

/**
 * Sends e-mail directly over SMTP, so birthday wishes can go out automatically
 * in the background. With Gmail/Google Workspace use smtp.gmail.com, port 587,
 * the full address as user and a 16-character App Password (needs 2-Step Verification).
 */
object EmailSender {

    private fun session(s: Settings): Session {
        val port = s.smtpPort.trim().ifBlank { "587" }
        val props = Properties().apply {
            put("mail.smtp.auth", "true")
            put("mail.smtp.host", s.smtpHost.trim())
            put("mail.smtp.port", port)
            put("mail.smtp.connectiontimeout", "20000")
            put("mail.smtp.timeout", "30000")
            if (port == "465") put("mail.smtp.ssl.enable", "true") else put("mail.smtp.starttls.enable", "true")
        }
        val user = s.smtpUser.trim()
        val pass = s.smtpPassword.replace(" ", "")
        return Session.getInstance(props, object : Authenticator() {
            override fun getPasswordAuthentication() = PasswordAuthentication(user, pass)
        })
    }

    suspend fun send(
        s: Settings,
        to: String,
        subject: String,
        body: String,
        attachment: File? = null,
    ) = withContext(Dispatchers.IO) {
        val session = session(s)
        val msg = MimeMessage(session).apply {
            setFrom(InternetAddress(s.smtpUser.trim(), s.officeName, "UTF-8"))
            setRecipients(Message.RecipientType.TO, InternetAddress.parse(to))
            setSubject(subject, "UTF-8")
        }
        if (attachment == null) {
            msg.setText(body, "UTF-8")
        } else {
            val text = MimeBodyPart().apply { setText(body, "UTF-8") }
            val file = MimeBodyPart().apply {
                dataHandler = DataHandler(FileDataSource(attachment))
                fileName = attachment.name
            }
            msg.setContent(MimeMultipart().apply { addBodyPart(text); addBodyPart(file) })
        }
        Transport.send(msg)
    }

    /** Sends one message per recipient (keeps addresses private). Returns (sent, failed). */
    suspend fun sendEach(
        s: Settings,
        recipients: List<Pair<String, String>>,   // address to personalised body
        subject: (String) -> String,
        attachment: File? = null,
        onProgress: (Int, Int) -> Unit = { _, _ -> },
    ): Pair<Int, Int> {
        var ok = 0; var fail = 0
        recipients.forEachIndexed { i, (addr, body) ->
            try { send(s, addr, subject(addr), body, attachment); ok++ } catch (e: Exception) { fail++ }
            onProgress(i + 1, recipients.size)
        }
        return ok to fail
    }
}
