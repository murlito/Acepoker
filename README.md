# USB Camera Streamer for Android

An Android application that streams USB webcam video from Samsung tablets to devices on the local network.

## Features

- ✅ USB webcam detection and connection
- ✅ Live camera feed display
- ✅ Local network HTTP streaming server (MJPEG)
- ✅ Web browser viewer interface
- ✅ Automatic IP address display
- ✅ Simple start/stop controls

## Requirements

- Android device with Android 7.0 (API 24) or higher
- USB OTG support
- UVC-compatible USB webcam
- WiFi connection for streaming

## Building the App

### Using Android Studio (Recommended)

1. Download and install [Android Studio](https://developer.android.com/studio)
2. Open this project folder in Android Studio
3. Wait for Gradle sync to complete
4. Connect your Samsung tablet via USB with USB debugging enabled
5. Click the **Run** button (green triangle)

### Using Command Line

```bash
./gradlew assembleDebug
```

The APK will be generated in `app/build/outputs/apk/debug/`

## Installation

1. Transfer the APK to your Samsung tablet
2. Enable "Install from Unknown Sources" in Settings
3. Open the APK file to install

## Usage

1. Launch the app on your Samsung tablet
2. Connect a USB webcam using a USB OTG adapter
3. Grant USB permissions when prompted
4. The camera feed will appear on screen
5. Tap **"Start Streaming"**
6. The app displays a URL like `http://192.168.1.100:8080`
7. Open this URL in any browser on a device connected to the same WiFi
8. View the live stream in your browser!

## Technical Details

- **Streaming Protocol**: MJPEG over HTTP
- **Server Port**: 8080
- **Libraries Used**:
  - UVCCamera (v2.4.6) - USB camera support
  - NanoHTTPD (v2.3.1) - HTTP server
  - AndroidX libraries

## Project Structure

```
app/src/main/
├── AndroidManifest.xml                 # App configuration with USB permissions
├── java/com/usbcamera/streamer/
│   ├── MainActivity.kt                 # Main activity with USB camera handling
│   └── StreamingServer.kt              # MJPEG HTTP streaming server
└── res/
    ├── layout/activity_main.xml        # UI layout
    ├── values/strings.xml              # String resources
    └── xml/device_filter.xml           # USB device filter
```

## Troubleshooting

**Camera not detected:**
- Ensure your USB camera is UVC-compatible
- Check the USB OTG adapter is working
- Try disconnecting and reconnecting the camera

**Can't access stream from browser:**
- Ensure both devices are on the same WiFi network
- Check the IP address matches what's shown in the app
- Try disabling any firewall on your tablet

**App crashes on start:**
- Grant all permissions when prompted
- Ensure Android version is 7.0 or higher

## License

This project is provided as-is for educational and personal use.

## Support

For issues or questions, refer to the documentation in `replit.md`
