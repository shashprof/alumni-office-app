package com.alumnioffice.kengeri

import com.alumnioffice.kengeri.data.Db
import com.alumnioffice.kengeri.data.Settings
import com.alumnioffice.kengeri.data.Store
import java.io.File

/** Desktop counterpart of the phone app's AppContainer. */
object App {
    val dataDir: File = run {
        val base = System.getenv("APPDATA")?.let { File(it) } ?: File(System.getProperty("user.home"), ".config")
        File(base, "AlumniOffice").apply { mkdirs() }
    }
    val store = Store(dataDir)
    val db = Db(store)
    val settings = Settings(dataDir)
    val flyersDir: File = File(dataDir, "flyers").apply { mkdirs() }
    val reportPhotosDir: File = File(dataDir, "report_photos").apply { mkdirs() }
    val cacheDir: File = File(dataDir, "exports").apply { mkdirs() }
}

val App.container: App get() = this
