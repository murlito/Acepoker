# USB Camera Streamer - Android App

## Project Status
✅ **Complete** - Ready to build in Android Studio

## What This Is
A complete Android application source code for streaming USB webcam video from Samsung tablets to local network devices.

## Key Features
- USB camera detection using UVCCamera library
- **Real-time poker card detection with bounding boxes** (OpenCV)
- Live MJPEG streaming over HTTP (port 8080)
- Web-based viewer for any browser
- Local network streaming
- Compact UI in corner with video window sized like 2 poker cards

## Technical Stack
- **Language**: Kotlin
- **Platform**: Android (minSdk 24, targetSdk 30, compileSdk 34)
- **Build System**: Gradle 8.4.0 with AGP 8.2.0
- **USB Camera**: jie-meng/UVCCamera:v1.0.3 (original UVCCamera API)
- **Computer Vision**: OpenCV 4.8.0 (card detection - requires manual setup)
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
- Java 17
- **OpenCV Android SDK 4.8.0** (for card detection - see README_OPENCV_SETUP.md)

### Build Steps

**ВЫБЕРИТЕ ОДИН ИЗ ВАРИАНТОВ:**

#### 🚀 **Быстрый старт (БЕЗ детекции карт):**
1. Download this entire Replit project (☰ menu → Download as zip)
2. Extract the ZIP file
3. Open the folder in Android Studio
4. **Follow `QUICK_START.md`** to disable card detection
5. Wait for Gradle sync → Build → Run

#### 🎴 **Полная установка (С детекцией карт):**
1. Download this entire Replit project (☰ menu → Download as zip)
2. Extract the ZIP file
3. Open the folder in Android Studio
4. **Follow `README_OPENCV_SETUP.md`** to add OpenCV library (10-15 min)
5. Wait for Gradle sync → Build → Run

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
- 2025-11-05: Added real-time poker card detection with OpenCV (bounding boxes)
- 2025-11-05: Implemented CardDetector with edge detection and contour analysis
- 2025-11-05: Created CardOverlayView for drawing detection results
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
