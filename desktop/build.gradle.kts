import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm") version "2.0.21"
    kotlin("plugin.serialization") version "2.0.21"
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21"
    id("org.jetbrains.compose") version "1.7.3"
}

group = "com.alumnioffice"
version = "1.0.0"

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        freeCompilerArgs.add("-opt-in=androidx.compose.material3.ExperimentalMaterial3Api")
    }
}
java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.sun.mail:javax.mail:1.6.2")
    implementation("com.anthropic:anthropic-java:3.17.0")
    implementation("com.google.zxing:core:3.5.3")
}

compose.desktop {
    application {
        mainClass = "com.alumnioffice.kengeri.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Exe)
            packageName = "AlumniOffice"
            packageVersion = "1.0.0"
            description = "Alumni Office desktop app"
            vendor = "Alumni Office"
            modules("java.sql", "java.naming", "jdk.httpserver", "java.desktop", "jdk.crypto.ec")
            windows {
                menu = true
                menuGroup = "Alumni Office"
                shortcut = true
                perUserInstall = true
                dirChooser = true
                // Keep this id fixed so new versions upgrade the installed app.
                upgradeUuid = "6f1d3a52-8c1e-4a4f-9a51-2f0b6c3d9e71"
            }
        }
    }
}
