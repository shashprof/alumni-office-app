package com.alumnioffice.kengeri.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files as NioFiles
import java.nio.file.StandardCopyOption
import java.util.concurrent.Executors

/** Same shape as the phone app's backup, so the PC and phones share one Drive backup. */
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

val SEED_DEPARTMENTS = listOf(
    Department("dept-cse", "Computer Science & Engineering", "School of Engineering & Technology", 0),
    Department("dept-aiml", "Artificial Intelligence & Machine Learning", "School of Engineering & Technology", 0),
    Department("dept-ece", "Electronics & Communication Engineering", "School of Engineering & Technology", 0),
    Department("dept-eee", "Electrical & Electronics Engineering", "School of Engineering & Technology", 0),
    Department("dept-mech", "Mechanical & Automobile Engineering", "School of Engineering & Technology", 0),
    Department("dept-civil", "Civil Engineering", "School of Engineering & Technology", 0),
    Department("dept-sh", "Sciences & Humanities", "School of Engineering & Technology", 0),
    Department("dept-bm", "Business & Management", "School of Business & Management", 0),
    Department("dept-arch", "Architecture", "School of Architecture", 0),
    Department("dept-psy", "Psychology", "School of Psychological Sciences", 0),
    Department("dept-other", "Other", "", 0),
)

/**
 * The whole database lives in memory and is saved as JSON in the user's profile
 * (%APPDATA%\AlumniOffice\data.json). A college alumni list of tens of thousands of
 * records is still only a few MB, so this stays fast and simple.
 */
class Store(private val dir: File) {
    private val file = File(dir, "data.json")
    val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val writer = Executors.newSingleThreadExecutor { r -> Thread(r, "store-writer").apply { isDaemon = false } }
    private val _data = MutableStateFlow(load())
    val data: StateFlow<BackupData> = _data

    private fun load(): BackupData {
        val d = try {
            if (file.exists()) json.decodeFromString<BackupData>(file.readText()) else BackupData()
        } catch (e: Exception) {
            // Keep the unreadable file aside rather than overwrite it.
            file.copyTo(File(dir, "data-unreadable-${System.currentTimeMillis()}.json"), overwrite = true)
            BackupData()
        }
        return if (d.departments.isEmpty()) d.copy(departments = SEED_DEPARTMENTS) else d
    }

    @Synchronized
    fun update(fn: (BackupData) -> BackupData) {
        val next = fn(_data.value)
        _data.value = next
        writer.execute { save(next) }
    }

    private fun save(d: BackupData) {
        val tmp = File(dir, "data.json.tmp")
        tmp.writeText(json.encodeToString(BackupData.serializer(), d))
        NioFiles.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }

    fun flush() { writer.shutdown(); writer.awaitTermination(10, java.util.concurrent.TimeUnit.SECONDS) }

    fun <R> observe(fn: (BackupData) -> R): Flow<R> = data.map(fn).distinctUntilChanged()
}

/** Replaces the item with the same id (keeping its position) or appends it. */
fun <T> List<T>.upsert(items: List<T>, id: (T) -> String): List<T> {
    if (items.isEmpty()) return this
    val byId = items.associateBy(id)
    val seen = HashSet<String>()
    val out = map { old -> byId[id(old)]?.also { seen.add(id(old)) } ?: old }.toMutableList()
    items.forEach { if (id(it) !in seen) { out.add(it); seen.add(id(it)) } }
    return out
}
