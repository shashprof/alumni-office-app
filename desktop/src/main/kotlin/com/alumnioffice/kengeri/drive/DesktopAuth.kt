package com.alumnioffice.kengeri.drive

import com.alumnioffice.kengeri.App
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.awt.Desktop
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/**
 * Google sign-in for the PC using the standard "installed app" flow: the browser opens
 * Google's sign-in page, Google redirects back to a temporary local address
 * (http://127.0.0.1:<port>), and the app keeps a refresh token in the settings file.
 * Needs an OAuth client of type "Desktop app" (client ID + client secret) — see docs/SETUP.md.
 */
object DesktopAuth {
    private const val SCOPE = "https://www.googleapis.com/auth/drive.file"
    private val http = OkHttpClient()
    private val json = Json { ignoreUnknownKeys = true }
    private var cachedToken: String? = null
    private var expiresAt = 0L

    @Serializable private data class TokenResponse(
        val access_token: String = "", val expires_in: Long = 3600, val refresh_token: String? = null,
        val error: String? = null, val error_description: String? = null,
    )

    private fun b64(bytes: ByteArray) = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    /** Opens the browser for consent; returns an access token. */
    suspend fun signIn(): String = withContext(Dispatchers.IO) {
        val s = App.settings
        require(s.driveClientId.isNotBlank()) { "Enter the Google OAuth client ID first (Settings › Google Drive)" }
        val verifier = b64(ByteArray(48).also { SecureRandom().nextBytes(it) })
        val challenge = b64(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()))
        val state = b64(ByteArray(16).also { SecureRandom().nextBytes(it) })
        val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        val redirect = "http://127.0.0.1:${server.address.port}"
        val result = CompletableDeferred<Map<String, String>>()
        server.createContext("/") { ex ->
            val q = (ex.requestURI.rawQuery ?: "").split("&").filter { it.contains("=") }
                .associate { val (k, v) = it.split("=", limit = 2); k to URLDecoder.decode(v, "UTF-8") }
            val ok = q["code"] != null && q["state"] == state
            val page = if (ok) "<h2>Alumni Office is connected to Google Drive.</h2><p>You can close this tab and return to the app.</p>"
            else "<h2>Sign-in did not complete.</h2><p>${q["error"] ?: "Please try again from the app."}</p>"
            val bytes = "<html><body style='font-family:sans-serif;padding:40px'>$page</body></html>".toByteArray()
            ex.responseHeaders.add("Content-Type", "text/html; charset=utf-8")
            ex.sendResponseHeaders(200, bytes.size.toLong())
            ex.responseBody.use { it.write(bytes) }
            if (q.containsKey("code") || q.containsKey("error")) result.complete(q)
        }
        server.start()
        try {
            val url = "https://accounts.google.com/o/oauth2/v2/auth?client_id=${enc(s.driveClientId.trim())}" +
                "&redirect_uri=${enc(redirect)}&response_type=code&scope=${enc(SCOPE)}" +
                "&code_challenge=$challenge&code_challenge_method=S256&state=$state&access_type=offline&prompt=${enc("select_account consent")}"
            Desktop.getDesktop().browse(URI(url))
            val q = withTimeout(5 * 60_000) { result.await() }
            if (q["state"] != state) throw IOException("Sign-in was not completed (state mismatch)")
            val code = q["code"] ?: throw IOException("Google sign-in failed: ${q["error"]}")
            val t = tokenCall(
                FormBody.Builder()
                    .add("code", code).add("client_id", s.driveClientId.trim()).add("client_secret", s.driveClientSecret.trim())
                    .add("redirect_uri", redirect).add("grant_type", "authorization_code").add("code_verifier", verifier).build()
            )
            t.refresh_token?.let { s.driveRefreshToken = it }
            s.driveAccount = accountEmail(t.access_token) ?: ""
            t.access_token
        } finally {
            server.stop(0)
        }
    }

    /** A valid access token without user interaction, or null if not connected. */
    suspend fun token(): String? = withContext(Dispatchers.IO) {
        val s = App.settings
        cachedToken?.let { if (System.currentTimeMillis() < expiresAt - 60_000) return@withContext it }
        if (s.driveRefreshToken.isBlank()) return@withContext null
        tokenCall(
            FormBody.Builder()
                .add("refresh_token", s.driveRefreshToken).add("client_id", s.driveClientId.trim())
                .add("client_secret", s.driveClientSecret.trim()).add("grant_type", "refresh_token").build()
        ).access_token
    }

    fun signOut() { App.settings.driveRefreshToken = ""; App.settings.driveAccount = ""; cachedToken = null }

    /** The signed-in account's e-mail, shown in Settings. */
    private fun accountEmail(token: String): String? = try {
        val req = Request.Builder().url("https://www.googleapis.com/drive/v3/about?fields=user(emailAddress)")
            .header("Authorization", "Bearer $token").build()
        http.newCall(req).execute().use { r ->
            Regex("\"emailAddress\"\\s*:\\s*\"([^\"]+)\"").find(r.body?.string() ?: "")?.groupValues?.get(1)
        }
    } catch (e: Exception) { null }

    private fun tokenCall(body: FormBody): TokenResponse {
        val req = Request.Builder().url("https://oauth2.googleapis.com/token").post(body).build()
        http.newCall(req).execute().use { r ->
            val t = json.decodeFromString<TokenResponse>(r.body?.string() ?: "{}")
            if (!r.isSuccessful || t.access_token.isBlank()) {
                if (t.error == "invalid_grant") App.settings.driveRefreshToken = ""
                throw IOException("Google token error: ${t.error_description ?: t.error ?: r.code}")
            }
            cachedToken = t.access_token
            expiresAt = System.currentTimeMillis() + t.expires_in * 1000
            return t
        }
    }
}
