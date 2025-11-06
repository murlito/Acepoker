# USB Camera Streamer - Android App

## Project Status
✅ **FULLY WORKING** - Application running on Samsung 32-bit tablets with card detection!
⚠️ **Note:** Only works on 32-bit devices (armeabi-v7a) due to UVCCamera library limitations

## What This Is
A complete Android application for detecting poker cards in real-time using USB webcam (Logitech C270) on Samsung tablets. Displays green bounding boxes around detected cards.

## Working Features
✅ **Real-time poker card detection with green bounding boxes** (OpenCV 4.5.1)
✅ USB camera detection using UVCCamera library  
✅ Live preview 640x480 MJPEG
✅ Digital zoom (Z+/Z- buttons, 1.0x - 3.0x scale)
✅ MJPEG streaming over HTTP (port 8080) - optional
✅ Compact UI (400x300dp video window, 4:3 ratio)
✅ Edge detection and contour analysis for card shapes

## Card Detection Algorithm
- Detects rectangular objects with aspect ratio ~0.71 (poker card ratio)
- Updates 5 times per second (200ms interval)
- Green bounding boxes around detected cards
- Works best with good lighting and contrasting background

## Technical Stack
- **Language**: Kotlin
- **Platform**: Android (minSdk 24, targetSdk 30, compileSdk 34)
- **Build System**: Gradle 8.4.0 with AGP 8.2.0
- **USB Camera**: jie-meng/UVCCamera:v1.0.3 (original UVCCamera API)
- **Computer Vision**: OpenCV 4.5.1 (manual AAR installation for card detection)
- **HTTP Server**: NanoHTTPD v2.3.1
- **Architecture**: 32-bit (armeabi-v7a) for compatibility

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
- 2025-11-06: **NEW! Card recognition with template matching** 🎯 - identifies specific cards from 52-card database
- 2025-11-06: Added CardTemplate class to load card images from assets/cards/
- 2025-11-06: Extended CardDetector with OpenCV matchTemplate (TM_CCOEFF_NORMED, 65% threshold)
- 2025-11-06: Updated CardOverlayView to display card names above bounding boxes (e.g., "7S 87%")
- 2025-11-06: Created HOW_TO_ADD_CARD_TEMPLATES.md - comprehensive guide for adding card images
- 2025-11-06: **Improved CardDetector algorithm** - detects white/light-gray cards with brightness filter (≥70%)
- 2025-11-06: **Card detection WORKING with manual OpenCV installation!** 🎴✨
- 2025-11-06: Successfully integrated OpenCV 4.5.1 AAR + native libraries (32-bit only)
- 2025-11-06: Application fully operational on Samsung 32-bit tablet with Logitech C270
- 2025-11-06: Note: 64-bit tablets (arm64-v8a) not supported due to UVCCamera 32-bit limitation
- 2025-11-05: Implemented CardDetector with edge detection and contour analysis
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
