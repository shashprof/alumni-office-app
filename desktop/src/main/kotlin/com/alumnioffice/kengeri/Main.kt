package com.alumnioffice.kengeri

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.School
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.*
import com.alumnioffice.kengeri.platform.Files
import com.alumnioffice.kengeri.ui.AppNav
import com.alumnioffice.kengeri.ui.theme.AlumniTheme

fun main(args: Array<String>) = application {
    val startHidden = "--minimized" in args
    var visible by remember { mutableStateOf(!startHidden) }
    val trayState = rememberTrayState()
    // Placeholder icon: replace with approved artwork (see README).
    val icon = rememberVectorPainter(Icons.Filled.School)

    fun quit() { App.store.flush(); exitApplication() }

    LaunchedEffect(Unit) {
        AutoTasks.start(this) { title, text -> trayState.sendNotification(Notification(title, text, Notification.Type.Info)) }
    }

    if (isTraySupported) Tray(
        icon = icon,
        state = trayState,
        tooltip = "Alumni Office",
        onAction = { visible = true },
        menu = {
            Item("Open Alumni Office", onClick = { visible = true })
            Item("Exit", onClick = { quit() })
        },
    )

    Window(
        onCloseRequest = { if (App.settings.keepInTray && isTraySupported) visible = false else quit() },
        visible = visible,
        title = "Alumni Office · Kengeri Campus",
        icon = icon,
        state = rememberWindowState(width = 1280.dp, height = 820.dp),
    ) {
        LaunchedEffect(Unit) { Files.window = window }
        AlumniTheme { AppNav() }
    }
}
