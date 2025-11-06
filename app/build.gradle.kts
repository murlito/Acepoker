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
        mlModelBinding = true
    }

    packaging {
        resources {
            excludes += setOf("META-INF/DEPENDENCIES", "META-INF/LICENSE", "META-INF/NOTICE")
        }
    }
    
    aaptOptions {
        noCompress("tflite")
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("com.google.android.material:material:1.11.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    
    implementation("com.github.jie-meng.UVCCamera:libuvccamera:v1.0.3") {
        exclude(group = "com.android.support")
        exclude(group = "androidx.core", module = "core")
    }
    implementation("com.github.jie-meng.UVCCamera:usbCameraCommon:v1.0.3") {
        exclude(group = "com.android.support")
        exclude(group = "androidx.core", module = "core")
    }
    
    implementation("org.nanohttpd:nanohttpd:2.3.1")
    
    // OpenCV AAR file (manually added to app/libs/)
    implementation(files("libs/opencv.aar"))
    
    // TensorFlow Lite for YOLOv8
    implementation("org.tensorflow:tensorflow-lite:2.13.0")
    implementation("org.tensorflow:tensorflow-lite-support:0.4.4")
}
