import java.util.Properties
import java.net.URI

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("app.cash.paparazzi")
}

val gongmuLocalSecrets = Properties().also { properties ->
    val secretFile = rootProject.file("keystore.properties")
    if (secretFile.exists()) secretFile.inputStream().use { stream -> properties.load(stream) }
}

fun gongmuValue(gradleKey: String, envKey: String): String? =
    ((project.findProperty(gradleKey) as String?) ?: System.getenv(envKey) ?: gongmuLocalSecrets.getProperty(gradleKey))
        ?.trim()
        ?.takeIf { it.isNotEmpty() && !it.startsWith("CHANGE_ME") }

val gongmuApiBaseUrl = gongmuValue("gongmu.apiBaseUrl", "GONGMU_API_BASE_URL") ?: ""

// A release APK must never talk to a cleartext (or otherwise malformed) API
// origin: the bearer token would be exposed on the network. Debug builds keep
// accepting http:// so a local mock server can still be used.
val gongmuReleaseApiBaseUrlProblem: String? = run {
    val raw = gongmuApiBaseUrl
    if (raw.isEmpty()) return@run null
    val uri = try {
        URI(raw)
    } catch (_: Exception) {
        null
    }
    when {
        uri == null -> "gongmu.apiBaseUrl is not a valid URL"
        !uri.scheme.equals("https", ignoreCase = true) ->
            "release builds require gongmu.apiBaseUrl to use https:// (was \"${uri.scheme}\")"
        uri.host.isNullOrBlank() -> "gongmu.apiBaseUrl must include a host"
        uri.rawUserInfo != null || uri.rawQuery != null || uri.rawFragment != null ->
            "gongmu.apiBaseUrl must not contain credentials, a query or a fragment"
        else -> null
    }
}

gradle.taskGraph.whenReady {
    if (gongmuReleaseApiBaseUrlProblem != null && allTasks.any { it.name.contains("Release") }) {
        throw GradleException(
            "Refusing to build a release variant: $gongmuReleaseApiBaseUrlProblem. " +
                "Set an https:// URL or leave gongmu.apiBaseUrl empty for local demo mode.",
        )
    }
}

val releaseStoreFile = gongmuValue("gongmu.release.storeFile", "GONGMU_RELEASE_STORE_FILE")
val releaseStorePassword = gongmuValue("gongmu.release.storePassword", "GONGMU_RELEASE_STORE_PASSWORD")
val releaseKeyAlias = gongmuValue("gongmu.release.keyAlias", "GONGMU_RELEASE_KEY_ALIAS")
val releaseKeyPassword = gongmuValue("gongmu.release.keyPassword", "GONGMU_RELEASE_KEY_PASSWORD")
val hasReleaseKeystore = listOf(releaseStoreFile, releaseStorePassword, releaseKeyAlias, releaseKeyPassword).all { it != null }

android {
    namespace = "com.gongmu.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.gongmu.app"
        minSdk = 26
        targetSdk = 34
        versionCode = 4
        versionName = "0.4.0"
        buildConfigField(
            "String",
            "API_BASE_URL",
            "\"${gongmuApiBaseUrl.replace("\\", "\\\\").replace("\"", "\\\"")}\"",
        )
        vectorDrawables.useSupportLibrary = true
    }

    signingConfigs {
        if (hasReleaseKeystore) {
            create("release") {
                storeFile = rootProject.file(releaseStoreFile!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = if (hasReleaseKeystore) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs += listOf(
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
            "-opt-in=androidx.compose.foundation.layout.ExperimentalLayoutApi",
            "-opt-in=androidx.compose.foundation.ExperimentalFoundationApi",
        )
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.14"
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.testLogging {
                    showStandardStreams = true
                }
                it.systemProperty(
                    "gongmu.screenshot.dir",
                    rootProject.file("artwork/screenshots").absolutePath,
                )
            }
        }
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.02.00"))
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.activity:activity-compose:1.8.2")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended:1.6.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.7.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.7.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.7.0")
    implementation("androidx.navigation:navigation-compose:2.7.7")
    implementation("androidx.media3:media3-exoplayer:1.3.1")
    implementation("androidx.media3:media3-ui:1.3.1")

    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.12.2")
    testImplementation("androidx.test:core:1.5.0")
    testImplementation("androidx.test.ext:junit:1.1.5")
    testImplementation(platform("androidx.compose:compose-bom:2024.02.00"))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("org.hamcrest:hamcrest:2.2")
}
