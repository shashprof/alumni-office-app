package com.alumnioffice.kengeri.platform

import androidx.compose.foundation.Image
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.alumnioffice.kengeri.App
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

/* Small desktop stand-ins for the Android APIs the shared screens use. */

object LocalContext { val current: App get() = App }

@Composable
fun <T> Flow<T>.collectAsStateWithLifecycle(initial: T): State<T> = collectAsState(initial)

/** String-route navigation, same calls as the Android screens make. */
class NavHostController {
    val stack = mutableStateListOf("home")
    val current: String get() = stack.last()
    fun navigate(route: String) { stack.add(route) }
    fun popBackStack(): Boolean { if (stack.size > 1) { stack.removeAt(stack.lastIndex); return true }; return false }
    fun goTab(route: String) { stack.clear(); stack.add(route) }
}

/** Loads an image file (or File) for display. */
@Composable
fun AsyncImage(model: Any?, contentDescription: String?, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Fit) {
    val file = model as? File
    val bmp by produceState<ImageBitmap?>(null, file?.path, file?.lastModified()) {
        value = withContext(Dispatchers.IO) {
            try { file?.readBytes()?.let { org.jetbrains.skia.Image.makeFromEncoded(it).toComposeImageBitmap() } } catch (e: Exception) { null }
        }
    }
    bmp?.let { Image(it, contentDescription, modifier, contentScale = contentScale) }
}

object Files {
    var window: Frame? = null

    fun open(title: String = "Open", extensions: List<String> = emptyList()): File? {
        val d = FileDialog(window, title, FileDialog.LOAD)
        if (extensions.isNotEmpty()) {
            d.setFilenameFilter { _, name -> extensions.any { name.lowercase().endsWith(".$it") } }
            d.file = extensions.joinToString(";") { "*.$it" } // Windows uses this as the filter
        }
        d.isVisible = true
        return d.file?.let { File(d.directory, it) }
    }

    fun openMultiple(title: String, extensions: List<String>): List<File> {
        val d = FileDialog(window, title, FileDialog.LOAD)
        d.isMultipleMode = true
        d.setFilenameFilter { _, name -> extensions.any { name.lowercase().endsWith(".$it") } }
        d.file = extensions.joinToString(";") { "*.$it" }
        d.isVisible = true
        return d.files.toList()
    }

    fun save(defaultName: String, title: String = "Save as"): File? {
        val d = FileDialog(window, title, FileDialog.SAVE)
        d.file = defaultName
        d.isVisible = true
        return d.file?.let { File(d.directory, it) }
    }
}

class FileLauncher(private val save: Boolean, private val cb: State<(File?) -> Unit>) {
    /** Android passes MIME types or a file name; here a String is the suggested save name,
     *  an Array of extensions filters the open dialog. */
    fun launch(arg: Any?) {
        val f = if (save) Files.save(arg as? String ?: "export") else {
            val exts = (arg as? Array<*>)?.mapNotNull { a ->
                when (a) {
                    "text/*", "application/csv", "application/vnd.ms-excel" -> "csv"
                    "application/zip", "application/octet-stream" -> "zip"
                    is String -> if (a.contains('/')) null else a
                    else -> null
                }
            }?.distinct() ?: emptyList()
            Files.open(extensions = exts)
        }
        cb.value(f)
    }
}

@Composable
fun rememberOpenFile(cb: (File?) -> Unit): FileLauncher {
    val s = rememberUpdatedState(cb)
    return remember { FileLauncher(false, s) }
}

@Composable
fun rememberSaveFile(cb: (File?) -> Unit): FileLauncher {
    val s = rememberUpdatedState(cb)
    return remember { FileLauncher(true, s) }
}
