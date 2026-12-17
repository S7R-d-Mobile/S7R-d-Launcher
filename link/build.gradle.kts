import java.util.Properties
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// "S7R-d Link": optional add-on that lets the S7R-d launcher show this phone's notifications, SMS and calls on
// the user's PC. Kept separate so the launcher itself never needs those sensitive permissions.
android {
    namespace = "com.s7rd.link"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.s7rd.link"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "1.1"
    }
    val ksFile = rootProject.file("keystore.properties")
    signingConfigs {
        if (ksFile.exists()) create("release") {
            val p = Properties().apply { ksFile.inputStream().use { load(it) } }
            storeFile = file(p.getProperty("storeFile"))
            storePassword = p.getProperty("storePassword")
            keyAlias = p.getProperty("keyAlias")
            keyPassword = p.getProperty("keyPassword")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }
    // "notifs" = notifications + music only (no SMS / call permissions), "full" = everything.
    flavorDimensions += "scope"
    productFlavors {
        create("notifs") { dimension = "scope"; versionNameSuffix = "-notifications"; buildConfigField("boolean", "PHONE", "false") }
        create("full") { dimension = "scope"; buildConfigField("boolean", "PHONE", "true") }
    }
    buildFeatures { buildConfig = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
}
