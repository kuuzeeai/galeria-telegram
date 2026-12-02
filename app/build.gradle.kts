plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("kotlin-parcelize")
}

android {
    namespace = "com.kuzeai.galeriatelegram"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.kuzeai.galeriatelegram"
        minSdk = 26
        targetSdk = 36
        versionCode = 3
        versionName = "0.3"

        val apiId = System.getenv("TG_API_ID")?.trim()?.toIntOrNull() ?: 0
        val apiHash = System.getenv("TG_API_HASH")?.trim() ?: ""
        buildConfigField("int", "TG_API_ID", apiId.toString())
        buildConfigField("String", "TG_API_HASH", "\"$apiHash\"")
        ndk { abiFilters += "arm64-v8a" }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    buildTypes {
        getByName("debug") {
            isDebuggable = false
        }
        // Versión ligera: R8 quita código y recursos que no se usan (el APK pesa bastante menos)
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    lint {
        checkReleaseBuilds = false
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    // PixelPlayer base (paso 1)
    implementation(platform("androidx.compose:compose-bom:2026.06.00"))
    implementation("androidx.compose.ui:ui-text-google-fonts")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")
    implementation("androidx.palette:palette-ktx:1.0.0")
    implementation("androidx.graphics:graphics-shapes:1.1.0")
    implementation("com.google.android.material:material:1.14.0")
    implementation("com.github.racra:smooth-corner-rect-android-compose:v1.0.0")
    implementation("androidx.compose.material3:material3:1.5.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.work:work-runtime-ktx:2.10.1")
    implementation("dev.g000sha256:tdl-coroutines:18.0.0")
    implementation("com.google.mlkit:image-labeling:17.0.9")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("androidx.media3:media3-transformer:1.10.1")
    implementation("androidx.media3:media3-effect:1.10.1")
    implementation("androidx.media3:media3-exoplayer:1.10.1")
    implementation("androidx.media3:media3-common:1.10.1")
    implementation("androidx.media3:media3-session:1.10.1")
}

android {
    val ruta = System.getenv("KEYSTORE_PATH")
    if (ruta != null) {
        signingConfigs {
            create("fijo") {
                storeFile = file(ruta)
                storePassword = System.getenv("KEYSTORE_PASS")
                keyAlias = "galeria"
                keyPassword = System.getenv("KEYSTORE_PASS")
            }
        }
        buildTypes {
            getByName("debug") {
                signingConfig = signingConfigs.getByName("fijo")
            }
            getByName("release") {
                signingConfig = signingConfigs.getByName("fijo")
            }
        }
    }
}
