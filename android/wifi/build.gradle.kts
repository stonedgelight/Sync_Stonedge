plugins {
    id("com.android.application")
}

// Gestor Wi-Fi (Android): prioridades de redes Wi-Fi, irmão do GestorWiFi do Windows.
// targetSdk 28 de propósito: no Android 10+ só as apps com targetSdk <= 28 podem criar redes e trocar de rede
// (developer.android.com/about/versions/10/privacy/changes). Por isso esta app não vai para a Play Store.
android {
    namespace = "pt.andrecarmo.gestorwifi"
    compileSdk = 34

    defaultConfig {
        applicationId = "pt.andrecarmo.gestorwifi"
        minSdk = 21
        @Suppress("ExpiredTargetSdkVersion")
        targetSdk = 28
        versionCode = (System.getenv("VERSION_CODE") ?: "1").toInt()
        versionName = System.getenv("WIFI_VERSION_NAME") ?: "0.1.0-dev"
    }

    signingConfigs {
        create("shared") {
            val custom = System.getenv("SIGNING_STORE_FILE")
            storeFile = if (custom != null) file(custom) else rootProject.file("keystore/sync_stonedge_debug.jks")
            storePassword = System.getenv("SIGNING_STORE_PASSWORD") ?: "syncstonedge"
            keyAlias = System.getenv("SIGNING_KEY_ALIAS") ?: "syncstonedge"
            keyPassword = System.getenv("SIGNING_KEY_PASSWORD") ?: "syncstonedge"
        }
    }

    buildTypes {
        getByName("debug") { signingConfig = signingConfigs.getByName("shared") }
        getByName("release") {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("shared")
        }
    }

    buildFeatures { buildConfig = true }

    lint {
        checkReleaseBuilds = false
        abortOnError = false
        disable += setOf("ExpiredTargetSdkVersion", "OldTargetApi")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
