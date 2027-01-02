plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.example.neuplayer"
    val legacyEmulator = providers.gradleProperty("legacyEmulator").orNull == "true"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.example.neuplayer"
        minSdk = 28
        targetSdk = 35
        versionCode = maxOf(114, 1 + (System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 0))
        versionName = "1.2.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk { abiFilters += listOf(if (legacyEmulator) "x86_64" else "arm64-v8a") }
    }
    // Фиксированный ключ подписи, чтобы новые сборки ставились поверх старых
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
        }
    }
    buildTypes {
        getByName("release") {
            isDebuggable = false
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    testBuildType = "release"
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true // нужно для NewPipeExtractor при minSdk < 33
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    packaging { resources { excludes += listOf("/META-INF/{AL2.0,LGPL2.1}", "/META-INF/DEPENDENCIES", "/META-INF/INDEX.LIST", "/META-INF/LICENSE*", "/META-INF/NOTICE*") } }
}

dependencies {
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    val media3 = "1.7.1"
    implementation("androidx.media3:media3-exoplayer:$media3")
    // источники данных (в т.ч. ResolvingDataSource для SoundCloud/YouTube)
    implementation("androidx.media3:media3-datasource:$media3")
    implementation("androidx.media3:media3-database:$media3")
    implementation("androidx.media3:media3-session:$media3")
    // HLS-радиостанции (формат m3u8)
    implementation("androidx.media3:media3-exoplayer-hls:$media3")
    // FFmpeg-декодеры (ALAC, FLAC, Opus, Vorbis, AC3, DTS, TrueHD ...)
    implementation("io.github.anilbeesetti:nextlib-media3ext:1.7.1-0.9.0")
    implementation("com.google.guava:guava:33.4.8-android")
    // Перевод текстов на русский прямо на телефоне (бесплатно, без ключей)
    implementation("com.google.mlkit:translate:17.0.3")
    implementation("com.google.mlkit:language-id:17.0.6")
    // Скачивание по ссылке (YouTube, SoundCloud): достаёт адрес аудиопотока
    implementation("com.github.TeamNewPipe:NewPipeExtractor:v0.27.1")
    // Чтение плейлистов со скриншотов: распознавание текста на телефоне (русский и английский, модели в assets/tessdata)
    implementation("cz.adaptech.tesseract4android:tesseract4android:4.9.0")
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs_nio:2.1.5")

    implementation(platform("androidx.compose:compose-bom:2025.06.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.core:core-ktx:1.16.0")
}
