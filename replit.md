# USB Camera Streamer - Web Version

## Project Overview
A simple web-based camera streaming application that works directly in web browsers on Samsung tablets and other devices.

## Features
- Web-based camera access using browser APIs
- No installation or download required
- Works on any device with a camera and modern browser
- Simple start/stop controls
- Can be accessed from other devices on the same network

## Usage
1. Open the Replit webview or click the URL
2. Click "Start Camera"
3. Grant camera permissions when prompted
4. Camera feed will display
5. Share the URL with others on the same network to view

## Technical Details
- Pure HTML/CSS/JavaScript
- Uses WebRTC getUserMedia API
- No backend server needed for basic functionality
- Works with built-in device cameras

## Browser Compatibility
- Chrome/Edge (recommended)
- Firefox
- Safari (iOS/macOS)

## Limitations
- Web browsers have limited USB camera support
- Works best with built-in cameras
- External USB cameras may not be detected by all browsers
- For full USB camera support, an Android native app would be needed

## Recent Changes
- 2025-11-02: Converted from Android app to web-based solution for easier access
