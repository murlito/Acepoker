plugins {
    id("com.android.application")
    id("kotlin-android")
}

android {
    namespace = "com.usbcamera.streamer"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.usbcamera.streamer"
        minSdk = 24
        targetSdk = 30
        versionCode = 1
        versionName = "1.0"
        
        ndk {
            abiFilters.addAll(listOf("armeabi-v7a"))
        }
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
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }

    kotlinOptions {
        jvmTarget = "1.8"
    }

    buildFeatures {
        viewBinding = true
    }

    packaging {
        resources {
            excludes += setOf("META-INF/DEPENDENCIES", "META-INF/LICENSE", "META-INF/NOTICE")
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("com.google.android.material:material:1.11.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    
    implementation("com.github.saki4510t:UVCCamera:2.4.6")
    
    implementation("org.nanohttpd:nanohttpd:2.3.1")
    
    // Official OpenCV from Maven Central (no manual AAR needed!)
    implementation("org.opencv:opencv:4.10.0")
}
