package com.alumnioffice.kengeri.ui.alumni

import android.content.Context
import com.alumnioffice.kengeri.container
import com.alumnioffice.kengeri.reports.ReportFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Alumni profile photos: picked from the gallery/PC or downloaded from an image link (e.g. a LinkedIn photo's "Copy image address"). */
object AlumniPhotos {
    fun dir(ctx: Context): File = ctx.container.alumniPhotosDir
    fun file(ctx: Context, name: String): File? = name.takeIf { it.isNotBlank() }?.let { File(dir(ctx), it) }?.takeIf { it.exists() }

    /** Resizes and stores the picture; returns its file name. */
    fun save(ctx: Context, bytes: ByteArray): String {
        val tmp = ReportFiles.savePhoto(ctx, bytes)
        val src = ReportFiles.photoFile(ctx, tmp)
        val name = "al_" + tmp.removePrefix("rp_")
        src.copyTo(File(dir(ctx), name), overwrite = true)
        src.delete()
        return name
    }

    /** Downloads an image link. Throws with a helpful message when the link is a web page (such as the profile itself). */
    suspend fun fromUrl(ctx: Context, url: String): String = withContext(Dispatchers.IO) {
        val u = url.trim()
        if (Regex("linkedin\\.com/(in|pub)/").containsMatchIn(u))
            throw IllegalArgumentException("That is the profile page, not the photo. On the profile, right-click (or long-press) the photo, choose \"Copy image address\" and paste that.")
        val c = URL(u).openConnection() as HttpURLConnection
        c.instanceFollowRedirects = true; c.connectTimeout = 20000; c.readTimeout = 30000
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (AlumniOffice app)")
        try {
            if (c.responseCode !in 200..299) throw IllegalStateException("The link answered ${c.responseCode}. Image links from LinkedIn expire after a while; copy the image address again.")
            val type = c.contentType ?: ""
            val bytes = c.inputStream.use { it.readBytes() }
            if (!type.startsWith("image/") && !(bytes.size > 3 && ((bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte()) || (bytes[0] == 0x89.toByte() && bytes[1] == 'P'.code.toByte()))))
                throw IllegalArgumentException("That link is not a picture. Copy the photo's image address (right-click or long-press on the photo).")
            save(ctx, bytes)
        } finally { c.disconnect() }
    }
}
