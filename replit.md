# AcePoker Player - Android Poker Application

## Project Overview
Android poker application using external USB camera (icspring) to scan QR codes on physical playing cards. Connects to dealer's tablet via WebSocket for multiplayer poker games.

## Recent Changes (November 25, 2025)

### CRITICAL FIX: KIOSK Mode Was Blocking USB Permissions
- **ROOT CAUSE IDENTIFIED**: App was installed as Device Owner with KIOSK mode enabled
- **PROBLEM**: KIOSK mode blocked Android system dialogs, including USB permission dialog
- **RESULT**: USB camera could not get permission to scan cards
- **SOLUTION**: Completely removed all KIOSK mode functionality from the app

### Changes Made:
1. ✅ Created special "Device Owner Release" build to remove Device Owner status
2. ✅ User successfully removed Device Owner status using the release tool
3. ✅ Removed all KIOSK mode code from entire codebase:
   - Removed `KioskAdminReceiver` receiver
   - Removed `device_admin.xml` configuration
   - Removed `setupKioskMode()` and secret exit zone functionality
   - Removed all Lock Task Mode code
4. ✅ Restored normal app launcher to `SignUpActivity`
5. ✅ App now runs in normal mode without restrictions

## Current Status
- ✅ App compiles without errors
- ✅ All KIOSK mode code removed
- ✅ Device Owner status removed from tablet
- ⏳ Ready to test USB camera scanning in normal mode

## Project Architecture

### USB Camera Integration
- **Camera Model**: icspring USB camera (VID: 13030, PID: 37409)
- **Detection**: UVC-compatible device
- **Scanning**: ML Kit barcode detection for QR codes
- **Permission Flow**: Standard Android USB permission dialog (no longer blocked!)

### Camera Initialization Sequence
1. Wait for TextureView layout (ViewTreeObserver.OnGlobalLayoutListener)
2. Call `selectDevice()` to find USB camera
3. Request USB permission via standard dialog
4. On permission granted → `onDeviceOpen()` callback
5. Call `openCamera()` to start preview and scanning

### Key Files
- `MainActivity.kt` - Main game screen with camera scanning
- `SignUpActivity.kt` - Player registration (launcher activity)
- `OnlinePlayerActivity.kt` - Dealer discovery and connection
- `USBScannerController.kt` - USB camera control and QR scanning
- `AndroidManifest.xml` - App configuration (KIOSK mode removed)
- `device_filter.xml` - USB device filter for icspring camera

## Next Steps
1. Rebuild project in Android Studio
2. Install on tablet (old version should be uninstalled first)
3. Test USB camera scanning - should now work!
4. Verify USB permission dialog appears when camera is connected
5. Test QR code scanning on physical cards

## User Preferences
- Language: Russian (Русский)
- Communication: Clear, non-technical explanations
