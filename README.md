# 🎴 YOLOv8 Playing Card Detection for Android

**Real-time playing card recognition using YOLOv8 machine learning on Samsung tablets**

---

## ✅ LATEST UPDATE (Nov 08, 2025)

**CRITICAL FIX:** Fixed app startup crash `NoClassDefFoundError: HandlerThreadHandler`:
- ❌ PROBLEM: `exclude(group = "com.serenegiant")` was removing required classes
- ✅ SOLUTION: Removed exclusions, using `com.herohan:UVCAndroid:1.0.10` from Maven Central

**Changes made:**
1. Removed `exclude(group = "com.serenegiant")` from dependencies
2. Adapted code to new library API:
   - `onDettach` → `onDetach` (one "t")
   - `onConnect` → `onDeviceOpen(device, ctrlBlock, createNew)`
   - `onDisconnect` → `onDeviceClose(device, ctrlBlock)`
   - `UVCCamera()` → `UVCCamera(UVCParam())` (requires UVCParam)
   - `DEFAULT_PREVIEW_MODE` → `0`
   - `PIXEL_FORMAT_YUV420SP` → `4`

**Previous fix (Nov 07):** Replaced UVCCamera library:
- ❌ OLD: `jie-meng v1.0.3` (missing libjpeg-turbo1500.so)
- ✅ NEW: `herohan UVCAndroid v1.0.10` (includes all native libraries)

📖 **Full fix details:** See [API_FIX_NOV_08.md](API_FIX_NOV_08.md)

**Now supports:** Both 32-bit (armeabi-v7a) and 64-bit (arm64-v8a) architectures!

---

## ⚠️ Important: This Requires Android Studio

This is a **native Android app**. It cannot run in Replit or in a web browser.

---

## 🚀 Quick Start

### Step 1: Download This Project
```
Click ☰ menu (top-left) → "Download as ZIP"
```

### Step 2: Install Android Studio
Download from: https://developer.android.com/studio

### Step 3: Build & Run
1. Extract the ZIP file
2. Open Android Studio
3. File → Open → Select extracted folder
4. File → Sync Project with Gradle Files
5. Build → Rebuild Project
6. Connect Samsung tablet via USB
7. Click green Run button ▶️

---

## ✨ Features

- ✅ **Detects all 52 playing cards** using YOLOv8 TensorFlow Lite
- ✅ **Green bounding boxes** around detected cards
- ✅ **Card names displayed** with confidence % (e.g., "10C 85%")
- ✅ **USB webcam support** (Logitech C270)
- ✅ **MJPEG streaming** on port 8080
- ✅ **Non-Maximum Suppression** to eliminate duplicates

---

## 📋 Requirements

### Hardware:
- Samsung tablet with Android 10+ (both 32-bit and 64-bit supported)
- Logitech C270 USB webcam (UVC-compatible)
- USB OTG adapter

### Software:
- Android Studio (Hedgehog 2023.1.1+)
- JDK 17 or JDK 20
- Gradle 8.4

---

## 🎯 Card Format

Model recognizes all 52 cards in format: **Rank + Suit**

### Suits:
- **C** = Clubs (♣)
- **D** = Diamonds (♦)
- **H** = Hearts (♥)
- **S** = Spades (♠)

### Examples:
```
10C = 10 of Clubs
AH  = Ace of Hearts
KS  = King of Spades
2D  = 2 of Diamonds
```

---

## 🐛 Troubleshooting

### Cards not detected?

**Check Logcat in Android Studio:**
```
View → Tool Windows → Logcat
Filter: CardDetectorYolo
```

**Look for:**
```
✅ YOLOv8 model initialized successfully
✅ 📊 Detection #10, Output shape: [1, 84, 8400]
✅ 🎴 YOLOv8 detected 2 cards!
```

If you see "⚪ No cards detected" - detector works, but try:
- Better lighting
- Hold cards 20-50 cm from camera
- Show card face clearly

**For detailed troubleshooting:**  
📖 See **LIBRARY_UPDATE_FIX.md** and **USB_CAMERA_DEBUG.md**

---

## 📚 Documentation

- **[README_RU.md](README_RU.md)** - Russian documentation
- **[LIBRARY_UPDATE_FIX.md](LIBRARY_UPDATE_FIX.md)** - Fixed libjpeg-turbo issue
- **[USB_CAMERA_DEBUG.md](USB_CAMERA_DEBUG.md)** - USB camera debugging

---

## 📂 Project Structure

```
app/
├── src/main/
│   ├── assets/
│   │   ├── best.tflite         ← YOLOv8 model (16 MB)
│   │   └── labels.txt          ← 52 card names
│   ├── java/.../streamer/
│   │   ├── CardDetectorYolo.kt ← YOLOv8 detector
│   │   ├── MainActivity.kt     ← Main activity
│   │   └── CardOverlayView.kt  ← Green boxes overlay
│   └── res/layout/
└── build.gradle.kts
```

---

## ⚙️ Technologies

- **Kotlin** - Main language
- **YOLOv8** - Card recognition model (640×640 input, 52 classes)
- **TensorFlow Lite 2.13.0** - On-device inference
- **UVCAndroid 1.0.10** - USB camera support (herohan fork from Maven Central)
- **NanoHTTPD 2.3.1** - MJPEG streaming server

---

## 🎉 Ready to Use!

App is complete and ready to build. Just download, open in Android Studio, and run!

**Happy card detecting! 🎴✨**
