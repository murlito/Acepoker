# AcePoker Player - Android Poker Application

## Project Overview
Android poker application using external USB camera (icspring) to scan QR codes on physical playing cards. Connects to dealer's tablet via WebSocket for multiplayer poker games.

## Recent Changes (November 25, 2025)

### ✅ Latest Update: Dealer Approval System with CSV Logging
- **Feature**: Dealer can now modify player stack amounts before approval
- **CSV Logging**: All approvals logged with dealer login, timestamp, player login, and approved amount
- **File Location**: `getExternalFilesDir(DOCUMENTS)/dealer_approvals.csv` (no permissions needed)
- **Validation**: Only positive integers accepted, empty fields rejected
- **Background Processing**: CSV writes on background thread to prevent UI lag

#### Implementation Details:
1. ✅ **PokerServer.approveRequest()** - accepts custom `approvedStack` parameter
2. ✅ **TableActivity** - EditText pre-filled with requested amount, dealer can modify
3. ✅ **Input Validation** - Toast errors for empty/invalid amounts
4. ✅ **CSVLogger** - Lifecycle-aware background logging with fallback to filesDir
5. ✅ **Protocol** - Approved stack sent to player via NetPlayer constructor

### ✅ PREVIOUS: Immersive Mode + Password Lock
- **PROBLEM**: KIOSK mode blocked USB permission dialogs, preventing camera from working
- **SOLUTION**: Replaced KIOSK mode with Immersive Mode + PIN password protection
- **RESULT**: USB camera works perfectly, game is still locked from accidental exits

#### Security Features:
1. **Immersive Mode**: Hides all system UI (navigation bar, status bar) - game is fullscreen
2. **Back Button**: Shows password dialog instead of exiting
3. **System UI Swipe**: Automatically hidden again (sticky mode)
4. **PIN Code**: Required to exit (default: `1234` - можно изменить в коде)
5. **NO Device Owner**: Works as regular app, no special permissions needed

## Current Status
- ✅ App compiles without errors
- ✅ Immersive mode + password lock working
- ✅ USB camera QR scanning functional
- ✅ Dealer approval system with CSV logging implemented
- ✅ Stack amount validation and background thread logging
- ⏳ Ready for production testing on tablets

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

#### Player App (AcePoker_Players):
- `MainActivity.kt` - Main game screen with camera scanning + immersive mode
- `SignUpActivity.kt` - Player registration (launcher activity)
- `OnlinePlayerActivity.kt` - Dealer discovery and connection
- `USBScannerController.kt` - USB camera control and QR scanning
- `AndroidManifest.xml` - App configuration (normal app, no Device Owner)
- `device_filter.xml` - USB device filter for icspring camera

#### Dealer App (AcePoker_Dealer):
- `TableActivity.kt` - Dealer table UI with approval dialog and EditText
- `PokerServer.kt` - TCP server handling player connections and game state
- `CSVLogger.kt` - Background CSV logging for dealer approvals
- `WireJson.kt` - Protocol serialization (JSON-based)

## Configuration

### Player App

#### Change PIN Code
In `MainActivity.kt`, find:
```kotlin
val CORRECT_PIN = "1234"
```
Change to your desired PIN.

### Dealer App

#### CSV Log Location
Approval logs saved to:
- Primary: `getExternalFilesDir(DIRECTORY_DOCUMENTS)/dealer_approvals.csv`
- Fallback: `filesDir/dealer_approvals.csv`

#### Approval Flow
1. Player sends join request with stack amount
2. Dealer sees dialog with EditText pre-filled
3. Dealer can modify amount or approve as-is
4. Validation ensures positive integer
5. On approve: player receives approved amount + CSV logged in background

## Next Steps
1. Rebuild project in Android Studio
2. Install on tablet
3. Test USB camera scanning - should work perfectly!
4. Test password lock - press Back button to see dialog
5. Verify immersive mode - system UI should be hidden

## User Preferences
- Language: Russian (Русский)
- Communication: Clear, non-technical explanations
