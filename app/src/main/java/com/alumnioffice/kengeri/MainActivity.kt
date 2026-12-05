package com.alumnioffice.kengeri

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import com.alumnioffice.kengeri.ui.AppNav
import com.alumnioffice.kengeri.ui.theme.AlumniTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 33) {
            registerForActivityResult(ActivityResultContracts.RequestPermission()) {}
                .launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        val startTab = intent?.getStringExtra(EXTRA_TAB)
        setContent { AlumniTheme { AppNav(startTab) } }
    }

    companion object { const val EXTRA_TAB = "tab" }
}
