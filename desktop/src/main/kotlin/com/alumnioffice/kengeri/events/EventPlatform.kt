package com.alumnioffice.kengeri.events

import androidx.compose.runtime.Composable
import com.alumnioffice.kengeri.App
import com.alumnioffice.kengeri.comms.Messaging
import com.alumnioffice.kengeri.platform.Files
import com.alumnioffice.kengeri.reports.ReportFiles
import java.io.File
import javax.imageio.ImageIO

/** Files, pickers, QR reading and SMS for the event screens (Windows). */
object EventFiles {
    fun dir(ctx: Any?): File = App.eventFilesDir
    fun outDir(ctx: Any?): File = ReportFiles.docsDir(ctx)

    fun mime(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "pdf" -> "application/pdf"
        "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        "jpg", "jpeg" -> "image/jpeg"; "png" -> "image/png"; "webp" -> "image/webp"
        "mp4" -> "video/mp4"; "mov" -> "video/quicktime"; "3gp" -> "video/3gpp"; "mkv" -> "video/x-matroska"; "avi" -> "video/x-msvideo"; "wmv" -> "video/x-ms-wmv"
        else -> "application/octet-stream"
    }
    fun isImage(name: String) = mime(name).startsWith("image/")
    fun isVideo(name: String) = mime(name).startsWith("video/")

    fun open(ctx: Any?, file: File) {
        try { java.awt.Desktop.getDesktop().open(file) } catch (e: Exception) { Messaging.showInFolder(file) }
    }
    fun share(ctx: Any?, file: File) = Messaging.showInFolder(file)
    fun saveCopy(ctx: Any?, file: File): String {
        val target = Files.save(file.name, "Save a copy") ?: return "Not saved"
        file.copyTo(target, overwrite = true)
        return "Saved: ${target.absolutePath}"
    }

    /** Windows has no SMS app: the numbers and message are copied for an SMS website or gateway. */
    fun sms(ctx: Any?, phones: List<String>, text: String) {
        val to = phones.map { EventMessages.normalisePhone(it) }.filter { it.length >= 10 }.joinToString(", ")
        Messaging.copyText("Numbers: $to\n\nMessage:\n$text")
        Messaging.toast(null, "Numbers and message copied. Paste them into your SMS provider, or add an SMS gateway in Settings to send directly.")
    }

    fun copy(ctx: Any?, text: String) { Messaging.copyText(text); Messaging.toast(null, "Copied") }

    const val CAN_SCAN_CAMERA = false
}

@Composable
fun rememberAnyFilePicker(types: Array<String> = arrayOf("*/*"), onPicked: (String, ByteArray) -> Unit): () -> Unit = {
    val exts = types.flatMap {
        when {
            it.startsWith("image/") -> listOf("jpg", "jpeg", "png", "webp")
            it.startsWith("video/") -> listOf("mp4", "mov", "avi", "mkv", "wmv")
            it.contains("csv") || it == "text/*" -> listOf("csv")
            else -> emptyList()
        }
    }.distinct()
    Files.open("Choose a file", exts)?.let { onPicked(it.name, it.readBytes()) }
}

/** Reads the QR code from a picture of the ticket (a USB scanner types into the code box instead). */
@Composable
fun rememberQrScanner(onResult: (String) -> Unit): () -> Unit = {
    Files.open("Choose a photo or screenshot of the QR ticket", listOf("png", "jpg", "jpeg"))?.let { f ->
        val img = ImageIO.read(f)
        val text = img?.let { Qr.decode(it.getRGB(0, 0, it.width, it.height, null, 0, it.width), it.width, it.height) }
        if (text != null) onResult(text) else Messaging.toast(null, "No QR code found in that picture")
    }
}
