# 🛠️ Android Studio Build Instructions

## ✅ YOLOv8 Card Detection App - Ready to Build!

This project uses **YOLOv8 TensorFlow Lite** for real-time playing card recognition.
**OpenCV is NOT required** - it has been removed from dependencies.

---

## 📥 STEP 1: Download Project from Replit

### Option A: Download as ZIP
```
1. In Replit: Click ☰ menu (top-left)
2. Select "Download as zip"
3. Extract the ZIP file on your computer
```

### Option B: Clone via Git
```bash
git clone [your-replit-url]
```

---

## 🔧 STEP 2: Open in Android Studio

### Prerequisites:
- **Android Studio** (Hedgehog 2023.1.1 or newer)
- **JDK 17 or JDK 20** (NOT JDK 21+)
- **Samsung tablet** with USB debugging enabled

### Open the project:
```
1. Launch Android Studio
2. File → Open
3. Select the extracted project folder
4. Wait for Gradle sync to complete
```

---

## ⚙️ STEP 3: Configure JDK (If you see JVM errors)

If you get "Maximum compatible Gradle JVM version is 20" error:

```
1. File → Settings (Ctrl+Alt+S)
2. Build, Execution, Deployment → Build Tools → Gradle
3. Gradle JDK: Select "JDK 17" or "JDK 20"
4. Click OK
5. File → Sync Project with Gradle Files
```

---

## 🔄 STEP 4: Sync & Build

### Sync Gradle:
```
File → Sync Project with Gradle Files
```

Wait for the message: **"BUILD SUCCESSFUL"**

### If sync fails:
```
1. File → Invalidate Caches / Restart...
2. Click "Invalidate and Restart"
3. After restart: File → Sync Project with Gradle Files
```

---

## 📱 STEP 5: Connect Device & Run

### Enable USB Debugging on Samsung Tablet:
```
1. Settings → About tablet
2. Tap "Build number" 7 times
3. Go back → Developer options
4. Enable "USB debugging"
5. Connect tablet to PC via USB cable
```

### Run the app:
```
1. In Android Studio, select your device from the dropdown
2. Click the green ▶️ Run button (or press Shift+F10)
3. App will build and install on your tablet
```

---

## 🎯 STEP 6: Test with Playing Cards

### Hardware needed:
- Logitech C270 USB webcam
- USB OTG adapter (to connect webcam to tablet)
- Standard deck of playing cards

### Testing:
```
1. Connect USB webcam to Samsung tablet
2. Launch the app
3. Point camera at playing cards
4. Green bounding boxes should appear with card names
5. Example: "10C 85%" = 10 of Clubs with 85% confidence
```

---

## 🐛 Troubleshooting

### Problem: "Null extracted folder for artifact: opencv.aar"
**Solution:** This error should NOT appear anymore. OpenCV has been removed.
If you still see it, delete these folders and rebuild:
```
- Delete: YourProject/.gradle
- Delete: YourProject/.idea
- File → Invalidate Caches / Restart
```

### Problem: Cards not detected
**Solutions:**
1. Ensure good lighting
2. Cards should be clearly visible
3. Check logcat for errors: View → Tool Windows → Logcat
4. Look for messages starting with "🎴 YOLOv8"

### Problem: Camera not working
**Solutions:**
1. Check USB connection
2. Grant camera permissions when prompted
3. Try different USB OTG adapter
4. Check logcat for "UVCCamera" errors

### Problem: App crashes on startup
**Solutions:**
1. Check if best.tflite exists in app/src/main/assets/
2. Check if labels.txt exists in app/src/main/assets/
3. View logcat for TensorFlow Lite errors

---

## 📂 Project Structure

```
YourProject/
├── app/
│   ├── src/main/
│   │   ├── assets/
│   │   │   ├── best.tflite     (16 MB YOLOv8 model)
│   │   │   └── labels.txt      (52 card names)
│   │   ├── java/.../
│   │   │   ├── CardDetectorYolo.kt
│   │   │   ├── MainActivity.kt
│   │   │   └── CardOverlayView.kt
│   │   └── res/
│   └── build.gradle.kts
├── gradle/
├── build.gradle.kts
└── settings.gradle.kts
```

---

## 📚 Dependencies

The project uses these libraries:

```kotlin
// Android Core
androidx.core:core-ktx:1.12.0
androidx.appcompat:appcompat:1.6.1

// USB Camera Support
UVCCamera:libuvccamera:v1.0.3
UVCCamera:usbCameraCommon:v1.0.3

// Web Streaming
nanohttpd:2.3.1

// Machine Learning (YOLOv8)
tensorflow-lite:2.13.0
tensorflow-lite-support:0.4.4
```

**Note:** OpenCV is NO LONGER used or required!

---

## 🎉 Success!

If everything works correctly, you should see:

```
📱 App launches successfully
📷 Camera preview appears
🎴 Cards are detected in real-time
🟢 Green bounding boxes with card names
💯 Confidence percentages displayed
```

Example output in logcat:
```
🎴 YOLOv8 detected 2 cards!
   📐 10C: 85%
   📐 AH: 92%
```

---

## 📖 Additional Documentation

- `YOLO_INTEGRATION.md` - YOLOv8 technical details
- `replit.md` - Project overview and history

---

## 🆘 Still Having Issues?

Check the logcat output:
```
View → Tool Windows → Logcat
Filter by: "CardDetectorYolo" or "MainActivity"
```

Look for error messages and check against troubleshooting section above.

---

**Happy card detecting! 🎴✨**
