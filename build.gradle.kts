plugins {
    // AGP 9.0+ has built-in Kotlin support; org.jetbrains.kotlin.android is
    // no longer applied. org.jetbrains.kotlin.plugin.compose (the Compose
    // compiler) is still required and is what pins the KGP version used.
    id("com.android.application") version "9.5.3" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0" apply false
}
