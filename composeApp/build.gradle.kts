import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// CI passes the full versionCode as appVersionCode: a fixed offset plus the
// workflow run number (+1), and the GitHub release tag is v<that full
// number> (e.g. v100570). Tag and APK versionCode MUST stay identical:
// updaters in pre-offset installs (<= 1.559) reject a downloaded APK whose
// versionCode differs from the release tag, which is exactly what broke
// in-app updates to 1.563/1.568 (tag v568, APK versionCode 100568).
// A bare sequence (< offset) is still accepted and offset here, so local
// and trial builds keep working. If the workflow is ever recreated and run
// numbers reset, raise versionCodeOffset in the workflow and here instead
// of letting versionCode go backwards.
val versionCodeOffset = 100_000
val ciVersionSequence = providers.gradleProperty("appVersionCode").orNull?.toIntOrNull() ?: 1
val appVersionCode = if (ciVersionSequence >= versionCodeOffset) {
    ciVersionSequence
} else {
    versionCodeOffset + ciVersionSequence
}
val appVersionName = providers.gradleProperty("appVersionName").orNull ?: "1.0"

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

kotlin {
    compilerOptions { freeCompilerArgs.add("-Xexpect-actual-classes") }
    androidTarget { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }
    room { schemaDirectory("$projectDir/schemas") }
    sourceSets {
        androidMain.dependencies {
            implementation(libs.jetbrains.compose.ui.tooling.preview)
            implementation(libs.androidx.activity.compose)
            implementation(libs.koin.android)
            implementation(libs.koin.androidx.compose)
            implementation(libs.ktor.client.android)
            implementation(libs.ktor.client.okhttp)
            implementation(libs.bundles.exoplayer)
            implementation(libs.core.splashscreen)
        }
        commonMain.dependencies {
            implementation(libs.jetbrains.compose.runtime)
            implementation(libs.jetbrains.compose.foundation)
            implementation(libs.jetbrains.compose.material3)
            implementation(libs.jetbrains.compose.material.icons.core)
            implementation(libs.jetbrains.compose.ui)
            implementation(libs.jetbrains.compose.components.resources)
            implementation(libs.jetbrains.compose.components.ui.tooling.preview)
            implementation(libs.androidx.lifecycle.viewmodel)
            implementation(libs.androidx.lifecycle.runtime.compose)
            implementation(libs.navigation.compose)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.koin.compose)
            implementation(libs.koin.compose.viewmodel)
            implementation(libs.bundles.ktor)
            implementation(libs.bundles.coil)
            implementation(libs.androidx.room.runtime)
            implementation(libs.sqlite.bundled)
            implementation(libs.kotlinx.datetime)
            api(libs.datastore.preferences)
            api(libs.datastore)
            api(libs.koin.core)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
        androidUnitTest.dependencies {
            implementation(libs.kotlin.test.junit)
        }
    }
}

android {
    namespace = "org.onedroid.radiowave"
    compileSdk = libs.versions.android.compileSdk.get().toInt()
    defaultConfig {
        applicationId = "org.onedroid.radiowave"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = appVersionCode
        versionName = appVersionName
    }
    // Always sign with the persistent keystore restored by android-build.yml.
    // The release build intentionally uses this same existing key so updates
    // install over current installs instead of requiring a reinstall.
    signingConfigs {
        getByName("debug") {
            storeFile = file("${System.getProperty("user.home")}/.android/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }
    packaging { resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" } }
    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            // Same existing key as current installs: do not change this,
            // or Android will refuse to install updates over them.
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }
}

dependencies {
    add("kspAndroid", libs.androidx.room.compiler)
    coreLibraryDesugaring(libs.desugar.jdk.libs)
    debugImplementation(libs.jetbrains.compose.ui.tooling)
}
// Pin the generated resources package: it used to be derived from the old
// template root project name (RadioWave), and renaming the project must not
// silently move the Res class away from its existing imports.
compose.resources {
    packageOfResClass = "radiowave.composeapp.generated.resources"
}
