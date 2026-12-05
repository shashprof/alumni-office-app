package com.alumnioffice.kengeri.drive

import com.alumnioffice.kengeri.App
import com.alumnioffice.kengeri.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Backup = one zip (data.json + flyer images) in a Drive folder named
 * "Alumni Office Backup". "Sync" downloads the Drive copy, merges it record by
 * record (newest edit wins), then uploads the merged result. A dated snapshot is
 * also kept each day so an older state can be recovered.
 */
class BackupManager(private val context: Any? = null) {
    private val c = App
    private val db = c.db
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    companion object {
        const val FOLDER = "Alumni Office Backup"
        const val LATEST = "alumni_office_latest.zip"
    }

    suspend fun exportData(): BackupData = c.store.data.value.copy(exportedAt = now())

    suspend fun toZip(data: BackupData): ByteArray = withContext(Dispatchers.IO) {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry("data.json"))
            zip.write(json.encodeToString(data).toByteArray())
            zip.closeEntry()
            c.flyersDir.listFiles()?.forEach { f ->
                zip.putNextEntry(ZipEntry("flyers/${f.name}"))
                f.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
        out.toByteArray()
    }

    /** Reads a backup zip; flyer images not already on this phone are extracted. */
    suspend fun fromZip(bytes: ByteArray): BackupData = withContext(Dispatchers.IO) {
        var data: BackupData? = null
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            var e = zip.nextEntry
            while (e != null) {
                when {
                    e.name == "data.json" -> data = json.decodeFromString<BackupData>(zip.readBytes().decodeToString())
                    e.name.startsWith("flyers/") && !e.isDirectory -> {
                        val target = File(c.flyersDir, File(e.name).name) // name only: no path traversal
                        if (!target.exists()) target.outputStream().use { zip.copyTo(it) }
                    }
                }
                e = zip.nextEntry
            }
        }
        data ?: throw IllegalArgumentException("Not an Alumni Office backup file")
    }

    private fun <T> newer(remote: List<T>, local: List<T>, id: (T) -> String, ts: (T) -> Long): List<T> {
        val byId = local.associateBy(id)
        return remote.filter { r -> byId[id(r)]?.let { ts(r) > ts(it) } ?: true }
    }

    /** Merges [remote] into the local data (last edit wins). Returns records changed. */
    suspend fun merge(remote: BackupData): Int {
        var n = 0
        c.store.update { local ->
            fun <T> m(r: List<T>, l: List<T>, id: (T) -> String, ts: (T) -> Long): List<T> =
                newer(r, l, id, ts).also { n += it.size }.let { l.upsert(it, id) }
            local.copy(
                departments = m(remote.departments, local.departments, { it.id }, { it.updatedAt }),
                alumni = m(remote.alumni, local.alumni, { it.id }, { it.updatedAt }),
                funds = m(remote.funds, local.funds, { it.id }, { it.updatedAt }),
                contributions = m(remote.contributions, local.contributions, { it.id }, { it.updatedAt }),
                disbursements = m(remote.disbursements, local.disbursements, { it.id }, { it.updatedAt }),
                events = m(remote.events, local.events, { it.id }, { it.updatedAt }),
                rsvps = m(remote.rsvps, local.rsvps, { it.id }, { it.updatedAt }),
                opportunities = m(remote.opportunities, local.opportunities, { it.id }, { it.updatedAt }),
                news = m(remote.news, local.news, { it.id }, { it.updatedAt }),
                wishLogs = m(remote.wishLogs, local.wishLogs, { it.id }, { it.updatedAt }),
            )
        }
        return n
    }

    private suspend fun uploadAll(drive: DriveClient, folder: String) {
        val zip = toZip(exportData())
        drive.upload(folder, LATEST, zip, "application/zip", drive.findFile(folder, LATEST)?.id)
        val snap = "alumni_office_${LocalDate.now()}.zip"
        drive.upload(folder, snap, zip, "application/zip", drive.findFile(folder, snap)?.id)
    }

    suspend fun backup(token: String): String {
        val drive = DriveClient(token)
        uploadAll(drive, drive.findOrCreateFolder(FOLDER))
        return done("Backed up to Google Drive")
    }

    suspend fun restore(token: String): String {
        val drive = DriveClient(token)
        val folder = drive.findOrCreateFolder(FOLDER)
        val file = drive.findFile(folder, LATEST) ?: return done("No backup found on Drive yet")
        val changed = merge(fromZip(drive.download(file.id)))
        return done("Restored from Drive: $changed records updated")
    }

    suspend fun sync(token: String): String {
        val drive = DriveClient(token)
        val folder = drive.findOrCreateFolder(FOLDER)
        val changed = drive.findFile(folder, LATEST)?.let { merge(fromZip(drive.download(it.id))) } ?: 0
        uploadAll(drive, folder)
        return done("Synced with Drive: $changed records pulled in, local copy uploaded")
    }

    private fun done(msg: String): String {
        c.settings.lastSync = now()
        c.settings.lastSyncMessage = msg
        return msg
    }
}
