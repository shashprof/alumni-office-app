package com.alumnioffice.kengeri.reports

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import com.alumnioffice.kengeri.comms.Messaging
import com.alumnioffice.kengeri.container
import com.alumnioffice.kengeri.data.newId
import com.alumnioffice.kengeri.drive.DriveAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

/** Phone-specific file handling for activity reports (photos, template, opening .docx files). */
object ReportFiles {
    const val DOCX_MIME = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
    const val PPTX_MIME = "application/vnd.openxmlformats-officedocument.presentationml.presentation"

    fun photosDir(ctx: Context): File = ctx.container.reportPhotosDir
    fun docsDir(ctx: Context): File = File(ctx.filesDir, "reports").apply { mkdirs() }
    fun template(ctx: Context): ByteArray = ctx.assets.open("report_template.docx").use { it.readBytes() }
    fun slidesTemplate(ctx: Context): ByteArray = ctx.assets.open("slides_template.pptx").use { it.readBytes() }

    /** Re-encodes any image as a JPEG of at most 1600 px (upright), saves it, returns the file name. */
    fun savePhoto(ctx: Context, bytes: ByteArray): String {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= 1600 || bounds.outHeight / (sample * 2) >= 1600) sample *= 2
        var bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: throw IllegalArgumentException("Not an image")
        val rotation = try {
            when (ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } catch (e: Exception) { 0f }
        val scale = minOf(1f, 1600f / maxOf(bmp.width, bmp.height))
        if (rotation != 0f || scale < 1f) {
            val m = Matrix().apply { postScale(scale, scale); postRotate(rotation) }
            bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        }
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 85, out)
        val name = "rp_${newId().take(12)}.jpg"
        File(photosDir(ctx), name).writeBytes(out.toByteArray())
        return name
    }

    fun loadPhotos(ctx: Context, names: List<String>): List<ReportDocx.Photo> = names.mapNotNull { n ->
        val f = File(photosDir(ctx), n)
        if (!f.exists()) null else f.readBytes().let { b -> val (w, h) = ReportDocx.jpegSize(b); ReportDocx.Photo(b, w, h) }
    }

    fun photoFile(ctx: Context, name: String) = File(photosDir(ctx), name)

    /** Opens the .docx in Word, Google Docs or WPS for free editing. */
    fun open(ctx: Context, file: File, mime: String = DOCX_MIME) {
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)
        val i = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        try { ctx.startActivity(Intent.createChooser(i, "Open report with")) }
        catch (e: Exception) { Messaging.toast(ctx, "Install Microsoft Office, Google Docs or Google Slides to open this file") }
    }

    fun share(ctx: Context, file: File, mime: String = DOCX_MIME) = Messaging.shareFile(ctx, file, mime, "Share")

    /** Copies the file into the phone's Downloads folder. Returns a short description of where it went. */
    fun download(ctx: Context, file: File, mime: String): String {
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            val values = android.content.ContentValues().apply {
                put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, file.name)
                put(android.provider.MediaStore.MediaColumns.MIME_TYPE, mime)
                put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS)
            }
            val uri = ctx.contentResolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Downloads folder not available")
            ctx.contentResolver.openOutputStream(uri)!!.use { out -> file.inputStream().use { it.copyTo(out) } }
            return "Saved to Downloads: ${file.name}"
        }
        share(ctx, file, mime)
        return "Choose where to save ${file.name}"
    }

    suspend fun driveToken(ctx: Context): String? = DriveAuth.silentToken(ctx)
}

/** Lets the user pick photos; each is resized and stored, then [onPicked] gets the file names. */
@Composable
fun rememberReportPhotoPicker(onPicked: (List<String>) -> Unit): () -> Unit {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(4)) { uris: List<Uri> ->
        if (uris.isNotEmpty()) scope.launch {
            val names = withContext(Dispatchers.IO) {
                uris.mapNotNull { u ->
                    try { ctx.contentResolver.openInputStream(u)?.use { ReportFiles.savePhoto(ctx, it.readBytes()) } } catch (e: Exception) { null }
                }
            }
            onPicked(names)
        }
    }
    return { launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
}

/** Lets the user pick a .docx file; [onPicked] gets its bytes. */
@Composable
fun rememberDocxPicker(onPicked: (ByteArray) -> Unit): () -> Unit {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            val bytes = withContext(Dispatchers.IO) { ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } }
            if (bytes != null) onPicked(bytes)
        }
    }
    return { launcher.launch(arrayOf(ReportFiles.DOCX_MIME, "application/octet-stream")) }
}
