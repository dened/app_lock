import java.util.Properties
import com.google.firebase.appdistribution.gradle.firebaseAppDistribution

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.firebase.appdistribution)
    alias(libs.plugins.google.services)
    alias(libs.plugins.firebase.crashlytics)
}

fun readReleaseNotesFromChangelog(changelogFile: File, versionName: String): String? {
    if (!changelogFile.exists()) return null
    val lines = changelogFile.readLines()
    val headerRegex = Regex("""^##\s+${Regex.escape(versionName)}(?:\s|$)""")
    val startIndex = lines.indexOfFirst { headerRegex.containsMatchIn(it.trim()) }
    if (startIndex == -1) return null
    val collected = mutableListOf<String>()
    for (i in (startIndex + 1) until lines.size) {
        val line = lines[i]
        if (line.trimStart().startsWith("## ")) break
        collected.add(line)
    }
    return collected.joinToString("\n").trim().takeIf { it.isNotEmpty() }
}

val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) {
        keystorePropertiesFile.inputStream().use { load(it) }
    }
}
val hasReleaseSigning = keystorePropertiesFile.exists() &&
    !keystoreProperties.getProperty("storeFile").isNullOrBlank() &&
    !keystoreProperties.getProperty("storePassword").isNullOrBlank() &&
    !keystoreProperties.getProperty("keyAlias").isNullOrBlank() &&
    !keystoreProperties.getProperty("keyPassword").isNullOrBlank()

val versionPropertiesFile = rootProject.file("version.properties")
val versionProperties = Properties().apply {
    if (versionPropertiesFile.exists()) {
        versionPropertiesFile.inputStream().use { load(it) }
    }
}
val isReleaseBuild = gradle.startParameter.taskNames.any { taskName ->
    val simpleName = taskName.substringAfterLast(':')
    simpleName.equals("assembleRelease", ignoreCase = true) ||
        simpleName.equals("bundleRelease", ignoreCase = true) ||
        simpleName.equals("appDistributionUploadRelease", ignoreCase = true)
}
val skipVersionBump = providers.gradleProperty("skipVersionBump").orNull?.toBoolean() == true
val currentVersionName = versionProperties.getProperty("VERSION_NAME") ?: "1.0.0"
val currentVersionCode = (versionProperties.getProperty("VERSION_CODE")?.toIntOrNull() ?: 1).let { baseCode ->
    if (isReleaseBuild && !skipVersionBump) {
        val nextCode = baseCode + 1
        versionPropertiesFile.writeText(
            "VERSION_CODE=$nextCode\nVERSION_NAME=$currentVersionName\n"
        )
        nextCode
    } else {
        baseCode
    }
}

android {
    namespace = "com.applock.pixel"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.applock.pixel"
        minSdk = 28
        targetSdk = 37
        versionCode = currentVersionCode
        versionName = currentVersionName

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = rootProject.file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".dev"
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
            ndk {
                debugSymbolLevel = "FULL"
            }
            firebaseAppDistribution {
                appId = "1:604097260233:android:597fffdc224eac5e5a7b18"
                artifactType = "APK"
                groups = "personal"
                releaseNotes = providers.gradleProperty("releaseNotes").orNull
                    ?: readReleaseNotesFromChangelog(rootProject.file("CHANGELOG.md"), currentVersionName)
                    ?: "Release ${defaultConfig.versionName} (${defaultConfig.versionCode})"
                val serviceAccountFile = rootProject.file("firebase-service-account.json")
                if (serviceAccountFile.exists()) {
                    serviceCredentialsFile = serviceAccountFile.absolutePath
                }
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.analytics)
    implementation(libs.firebase.auth)
    implementation(libs.firebase.crashlytics)
    implementation(libs.firebase.firestore)

    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)

    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(libs.androidx.uiautomator)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    androidTestImplementation(libs.kotlinx.coroutines.test)
}
