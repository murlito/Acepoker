# USB Camera Streamer for Android

## Project Overview
An Android application that enables USB webcam streaming from Samsung tablets to devices on the local network. The app detects USB cameras, displays the live feed, and streams video over HTTP that can be viewed in any web browser on the same network.

## Architecture
- **Language**: Kotlin
- **Build System**: Gradle 8.1.0
- **Target Platform**: Android (minSdk 24, targetSdk 34)
- **Key Libraries**:
  - UVCCamera (v2.4.6) - USB camera support
  - NanoHTTPD (v2.3.1) - Local HTTP server for streaming
  - AndroidX Core and AppCompat

## Project Structure
```
/
├── app/
│   ├── build.gradle              # App-level dependencies and configuration
│   ├── proguard-rules.pro        # ProGuard configuration
│   └── src/main/
│       ├── AndroidManifest.xml   # App manifest with USB permissions
│       ├── java/com/usbcamera/streamer/
│       │   ├── MainActivity.kt   # Main activity with USB camera handling
│       │   └── StreamingServer.kt # MJPEG HTTP streaming server
│       └── res/
│           ├── layout/
│           │   └── activity_main.xml  # Main UI layout
│           ├── values/
│           │   ├── strings.xml   # String resources
│           │   └── colors.xml    # Color resources
│           └── xml/
│               └── device_filter.xml  # USB device filter
├── build.gradle                  # Project-level Gradle configuration
├── settings.gradle               # Gradle settings
├── gradle.properties             # Gradle properties
└── gradlew                       # Gradle wrapper script
```

## Features Implemented
1. ✅ USB webcam detection and connection for Samsung tablets
2. ✅ Live camera feed display on the Android device screen
3. ✅ Local network HTTP video streaming server (port 8080)
4. ✅ Web viewer interface accessible via browser on local network
5. ✅ Display device's local IP address for easy connection
6. ✅ Basic streaming controls (start/stop stream)

## Building and Deployment
This is an Android project that requires Android Studio to build and deploy:

1. **Install Android Studio** (version 2022.1 or later)
2. **Open Project**: Open this folder in Android Studio
3. **Sync Gradle**: Android Studio will automatically sync Gradle dependencies
4. **Connect Device**: Connect your Samsung tablet via USB with USB debugging enabled
5. **Build and Run**: Click the Run button in Android Studio

### Alternative: Command Line Build
```bash
./gradlew assembleDebug
```
The APK will be generated in `app/build/outputs/apk/debug/`

## Usage Instructions
1. Install the app on your Samsung tablet
2. Connect a USB webcam to your tablet using a USB OTG adapter
3. Grant USB permissions when prompted
4. The camera feed will appear on screen
5. Tap "Start Streaming" to begin network streaming
6. The app will display the local IP address (e.g., http://192.168.1.100:8080)
7. Open this URL in any browser on a device connected to the same WiFi network
8. The live camera stream will appear in the browser

## Technical Details
- **Streaming Protocol**: MJPEG (Motion JPEG) over HTTP
- **Server Port**: 8080
- **Video Format**: MJPEG from USB camera
- **Preview Resolution**: UVCCamera default (configurable)
- **Screen Orientation**: Landscape mode

## Requirements
- Android device with Android 7.0 (API 24) or higher
- USB OTG support
- UVC-compatible USB webcam
- WiFi connection for streaming

## Known Limitations
- This project cannot be built or run directly in Replit (requires Android SDK and emulator)
- Must be deployed using Android Studio or Android SDK command-line tools
- USB camera must be UVC-compatible
- Streaming is limited to local network only

## Recent Changes
- 2025-11-01: Initial project creation with complete USB camera streaming functionality
