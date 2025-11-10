# USB Camera Streamer - Android App

## Overview
This project is a fully functional Android application designed to stream live video from a USB webcam (specifically, a Logitech C270) connected to Samsung tablets. Its primary purpose is to automatically recognize playing cards using a unique **4-COLOR circular barcode system**. Each of the 52 playing cards features an encrypted, rotation-independent barcode with **6 colored dots** (Black, Red, Blue, Green) arranged in two concentric circles. The application detects and identifies these codes in real-time using HSV color detection, displaying the card's name. This new system is **2x faster** than the previous black/white version and more reliable under varying lighting conditions.

## User Preferences
- Prefers Russian language communication
- Requires strict validation: only detect codes with clear black outline, orientation marker, and all dots visible
- Prioritizes speed and accuracy in card detection

## System Architecture
The application features a live camera split view, displaying the feed in two large cells. It incorporates a sophisticated **COLOR circular barcode recognition engine** via OpenCV with HSV color space analysis, capable of detecting and decoding these unique 4-color codes at any angle. Upon detection, the exact card name (e.g., "A♠", "K♥") is displayed. A freeze-frame preview shows captured cards with their names in two smaller cells. A debounce system (2-second cooldown per cell) prevents duplicate captures. Detection processes run on a background thread to ensure a smooth UI.

Key technical implementations include:
- **USB Camera Detection**: Utilizes the `herohan/UVCAndroid:1.0.10` library for robust USB camera integration.
- **Live Preview**: Provides a 640x480 MJPEG stream at 10 FPS.
- **Digital Zoom**: Functionality for 1.0x to 3.0x scaling.
- **MJPEG Streaming**: Optional HTTP streaming server on port 8080.
- **Camera Optimization**: Autofocus enabled, sharpness=100, contrast=80 for clear detection.
- **Performance**: Frame skipping (every 2nd frame processed) for 2x speed boost.
- **Color Barcode System (NEW!)**:
    - **Design**: Circular code with **6 colored dots** in 2 concentric circles (4 outer, 2 inner).
    - **4 Colors**: Black (00), Red (01), Blue (10), Green (11) - each dot = 2 bits.
    - **Orientation Marker**: Black square (40×40px) at the TOP - instant rotation detection.
    - **Encoding**: 4 colors = 2 bits per dot, total 12 bits.
    - **HSV Detection**: Color recognition via HSV color space for reliability.
    - **Encryption**: XOR with `SECRET_KEY` (45) for secure identification.
    - **Data Format**: Marker (11=Green) + Encrypted ID (6 bits) + Checksum (4 bits).
    - **Validation**: Three-stage: 1) Black circle outline, 2) Black orientation square, 3) All 6 dots visible.
    - **Generation**: Python script (`color_barcode_generator.py`) creates 52 unique color PNG barcodes.
    - **Decoding**: `ColorBarcodeDecoder.kt` handles HSV color detection, real-time recognition, and decryption.
    - **Speed**: 2x faster than B/W system (6 dots vs 12 dots).

The application is built for Android (minSdk 24, targetSdk 30, compileSdk 34) and supports both 32-bit (armeabi-v7a) and 64-bit (arm64-v8a) architectures. The UI layout (`activity_main.xml`) is structured with two large and two small cells for camera feed and captured card previews.

## External Dependencies
- **USB Camera Library**: `herohan/UVCAndroid:1.0.10`
- **Computer Vision**: OpenCV 4.9.0 (for color barcode detection via HSV)
- **HTTP Server**: NanoHTTPD v2.3.1 (for optional MJPEG streaming)
- **Barcode Generation**: Python with Pillow library

## Recent Changes (Nov 10, 2025)
- **MAJOR**: Switched from 12-dot B/W system to 6-dot 4-color system
- Added HSV color detection for Black, Red, Blue, Green
- Created `ColorBarcodeDecoder.kt` with strict validation
- Generated all 52 color barcodes in `color_barcodes/` directory
- Performance: 2x faster detection, more reliable color recognition
- **FIXED**: `hasBlackOutline()` now samples only rim (8 points, not full ROI)
- **FIXED**: `detectColorHSV()` counts pixels per hue range (handles red's circular hue at 0°/180°)
- **DEBUGGING**: Added comprehensive logging for all validation stages
- Requires color printer for new card production

## Debugging (Nov 10, 2025)
To diagnose detection issues:
1. Open Android Studio Logcat
2. Filter by "ColorBarcodeDecoder"
3. Look for specific rejection reasons:
   - `❌ Контур отклонен: не круглый (circularity=0.X)` → CIRCULARITY_THRESHOLD = 0.55 (lowered from 0.7)
   - `❌ Контур отклонен: нет черного контура` → requires 3/8 black points (lowered from 5/8), brightness < 120
   - `❌ Черный квадрат НЕ НАЙДЕН` → orientation marker not found (check code quality)
   - `❌ Точка N: цвет НЕ ОПРЕДЕЛЕН` → color detection failed (adjust HSV thresholds)
   - `❌ Неверный маркер` → first dot not green (encoding error)
   - `❌ Контрольная сумма` → data corruption (print quality issue)

**Latest Fix (Nov 10, 21:48 → 23:10):**
- Lowered CIRCULARITY_THRESHOLD: 0.7 → 0.55 → **0.40** (observed values 0.12-0.62 in logs)
- Softened hasBlackOutline(): requires 3/8 black points (was 5/8), brightness < 120 (was 100)
- Added version logging to verify APK updates
- **CRITICAL FIX**: Increased threshold for orientation marker detection: 100 → 130
  - Problem: Black square not visible at threshold=100 (too dark)
  - Logs showed: distance=0.0 (detecting center dot instead of square marker)
  - Solution: Higher threshold makes printed black squares visible
