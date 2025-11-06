# OpenCV Installation Guide

## ✅ Current Method: Maven Dependency (Recommended)

The app now uses **org.openpnp:opencv-android:4.9.0-0** - a community-maintained OpenCV distribution that includes:
- ✅ Java OpenCV bindings
- ✅ Native libraries (libopencv_java4.so) for all ABIs
- ✅ Automatic integration via Gradle

### To Build:

1. **Clean Project:**
   - File → Invalidate Caches → Invalidate and Restart
   - After restart: Build → Clean Project

2. **Sync and Build:**
   - File → Sync Project with Gradle Files
   - Wait for OpenCV download (may take 2-3 minutes first time)
   - Build → Rebuild Project

3. **Run on Device:**
   - Connect Samsung tablet via USB
   - Click ▶️ Run
   - Card detection will work automatically! 🎴

---

## 📦 Alternative: Local AAR Installation

If Maven fails, download OpenCV SDK manually:

### Step 1: Download OpenCV Android SDK

```
https://github.com/opencv/opencv/releases/download/4.9.0/opencv-4.9.0-android-sdk.zip
```

### Step 2: Create opencv Module

1. Extract ZIP file
2. In Android Studio: File → New → Import Module
3. Select: `opencv-4.9.0-android-sdk/sdk`
4. Module name: `:opencv`

### Step 3: Copy Native Libraries

Copy files from:
```
opencv-4.9.0-android-sdk/sdk/native/libs/armeabi-v7a/
```

To:
```
app/src/main/jniLibs/armeabi-v7a/
```

Files needed:
- `libopencv_java4.so`

### Step 4: Update Gradle

In `settings.gradle.kts`:
```kotlin
include(":app")
include(":opencv")
```

In `app/build.gradle.kts`:
```kotlin
dependencies {
    implementation(project(":opencv"))
    // ... other dependencies
}
```

### Step 5: Build Project

1. File → Sync Project with Gradle Files
2. Build → Rebuild Project

---

## 🔍 Verification

After successful build, check logcat for:
```
OpenCV loaded successfully
```

Card detection will show green rectangles around detected playing cards! 🎴✨

---

## 🚨 Troubleshooting

### "Could not find org.openpnp:opencv-android"

Add to `settings.gradle.kts` (already configured):
```kotlin
repositories {
    mavenCentral()
    // ... others
}
```

### "UnsatisfiedLinkError: libopencv_java4.so"

Native library missing. Use local AAR method above.

### Card Detection Not Working

Check:
1. OpenCV initialized: look for "OpenCV loaded successfully" in logcat
2. Proper lighting on cards
3. Cards visible to camera (640x480 preview)
4. Adjust detection parameters in `CardDetector.kt` if needed

---

## 📝 Current Configuration

- **OpenCV Version:** 4.9.0
- **Distribution:** org.openpnp (Maven)
- **ABI:** armeabi-v7a (32-bit)
- **Detection Method:** Contour analysis
- **Card Aspect Ratio:** 0.71 ± 0.15 (poker cards)
