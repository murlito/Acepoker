# AcePoker - Android Poker Application

## Overview
AcePoker is an Android poker application designed for multiplayer games using physical playing cards equipped with QR codes. It connects players to a dealer's tablet via WebSocket, allowing for a secure and immersive poker experience. Key features include in-game tipping, dynamic chip visualization, and robust security measures for kiosk environments. The project offers two player application versions: an original design and a premium UI redesign.

## User Preferences
- Language: Russian (Русский)
- Communication: Clear, non-technical explanations

## System Architecture

### UI/UX Decisions
- **Clean Interface**: Transparent backgrounds for game info and action buttons, dynamic bet visualization with chips animating to the pot center.
- **Player App Redesign (AcePoker_Players_NewDesign)**: Features hexagon-style action buttons, precise bet controls with a slider, premium glassmorphism backgrounds with gold accents, customizable player badges (7 styles), and customizable table backgrounds (4 styles).
- **Card Display**: Pocket cards are displayed in a fanned layout with animated transitions.
- **Visual Timers**: Replaced numeric timers with an animated gradient progress bar (green → yellow → red).
- **Showdown Visualization**: Cards on badges flip to reveal values, winner overlay shows player name, combination, and win amount. Winning combination cards are highlighted, and the combination name is displayed on the table.
- **Bet Chip Display**: Enhanced visibility with gold text on a dark background, larger text and chip size, and vertical layout. Chips remain visible throughout the hand.

### Technical Implementations
- **USB Camera Integration**: Utilizes icspring USB cameras for QR code scanning on physical cards via ML Kit barcode detection, with a robust permission flow.
- **WebSocket Communication**: Real-time communication between player and dealer apps using a custom JSON-based protocol (`NetModels.kt` and `WireJson.kt`).
- **Game State Management**: The Dealer app's `PokerServer.kt` manages player connections, game state, and stack updates, including Texas Hold'em blind system (Button, SB, BB calculation) and side pot distribution.
- **Dealer Authentication**: Features a login/registration system for dealers with SHA-256 password hashing and persistent storage via SharedPreferences.
- **Kiosk Mode**: Enhanced Immersive Mode, PIN-protected exit, exclusion from Recent Apps, and optional Device Owner mode for complete lockdown.
- **Add Stack Feature**: Players can request stack additions during the WAITING stage, approved/modified by the dealer.
- **Tipping System**: Players can send tips to the dealer during the WAITING stage, requiring dealer approval, with real-time feedback and CSV logging.
- **Card Handling**: Scanned cards are synchronized across players, with badge cards matching scanned cards for the local player, and cards remaining face-down until showdown.
- **Animations**: Card deal animation (cards fly from center to players), community card flip animation (face-down to reveal), and showdown card reveal animation.
- **Betting Logic**: Aligned with Texas Hold'em rules, preventing check-check loops, enforcing bet limits (player's stack), and resetting slider on each turn.
- **Player Analytics Panel**: Dealer app features a dialog displaying player statistics (e.g., hands played, session result, play style, wrong decisions) with visual charts.
- **Auto Table Reset**: The game automatically resets to WAITING if the player count drops below two during a hand.
- **CSV Logging**: Critical game events (approvals, stack additions, tips) are logged to CSV files on a background thread.

### Feature Specifications
- **Player App (AcePoker_Players)**: Handles camera scanning, player registration, dealer discovery, and game UI, including the premium redesigned version.
- **Dealer App (AcePoker_Dealer)**: Manages poker server, player connections, approval systems, and logging, with added dealer authentication and player analytics.
- **Security Features**: PIN-protected exit, immersive mode, and optional Device Owner mode for kiosk environments.
- **Real-time Updates**: Stack changes, game state, and showdown information are broadcast to all connected players.

## External Dependencies
- **USB Camera**: icspring USB camera (UVC-compatible).
- **ML Kit**: For barcode detection (QR codes) for card scanning.
- **Android System APIs**: `WindowInsetsController` for immersive mode, standard USB host APIs.
- **WireJSON**: For serialization and deserialization of network protocol data models.