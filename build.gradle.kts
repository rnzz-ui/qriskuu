plugins {
    id("com.android.application") version "9.5.3" apply false
    // AGP 9 sudah membawa Kotlin bawaan (built-in Kotlin): plugin kotlin-android tidak dipakai lagi.
    // Versi plugin compose & serialization di bawah ini sekaligus menentukan versi Kotlin.
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.4.21" apply false
    id("com.google.gms.google-services") version "4.6.0" apply false
}
