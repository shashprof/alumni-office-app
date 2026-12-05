package com.alumnioffice.kengeri.drive

import android.content.Context
import com.alumnioffice.kengeri.container
import com.alumnioffice.kengeri.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@Serializable
data class BackupData(
    val version: Int = 1,
    val exportedAt: Long = now(),
    val departments: List<Department> = emptyList(),
    val alumni: List<Alumni> = emptyList(),
    val funds: List<EndowmentFund> = emptyList(),
    val contributions: List<Contribution> = emptyList(),
    val disbursements: List<Disbursement> = emptyList(),
    val events: List<AlumniEvent> = emptyList(),
    val rsvps: List<Rsvp> = emptyList(),
    val opportunities: List<Opportunity> = emptyList(),
    val news: List<NewsPost> = emptyList(),
    val wishLogs: List<WishLog> = emptyList(),
    val reports: List<ActivityReport> = emptyList(),
    val eventItems: List<EventItem> = emptyList(),
    val writtenBy: String = "",
)

/**
 * Backup = one zip (data.json + flyer images) in a Drive folder named
 * "Alumni Office Backup". "Sync" downloads the Drive copy, merges it record by
 * record (newest edit wins), then uploads the merged result. A dated snapshot is
 * also kept each day so an older state can be recovered.
 */
class BackupManager(private val context: Context) {
    private val c = context.container
    private val db = c.db
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    companion object {
        const val FOLDER = "Alumni Office Backup"
        const val LATEST = "alumni_office_latest.zip"
        val DEVICE = "Android phone ("+android.os.Build.MODEL+")"
    }

    suspend fun exportData() = BackupData(
        departments = db.departments().all(),
        alumni = db.alumni().all(),
        funds = db.funds().allFunds(),
        contributions = db.funds().allContributions(),
        disbursements = db.funds().allDisbursements(),
        events = db.events().all(),
        rsvps = db.events().allRsvps(),
        opportunities = db.community().allOpportunities(),
        news = db.community().allNews(),
        wishLogs = db.wishes().all(),
        reports = db.reports().all(),
        eventItems = db.eventItems().all(),
    )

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
            c.alumniPhotosDir.listFiles()?.filter { it.isFile }?.forEach { f ->
                zip.putNextEntry(ZipEntry("alumniphotos/${f.name}"))
                f.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
            c.eventFilesDir.listFiles()?.filter { it.isFile && it.length() <= 25L * 1024 * 1024 }?.forEach { f ->
                zip.putNextEntry(ZipEntry("eventfiles/${f.name}"))
                f.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
            c.reportPhotosDir.listFiles()?.forEach { f ->
                zip.putNextEntry(ZipEntry("reportphotos/${f.name}"))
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
                    e.name.startsWith("alumniphotos/") && !e.isDirectory -> {
                        val target = File(c.alumniPhotosDir, File(e.name).name)
                        if (!target.exists()) target.outputStream().use { zip.copyTo(it) }
                    }
                    e.name.startsWith("eventfiles/") && !e.isDirectory -> {
                        val target = File(c.eventFilesDir, File(e.name).name)
                        if (!target.exists()) target.outputStream().use { zip.copyTo(it) }
                    }
                    e.name.startsWith("reportphotos/") && !e.isDirectory -> {
                        val target = File(c.reportPhotosDir, File(e.name).name)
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

    /** Merges [remote] into the local database (last edit wins). Returns records changed. */
    suspend fun merge(remote: BackupData): Int {
        val local = exportData()
        var n = 0
        newer(remote.departments, local.departments, { it.id }, { it.updatedAt }).also { n += it.size; db.departments().upsertAll(it) }
        newer(remote.alumni, local.alumni, { it.id }, { it.updatedAt }).also { n += it.size; db.alumni().upsertAll(it) }
        newer(remote.funds, local.funds, { it.id }, { it.updatedAt }).also { n += it.size; db.funds().upsertFunds(it) }
        newer(remote.contributions, local.contributions, { it.id }, { it.updatedAt }).also { n += it.size; db.funds().upsertContributions(it) }
        newer(remote.disbursements, local.disbursements, { it.id }, { it.updatedAt }).also { n += it.size; db.funds().upsertDisbursements(it) }
        newer(remote.events, local.events, { it.id }, { it.updatedAt }).also { n += it.size; db.events().upsertAll(it) }
        newer(remote.rsvps, local.rsvps, { it.id }, { it.updatedAt }).also { n += it.size; db.events().upsertRsvps(it) }
        newer(remote.opportunities, local.opportunities, { it.id }, { it.updatedAt }).also { n += it.size; db.community().upsertOpportunities(it) }
        newer(remote.news, local.news, { it.id }, { it.updatedAt }).also { n += it.size; db.community().upsertNewsAll(it) }
        newer(remote.wishLogs, local.wishLogs, { it.id }, { it.updatedAt }).also { n += it.size; db.wishes().upsertAll(it) }
        newer(remote.reports, local.reports, { it.id }, { it.updatedAt }).also { n += it.size; db.reports().upsertAll(it) }
        newer(remote.eventItems, local.eventItems, { it.id }, { it.updatedAt }).also { n += it.size; db.eventItems().upsertAll(it) }
        return n
    }

    private suspend fun uploadAll(drive: DriveClient, folder: String, existingLatestId: String?) {
        val zip = toZip(exportData().copy(writtenBy = DEVICE))
        drive.upload(folder, LATEST, zip, "application/zip", existingLatestId)
        val snap = "alumni_office_${LocalDate.now()}.zip"
        drive.upload(folder, snap, zip, "application/zip", drive.findFile(folder, snap)?.id)
    }

    /** Every copy of the backup this sign-in can see (normally one; more if two devices each started their own). */
    private suspend fun remoteCopies(drive: DriveClient) = drive.findAllByName(LATEST)

    private suspend fun mergeAll(drive: DriveClient, copies: List<DriveClient.DFile>): Pair<Int, List<String>> {
        var changed = 0
        val seen = mutableListOf<String>()
        for (f in copies) {
            val data = fromZip(drive.download(f.id))
            changed += merge(data)
            seen += (data.writtenBy.ifBlank { "a device" }) + " (" + (f.modifiedTime ?: "").take(16).replace('T', ' ') + " UTC)"
        }
        return changed to seen
    }

    private fun describe(seen: List<String>) =
        if (seen.isEmpty()) "No backup from another device is visible on Drive yet"
        else "Found ${seen.size} backup cop${if (seen.size == 1) "y" else "ies"} on Drive, last saved by " + seen.joinToString("; ")

    suspend fun backup(token: String): String {
        val drive = DriveClient(token)
        val copies = remoteCopies(drive)
        val target = copies.firstOrNull()
        val folder = target?.parents?.firstOrNull() ?: drive.findOrCreateFolder(FOLDER)
        uploadAll(drive, folder, target?.id)
        return done("Backed up to Google Drive")
    }

    suspend fun restore(token: String): String {
        val drive = DriveClient(token)
        val copies = remoteCopies(drive)
        if (copies.isEmpty()) return done("No backup found on Drive. If another device has backed up, see 'Sync troubleshooting' in docs/SETUP.md")
        val (changed, seen) = mergeAll(drive, copies)
        return done("Restored: $changed records updated. ${describe(seen)}")
    }

    suspend fun sync(token: String): String {
        val drive = DriveClient(token)
        val copies = remoteCopies(drive)
        val (changed, seen) = mergeAll(drive, copies)
        val target = copies.firstOrNull()
        val folder = target?.parents?.firstOrNull() ?: drive.findOrCreateFolder(FOLDER)
        uploadAll(drive, folder, target?.id)
        return done("Synced: $changed records pulled in. ${describe(seen)}")
    }

    private fun done(msg: String): String {
        c.settings.lastSync = now()
        c.settings.lastSyncMessage = msg
        return msg
    }
}
