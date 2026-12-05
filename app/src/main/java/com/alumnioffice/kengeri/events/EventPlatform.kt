package com.alumnioffice.kengeri.events

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import com.alumnioffice.kengeri.comms.Messaging
import com.alumnioffice.kengeri.container
import com.alumnioffice.kengeri.reports.ReportFiles
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import java.io.File

/** Files, pickers, QR scanner and SMS for the event screens (Android). */
object EventFiles {
    fun dir(ctx: Context): File = ctx.container.eventFilesDir
    /** Generated PDFs and spreadsheets (not backed up; they can be made again). */
    fun outDir(ctx: Context): File = ReportFiles.docsDir(ctx)

    fun mime(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "pdf" -> "application/pdf"
        "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        "docx" -> ReportFiles.DOCX_MIME
        "pptx" -> ReportFiles.PPTX_MIME
        "jpg", "jpeg" -> "image/jpeg"; "png" -> "image/png"; "webp" -> "image/webp"
        "mp4" -> "video/mp4"; "mov" -> "video/quicktime"; "3gp" -> "video/3gpp"; "mkv" -> "video/x-matroska"
        "csv" -> "text/csv"; "txt" -> "text/plain"
        else -> "application/octet-stream"
    }

    fun isImage(name: String) = mime(name).startsWith("image/")
    fun isVideo(name: String) = mime(name).startsWith("video/")

    fun open(ctx: Context, file: File) {
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)
        val i = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime(file.name)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try { ctx.startActivity(Intent.createChooser(i, "Open with")) } catch (e: Exception) { Messaging.toast(ctx, "No app found to open ${file.name}") }
    }

    fun share(ctx: Context, file: File) = Messaging.shareFile(ctx, file, mime(file.name), "Share")

    fun saveCopy(ctx: Context, file: File): String = ReportFiles.download(ctx, file, mime(file.name))

    /** Opens the SMS app with the message and all numbers filled in. */
    fun sms(ctx: Context, phones: List<String>, text: String) {
        val to = phones.map { EventMessages.normalisePhone(it) }.filter { it.length >= 10 }.joinToString(";") { "+$it" }
        val i = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$to")).putExtra("sms_body", text)
        try { ctx.startActivity(i) } catch (e: Exception) { Messaging.toast(ctx, "No SMS app found") }
    }

    fun copy(ctx: Context, text: String) {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        cm.setPrimaryClip(android.content.ClipData.newPlainText("text", text))
        Messaging.toast(ctx, "Copied")
    }

    const val CAN_SCAN_CAMERA = true
}

/** Pick any file; [onPicked] gets its name and bytes. [types] are MIME types. */
@Composable
fun rememberAnyFilePicker(types: Array<String> = arrayOf("*/*"), onPicked: (String, ByteArray) -> Unit): () -> Unit {
    val ctx = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) try {
            var name = "file"
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) name = c.getString(0) ?: name }
            val bytes = ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
            onPicked(name, bytes)
        } catch (e: Exception) { Messaging.toast(ctx, "Could not read that file: ${e.message}") }
    }
    return { launcher.launch(types) }
}

/** Camera QR scanner for check-in. */
@Composable
fun rememberQrScanner(onResult: (String) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ScanContract()) { r -> r.contents?.let(onResult) }
    return {
        launcher.launch(ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE).setPrompt("Scan the ticket QR code")
            .setBeepEnabled(true).setOrientationLocked(false))
    }
}
