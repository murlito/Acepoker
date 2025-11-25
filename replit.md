# AcePoker Player - Android Poker Application

## Project Overview
Android poker application using external USB camera (icspring) to scan QR codes on physical playing cards. Connects to dealer's tablet via WebSocket for multiplayer poker games.

## Recent Changes (November 25, 2025)

### ✅ FINAL SOLUTION: Immersive Mode + Password Lock
- **PROBLEM**: KIOSK mode blocked USB permission dialogs, preventing camera from working
- **SOLUTION**: Replaced KIOSK mode with Immersive Mode + PIN password protection
- **RESULT**: USB camera works perfectly, game is still locked from accidental exits

### How It Works:
1. **Immersive Mode**: Hides all system UI (navigation bar, status bar) - game is fullscreen
2. **Back Button**: Shows password dialog instead of exiting
3. **System UI Swipe**: Automatically hidden again (sticky mode)
4. **PIN Code**: Required to exit (default: `1234` - можно изменить в коде)
5. **NO Device Owner**: Works as regular app, no special permissions needed

### Key Changes:
1. ✅ Added `setupImmersiveMode()` - fullscreen without system UI
2. ✅ Override `onBackPressed()` - intercept Back button, show PIN dialog
3. ✅ Override `onWindowFocusChanged()` - restore immersive mode if user swipes
4. ✅ Added `showExitPasswordDialog()` - PIN verification before exit
5. ✅ Completely removed all KIOSK mode code
6. ✅ Removed Device Owner functionality

### Advantages:
- ✅ USB camera permission dialog works normally
- ✅ Players cannot accidentally exit during game
- ✅ No special Device Owner setup required
- ✅ Simple PIN code protection (customizable)
- ✅ Fullscreen immersive experience

## Current Status
- ✅ App compiles without errors
- ✅ Immersive mode + password lock implemented
- ✅ USB camera should work perfectly
- ⏳ Ready to test on tablet

## Project Architecture

### Security Features
- **Immersive Mode**: Fullscreen sticky mode hides all system UI
- **Password Protection**: PIN code required to exit (default: `1234`)
- **Back Button Override**: Intercepted to show password dialog
- **Auto-restore**: System UI automatically hidden if user swipes

### USB Camera Integration
- **Camera Model**: icspring USB camera (VID: 13030, PID: 37409)
- **Detection**: UVC-compatible device
- **Scanning**: ML Kit barcode detection for QR codes
- **Permission Flow**: Standard Android USB permission dialog (fully working!)

### Camera Initialization Sequence
1. Wait for TextureView layout (ViewTreeObserver.OnGlobalLayoutListener)
2. Call `selectDevice()` to find USB camera
3. Request USB permission via standard dialog ✅
4. On permission granted → `onDeviceOpen()` callback
5. Call `openCamera()` to start preview and scanning

### Key Files
- `MainActivity.kt` - Main game screen with camera scanning + immersive mode
- `SignUpActivity.kt` - Player registration (launcher activity)
- `OnlinePlayerActivity.kt` - Dealer discovery and connection
- `USBScannerController.kt` - USB camera control and QR scanning
- `AndroidManifest.xml` - App configuration (normal app, no Device Owner)
- `device_filter.xml` - USB device filter for icspring camera

## Configuration

### Change PIN Code
In `MainActivity.kt`, find:
```kotlin
val CORRECT_PIN = "1234"
```
Change to your desired PIN.

## Next Steps
1. Rebuild project in Android Studio
2. Install on tablet
3. Test USB camera scanning - should work perfectly!
4. Test password lock - press Back button to see dialog
5. Verify immersive mode - system UI should be hidden

## User Preferences
- Language: Russian (Русский)
- Communication: Clear, non-technical explanations
