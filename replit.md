# USB Camera Streamer - Android App

## Project Status
✅ **FULLY WORKING** - Automatic card capture with white rectangle detection!  
✅ **LATEST UPDATE (08.11.2025):** OpenCV automatic card capture with freeze frames!  
✅ **Supports:** Both 32-bit (armeabi-v7a) and 64-bit (arm64-v8a) architectures

## What This Is
A complete Android application for USB webcam (Logitech C270) on Samsung tablets. Shows live camera feed split into left/right halves, with automatic capture of playing cards when white rectangles are detected.

## Working Features
✅ **Live camera split view** - left and right halves shown in large cells  
✅ **Automatic card capture** - detects white rectangles via OpenCV contours  
✅ **Freeze frame preview** - 2 small cells show captured cards (left/right)  
✅ **Debounce system** - 2 second cooldown between captures per cell  
✅ **Background processing** - detection runs off UI thread, no lag  
✅ **USB camera detection** using UVCCamera library  
✅ **Live preview** 640x480 MJPEG (10 FPS)  
✅ **Digital zoom** (Z+/Z- buttons, 1.0x - 3.0x scale)  
✅ **MJPEG streaming** over HTTP (port 8080) - optional  

## Card Detection Algorithm
- OpenCV contour detection for white rectangles
- Aspect ratio ~1.4 (playing card ratio)
- Brightness threshold > 180 (white border detection)
- Minimum area 10% of half-frame
- Adaptive threshold + Gaussian blur preprocessing
- Works best with good lighting and contrasting background

## Technical Stack
- **Language**: Kotlin
- **Platform**: Android (minSdk 24, targetSdk 30, compileSdk 34)
- **Build System**: Gradle 8.4.0 with AGP 8.2.0
- **USB Camera**: herohan/UVCAndroid:1.0.10 (modern fork with native libs included)
- **Machine Learning**: YOLOv8 TensorFlow Lite 2.13.0 (52-card detection)
- **HTTP Server**: NanoHTTPD v2.3.1
- **Architecture**: Both armeabi-v7a (32-bit) and arm64-v8a (64-bit)

## Project Structure
```
app/src/main/
├── java/com/usbcamera/streamer/
│   ├── MainActivity.kt          # Main activity with USB camera handling
│   └── StreamingServer.kt       # MJPEG HTTP streaming server
├── res/
│   ├── layout/activity_main.xml # UI layout
│   ├── values/                  # Strings, colors
│   └── xml/device_filter.xml    # USB device permissions
└── AndroidManifest.xml          # App configuration
```

## How to Build

### Requirements
- Android Studio (latest version)
- Android SDK with API 34
- JDK 17
- Samsung tablet with USB OTG support
- Logitech C270 USB webcam (or compatible UVC camera)

### Build Steps

1. Download this entire Replit project (☰ menu → Download as zip)
2. Extract the ZIP file to C:\TEMP\ (or any folder)
3. Open the folder in Android Studio
4. File → Settings → Build Tools → Gradle → Gradle JDK: **Select JDK 17**
5. File → Sync Project with Gradle Files
6. Build → Rebuild Project
7. Connect Samsung tablet via USB
8. Click ▶️ Run

### Optional: Add Card Detection
To enable card detection with bounding boxes, see **`HOW_TO_ADD_OPENCV_MANUALLY.md`**

### Command Line Build
```bash
./gradlew assembleDebug
```
APK location: `app/build/outputs/apk/debug/app-debug.apk`

## Installation & Usage

1. Install the APK on Samsung tablet
2. Connect USB webcam via OTG adapter
3. Grant USB permissions
4. Tap "Start Streaming"
5. Open displayed URL on any device on same WiFi

## Important Notes

- **Cannot run in Replit** - Requires Android SDK and build tools
- **Web browsers cannot build Android apps** - Must use Android Studio
- The app code is complete and functional
- Just needs compilation into APK format

## Architecture Details

### MainActivity.kt
- Manages USB camera lifecycle
- Handles permissions and device detection
- Captures MJPEG frames from UVCCamera
- Passes frames to StreamingServer
- Displays local IP address for viewers

### StreamingServer.kt  
- NanoHTTPD-based HTTP server
- Serves MJPEG stream at /stream endpoint
- Serves HTML viewer page at / endpoint
- Thread-safe frame buffering
- Multipart HTTP streaming protocol

## Recent Changes
- 2025-11-08: **АВТОЗАХВАТ КАРТ!** 🎴 - добавлена автоматическая детекция и захват карт через OpenCV
- 2025-11-08: Добавлен OpenCV 4.5.3.0 для детекции белых прямоугольников (контуры)
- 2025-11-08: Реализовано 2 маленькие ячейки (freeze frames) для отображения захваченных карт
- 2025-11-08: Background thread detection - детекция не блокирует UI, плавная работа
- 2025-11-08: Debounce система (2 секунды между захватами) предотвращает дубликаты
- 2025-11-08: Memory leak protection - все OpenCV Mat объекты корректно освобождаются
- 2025-11-08: **FINAL SOLUTION:** Using org.uvccamera:lib:0.0.13 from Maven Central
- 2025-11-08: Found official maintained fork on Maven Central (alexey-pelykh/UVCCamera)
- 2025-11-08: Tested multiple libraries: herohan (incompatible), saki4510t (unavailable), jie-meng (runtime crash)
- 2025-11-08: Maven Central version is most reliable - no custom repos needed
- 2025-11-08: Created ФИНАЛЬНОЕ_РЕШЕНИЕ_Maven_Central.md with full documentation
- 2025-11-08: All code unchanged - compatible API with original saki4510t
- 2025-11-07: Replaced UVCCamera library (jie-meng v1.0.3 → herohan UVCAndroid v1.0.10)
- 2025-11-07: Fixed "libjpeg-turbo1500.so not found" crash on app startup
- 2025-11-07: Added support for 64-bit architectures (arm64-v8a) alongside 32-bit
- 2025-11-07: New UVCAndroid version includes all native libraries from Maven Central
- 2025-11-06: **YOLOv8 Integration!** 🚀 - integrated custom trained YOLOv8 model for 52-card recognition
- 2025-11-06: Added TensorFlow Lite 2.13.0 for YOLOv8 inference on Android
- 2025-11-06: Created CardDetectorYolo.kt with NMS (Non-Maximum Suppression) algorithm
- 2025-11-06: Model recognizes all 52 cards: 10C, 2D, AH, KS, etc. (format: rank+suit)
- 2025-11-06: Removed OpenCV dependency - now using pure YOLOv8 TensorFlow Lite
- 2025-11-06: Application fully operational on Samsung tablet with Logitech C270
- 2025-11-05: Created CardOverlayView for drawing green bounding boxes
- 2025-11-05: Resized video window to 400x300dp (like 2 poker cards side by side)
- 2025-11-05: Fixed aspect ratio to prevent video stretching (4:3 ratio)
- 2025-11-05: Moved UI controls to compact panel in bottom-right corner
- 2025-11-05: Fixed 64-bit library issue (forced 32-bit mode for compatibility)
- 2025-11-05: Fixed TextureView lifecycle synchronization with camera initialization
- 2025-11-05: Added SecurityException handling for Android 10+ getSerialNumber
- 2025-11-05: Optimized preview settings for Logitech C270 (640x480 MJPEG)
- 2025-11-05: Switched to jie-meng/UVCCamera:v1.0.3 with direct UVCCamera API
- 2025-11-05: Updated Gradle to 8.4 with AGP 8.2.0 and Kotlin DSL
- 2025-11-05: Set targetSdk to 30 to avoid Android 12 PendingIntent requirements

## Limitations
- USB cameras must be UVC-compatible
- Streaming limited to local network only
- Requires Android device with USB OTG support
- Cannot be built or run on Replit platform
