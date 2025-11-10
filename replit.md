# USB Camera Streamer - Android App

## Overview
This project is a fully functional Android application designed to stream live video from a USB webcam (specifically, a Logitech C270) connected to Samsung tablets. Its primary purpose is to automatically recognize playing cards using **QR code system**. Each of the 52 playing cards features a standard QR code that can be printed on any black & white printer. The application uses Google ML Kit Barcode Scanning for fast, reliable detection under any lighting conditions, displaying the card's name upon recognition.

## User Preferences
- Prefers Russian language communication
- Requires strict validation: only detect codes with clear black outline, orientation marker, and all dots visible
- Prioritizes speed and accuracy in card detection

## System Architecture
The application features a live camera split view, displaying the feed in two large cells. It incorporates **ML Kit Barcode Scanning** for fast, reliable QR code detection. Upon detection, the exact card name (e.g., "A♠", "K♥") is displayed. A freeze-frame preview shows captured cards with their names in two smaller cells. A debounce system (2-second cooldown per cell) prevents duplicate captures. Detection processes run on a background thread to ensure a smooth UI.

Key technical implementations include:
- **USB Camera Detection**: Utilizes the `herohan/UVCAndroid:1.0.10` library for robust USB camera integration.
- **Live Preview**: Provides a 640x480 MJPEG stream at 10 FPS.
- **Digital Zoom**: Functionality for 1.0x to 3.0x scaling.
- **MJPEG Streaming**: Optional HTTP streaming server on port 8080.
- **Camera Optimization**: Autofocus enabled, sharpness=100, contrast=80 for clear detection.
- **Performance**: Frame skipping (every 2nd frame processed) for optimal speed.
- **QR Code System (NEW!)**:
    - **Technology**: Google ML Kit Barcode Scanning (industry standard)
    - **Design**: Standard QR codes, one per card (e.g., "AS" for Ace of Spades)
    - **Generation**: Python script (`qr_generator.py`) creates 52 QR codes
    - **Decoding**: `QRBarcodeDecoder.kt` handles ML Kit integration and card name conversion
    - **Print**: Works with any black & white printer (no color printer needed!)
    - **Reliability**: Works under any lighting conditions, automatic error correction
    - **Size**: Recommended 2x2 cm per card for optimal scanning

The application is built for Android (minSdk 24, targetSdk 30, compileSdk 34) and supports both 32-bit (armeabi-v7a) and 64-bit (arm64-v8a) architectures. The UI layout (`activity_main.xml`) is structured with two large and two small cells for camera feed and captured card previews.

## External Dependencies
- **USB Camera Library**: `herohan/UVCAndroid:1.0.10`
- **Barcode Scanning**: Google ML Kit Barcode Scanning 17.2.0
- **HTTP Server**: NanoHTTPD v2.3.1 (for optional MJPEG streaming)
- **QR Generation**: Python with qrcode library

## Recent Changes (Nov 10, 2025)
- **MAJOR PIVOT (23:15)**: Switched from 4-color circular barcodes to standard QR codes
  - Reason: Color barcodes failed due to threshold issues (black square not detectable without affecting colored dots)
  - Solution: ML Kit Barcode Scanning with standard QR codes
  - Benefits: Works with B/W printer, reliable under any lighting, industry-standard technology
- Created `qr_generator.py` to generate 52 QR codes (one per card)
- Implemented `QRBarcodeDecoder.kt` using Google ML Kit
- Replaced OpenCV dependency with ML Kit Barcode Scanning
- Updated MainActivity to use QR scanner instead of color decoder
- Removed deprecated files: `color_barcodes/`, `ColorBarcodeDecoder.kt`, `color_barcode_generator.py`

## Debugging QR System
To diagnose detection issues:
1. Open Android Studio Logcat
2. Filter by "QRBarcodeDecoder"
3. Look for messages:
   - `✅ QR-код распознан: AS → A♠` → successful detection
   - `⚠️ QR-код не является картой: XYZ` → QR code found but not a valid card
   - `🎴 Найдено карт: N` → summary of detected cards
4. Print QR codes at 2x2 cm for optimal scanning
5. Ensure good lighting and camera focus (40-60cm distance)
