plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.example.acepoker"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.example.acepoker"
        minSdk = 24
        targetSdk = 27  // Понижено с 34 до 27 для исправления Android 10+ USB permission bug
        versionCode = 1
        versionName = "1.0"

        // CameraX needs this sometimes on some devices
        vectorDrawables.useSupportLibrary = true
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isMinifyEnabled = false
        }
    }

    buildFeatures {
        viewBinding = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }


    packaging {
        // На всякий случай, чтобы не конфликтовали лицензии и т.п.
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    // AndroidX UI
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    implementation("androidx.recyclerview:recyclerview:1.3.2")


    // Gson (ты его используешь)
    implementation("com.google.code.gson:gson:2.11.0")

    // CameraX
    val cameraX = "1.3.4"
    implementation("androidx.camera:camera-core:$cameraX")
    implementation("androidx.camera:camera-camera2:$cameraX")
    implementation("androidx.camera:camera-lifecycle:$cameraX")
    implementation("androidx.camera:camera-view:$cameraX")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")

    // Coroutines (если используешь)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    // ML Kit Barcode Scanning for QR codes
    implementation("com.google.mlkit:barcode-scanning:17.2.0")
    
    // UVCCamera for USB external cameras only
    implementation("com.herohan:UVCAndroid:1.0.10")
}
