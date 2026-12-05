package com.alumnioffice.kengeri.reports

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import com.alumnioffice.kengeri.App
import com.alumnioffice.kengeri.comms.Messaging
import com.alumnioffice.kengeri.data.newId
import com.alumnioffice.kengeri.drive.DesktopAuth
import com.alumnioffice.kengeri.platform.Files
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.Desktop
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO

/** PC-specific file handling for activity reports (photos, template, opening .docx files). */
object ReportFiles {
    const val DOCX_MIME = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
    const val PPTX_MIME = "application/vnd.openxmlformats-officedocument.presentationml.presentation"

    fun photosDir(ctx: Any?): File = App.reportPhotosDir
    fun docsDir(ctx: Any?): File = File(App.dataDir, "reports").apply { mkdirs() }
    fun template(ctx: Any?): ByteArray = ReportFiles::class.java.getResourceAsStream("/report_template.docx")!!.use { it.readBytes() }
    fun slidesTemplate(ctx: Any?): ByteArray = ReportFiles::class.java.getResourceAsStream("/slides_template.pptx")!!.use { it.readBytes() }

    /** Re-encodes any image as a JPEG of at most 1600 px, saves it, returns the file name. */
    fun savePhoto(ctx: Any?, bytes: ByteArray): String {
        val src = ImageIO.read(ByteArrayInputStream(bytes)) ?: throw IllegalArgumentException("Not an image")
        val scale = minOf(1.0, 1600.0 / maxOf(src.width, src.height))
        val w = (src.width * scale).toInt().coerceAtLeast(1); val h = (src.height * scale).toInt().coerceAtLeast(1)
        val img = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        img.createGraphics().apply {
            setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
            drawImage(src, 0, 0, w, h, java.awt.Color.WHITE, null); dispose()
        }
        val out = ByteArrayOutputStream()
        ImageIO.write(img, "jpg", out)
        val name = "rp_${newId().take(12)}.jpg"
        File(photosDir(ctx), name).writeBytes(out.toByteArray())
        return name
    }

    fun loadPhotos(ctx: Any?, names: List<String>): List<ReportDocx.Photo> = names.mapNotNull { n ->
        val f = File(photosDir(ctx), n)
        if (!f.exists()) null else f.readBytes().let { b -> val (w, h) = ReportDocx.jpegSize(b); ReportDocx.Photo(b, w, h) }
    }

    fun photoFile(ctx: Any?, name: String) = File(photosDir(ctx), name)

    /** Opens the .docx in Word (or whatever opens .docx on this PC) for free editing. */
    fun open(ctx: Any?, file: File, mime: String = DOCX_MIME) {
        try { Desktop.getDesktop().open(file) } catch (e: Exception) { Messaging.toast(null, "No app on this PC opens .${file.extension} files: ${e.message}") }
    }

    fun share(ctx: Any?, file: File, mime: String = DOCX_MIME) = Messaging.showInFolder(file)

    /** Asks where to save a copy (Downloads by default). */
    fun download(ctx: Any?, file: File, mime: String): String {
        val target = Files.save(file.name, "Save a copy") ?: return "Not saved"
        file.copyTo(target, overwrite = true)
        return "Saved: ${target.path}"
    }

    suspend fun driveToken(ctx: Any?): String? = try { DesktopAuth.token() ?: DesktopAuth.signIn() } catch (e: Exception) { null }
}

@Composable
fun rememberReportPhotoPicker(onPicked: (List<String>) -> Unit): () -> Unit {
    val scope = rememberCoroutineScope()
    return {
        val files = Files.openMultiple("Choose photos", listOf("jpg", "jpeg", "png", "webp", "bmp"))
        if (files.isNotEmpty()) scope.launch {
            val names = withContext(Dispatchers.IO) { files.take(4).mapNotNull { f -> try { ReportFiles.savePhoto(null, f.readBytes()) } catch (e: Exception) { null } } }
            onPicked(names)
        }
    }
}

@Composable
fun rememberDocxPicker(onPicked: (ByteArray) -> Unit): () -> Unit = {
    Files.open("Open activity report", listOf("docx"))?.let { onPicked(it.readBytes()) }
}
