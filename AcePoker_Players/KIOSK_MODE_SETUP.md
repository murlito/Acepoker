# AcePoker Kiosk Mode Setup Instructions

## Overview
This guide explains how to configure AcePoker Player tablets for kiosk mode in a poker club environment. Once configured, tablets will:

- ✅ Keep screen always on (no auto-lock)
- ✅ Automatically unlock screen if locked
- ✅ Block HOME button (hidden in Lock Task Mode)
- ✅ Block Recent Apps button (hidden in Lock Task Mode)
- ✅ Block BACK button
- ✅ Hide status bar and navigation bar (fullscreen)
- ✅ Prevent exit to other apps

---

## Requirements

- **Windows/Mac/Linux computer** with ADB installed
- **USB cable** for each tablet
- **Factory reset tablets** (no Google accounts added)
- **USB debugging enabled** on each tablet

---

## Step 1: Install ADB on Your Computer

### Windows
1. Download [Platform Tools](https://developer.android.com/studio/releases/platform-tools) from Android Developers
2. Extract to `C:\adb\`
3. Open Command Prompt and test: `C:\adb\adb.exe version`

### Mac
```bash
brew install android-platform-tools
adb version
```

### Linux
```bash
sudo apt-get install adb
adb version
```

---

## Step 2: Prepare Each Tablet

### 2.1 Factory Reset
1. Go to **Settings → System → Reset → Factory data reset**
2. Confirm reset (this will erase all data!)
3. **IMPORTANT:** After reset, skip ALL account setup screens
   - Do NOT add Google account
   - Do NOT sign in to Samsung account
   - Skip everything until you reach home screen

### 2.2 Enable USB Debugging
1. Go to **Settings → About tablet**
2. Tap **Build number** 7 times (enables Developer options)
3. Go back to **Settings → Developer options**
4. Enable **USB debugging**
5. Enable **Stay awake** (optional, helps during setup)

---

## Step 3: Install AcePoker App

1. Connect tablet to computer via USB
2. On tablet, allow USB debugging when prompted
3. Copy APK to tablet:
   ```bash
   adb install AcePoker_Players.apk
   ```
4. Verify package name:
   ```bash
   adb shell pm list packages | grep acepoker
   ```
   Should show: `package:com.example.acepoker`

---

## Step 4: Set Device Owner (CRITICAL!)

This step enables true kiosk mode. Run this command for each tablet:

```bash
adb shell dpm set-device-owner com.example.acepoker/.admin.KioskAdminReceiver
```

### Expected Output
✅ **Success:**
```
Success: Device owner set to package com.example.acepoker
Active admin set to component {com.example.acepoker/com.example.acepoker.admin.KioskAdminReceiver}
```

❌ **Error: "Not allowed to set the device owner..."**
- Tablet has Google account → Factory reset again, skip account setup
- Lock screen is set → Go to Settings → Security → Screen lock → None

❌ **Error: "java.lang.IllegalStateException..."**
- ADB command syntax wrong → Copy command exactly as shown above
- Package not installed → Run `adb install` again

---

## Step 5: Launch AcePoker App

```bash
adb shell am start -n com.example.acepoker/.ui.SignUpActivity
```

The app will:
1. Start normally
2. Join a game as usual
3. Enter MainActivity
4. **Automatically enable Lock Task Mode** (HOME/Recent buttons disappear!)
5. Screen stays on permanently

---

## Step 6: Verify Kiosk Mode

Check `adb logcat` for these messages:

```
POKER_DEBUG: 🔒 Setting up Kiosk Mode...
POKER_DEBUG: ✅ Screen will stay on
POKER_DEBUG: ✅ Screen unlock configured
POKER_DEBUG: ✅ This app is Device Owner - enabling Lock Task Mode
POKER_DEBUG: ✅ Lock Task Mode ENABLED - HOME/Recent buttons hidden
POKER_DEBUG: ✅ Fullscreen immersive mode enabled
```

If you see `⚠️ NOT Device Owner`, repeat Step 4.

---

## Testing Kiosk Mode

Try these on the tablet:

| Action | Expected Result |
|--------|----------------|
| **Press HOME button** | Nothing happens (button hidden in Lock Task Mode) |
| **Press Recent Apps** | Nothing happens (button hidden in Lock Task Mode) |
| **Press BACK** | Nothing happens (blocked by app) |
| **Swipe status bar** | Bar temporarily appears, then hides (immersive mode) |
| **Wait 5+ minutes** | Screen stays on (FLAG_KEEP_SCREEN_ON) |
| **Lock tablet manually** | App appears over lockscreen when unlocked |

---

## Emergency Exit (For Admin Only)

If you need to exit kiosk mode for maintenance:

### Method 1: ADB Command
```bash
adb shell am task lock stop
```

### Method 2: Remove Device Owner
```bash
adb shell dpm remove-active-admin com.example.acepoker/.admin.KioskAdminReceiver
```

### Method 3: Factory Reset
Settings → System → Reset → Factory data reset

---

## Troubleshooting

### "App still exits when I press HOME"
- Lock Task Mode not active → Check `adb logcat` for "NOT Device Owner"
- Re-run Step 4 on a factory-reset tablet

### "Screen still locks after 1 minute"
- Check Settings → Display → Screen timeout is set (system setting overrides app)
- Go to Settings → Display → Screen timeout → Never (or max 30 minutes)
- App should override this with FLAG_KEEP_SCREEN_ON

### "Status bar keeps showing"
- Normal behavior - swipe down shows status bar temporarily
- It will auto-hide after 3-5 seconds (IMMERSIVE_STICKY mode)

### "Can't install APK - device offline"
```bash
adb kill-server
adb start-server
adb devices
```

### "Getting 'device unauthorized' error"
- Disconnect USB cable
- On tablet, go to Developer options → Revoke USB debugging authorizations
- Reconnect USB, accept prompt

---

## Production Deployment Checklist

For each tablet in the poker club:

- [ ] Factory reset tablet
- [ ] Skip all account setup screens
- [ ] Enable USB debugging
- [ ] Install AcePoker APK via ADB
- [ ] Set device owner: `adb shell dpm set-device-owner ...`
- [ ] Launch app and join game
- [ ] Verify Lock Task Mode active (check logcat)
- [ ] Test HOME/BACK buttons (should be blocked)
- [ ] Verify screen stays on for 10+ minutes
- [ ] Label tablet with table number/position
- [ ] Disconnect from computer, place at table

---

## Package Name Reference

- **Package:** `com.example.acepoker`
- **Device Admin Receiver:** `com.example.acepoker.admin.KioskAdminReceiver`
- **Main Activity:** `com.example.acepoker.ui.MainActivity`
- **Sign Up Activity:** `com.example.acepoker.ui.SignUpActivity`

---

## Support

For issues or questions:
1. Check `adb logcat` for error messages
2. Review this guide's Troubleshooting section
3. Ensure tablet is factory reset without accounts

---

**Last Updated:** November 2025  
**AcePoker Version:** 1.0  
**Android Target SDK:** 30 (Android 11)
