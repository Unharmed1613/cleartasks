import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

// Machine-specific settings: SDK path, where the upload key and the Play bundles live.
val localProperties = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}

android {
    namespace = "eu.cleartasks.app"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "eu.cleartasks.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 10
        versionName = "1.9"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        getByName("debug") {
            storeFile = rootProject.file("keystore/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        // Upload key for Google Play; Google creates and keeps the app signing key.
        // Key and password are kept outside the repo: uploadSigning.keystoreProperties in local.properties
        // names the file with storeFile (relative to that file), passwords and alias.
        // Without that entry release builds are left unsigned.
        val uploadProps = localProperties.getProperty("uploadSigning.keystoreProperties")?.let { file(it) }
        if (uploadProps != null && uploadProps.exists()) {
            val p = Properties()
            uploadProps.inputStream().use { p.load(it) }
            create("release") {
                storeFile = uploadProps.resolveSibling(p.getProperty("storeFile"))
                storePassword = p.getProperty("storePassword")
                keyAlias = p.getProperty("keyAlias")
                keyPassword = p.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debug")
            // Own package id, so the debug build installs next to a store version.
            applicationIdSuffix = ".debug"
        }
        release {
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        // The release build as R8 leaves it, installable for tests without the release key.
        create("minified") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            applicationIdSuffix = ".debug"
        }
    }

    // MigrationTest reads the older schemas.
    sourceSets.getByName("androidTest").assets.directories.add("$projectDir/schemas")

    // Android reads regular expressions with another library, so the date phrases are tested on both.
    listOf("test", "androidTest").forEach { sourceSets.getByName(it).kotlin.directories.add("src/sharedTest/java") }

    // Same package id as debug, so the same app name.
    sourceSets.getByName("minified").res.directories.add("src/debug/res")

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    androidResources { generateLocaleConfig = true }
}

ksp {
    arg("room.generateKotlin", "true")
    // Schema history in the repo, so later versions can test their migrations against it.
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.remoteviews)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.datastore.preferences)
    implementation(libs.coroutines.android)
    // Only for backups to Google Drive (ADR 0006).
    implementation(libs.play.services.auth)
    // For assistants, from Android 16 on (ADR 0008).
    implementation(libs.androidx.appfunctions)
    ksp(libs.androidx.appfunctions.compiler)

    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
    // Android has it built in; the unit tests run without Android.
    testImplementation(libs.json)

    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.coroutines.test)
    androidTestImplementation(libs.room.testing)
    debugImplementation(libs.compose.ui.test.manifest)
    constraints {
        // room-testing needs this version; tests get the one the tested app has. The release keeps its own.
        debugImplementation(libs.serialization.core)
    }
}

// Copy the Play Store app bundle to playStore.bundleDir from local.properties, else to apk/,
// named with version name and code (cleartasks-1.0-1.aab).
val copyReleaseBundle = tasks.register<Copy>("copyReleaseBundle") {
    from(layout.buildDirectory.dir("outputs/bundle/release")) { include("*.aab") }
    into(localProperties.getProperty("playStore.bundleDir")?.let { file(it) } ?: rootProject.file("apk"))
    rename { "cleartasks-${android.defaultConfig.versionName}-${android.defaultConfig.versionCode}.aab" }
}
tasks.matching { it.name == "bundleRelease" }.configureEach { finalizedBy(copyReleaseBundle) }
