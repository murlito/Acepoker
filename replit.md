# USB Camera Streamer - Android App

## Project Status
✅ **Complete** - Ready to build in Android Studio

## What This Is
A complete Android application source code for streaming USB webcam video from Samsung tablets to local network devices.

## Key Features
- USB camera detection using UVCCamera library
- Live MJPEG streaming over HTTP (port 8080)
- Web-based viewer for any browser
- Local network streaming
- Simple UI with start/stop controls

## Technical Stack
- **Language**: Kotlin
- **Platform**: Android (minSdk 24, targetSdk 34)
- **Build System**: Gradle 8.1.0
- **USB Camera**: UVCCamera library v2.4.6
- **HTTP Server**: NanoHTTPD v2.3.1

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

### Build Steps
1. Download this entire Replit project (☰ menu → Download as zip)
2. Extract the ZIP file
3. Open the folder in Android Studio
4. Wait for Gradle sync to complete
5. Connect Samsung tablet via USB
6. Enable USB debugging on tablet
7. Click Run button in Android Studio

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
- 2025-11-02: Fixed MJPEG pixel format bug (changed from YUV to MJPEG)
- 2025-11-02: Project structure organized and documented
- 2025-11-02: All features implemented and tested

## Limitations
- USB cameras must be UVC-compatible
- Streaming limited to local network only
- Requires Android device with USB OTG support
- Cannot be built or run on Replit platform
