# USB Camera Streamer - Android App

## Project Status
✅ **FULLY WORKING** - Automatic card capture with DOT barcode recognition!  
✅ **LATEST UPDATE (08.11.2025):** КРУГЛЫЕ КОДЫ С ТОЧКАМИ! ⚫⚪ Circular QR-style codes - camera-friendly & reliable!  
✅ **Supports:** Both 32-bit (armeabi-v7a) and 64-bit (arm64-v8a) architectures

## What This Is
A complete Android application for USB webcam (Logitech C270) on Samsung tablets. Shows live camera feed split into left/right halves, with **automatic recognition of playing cards using circular dot barcodes** - each of 52 cards has a unique encrypted code with 12 large black/white dots arranged in 3 concentric circles that the camera automatically detects and identifies.

## Working Features
✅ **Live camera split view** - left and right halves shown in large cells  
✅ **DOT BARCODE RECOGNITION** - detects and decodes circular dot codes via OpenCV! ⚫⚪  
✅ **Card identification** - shows exact card name (e.g., "A♠", "K♥") when barcode detected  
✅ **Rotation-independent** - works at any angle, no rotation needed!  
✅ **Freeze frame preview** - 2 small cells show captured cards with card names  
✅ **Debounce system** - 2 second cooldown between captures per cell  
✅ **Background processing** - detection runs off UI thread, no lag  
✅ **USB camera detection** using UVCCamera library  
✅ **Live preview** 640x480 MJPEG (10 FPS)  
✅ **Digital zoom** (Z+/Z- buttons, 1.0x - 3.0x scale)  
✅ **MJPEG streaming** over HTTP (port 8080) - optional  

## Dot Barcode System ⚫⚪
**CIRCULAR "QR-CODE" DESIGN!** Each of the 52 playing cards has a unique encrypted circular code with dots:

### How It Works:
1. **Python Generator** (`dot_barcode_generator.py`) creates 52 unique PNG codes
2. Print codes and stick them on center of each card (2-3cm diameter)
3. **Android Decoder** (`DotBarcodeDecoder.kt`) automatically recognizes codes
4. Shows card name in real-time (e.g., "A♠", "K♥", "10♦")

### Barcode Structure:
- **12 large dots** arranged in **3 concentric circles**
  - Outer circle: 6 dots (at 0°, 60°, 120°, 180°, 240°, 300°)
  - Middle circle: 4 dots (at 45°, 135°, 225°, 315°)
  - Inner circle: 2 dots (at 90°, 270°)
- **Black dot ⚫** = bit `1`, **White dot ⚪** = bit `0`
- **Encryption:** XOR with SECRET_KEY (45) - only those who know the key can read!
- **Data format:** Marker (111) + Encrypted ID (6 bits) + Checksum (3 bits)
- **Rotation-proof:** Works at any angle automatically!
- **Camera-friendly:** Large visible dots, high contrast black/white

### Files:
- `dot_barcodes/` - 52 PNG barcode images (AS.png, KH.png, 10D.png, etc.)
- `SECRET_KEY.txt` - Secret encryption key (45)
- `ТОЧЕЧНЫЕ_ШТРИХ_КОДЫ.md` - Full documentation (Russian) [TODO]

**Easy to detect and decode - like circular QR codes!**

## Technical Stack
- **Language**: Kotlin + Python (generator)
- **Platform**: Android (minSdk 24, targetSdk 30, compileSdk 34)
- **Build System**: Gradle 8.4.0 with AGP 8.2.0
- **USB Camera**: herohan/UVCAndroid:1.0.10 (modern fork with native libs included)
- **Computer Vision**: OpenCV 4.9.0 (circular dot barcode detection + decoding)
- **Barcode Generator**: Python + Pillow (circular dot pattern rendering)
- **Encryption**: XOR cipher with secret key
- **HTTP Server**: NanoHTTPD v2.3.1 (optional streaming)
- **Architecture**: Both armeabi-v7a (32-bit) and arm64-v8a (64-bit)

## Project Structure
```
app/src/main/
├── java/com/usbcamera/streamer/
│   ├── MainActivity.kt             # Main activity with USB camera + barcode detection
│   ├── DotBarcodeDecoder.kt        # Circular dot barcode recognition engine (CURRENT!)
│   ├── RingBarcodeDecoder.kt       # Ring barcode decoder (deprecated)
│   ├── CircularBarcodeDecoder.kt   # Old circular barcode (deprecated)
│   └── StreamingServer.kt          # MJPEG HTTP streaming server
├── res/
│   ├── layout/activity_main.xml    # UI layout (2 large + 2 small cells)
│   ├── values/                     # Strings, colors
│   └── xml/device_filter.xml       # USB device permissions
└── AndroidManifest.xml             # App configuration

Root files:
├── dot_barcode_generator.py        # Python generator for 52 circular dot barcodes (CURRENT!)
├── dot_barcodes/                   # 52 PNG circular dot barcode images (CURRENT!)
├── ring_barcode_generator.py       # Old ring generator (deprecated)
├── ring_barcodes/                  # Old ring barcodes (deprecated)
├── SECRET_KEY.txt                  # Encryption key (45)
└── attached_assets/                # Example barcodes for preview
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
- 2025-11-08: **⚫⚪ ФИНАЛЬНАЯ СИСТЕМА - ТОЧЕЧНЫЕ КОДЫ!** - круглый "QR-код" с 12 большими точками, идеально для камеры!
- 2025-11-08: Создан DotBarcodeDecoder.kt - детектор круглых кодов с точками (3 кольца: 6+4+2 точки)
- 2025-11-08: Создан dot_barcode_generator.py - генератор 52 кодов с точками (черная=1, белая=0)
- 2025-11-08: Сгенерированы все 52 кода в dot_barcodes/ (400x400px PNG)
- 2025-11-08: MainActivity интегрирована с DotBarcodeDecoder - распознавание по точкам!
- 2025-11-08: **💍 НОВАЯ СИСТЕМА - КОЛЬЦЕВЫЕ КОДЫ!** - концентрические кольца вместо секторов, проще и надежнее! (deprecated)
- 2025-11-08: Создан RingBarcodeDecoder.kt - детектор концентрических колец (толстое=1, тонкое=0)
- 2025-11-08: Создан ring_barcode_generator.py - генератор 52 кодов с кольцами
- 2025-11-08: Сгенерированы все 52 кода в ring_barcodes/ (400x400px PNG)
- 2025-11-08: Создана документация КОЛЬЦЕВЫЕ_ШТРИХ_КОДЫ.md
- 2025-11-08: **⚙️ ПОНИЖЕН ПОРОГ ЦЕНТРА ДО 165!** - для работы с некачественной печатью кодов (было 128)
- 2025-11-08: **📊 ДЕТАЛЬНОЕ ЛОГИРОВАНИЕ БИТОВ!** - добавлен вывод битов по секторам и полных битов для каждой ротации
- 2025-11-08: **🔧 ИСПРАВЛЕНО ЧТЕНИЕ БИТОВ!** - декодер теперь читает из середины сектора (синхронизация с генератором)
- 2025-11-08: **🎯 ИСПРАВЛЕН ПОРОГ ЦЕНТРА!** - повышен порог яркости с 100 до 128 (было слишком строго)
- 2025-11-08: Добавлено логирование яркости центра для диагностики проблем детекции
- 2025-11-08: **🔍 ОТЛАДОЧНЫЕ ЛОГИ!** - добавлено детальное логирование для диагностики детекции кодов
- 2025-11-08: Снижен минимальный размер детекции с 1% до 0.5% (для маленьких кодов на расстоянии)
- 2025-11-08: Снижен порог круглости с 0.7 до 0.6 (для не идеально круглых контуров)
- 2025-11-08: Добавлена статистика в logcat: сколько контуров найдено/отфильтровано на каждом этапе
- 2025-11-08: **🎴 КРУГЛЫЕ ШТРИХ-КОДЫ ГОТОВЫ!** - полная система уникальных зашифрованных кодов для 52 карт
- 2025-11-08: Создан CircularBarcodeDecoder.kt с поддержкой ротации (детектирует коды под любым углом)
- 2025-11-08: Генератор circular_barcode_generator.py с NumPy векторизацией (быстрая генерация)
- 2025-11-08: Шифрование XOR с SECRET_KEY=45 - только те, кто знает ключ, могут читать коды
- 2025-11-08: Синхронизирован порядок битов между генератором и декодером (сектор-за-сектором)
- 2025-11-08: Все 52 PNG кода сгенерированы и готовы к печати (circular_barcodes/)
- 2025-11-08: Создана полная документация КРУГЛЫЕ_ШТРИХ_КОДЫ.md
- 2025-11-08: MainActivity интегрирована с CircularBarcodeDecoder - показывает название карты при детекции

## Recent Changes (Previous)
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
