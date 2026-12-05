package com.alumnioffice.kengeri.comms

import kotlinx.coroutines.flow.MutableSharedFlow
import java.awt.Desktop
import java.awt.Image
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.awt.datatransfer.Transferable
import java.io.File
import java.net.URI
import java.net.URLEncoder
import javax.imageio.ImageIO

/** Desktop hand-offs: WhatsApp (Desktop app or web), the default mail app, the clipboard. */
object Messaging {
    /** Messages shown at the bottom of the window. */
    val messages = MutableSharedFlow<String>(extraBufferCapacity = 16)

    fun toast(context: Any?, msg: String) { messages.tryEmit(msg) }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    fun normalisePhone(raw: String): String {
        var d = raw.filter { it.isDigit() }
        if (d.startsWith("0") && d.length == 11) d = d.drop(1)
        if (d.length == 10) d = "91$d"
        return d
    }

    /** Opens WhatsApp Desktop (if installed) or WhatsApp Web with the message filled in. */
    fun whatsApp(context: Any?, phone: String, text: String) {
        val number = normalisePhone(phone)
        if (number.length < 11) { toast(null, "No valid WhatsApp number"); return }
        if (!browse("whatsapp://send?phone=$number&text=${enc(text)}", quiet = true)) {
            browse("https://wa.me/$number?text=${enc(text)}")
        }
    }

    fun emailDraft(context: Any?, to: List<String>, subject: String, body: String, bcc: Boolean = false) {
        val list = to.joinToString(",")
        val uri = if (bcc) "mailto:?bcc=$list&subject=${enc(subject)}&body=${enc(body)}"
        else "mailto:$list?subject=${enc(subject)}&body=${enc(body)}"
        if (uri.length > 2000) {
            copyText(list)
            toast(null, "Too many addresses for a mail link: ${to.size} addresses copied to the clipboard; paste them into BCC")
            browseMail("mailto:?subject=${enc(subject)}&body=${enc(body)}")
        } else browseMail(uri)
    }

    /** "Share" on a PC: copy the text so it can be pasted into WhatsApp, LinkedIn, e-mail… */
    fun shareText(context: Any?, text: String, subject: String = "") {
        copyText(text)
        toast(null, "Copied to the clipboard. Paste it into WhatsApp, e-mail or social media.")
    }

    /** Copies the flyer image to the clipboard (paste into WhatsApp, LinkedIn, Facebook) and the caption is offered next. */
    fun shareImage(context: Any?, file: File, caption: String) {
        try {
            val img = ImageIO.read(file)
            if (img != null) {
                Toolkit.getDefaultToolkit().systemClipboard.setContents(ImageSelection(img), null)
                toast(null, "Flyer image copied. Paste it (Ctrl+V) into WhatsApp, LinkedIn or Facebook, then use Copy caption.")
            } else showInFolder(file)
        } catch (e: Exception) { showInFolder(file) }
        pendingCaption = caption
    }

    var pendingCaption: String? = null

    fun shareFile(context: Any?, file: File, mime: String, title: String) = showInFolder(file)

    fun upiLink(upiId: String, payee: String, note: String, amount: Double? = null): String =
        "upi://pay?pa=${enc(upiId)}&pn=${enc(payee)}&tn=${enc(note)}&cu=INR" + (amount?.let { "&am=%.2f".format(it) } ?: "")

    fun openUrl(context: Any?, url: String) {
        if (url.isBlank()) return
        browse(if (url.startsWith("http") || url.contains(":")) url else "https://$url")
    }

    fun dial(context: Any?, phone: String) { copyText(phone); toast(null, "Number copied: $phone") }

    fun copyText(text: String) = Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null)

    fun showInFolder(file: File) {
        try {
            if (System.getProperty("os.name").lowercase().contains("win")) Runtime.getRuntime().exec(arrayOf("explorer.exe", "/select,", file.absolutePath))
            else Desktop.getDesktop().open(file.parentFile)
        } catch (e: Exception) { toast(null, "File: ${file.absolutePath}") }
    }

    private fun browse(uri: String, quiet: Boolean = false): Boolean = try {
        Desktop.getDesktop().browse(URI(uri)); true
    } catch (e: Exception) { if (!quiet) toast(null, "Couldn't open: ${e.message}"); false }

    private fun browseMail(uri: String) {
        try { Desktop.getDesktop().mail(URI(uri)) } catch (e: Exception) { toast(null, "No e-mail app is set up on this PC: ${e.message}") }
    }

    private class ImageSelection(private val img: Image) : Transferable {
        override fun getTransferDataFlavors() = arrayOf(DataFlavor.imageFlavor)
        override fun isDataFlavorSupported(f: DataFlavor) = f == DataFlavor.imageFlavor
        override fun getTransferData(f: DataFlavor): Any = img
    }
}
