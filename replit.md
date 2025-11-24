# AcePoker QR Scanner Integration

## Overview
This project integrates a highly accurate, lighting-independent QR code-based card scanning system into the AcePoker suite's native Android applications (Dealer and Players). Utilizing Google ML Kit Barcode Scanning, it replaces an existing ML-based scanner to achieve 100% accurate card recognition, significantly improving the reliability and user experience of the poker platform. The system supports both USB cameras for the Dealer app and embedded cameras for the Player app, ensuring seamless operation across different devices.

## Recent Improvements
-   **USB Permission Dialog Fix (Nov 24, 2025)**: Fixed Android 10+ bug where USB camera permission dialog wouldn't appear. Solution: Lowered `targetSdk` from 34 to 27 in `build.gradle.kts`. This is a known Android platform bug (Issue Tracker #145082934) affecting targetSdk 28+ on Android 10+. Since APK is distributed directly (not via Google Play), targetSdk 27 is acceptable and ensures USB permission dialogs work correctly on all devices.
-   **Dealer Discovery Timeout Fix (Nov 24, 2025)**: Increased dealer discovery timeout from 8s to 20s with 2 automatic retries in `DiscoveryListener.kt`. Players now connect successfully in 1 attempt instead of requiring 5-8 manual retries. Total discovery time: up to 40 seconds (20s × 2 attempts) before showing error.
-   **USB Camera TextureView Deferred Start (Nov 24, 2025)**: Fixed race condition where USB camera would fail to start if TextureView wasn't ready. `USBScannerController.kt` now checks TextureView availability (size > 0) before starting camera. If not ready, sets `pendingStart` flag and waits for `onSurfaceTextureAvailable` callback to automatically start camera when TextureView is ready. Eliminates "TextureView not available" errors on slower devices.
-   **Secret Exit Zone for Admin Exit (Nov 22, 2025)**: Lock Task Mode blocks physical BACK button at system level. Solution: Added invisible 80x80dp zone in top-right corner of all activities in **both apps** (Players: SignUpActivity, MainActivity, OnlinePlayerActivity | Dealer: DealerDashboardActivity, TableActivity). Tap 5 times within 3 seconds → password dialog appears. Password "admin123" (configurable). stopLockTask() + finish()/finishAffinity() on correct password. Works on all screens during gameplay and connection for both dealer and player tablets.
-   **Lock Task Mode Fix (Nov 22, 2025)**: Fixed critical bug where isLockTaskPermitted() was checked BEFORE setLockTaskPackages(), preventing Lock Task Mode activation. Now whitelist is set first, then startLockTask() is called.
-   **Kiosk Mode for Poker Club Deployment**: Professional lock-down system for commercial tablets:
    - **Always-On Screen**: `FLAG_KEEP_SCREEN_ON` prevents screen timeout during games
    - **Auto-Unlock**: `KeyguardManager` + `setShowWhenLocked` automatically unlocks screen without physical buttons
    - **Lock Task Mode**: Full kiosk mode (requires Device Owner setup via ADB) - HOME/Recent Apps buttons hidden
    - **BACK Button Blocking**: `onBackPressed()` and `onKeyLongPress()` prevent accidental exit
    - **Fullscreen Immersive**: System bars auto-hide with `SYSTEM_UI_FLAG_IMMERSIVE_STICKY`
    - **Device Admin**: `KioskAdminReceiver` class handles device policy management
    - **Setup Guide**: Complete ADB instructions in `KIOSK_MODE_SETUP.md` for poker club deployment
-   **Modern Betting Interface**: Redesigned betting controls with XML gradients:
    - Left column: +/- buttons (58x50dp) for Big Blind adjustments
    - Center column: Dark recessed slider track (220dp) + 2.0x/5.0x multiplier buttons (104x50dp) below
    - Right column: Large green circular ACTION button (120dp) with gradient and glow
    - Dark rounded container (#4A4A4A) with XML gradient, shadow, and 28dp corner radius
    - Beige buttons with multi-layer XML drawables (bevel effect, highlights, inner shadows)
    - **Fixed RAISE Loop Bug**: Slider now starts at CALL amount (not minRaise). Button shows CALL when slider at minimum position, RAISE only when amount exceeds call. Prevents infinite raise cycle between players.
-   **Join Request Queue**: Dealer app now uses a queue system (`ArrayDeque`) to handle multiple simultaneous join requests. All requests are processed sequentially, preventing lost requests when multiple players connect at once.
-   **Retry Button on Player Wait Screen**: Players see a retry button after 15 seconds if dealer approval hasn't arrived, allowing them to resend their join request if it was lost.
-   **Badge Display**: Player badges always show card backs (not open cards), even for local player. Open cards are only visible in the pocket container at bottom of screen.
-   **Timer Protection**: Action timer stops if local player hasn't scanned cards yet, preventing time pressure during scanning. Timer includes duplicate-start protection.
-   **QR Code Rotation Support**: ML Kit now receives proper rotation parameter (0/90/180/270°) for USB camera frames. Configurable via `USBScannerController.cameraRotation` in `MainActivity.kt` line 246. This fixes issues where QR codes appear rotated due to USB camera orientation.
-   **Automatic WiFi→LAN Network Switching**: After join approval from dealer, player app automatically switches from WiFi to Ethernet (LAN) using modern Android NetworkRequest API. Uses `ConnectivityManager.bindProcessToNetwork()` to bind all connections (including WebSocket) to Ethernet while keeping WiFi as fallback. Graceful degradation if Ethernet unavailable.

## User Preferences
- Prefers Russian language communication
- Requires strict validation: only detect codes with clear black outline, orientation marker, and all dots visible
- Prioritizes speed and accuracy in card detection

## System Architecture

### AcePoker Suite Structure
The AcePoker suite consists of `AcePoker_Dealer` (Samsung Tablets with USB Camera) and `AcePoker_Players` (phones/tablets with built-in cameras), communicating initially over WiFi. After join approval, player apps automatically switch to LAN (Ethernet) for stable local network connection.

### Card Detection System
Both applications share identical QR scanning technology:
-   **Core Technology**: Google ML Kit Barcode Scanning for robust QR code detection.
-   **Card Conversion**: `QRBarcodeDecoder` and `CardConverter` translate QR codes (e.g., "AS") into `Card/GCard` objects.
-   **Stability System**: A 2-frame consistency check ensures detection stability.
-   **USB Camera Integration (Dealer & Players)**: Utilizes `herohan/UVCAndroid` for USB cameras (e.g., Logitech C270), providing live preview, digital zoom, and efficient frame processing (NV21 → RenderScript → Bitmap → ML Kit). Features persistent `CameraHelper` with **smart permission management** - USB device permissions are cached and reused, eliminating repeated permission dialogs. Camera continues running during lifecycle changes (onPause/onResume) when scanning is active.
-   **Embedded Camera Integration (Players)**: Integrates QR scanning directly into `MainActivity` using `ScannerController` for lifecycle-aware camera management.
-   **QR Code Design**: Standard QR codes, one per card, generated via Python, designed for reliable scanning under various lighting conditions.
-   **Android Platform**: Targets Android (minSdk 24, targetSdk 27, compileSdk 34) supporting armeabi-v7a and arm64-v8a. TargetSdk intentionally set to 27 to avoid Android 10+ USB permission dialog bug (affects targetSdk 28+).
-   **UI/UX**: Scanned cards are displayed in a `FrameLayout`, initially as card backs, revealed by a touch-and-hold gesture. Camera activation and display are managed to enhance privacy and provide a clean interface. During scanning, a large "SCANNING..." overlay appears with a small camera debug window (200x150dp) in the top-right corner for troubleshooting.
-   **Action Timer Delay**: The action timer for local players is delayed until their pocket cards are scanned, preventing premature time pressure. The timer logic uses explicit checks (`isOurTurn` and `haveScannedCards`) with debug logging for all timer start conditions. Timer startup is routed through `safeUiUpdate` to ensure proper sequencing with card detection. Cards are validated by stage (`lastScannedStage`) to prevent old cards from previous hands being counted as scanned.
-   **Dealer Scanned Cards**: The system ensures scanned community cards are accurately passed to the server and displayed on the table, with a consistent card format (`[s|h|d|c][2-9|t|j|q|k|a]`).
-   **Permission Management**: USB camera permissions are requested only once per session. The `currentDevice` reference is preserved across camera restarts, preventing repeated permission dialogs. Players app only stops USB camera when scanning is inactive (`shouldScan = false`).
-   **Network Management**: `NetworkSwitcher` class handles automatic WiFi→LAN switching using modern Android APIs. On Android 10+, uses `requestNetwork()` + `bindProcessToNetwork()` instead of deprecated `setWifiEnabled()`. Checks all available networks (not just active) to detect Ethernet. Network callbacks handle automatic fallback to WiFi if Ethernet is lost.

## External Dependencies
-   **USB Camera Library**: `herohan/UVCAndroid:1.0.10`
-   **Barcode Scanning**: Google ML Kit Barcode Scanning 17.2.0
-   **QR Generation**: Python with `qrcode` library