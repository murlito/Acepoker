# USB Camera Streamer - Android App

## Overview
This project is a fully functional Android application designed to stream live video from a USB webcam (specifically, a Logitech C270) connected to Samsung tablets. Its primary purpose is to automatically recognize playing cards using a unique system of circular dot barcodes. Each of the 52 playing cards features an encrypted, rotation-independent barcode consisting of 12 large black/white dots arranged in three concentric circles. The application detects and identifies these codes in real-time, displaying the card's name. This system provides a robust and camera-friendly solution for automated card identification in various applications, offering high reliability and ease of use.

## User Preferences
No specific user preferences were provided in the original document.

## System Architecture
The application features a live camera split view, displaying the feed in two large cells. It incorporates a sophisticated circular dot barcode recognition engine via OpenCV, capable of detecting and decoding these unique codes at any angle. Upon detection, the exact card name (e.g., "A♠", "K♥") is displayed. A freeze-frame preview shows captured cards with their names in two smaller cells. A debounce system (2-second cooldown per cell) prevents duplicate captures. Detection processes run on a background thread to ensure a smooth UI.

Key technical implementations include:
- **USB Camera Detection**: Utilizes the `herohan/UVCAndroid` library for robust USB camera integration.
- **Live Preview**: Provides a 640x480 MJPEG stream at 10 FPS.
- **Digital Zoom**: Functionality for 1.0x to 3.0x scaling.
- **MJPEG Streaming**: Optional HTTP streaming server on port 8080.
- **Barcode System**:
    - **Design**: Circular "QR-code" style with 12 large dots in 3 concentric circles (6 outer, 4 middle, 2 inner).
    - **Orientation Marker**: Black square (24×24px) at the TOP of each code - helps detector instantly identify rotation (180x faster than angle sweep!).
    - **Encoding**: Black dot = bit 1, White dot = bit 0.
    - **Encryption**: XOR with a `SECRET_KEY` (currently 45) for secure identification.
    - **Data Format**: Marker (111) + Encrypted ID (6 bits) + Checksum (3 bits).
    - **Generation**: Python script (`dot_barcode_generator.py`) creates 52 unique PNG barcode images with orientation markers.
    - **Decoding**: `DotBarcodeDecoder.kt` handles real-time recognition, rotation detection, and decryption.

The application is built for Android (minSdk 24, targetSdk 30, compileSdk 34) and supports both 32-bit (armeabi-v7a) and 64-bit (arm64-v8a) architectures. The UI layout (`activity_main.xml`) is structured with two large and two small cells for camera feed and captured card previews.

## External Dependencies
- **USB Camera Library**: `herohan/UVCAndroid:1.0.10`
- **Computer Vision**: OpenCV 4.9.0 (for circular dot barcode detection and decoding)
- **HTTP Server**: NanoHTTPD v2.3.1 (for optional MJPEG streaming)
- **Barcode Generation**: Python with Pillow library