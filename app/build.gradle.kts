plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val buildNo = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()

// Sürüm: 1.0 deneme sürümü 61. derlemeyle başladı; 1.1 171. derlemeyle (tempo, gece, molalar, testler). Sonraki her derleme 1.1.1, 1.1.2 …
// Yeni ana sürümde MAJOR/MINOR ve BASE güncellenir. 1.2: ilk üretim (Play) sürümü, 239. derleme.
// 1.3: ana ekran düzenleme, araçlar, gece düzeni, mola ve medyacı; 343. derleme 1.3.0, sonrakiler 1.3.1 …
// 1.4: ana ekran dersi, gelişim haritası, sekmeli Muhasebe ve Görevler, yenilenen anlatımlar
val verMajorMinor = "1.4"
val verBase = 478
val verPatch = buildNo - verBase
// -Pplay: Play Store paketi (com.sadecetelefon), Play yükleme anahtarıyla (PLAY_* secrets) imzalanır.
// Normal derleme: test APK'sı (com.humam.sade), SIGN_* anahtarıyla. İkisi ayrı uygulama, aynı telefonda yan yana durabilir.
val play = project.hasProperty("play")
val verName = "$verMajorMinor.${verPatch.coerceAtLeast(0)}"

android {
    namespace = "com.humam.sade"
    compileSdk = 36

    defaultConfig {
        applicationId = if (play) "com.sadecetelefon" else "com.humam.sade"
        minSdk = 26
        targetSdk = 36
        versionCode = buildNo
        versionName = verName
    }

    // Sabit imza: her derleme aynı anahtarla imzalanır, böylece güncellemeler
    // eski sürümün üstüne kurulur ve ayarlar silinmez.
    // Anahtar ve şifreler depoda durmaz: CI, GitHub Secrets'tan (SIGN_*) okur.
    // Ortam değişkenleri yoksa (yerel derleme) release imzasız, debug varsayılan debug anahtarıyla imzalanır.
    val pre = if (play) "PLAY" else "SIGN"
    val signKs = System.getenv("${pre}_KEYSTORE_FILE")?.takeIf { it.isNotBlank() }
    signingConfigs {
        if (signKs != null) create("sade") {
            storeFile = file(signKs)
            storePassword = System.getenv("${pre}_STORE_PASS")
            keyAlias = System.getenv("${pre}_KEY_ALIAS")
            keyPassword = System.getenv("${pre}_KEY_PASS")
        }
    }
    buildFeatures { buildConfig = true }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            if (signKs != null) signingConfig = signingConfigs.getByName("sade")
        }
        getByName("debug") {
            if (signKs != null) signingConfig = signingConfigs.getByName("sade")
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
    // Google'ın kendi puan kartı (ağ işini yine Play Store yapar)
    implementation("com.google.android.play:review:2.0.2")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
}

tasks.withType<Test> { testLogging { events("failed"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL } }
