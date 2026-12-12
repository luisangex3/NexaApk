plugins {
    id("com.android.application") version "9.3.1" apply false
    // AGP 9 includes Kotlin support. The Compose compiler plugin pins KGP 2.5.0.
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0" apply false
}
