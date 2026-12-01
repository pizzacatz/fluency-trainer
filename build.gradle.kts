// Root build file. Only the Android Gradle Plugin is needed: AGP 9 compiles Kotlin itself
// (built-in Kotlin), so no separate kotlin-android plugin is applied.
plugins {
    id("com.android.application") version "9.5.3" apply false
}
