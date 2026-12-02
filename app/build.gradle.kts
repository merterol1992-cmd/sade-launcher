plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val buildNo = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()

android {
    namespace = "com.humam.sade"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.humam.sade"
        minSdk = 26
        targetSdk = 34
        versionCode = buildNo
        versionName = "1.0.$buildNo"
    }

    // Sabit imza: her derleme aynı anahtarla imzalanır, böylece güncellemeler
    // eski sürümün üstüne kurulur ve ayarlar silinmez.
    signingConfigs {
        create("sade") {
            storeFile = file("sade.keystore")
            storePassword = "sadesade"
            keyAlias = "sade"
            keyPassword = "sadesade"
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("sade")
        }
        getByName("debug") {
            signingConfig = signingConfigs.getByName("sade")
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
        checkReleaseBuilds = false
    }
}
