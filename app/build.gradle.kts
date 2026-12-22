plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val buildNo = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()

// Sürüm: 1.0 deneme sürümü 61. derlemeyle başladı; 1.1 171. derlemeyle (tempo, gece, molalar, testler). Sonraki her derleme 1.1.1, 1.1.2 …
// Yeni ana sürümde MAJOR/MINOR ve BASE güncellenir. 1.2: ilk üretim (Play) sürümü, 239. derleme.
val verMajorMinor = "1.2"
val verBase = 239
val verPatch = buildNo - verBase
val verName = if (verPatch <= 0) verMajorMinor else "$verMajorMinor.$verPatch"

android {
    namespace = "com.humam.sade"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.humam.sade"
        minSdk = 26
        targetSdk = 36
        versionCode = buildNo
        versionName = verName
    }

    // Sabit imza: her derleme aynı anahtarla imzalanır, böylece güncellemeler
    // eski sürümün üstüne kurulur ve ayarlar silinmez.
    // Anahtar ve şifreler depoda durmaz: CI, GitHub Secrets'tan (SIGN_*) okur.
    // Secrets henüz eklenmediyse geçiş için eski dosyaya düşer; secrets eklenince o dosya depodan silinecek.
    signingConfigs {
        create("sade") {
            val ks = System.getenv("SIGN_KEYSTORE_FILE")?.takeIf { it.isNotBlank() }
            storeFile = file(ks ?: "sade.keystore")
            storePassword = System.getenv("SIGN_STORE_PASS")?.takeIf { it.isNotBlank() } ?: "sadesade"
            keyAlias = System.getenv("SIGN_KEY_ALIAS")?.takeIf { it.isNotBlank() } ?: "sade"
            keyPassword = System.getenv("SIGN_KEY_PASS")?.takeIf { it.isNotBlank() } ?: "sadesade"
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
    bundle {
        language { enableSplit = false }
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.isIncludeAndroidResources = true
    }
    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    // Play'den güncelleme haberi (ağ işini Play Store yapar; uygulamaya internet izni eklenmez)
    implementation("com.google.android.play:app-update:2.1.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
}
