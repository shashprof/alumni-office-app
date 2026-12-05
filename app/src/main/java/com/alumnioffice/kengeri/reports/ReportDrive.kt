package com.alumnioffice.kengeri.reports

import com.alumnioffice.kengeri.data.ActivityReport
import com.alumnioffice.kengeri.drive.DriveClient
import java.io.IOException

/** Saves activity reports as .docx files in the "Alumni Activity Reports" folder on Google Drive. */
object ReportDrive {
    const val FOLDER = "Alumni Activity Reports"

    fun fileName(r: ActivityReport): String {
        val base = listOf(r.dates, r.title.ifBlank { "Activity report" }).filter { it.isNotBlank() }.joinToString(" - ")
        return base.replace(Regex("[\\\\/:*?\"<>|\\r\\n]+"), " ").replace(Regex("\\s+"), " ").trim().take(120) + ".docx"
    }

    fun link(fileId: String) = "https://drive.google.com/file/d/$fileId/view"

    /** Updates the report's existing Drive file, or creates one. Returns the Drive file id. */
    suspend fun save(token: String, r: ActivityReport, bytes: ByteArray): String {
        val drive = DriveClient(token)
        if (r.driveFileId.isNotBlank()) {
            try { return drive.upload("", fileName(r), bytes, ReportFiles.DOCX_MIME, r.driveFileId).id }
            catch (e: IOException) { /* removed from Drive or not visible to this sign-in: save a new copy */ }
        }
        val folder = drive.findOrCreateFolder(FOLDER)
        return drive.upload(folder, fileName(r), bytes, ReportFiles.DOCX_MIME, null).id
    }

    /** Saves any file (e.g. slides) into the reports folder, replacing a file of the same name. Returns the Drive file id. */
    suspend fun saveFile(token: String, name: String, bytes: ByteArray, mime: String): String {
        val drive = DriveClient(token)
        val folder = drive.findOrCreateFolder(FOLDER)
        return drive.upload(folder, name, bytes, mime, drive.findFile(folder, name)?.id).id
    }

    suspend fun download(token: String, fileId: String): ByteArray = DriveClient(token).download(fileId)
}
