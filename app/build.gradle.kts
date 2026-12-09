import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.roborazzi)
}

// Tagged CI builds (v1.2.3) take the version from the tag and derive versionCode = major*10000 + minor*100 + patch
// (v1.0.0 -> 10000), so codes rise with the version. Untagged CI builds use the run number; local builds use 1.
val tagName: String? = System.getenv("GITHUB_REF_NAME")?.takeIf { Regex("v\\d+\\.\\d+\\.\\d+.*").matches(it) }
val appVersionName: String = tagName?.removePrefix("v") ?: "1.0.0"
val appVersionCode: Int = tagName
    ?.removePrefix("v")?.substringBefore('-')?.split('.')?.map { it.toInt() }
    ?.let { (major, minor, patch) -> major * 10_000 + minor * 100 + patch }
    ?: System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull()
    ?: 1

val msClientId: String = (providers.gradleProperty("MS_CLIENT_ID").orNull ?: System.getenv("MS_CLIENT_ID") ?: "")
    .trim().filter { it.isLetterOrDigit() || it == '-' }
// Web OAuth client ID for "Sign in with Google" (see docs/setup.md). Never committed:
// taken from the environment, a Gradle property, or local.properties. Empty = sign-in shows "not configured".
val googleWebClientId: String = (
    System.getenv("GOOGLE_WEB_CLIENT_ID")
        ?: providers.gradleProperty("GOOGLE_WEB_CLIENT_ID").orNull
        ?: rootProject.file("local.properties").takeIf { it.exists() }?.let { f ->
            Properties().apply { f.inputStream().use { load(it) } }.getProperty("GOOGLE_WEB_CLIENT_ID")
        }
        ?: ""
    ).trim().replace("\\", "").replace("\"", "")

// Release signing comes only from environment variables (GitHub Actions secrets).
val releaseKeystore: String? = System.getenv("RELEASE_KEYSTORE_PATH")

android {
    namespace = "io.github.ghostedlol.ultilauncher"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "io.github.ghostedlol.ultilauncher"
        // Azure app (client) ID for Microsoft sign-in. Empty = the feature shows "not configured".
        // Set with -PMS_CLIENT_ID=... (gradle.properties) or the MS_CLIENT_ID environment variable.
        buildConfigField("String", "MS_CLIENT_ID", "\"${msClientId}\"")
        minSdk = 31
        targetSdk = 37
        versionCode = appVersionCode
        versionName = appVersionName
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"$googleWebClientId\"")
    }

    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = System.getenv("RELEASE_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("RELEASE_KEY_ALIAS")
                keyPassword = System.getenv("RELEASE_KEY_PASSWORD")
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
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (releaseKeystore != null) signingConfig = signingConfigs.getByName("release")
        }
        // Release speed for everyday testing: R8-optimised and not debuggable (debug builds
        // run Compose far slower). Installs next to the debug app; signed with the release
        // key when CI has it, otherwise the debug key.
        create("preview") {
            initWith(getByName("release"))
            applicationIdSuffix = ".preview"
            versionNameSuffix = "-preview"
            matchingFallbacks += listOf("release")
            signingConfig = signingConfigs.getByName(if (releaseKeystore != null) "release" else "debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
        aidl = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }

    lint {
        abortOnError = true
        checkDependencies = true
        // New library versions appear weekly; don't fail CI on them.
        disable += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion")
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.webkit)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.fragment)
    implementation(libs.play.services.code.scanner)
    // Optional: lets the launcher switch off Android's own shade, recents and navigation bar (needs Shizuku running).
    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.ui.text.google.fonts)
    implementation(libs.compose.material3)
    debugImplementation(libs.compose.ui.tooling)

    // MSAL's Surface Duo helper only exists on a Microsoft-hosted feed and isn't needed on phones.
    implementation(libs.msal) { exclude(group = "com.microsoft.device.display") }
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)
    implementation(libs.googleid)
    implementation(libs.play.services.auth)

    implementation(libs.hilt.android)

    ksp(libs.hilt.compiler)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.org.json)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
}
