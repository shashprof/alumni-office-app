package com.alumnioffice.kengeri.drive

import android.content.Context
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.tasks.await

/**
 * Google authorization for the Drive "drive.file" scope: the app can only see the
 * files it creates itself (its backup folder), never the rest of the user's Drive.
 * Needs an Android OAuth client in Google Cloud for this package name + signing SHA-1
 * (see docs/SETUP.md). No API key or client secret is embedded in the app.
 */
object DriveAuth {
    const val DRIVE_FILE = "https://www.googleapis.com/auth/drive.file"

    fun request(): AuthorizationRequest =
        AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(DRIVE_FILE))).build()

    /** Starts authorization. If the result hasResolution(), launch its pendingIntent for consent. */
    suspend fun authorize(context: Context): AuthorizationResult =
        Identity.getAuthorizationClient(context).authorize(request()).await()

    /** A token without UI, once the user has granted access. Null if consent is needed again. */
    suspend fun silentToken(context: Context): String? = try {
        val r = authorize(context)
        if (r.hasResolution()) null else r.accessToken
    } catch (e: Exception) {
        null
    }
}
