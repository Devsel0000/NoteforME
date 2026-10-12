plugins {
    id("com.android.application") version "9.4.1" apply false
    // AGP 9 has Kotlin built in (2.2.10); this only bumps it to the version the Compose BOM is built with
    id("org.jetbrains.kotlin.android") version "2.4.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
}
