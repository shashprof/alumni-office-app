package com.alumnioffice.kengeri.drive

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Minimal Google Drive v3 REST client (folder lookup, upload, download). */
class DriveClient(private val token: String) {

    @Serializable data class DFile(val id: String, val name: String = "", val modifiedTime: String? = null, val size: String? = null, val parents: List<String> = emptyList())
    @Serializable private data class DList(val files: List<DFile> = emptyList())

    private val http = OkHttpClient.Builder().readTimeout(120, TimeUnit.SECONDS).writeTimeout(120, TimeUnit.SECONDS).build()
    private val json = Json { ignoreUnknownKeys = true }
    private val base = "https://www.googleapis.com/drive/v3/files"
    private val upload = "https://www.googleapis.com/upload/drive/v3/files"
    private val fields = "id,name,modifiedTime,size,parents"

    private fun auth(b: Request.Builder) = b.header("Authorization", "Bearer $token")

    private fun Response.bodyOrThrow(): String {
        val text = body?.string() ?: ""
        if (!isSuccessful) throw IOException("Drive error $code: ${text.take(300)}")
        return text
    }

    private suspend fun list(q: String): List<DFile> = withContext(Dispatchers.IO) {
        val url = base.toHttpUrl().newBuilder()
            .addQueryParameter("q", q)
            .addQueryParameter("spaces", "drive")
            .addQueryParameter("orderBy", "modifiedTime desc")
            .addQueryParameter("fields", "files($fields)")
            .build()
        http.newCall(auth(Request.Builder().url(url)).build()).execute().use {
            json.decodeFromString<DList>(it.bodyOrThrow()).files
        }
    }

    private fun esc(s: String) = s.replace("\\", "\\\\").replace("'", "\\'")

    suspend fun findOrCreateFolder(name: String): String {
        list("name = '${esc(name)}' and mimeType = 'application/vnd.google-apps.folder' and trashed = false")
            .firstOrNull()?.let { return it.id }
        return withContext(Dispatchers.IO) {
            val meta = """{"name":"${name.replace("\"", "")}","mimeType":"application/vnd.google-apps.folder"}"""
            val req = auth(Request.Builder().url("$base?fields=$fields"))
                .post(meta.toRequestBody("application/json; charset=utf-8".toMediaType())).build()
            http.newCall(req).execute().use { json.decodeFromString<DFile>(it.bodyOrThrow()).id }
        }
    }

    suspend fun findFile(folderId: String, name: String): DFile? =
        list("'${esc(folderId)}' in parents and name = '${esc(name)}' and trashed = false").firstOrNull()

    /** All non-trashed files with this name that the app can see, newest first. */
    suspend fun findAllByName(name: String): List<DFile> = list("name = '${esc(name)}' and trashed = false")

    suspend fun listFolder(folderId: String): List<DFile> =
        list("'${esc(folderId)}' in parents and trashed = false")

    suspend fun download(fileId: String): ByteArray = withContext(Dispatchers.IO) {
        val req = auth(Request.Builder().url("$base/$fileId?alt=media")).build()
        http.newCall(req).execute().use {
            if (!it.isSuccessful) throw IOException("Drive download error ${it.code}")
            it.body!!.bytes()
        }
    }

    /** Creates the file, or overwrites its content when [existingId] is given. */
    suspend fun upload(folderId: String, name: String, bytes: ByteArray, mime: String, existingId: String?): DFile =
        withContext(Dispatchers.IO) {
            val media = bytes.toRequestBody(mime.toMediaType())
            val req = if (existingId != null) {
                auth(Request.Builder().url("$upload/$existingId?uploadType=media&fields=$fields")).patch(media).build()
            } else {
                val meta = """{"name":"${name.replace("\"", "")}","parents":["$folderId"]}"""
                val body = MultipartBody.Builder().setType("multipart/related".toMediaType())
                    .addPart(meta.toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .addPart(media)
                    .build()
                auth(Request.Builder().url("$upload?uploadType=multipart&fields=$fields")).post(body).build()
            }
            http.newCall(req).execute().use { json.decodeFromString<DFile>(it.bodyOrThrow()) }
        }
}
