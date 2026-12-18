import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val catalogUrl: String = providers.gradleProperty("catalogUrl")
    .getOrElse("https://mappscreen.com/launcher/api/v1/templates")

// GitHub repository whose Releases the app updates itself from (docs/UPDATES.md). Empty = no self-update.
val updateRepo: String = providers.gradleProperty("updateRepo").getOrElse("engancha2/GoogleTV-Launcher")

// Release signing: create keystore.properties (not in git) with storeFile, storePassword, keyAlias, keyPassword.
val keystoreFile = rootProject.file("keystore.properties")
val keystore = Properties().apply { if (keystoreFile.isFile) keystoreFile.inputStream().use { load(it) } }

// Version: tools/release.ps1 raises it on every release.
val versionProps = Properties().apply { rootProject.file("version.properties").inputStream().use { load(it) } }

android {
    namespace = "com.mappscreen.tvlauncher"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.mappscreen.tvlauncher"
        minSdk = 22
        targetSdk = 35
        versionCode = versionProps.getProperty("versionCode").toInt()
        versionName = versionProps.getProperty("versionName")
        buildConfigField("String", "CATALOG_URL", "\"$catalogUrl\"")
        buildConfigField("String", "UPDATE_REPO", "\"$updateRepo\"")
        buildConfigField("int", "TEMPLATE_FORMAT", "1")
    }

    buildFeatures {
        buildConfig = true
    }

    // Where the app is installed from. "github": APK on GitHub Releases (ADB or a browser), updates
    // itself (docs/UPDATES.md). "play": Google Play bundle, TVs only, no self-update (docs/PLAY_STORE.md).
    flavorDimensions += "store"
    productFlavors {
        create("github") {
            dimension = "store"
        }
        create("play") {
            dimension = "store"
            buildConfigField("String", "UPDATE_REPO", "\"\"")
            // Play's automatic protection (installer check) needs API 24+; every Google TV is newer.
            minSdk = 24
        }
    }

    signingConfigs {
        if (keystoreFile.isFile) {
            create("release") {
                storeFile = rootProject.file(keystore.getProperty("storeFile"))
                storePassword = keystore.getProperty("storePassword")
                keyAlias = keystore.getProperty("keyAlias")
                keyPassword = keystore.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            if (keystoreFile.isFile) signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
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
    }
    lint {
        abortOnError = false
    }
    testOptions {
        // Android classes return defaults in plain JVM tests; org.json comes from the real library below.
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    testImplementation("com.google.zxing:core:3.5.3")
}
