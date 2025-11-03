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
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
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

    packagingOptions {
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
    
    implementation("com.github.jiangdongguo.AndroidUSBCamera:libausbc:3.1.7") {
        exclude(group = "com.android.support")
        exclude(group = "androidx.core", module = "core")
        exclude(group = "com.gr.immersionbar")
        exclude(module = "immersionbar")
        exclude(group = "com.zlc.glide")
        exclude(module = "webpdecoder")
    }
    
    implementation("org.nanohttpd:nanohttpd:2.3.1")
}
