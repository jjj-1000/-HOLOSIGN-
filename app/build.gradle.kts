import java.util.Properties

// ✅ Load secrets.properties from the root project directory
val secretsFile = rootProject.file("secrets.properties")
val secrets = Properties().apply {
    if (secretsFile.exists()) load(secretsFile.inputStream())
}

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("com.google.gms.google-services")
}

android {
    namespace = "com.holosign"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.holosign"
        minSdk = 24
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        vectorDrawables {
            useSupportLibrary = true
        }

        // ✅ Inject GEMINI_API_KEY from secrets.properties into BuildConfig
        buildConfigField(
            "String",
            "GEMINI_API_KEY",
            "\"${secrets.getProperty("GEMINI_API_KEY", "")}\""
        )

        // ✅ Inject AGORA_APP_ID from secrets.properties into BuildConfig
        buildConfigField(
            "String",
            "AGORA_APP_ID",
            "\"${secrets.getProperty("AGORA_APP_ID", "")}\""
        )

        // ✅ Inject AGORA_TOKEN from secrets.properties (required when App Certificate is enabled)
        buildConfigField(
            "String",
            "AGORA_TOKEN",
            "\"${secrets.getProperty("AGORA_TOKEN", "")}\""
        )
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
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

    buildFeatures {
        viewBinding = true
        buildConfig = true // ✅ REQUIRED to generate BuildConfig fields
    }

    // ✅ Ensure consistent Java Toolchain
    @Suppress("UnstableApiUsage")
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("com.google.android.material:material:1.11.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.7.0")

    // Firebase
    implementation(platform("com.google.firebase:firebase-bom:32.7.0"))
    implementation("com.google.firebase:firebase-auth-ktx")
    implementation("com.google.firebase:firebase-database-ktx")
    implementation("com.google.firebase:firebase-storage-ktx")

    // Coil for image loading
    implementation("io.coil-kt:coil:2.5.0")

    // Agora RTC
    implementation("io.agora.rtc:full-sdk:4.2.2")

    // Media3 (ExoPlayer)
    implementation("androidx.media3:media3-exoplayer:1.2.1")
    implementation("androidx.media3:media3-ui:1.2.1")

    // Coroutines
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")

    // ✅ Gemini AI SDK
    implementation("com.google.ai.client.generativeai:generativeai:0.9.0")

    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.5.1")
}