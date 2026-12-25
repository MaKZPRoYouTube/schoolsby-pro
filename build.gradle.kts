plugins {
    id("com.android.application") version "9.1.0" apply false
    // AGP 9+ provides built-in Kotlin; the kotlin-android plugin is neither needed nor allowed.
    // The Compose compiler plugin version selects the built-in Kotlin version (2.3.10);
    // KSP 2.3.x supports built-in Kotlin (KSP issue #2615, fixed in KSP 2.3.1).
    id("org.jetbrains.kotlin.plugin.compose") version "2.3.10" apply false
    id("com.google.devtools.ksp") version "2.3.16" apply false
}
