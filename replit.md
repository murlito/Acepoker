# AcePoker - Android Poker Application

## Overview
Android poker application designed for multiplayer poker games using physical playing cards. It utilizes an external USB camera (icspring) to scan QR codes on these cards, connecting players to a dealer's tablet via WebSocket. The project aims to provide a secure and immersive poker experience, with features like in-game tipping, dynamic chip visualization, and robust security measures for kiosk environments.

### Project Structure
- **AcePoker_Dealer/**: Android dealer app (manages game, approves players)
- **AcePoker_Players/**: Android player app (scans cards, places bets) - ORIGINAL
- **AcePoker_Players_NewDesign/**: Android player app with PREMIUM UI redesign

## User Preferences
- Language: Russian (Русский)
- Communication: Clear, non-technical explanations

## Recent Changes (December 2025)
- **AcePoker_Players_NewDesign - December 10** (LATEST): Premium UI redesign
  - New version with hexagon-style action buttons (FOLD/CALL/RAISE)
  - Plus/minus controls with slider for precise bet amounts
  - Premium glassmorphism backgrounds with gold accents
  - Player badges with avatar placeholders and gold stack text
  - Info panel with glassmorphism styling
  - **Badge Style Selector**: 7 customizable badge designs (tap on badge to change)
    - Classic Gold, Neon Cyan, Royal Purple, Carbon Racing, Art Deco, Frosted Glass, Black Marble
  - **Table Style Selector**: 4 table backgrounds (long-press on table to change)
    - Red Velvet Gold, Midnight Blue, Emerald Green, Royal Purple
  - BadgeStyleManager & TableStyleManager with SharedPreferences for persistent choices
  - Package name: com.example.acepoker.newdesign
  - All game logic identical to original - only UI redesigned
- **QA Fixes - December 10**: Multiple bug fixes from QA audit
  - Fixed isAllIn detection for CALL (was `newStack == 0 && amountToCall < amountNeeded`, now `newStack == 0`)
  - Fixed frontChips not clearing on FOLD (chips now disappear when player folds)
  - Fixed parseNetworkCard to support both card formats ("s2" and "2s")
  - Added fallback showdownInfo when HandEvaluator fails to parse cards
  - Removed USB camera registration from Dealer app (fixes constant USB dialog)
  - Added detailed logging in handleShowdown for debugging
- **Badge Cards Hidden Until Showdown**: Poker-standard card visibility
  - ALL cards on badges are face-down (card backs) until SHOWDOWN
  - At SHOWDOWN: only participating players' cards are revealed with flip animation
  - Players who folded do not have their cards shown
  - resolveCardRes now supports both card formats (2c ↔ c2) for QR/file compatibility
- **Layout Clipping Fix**: Fixed D/SB/BB indicators and chips being clipped by CardView
  - Restructured view_player_badge_left.xml and view_player_badge_right.xml
  - tvPosition (D/SB/BB badge) moved OUTSIDE CardView to prevent clipping
  - Added outer FrameLayout wrapper with clipChildren="false"
  - tvPosition now has elevation="12dp" to render above other elements
  - CardView now has margins to accommodate external position badge
- **FrontChips Visual Fix**: Chips now stay visible throughout entire hand
  - Added `frontChips` field to NetPlayer model - accumulates bets across all streets
  - Unlike `bet` (resets on FLOP/TURN/RIVER), frontChips persists until hand ends
  - Dealer app: PokerServer updates frontChips on BET, CALL, RAISE, and blinds
  - Player app: MainActivity displays frontChips instead of bet for chip visualization
  - WireJson: frontChips serialized/deserialized in both apps
  - Fixes bug where chips disappeared when transitioning between betting rounds
- **Texas Hold'em Blind System**: Complete implementation per official rules
  - Button (D), Small Blind (SB), Big Blind (BB) positions correctly calculated
  - Heads-up: Button = SB, other player = BB; Button acts first preflop
  - 3+ players: SB left of Button, BB left of SB; UTG acts first preflop
  - Postflop: First active player left of Button acts first
  - Visual position indicators (D/SB/BB) on player badges in both apps
  - Configurable blind sizes via "SB/BB" button in Dealer app
  - Protocol: dealerSeat, sbSeat, bbSeat fields in NetState
- **Scanned Cards Synchronization**: All players now see real scanned cards at SHOWDOWN
  - Player app sends scanned cards to server via `scanned_cards` message after QR scan
  - Server stores real cards in `seatPlayers[seat].cards` instead of virtual deck cards
  - At SHOWDOWN: own cards from local `detectedPocket`, other players' cards from server
  - HandEvaluator uses actual scanned cards for winner determination
  - Protocol: ScannedCards message in NetModels, sendScannedCards() in PokerClient
- **Badge Cards Match Scanned Cards**: Fixed mismatch between badge and bottom-right display
  - Badge now shows scanned cards (detectedPocket) for local player during gameplay
  - Previously showed card backs for all players, now shows actual scanned cards for self
  - Other players still show card backs as expected
- **Check-Check Loop Fix**: Fixed infinite loop when players both CHECK
  - Added playerHasActed.clear() in ALL deal functions (dealFlop/Turn/River with and without params)
  - Added player.bet reset to 0 for each new street
  - Added safeguard in handlePlayerAction to detect when all players have acted
  - When next player already acted + matched bet + no aggression → round ends
  - Prevents check-check-check infinite cycling on FLOP/TURN/RIVER
- **Bet Chip Display Improved**: Enhanced visibility of bet amounts
  - Vertical layout: chip on top, amount below
  - Gold text (#FFD700) on dark background for contrast
  - Larger text (14sp) and chip size (40dp)
- **Showdown Card Fix**: Own cards now display correctly from camera scanner
  - Uses detectedPocket (scanned cards) for local player instead of server virtual cards
  - Other players' cards still come from server as expected
- **Slider Always Resets**: Slider resets to minimum on every turn
  - currentRaiseAmount resets to minBetAmount
  - Raise mode disabled and slider hidden
  - Prevents accidental large bets from previous turn
- **Bet Limit Enforcement**: Maximum bet strictly limited to player's stack
  - maxBetAmount = me.stack + myBet (stack + current bet)
  - updateRaiseAmount() clamps value with coerceIn()
- **Card Deal Animation**: Cards fly from center to player positions
  - animateDealHoleCards() triggers on PREFLOP start
  - Each card animated with delay (80ms between cards)
  - Smooth scale, rotation and position animation
- **Community Card Flip Animation**: Flop/Turn/River cards flip dramatically
  - Cards appear face-down then flip to reveal value
  - Sequential 200ms delay between cards on flop
  - 3-phase animation: scale-in → rotate 90° → change image → rotate back
- **Showdown Card Reveal**: Player hole cards flip open at showdown
  - Cards on badges flip to reveal actual values
  - Uses flipHoleCard() animation (150ms rotate each direction)
  - Shows for 3 seconds before next hand starts
- **Hand Evaluator & Showdown**: Automatic winner determination with side pot distribution
  - HandEvaluator.kt evaluates all 10 poker hand rankings
  - handleShowdown() automatically determines winner(s) after RIVER
  - Side pots correctly distributed among eligible players
  - 3-second showdown display before new hand
- **Visual Timer Timeline**: Replaced numeric timer with animated progress bar
  - Gradient animation (green → yellow → red) over 30 seconds
  - Smooth 100ms update interval
- **Texas Hold'em Logic Alignment**: Complete poker betting logic aligned with official rules
  - BET action only when currentBet = 0, RAISE only when currentBet > 0
  - betThisRound (player.bet) correctly resets on FLOP/TURN/RIVER transitions
  - totalPutInPot tracks cumulative contributions for side pot calculations
- **Player Analytics Panel** (NEW): Comprehensive player statistics dialog in Dealer app
  - Tap on any player badge to open analytics panel
  - Header: Player name, seat, avatar, style badge (Aggressive/Solid/Calm)
  - Stats row: Hands played, Session result (+/- chips), Stacks bought, Wrong decisions
  - Luck Trend: Visual line chart showing cumulative chip changes over session
  - Play Style Analysis: VPIP, PFR, Aggression Factor with style classification
  - Wrong Decisions section: Percentage indicator with progress bar
  - Files: PlayerAnalytics.kt, LuckTrendView.kt, dialog_player_analytics.xml
  - NOTE: Currently uses estimated/mock data based on stack changes. 
    For real analytics, PokerServer needs to track hand history and player actions.
- **Showdown Card Reveal & Winner Display** (NEW): Complete showdown visualization
  - At SHOWDOWN, all player hole cards flip open to reveal scanned cards
  - Cards from camera QR scanning are displayed correctly for all players
  - Winner overlay shows: player name, combination name (Full House, etc.), win amount
  - Dealer app shows Toast with winner info and combination
  - Protocol: ShowdownInfo in NetModels with holeCards, bestFiveCards, combinationName, isWinner, winAmount
  - Server broadcasts complete showdown data including which cards made the winning hand
  - 5-second showdown display before next hand starts
- **Combination Name on Table** (NEW): Visual combination display like pro poker apps
  - Combination name (e.g., "STRAIGHT", "FULL HOUSE") shown under community cards
  - Gold text on dark background with gold border (combination_label_bg.xml)
  - Cards forming the winning combination highlighted with gold border
  - Both Player and Dealer apps show the same visual feedback
  - Files: view_board.xml (restructured), combination_label_bg.xml, card_highlight_border.xml
- **Showdown Serialization Fix** (NEW): Fixed missing showdownInfo in network protocol
  - WireJson now serializes showdownInfo with all fields (holeCards, bestFiveCards, combinationName, etc.)
  - Player app deserializes showdownInfo correctly from server
  - Enables winner overlay, combination label, and card highlighting at showdown
- **Bet Chips Z-Order Fix** (NEW): Bet chips now visible above player cards
  - Added elevation="8dp" to all betChip FrameLayouts in activity_main.xml
  - Prevents hole cards from obscuring bet amount displays
- **Auto Table Reset** (NEW): Table automatically resets when players leave
  - When player count drops below 2 during a hand, table resets to WAITING
  - Clears board cards, pot, and all game state
  - Works for both player disconnect and dealer kick scenarios
  - checkAndResetTableIfNeeded() called after player removal

## System Architecture

### UI/UX Decisions
- **Clean Interface**: Removal of top panel, transparent backgrounds for game info and action buttons.
- **Dynamic Bet Visualization**: Poker chips animate to the pot center upon betting round completion.
- **Button Redesign**: Centralized, smaller "ADD STACK" button with a money icon and rounded corners using a custom drawable.
- **Card Display**: Two pocket cards are displayed correctly in a fanned layout using `translationX/Y` for animation.

### Technical Implementations
- **USB Camera Integration**: Uses icspring USB camera (VID: 13030, PID: 37409) for QR code scanning via ML Kit barcode detection. A robust permission flow ensures the camera functions reliably.
- **WebSocket Communication**: Facilitates real-time communication between player and dealer apps using a custom JSON-based protocol defined in `NetModels.kt` and serialized with `WireJson.kt`.
- **Game State Management**: `PokerServer.kt` in the Dealer app manages player connections, game state, and stack updates.
- **CSV Logging**: Critical game events such as dealer approvals, stack additions, and tips are logged to CSV files (`dealer_approvals.csv`, `AcePoker_Tips_Log.csv`) on a background thread to prevent UI lag.
- **Immersive Kiosk Mode**:
    - Enhanced Immersive Mode (using WindowInsetsController API for Android 11+ and sticky flags for older versions) prevents swipe-based exits.
    - Back button is intercepted, requiring a PIN (`1234`) to exit the application.
    - Application is hidden from Recent Apps list (`excludeFromRecents`).
    - Optional Device Owner mode (via ADB setup) offers complete lockdown, blocking Home and Recent Apps buttons.
- **Add Stack Feature**: Players can request stack additions during the WAITING stage, which dealers approve or modify through a dedicated dialog.
- **Tipping System with Dealer Approval**: Players can send tips to the dealer during the WAITING stage. The dealer receives a dialog to Accept/Decline the tip (with option to modify amount). Upon approval, the tip is deducted from player's stack, added to total tips counter, and logged to CSV. Both dealer and player receive real-time feedback.

### Feature Specifications
- **Player App (AcePoker_Players)**: Handles camera scanning, player registration, dealer discovery, and game UI.
- **Dealer App (AcePoker_Dealer)**: Manages poker server, player connections, approval systems, and logging.
- **Security Features**: PIN-protected exit, immersive mode to prevent accidental exits, and optional Device Owner mode for full kiosk functionality.
- **Real-time Updates**: Stack changes and other game events are broadcast to all connected players.

## External Dependencies
- **USB Camera**: icspring USB camera (UVC-compatible).
- **ML Kit**: For barcode detection (QR codes) for card scanning.
- **Android System APIs**: `WindowInsetsController` for immersive mode, standard USB host APIs for camera interaction.
- **WireJSON**: For serialization and deserialization of network protocol data models.