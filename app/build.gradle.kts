import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

/**
 * Release signing is intentionally decoupled from the repository.
 *
 * Preferred source (local builds): `keystore.properties` in the repository root:
 *
 *   storeFile=keystore/scholar-release.jks
 *   storePassword=...
 *   keyAlias=scholar
 *   keyPassword=...
 *
 * CI falls back to environment variables:
 *   RELEASE_STORE_FILE, RELEASE_STORE_PASSWORD, RELEASE_KEY_ALIAS, RELEASE_KEY_PASSWORD
 *
 * Neither the keystore nor its passwords are committed. A release build without
 * signing material fails on purpose — shipping an unsigned or debug-signed APK
 * breaks update compatibility for every installed copy.
 */
val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.isFile) {
        keystorePropertiesFile.inputStream().use { load(it) }
    }
}

fun signingValue(property: String, environment: String): String? =
    keystoreProperties.getProperty(property)?.takeIf { it.isNotBlank() }
        ?: System.getenv(environment)?.takeIf { it.isNotBlank() }

val releaseStoreFile = signingValue("storeFile", "RELEASE_STORE_FILE")
val releaseStorePassword = signingValue("storePassword", "RELEASE_STORE_PASSWORD")
val releaseKeyAlias = signingValue("keyAlias", "RELEASE_KEY_ALIAS")
val releaseKeyPassword = signingValue("keyPassword", "RELEASE_KEY_PASSWORD")

val hasReleaseSigning = listOf(
    releaseStoreFile,
    releaseStorePassword,
    releaseKeyAlias,
    releaseKeyPassword
).all { !it.isNullOrBlank() } && rootProject.file(releaseStoreFile!!).isFile

android {
    namespace = "by.schoolbypro"
    compileSdk = 35

    defaultConfig {
        applicationId = "by.schoolbypro"
        minSdk = 33 // Android 13
        targetSdk = 35
        versionCode = 24
        versionName = "1.0.0-beta23"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        // No custom debug config: AGP manages ~/.android/debug.keystore itself,
        // so `assembleDebug` also works from a clean checkout and in CI.
        if (hasReleaseSigning) {
            create("release") {
                storeFile = rootProject.file(releaseStoreFile!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
                enableV1Signing = true
                enableV2Signing = true
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
    }

    sourceSets {
        // Schema JSON files are used by Room migration tests.
        getByName("androidTest").assets.srcDir("$projectDir/schemas")
    }

    bundle {
        // The app ships every locale in one APK and lets users switch language in-app;
        // language splits would break the in-app override for Play downloads.
        language {
            enableSplit = false
        }
    }

    lint {
        checkReleaseBuilds = true
        abortOnError = true
        // Warnings are tracked in the report; only errors gate the build for now.
        warningsAsErrors = false
    }
}

// Fail early and with an actionable message when a release artifact is requested
// without signing material, instead of silently producing an unsigned APK.
// A dedicated task (no outputs) always runs, even when packaging is up-to-date.
val verifyReleaseSigning = tasks.register("verifyReleaseSigning") {
    group = "verification"
    description = "Checks that release signing material is configured."
    doLast {
        if (!hasReleaseSigning) {
            throw GradleException(
                """
                Release signing is not configured.

                Create `keystore.properties` in the repository root:
                  storeFile=keystore/scholar-release.jks
                  storePassword=<password>
                  keyAlias=scholar
                  keyPassword=<password>

                …or provide RELEASE_STORE_FILE / RELEASE_STORE_PASSWORD /
                RELEASE_KEY_ALIAS / RELEASE_KEY_PASSWORD environment variables.
                See docs/RELEASING.md for details.
                """.trimIndent()
            )
        }
    }
}

tasks.matching {
    it.name in setOf("assembleRelease", "bundleRelease", "packageRelease")
}.configureEach {
    dependsOn(verifyReleaseSigning)
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")

    // Jetpack Compose
    val composeBom = platform("androidx.compose:compose-bom:2024.10.00")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    // Coroutines
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    // Liquid Glass backdrop blur (iOS 26/27 style). Haze 1.1.x targets Compose 1.7,
    // matching this project's BOM; newer majors require a Compose/Kotlin upgrade.
    implementation("dev.chrisbanes.haze:haze:1.1.1")

    // Network & HTML Parsing
    implementation("org.jsoup:jsoup:1.18.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    // Offline-First Room Database
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    // Background Sync
    implementation("androidx.work:work-runtime-ktx:2.9.1")

    // Security & Encrypted Credentials
    implementation("androidx.security:security-crypto:1.1.0")

    testImplementation("junit:junit:4.13.2")
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

