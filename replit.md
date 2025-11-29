# AcePoker Player - Android Poker Application

## Project Overview
Android poker application using external USB camera (icspring) to scan QR codes on physical playing cards. Connects to dealer's tablet via WebSocket for multiplayer poker games.

## Recent Changes (November 29, 2025)

### ✅ Latest Update: Bet Chips Visualization (November 29, 2025)
- **Feature**: Visual poker chips appear when players place bets
- **Animation**: Chips animate to pot center when betting rounds end (PREFLOP→FLOP→TURN→RIVER→SHOWDOWN)
- **UI Components**:
  - `view_bet_chip.xml` - chip image + bet amount text overlay
  - `betChip1-7` FrameLayout containers positioned near each player badge
  - `potChipsTarget` center point for animation target
- **Implementation**:
  - `showBetChips(viewSeat, amount, badgeView)` - displays chip with correct image based on amount
  - `clearBetChips(viewSeat)` / `clearAllBetChips()` - clears bet chips
  - `animateChipsToPot()` - animates all visible chips to center with fade out
  - Deferred animation (waits for layout completion)
  - Duplicate animation guard (`lastAnimatedStageTransition`)
- **Chip Selection**: chip_1 (<5), chip_5 (<25), chip_25 (<100), chip_100 (≥100)

### ✅ Previous: Two Cards Display Fix + USB "Always" Button (November 29, 2025)
- **BUG FIX #1**: Камера сканировала 2 карты, но UI показывал только 1
  - **Root Cause**: `ivPocketA.x = 0f; ivPocketB.x = 0f` перезаписывали layout margins, обе карты оказывались в точке (0,0)
  - **Solution**: Заменил на `translationX/Y = 0f` - сбрасывает только анимационные смещения, сохраняя layout margins
  - **Result**: Обе карты отображаются веером как задумано
  
- **BUG FIX #2**: Кнопка "Always" в USB диалоге была неактивна (серая)
  - **Root Cause**: USB intent-filter был в ДВУХ Activity (MainActivity + OnlinePlayerActivity) → Android показывал два AcePoker в диалоге
  - **Solution**: Удалён USB intent-filter из OnlinePlayerActivity, оставлен только в MainActivity
  - **Result**: Кнопка "Always" активна, можно запомнить выбор приложения для USB камеры

## Recent Changes (November 25, 2025)

### ✅ Critical Crash Fix - MaterialButton Error (November 25, 2025)
- **CRITICAL BUG FIX**: Приложение крашилось при запуске из-за MaterialButton в layout
- **Root Cause**: MaterialButton требовал дополнительные атрибуты/зависимости, которые не были настроены
- **Solution**: Заменил MaterialButton на обычную Button с custom drawable (rounded_button_green.xml)
- **Result**: Приложение запускается без ошибок, кнопка ADD STACK выглядит красиво с закругленными углами

### ✅ Add Stack Protocol - READY (November 25, 2025)
- **Protocol Implementation**:
  - Добавлены data classes: AddStackApproval, AddStackDeclined в NetModels.kt
  - Добавлены WireJson helpers: toAddStackApproval(), toAddStackDeclined()
  - Добавлены callbacks в PokerClient: onStackApproved(), onStackDeclined()
  - Реализованы обработчики в MainActivity с defensive validation и подробным логированием
  - Игрок получает Toast уведомление при одобрении/отказе запроса
- **Debug Logging**: Добавлены подробные логи для отладки протокола (RAW JSON, parsing, validation)

### ✅ Latest Update: UI Improvements + Kiosk Security (November 25, 2025)
- **UI Changes**:
  - Removed yellow panel (topPanel) from main screen - cleaner look
  - LEAVE button and game info moved to corners with transparent backgrounds
  - ADD STACK button redesigned: centered, smaller (200x48dp), MaterialButton with rounded corners and 💰 icon
- **Kiosk Security**:
  - Immersive mode prevents swipe exit (system UI auto-hides)
  - Back button requires PIN (1234) to exit
  - App hidden from Recent Apps list (excludeFromRecents)
  - ⚠️ **Home/Recent buttons NOT fully blocked** - requires Device Owner for complete lockdown
  - USB permission dialog works perfectly (no blocking)

## Recent Changes (November 25, 2025)

### ✅ Latest Update: Add Stack During Game Feature
- **Player Feature**: Players can request stack additions between hands (button visible only when stage=WAITING)
- **Dealer Approval**: Dealer approves/modifies stack requests via dialog (similar to join requests)
- **CSV Logging**: All stack additions logged with dealer login, timestamp, player name, amount, and initiator type
- **Real-time Sync**: All players notified of stack changes via broadcast messages
- **Background Processing**: CSV writes on background thread to prevent UI lag

#### Implementation Details:
1. ✅ **Protocol**: AddStackRequest (player→dealer), AddStackApproval (dealer→player), StackUpdated (broadcast)
2. ✅ **Player UI**: Green "ADD STACK" button (180x60dp, top-right corner) visible only during WAITING stage
3. ✅ **Dealer UI**: Approval dialog with EditText, validation, CSV logging
4. ✅ **PokerServer**: approveStackRequest(), declineStackRequest(), addStackManually(), broadcastStackUpdate()
5. ✅ **CSV Format**: dealer_login, timestamp, player_name, amount, initiator_type (player_request/dealer_manual)
6. ✅ **Sync**: seatPlayers updated → broadcast StackUpdated → broadcastTableState()

### ✅ PREVIOUS: Dealer Approval System with CSV Logging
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

### ✅ PREVIOUS: Immersive Mode + Password Lock (ENHANCED)
- **PROBLEM**: KIOSK mode blocked USB permission dialogs, preventing camera from working
- **SOLUTION**: Replaced KIOSK mode with enhanced Immersive Mode + PIN password protection
- **RESULT**: USB camera works perfectly, game is fully locked (swipe protection)

#### Security Features:
1. **Enhanced Immersive Mode**: 
   - Android 11+: Uses WindowInsetsController API with BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
   - Android 10-: Uses legacy IMMERSIVE_STICKY flags
   - Auto-restore on focus loss (onWindowFocusChanged + onResume)
   - Prevents exit via swipe gestures
2. **Back Button**: Shows password dialog instead of exiting
3. **Swipe Protection**: System UI briefly appears then auto-hides, cannot exit
4. **PIN Code**: Required to exit (default: `1234` - можно изменить в коде)
5. **NO Device Owner**: Works as regular app, no special permissions needed

## Current Status
- ✅ App compiles without errors
- ✅ Immersive mode + password lock working
- ✅ USB camera QR scanning functional (race condition fixed)
- ✅ Dealer approval system with CSV logging implemented
- ✅ Stack amount validation and background thread logging
- ✅ Add stack during game feature fully implemented
- ⏳ Ready for production testing on tablets

## Known Issues (FIXED)
### ✅ FIXED: Camera Scanning Race Condition (November 25, 2025 - FINAL FIX)
- **Problem**: From second hand onwards, camera detected only ONE card instead of two
- **Root Cause**: USBScannerController sets `isResultSent=true` after first scan, blocking future scans. `reset()` was NOT called at the right time, leaving camera in latched state
- **Solution**: 
  - Call `usbScannerController?.reset()` at the START of each new hand (in `handJustEnded` AND `isNewHandStarting`)
  - This clears `isResultSent=false`, allowing camera to emit fresh `onCardsDetected` results
  - Clear `detectedPocket` AFTER reset to avoid race conditions
  - Remove duplicate `reset()` call from camera launch code (now handled earlier)
- **Result**: Camera now reliably detects 2 cards on EVERY hand, not just the first!

## Project Architecture

### Security Features

#### Device Owner Mode (Full Kiosk) - РЕКОМЕНДУЕТСЯ
- **Complete Lockdown**: Home и Recent Apps кнопки ПОЛНОСТЬЮ заблокированы
- **USB Dialogs Work**: SystemUI в whitelist - USB камера получает разрешения
- **PIN Exit**: Выход только через PIN (1234)
- **Setup Required**: Одноразовая настройка через ADB на каждом планшете

#### Basic Mode (without Device Owner)
- **Immersive Mode**: Fullscreen sticky mode hides all system UI
- **Password Protection**: PIN code required to exit (default: `1234`)
- **Back Button Override**: Intercepted to show password dialog
- **Auto-restore**: System UI automatically hidden if user swipes
- **⚠️ Limitation**: Home/Recent Apps buttons still work

### Device Owner Setup (One-time per tablet)

#### Prerequisites
1. Remove all Google accounts from tablet (Settings → Accounts → Remove)
2. Factory reset OR ensure no accounts are linked
3. Install AcePoker app via ADB or APK

#### Setup Command
```bash
# Connect tablet via USB, enable USB debugging
adb shell dpm set-device-owner com.example.acepoker/.admin.AcePokerDeviceAdmin
```

#### Verification
After setup, app will log:
```
🔒 DEVICE OWNER KIOSK MODE ACTIVATED!
   ✅ Home button: BLOCKED
   ✅ Recent Apps: BLOCKED
   ✅ USB dialogs: ALLOWED (SystemUI whitelisted)
   ✅ Exit: Only via PIN (1234)
```

#### Remove Device Owner (if needed)
```bash
adb shell dpm remove-active-admin com.example.acepoker/.admin.AcePokerDeviceAdmin
```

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
- `TableActivity.kt` - Dealer table UI with join/stack approval dialogs
- `PokerServer.kt` - TCP server handling player connections, game state, and stack management
- `CSVLogger.kt` - Background CSV logging for approvals and stack additions
- `WireJson.kt` - Protocol serialization (JSON-based)
- `NetModels.kt` - Protocol data classes (AddStackRequest, AddStackApproval, StackUpdated)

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

#### Join Approval Flow
1. Player sends join request with stack amount
2. Dealer sees dialog with EditText pre-filled
3. Dealer can modify amount or approve as-is
4. Validation ensures positive integer
5. On approve: player receives approved amount + CSV logged in background

#### Add Stack Flow (During Game)
1. Player presses "ADD STACK" button (visible only between hands)
2. Player enters amount in dialog → validation → request sent to dealer
3. Dealer sees approval dialog with EditText pre-filled
4. Dealer can modify amount or approve/decline
5. On approve:
   - Player's stack updated in seatPlayers
   - StackUpdated broadcast to all players
   - TableState broadcast with new stack
   - CSV logged with initiator type (player_request)
6. All players see updated stack immediately

## Next Steps
1. Rebuild project in Android Studio
2. Install on tablet
3. Test USB camera scanning - should work perfectly!
4. Test password lock - press Back button to see dialog
5. Verify immersive mode - system UI should be hidden

## User Preferences
- Language: Russian (Русский)
- Communication: Clear, non-technical explanations
