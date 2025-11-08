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
            abiFilters.add("armeabi-v7a")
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
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    kotlinOptions {
        jvmTarget = "11"
    }

    buildFeatures {
        viewBinding = true
        mlModelBinding = true
    }

    packaging {
        resources {
            excludes += setOf("META-INF/DEPENDENCIES", "META-INF/LICENSE", "META-INF/NOTICE")
        }
        jniLibs {
            useLegacyPackaging = true
            pickFirsts.add("lib/armeabi-v7a/libjpeg-turbo1500.so")
            pickFirsts.add("lib/armeabi-v7a/libuvc.so")
            pickFirsts.add("lib/armeabi-v7a/libusb100.so")
            pickFirsts.add("lib/armeabi-v7a/libUVCCamera.so")
        }
    }
    
    androidResources {
        noCompress += listOf("tflite")
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("com.google.android.material:material:1.11.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    
    implementation("com.github.jie-meng.UVCCamera:libuvccamera:v1.0.3") {
        exclude(group = "com.android.support")
        exclude(group = "com.serenegiant")
    }
    implementation("com.github.jie-meng.UVCCamera:usbCameraCommon:v1.0.3") {
        exclude(group = "com.android.support")
        exclude(group = "com.serenegiant")
    }
    
    implementation("org.nanohttpd:nanohttpd:2.3.1")
    
    // TensorFlow Lite for YOLOv8
    implementation("org.tensorflow:tensorflow-lite:2.13.0")
    implementation("org.tensorflow:tensorflow-lite-support:0.4.4")
}
