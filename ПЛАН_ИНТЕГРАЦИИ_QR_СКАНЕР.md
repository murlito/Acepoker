# 🎯 План интеграции QR-сканера в AcePoker

## 📋 Общая схема

```
┌─────────────────────────────────────┐
│   AcePoker Dealer (Samsung Tablet)  │
│                                     │
│  ┌─────────────────────────────┐   │
│  │  USB Logitech C270 Camera   │   │
│  │  + ML Kit QR Scanner        │   │
│  └─────────────────────────────┘   │
│           │                         │
│           ▼                         │
│  ┌─────────────────────────────┐   │
│  │  Сканирует QR-коды на картах│   │
│  │  AS → A♠, KH → K♥, etc.     │   │
│  └─────────────────────────────┘   │
│           │                         │
│           ▼                         │
│  ┌─────────────────────────────┐   │
│  │  TableActivity (дилер)      │   │
│  │  - Раздает карты игрокам    │   │
│  │  - Показывает флоп/терн/ривер│  │
│  └─────────────────────────────┘   │
│           │                         │
│           │ (WiFi Network)          │
│           ▼                         │
└─────────────────────────────────────┘

           │  PokerServer
           │  JSON Protocol
           ▼

┌─────────────────────────────────────┐
│  AcePoker Players (Phones/Tablets)  │
│                                     │
│  ┌─────────────────────────────┐   │
│  │  OnlinePlayerActivity       │   │
│  │  - Видит свои карманные карты│  │
│  │  - Видит общие карты        │   │
│  │  - Делает ставки            │   │
│  └─────────────────────────────┘   │
└─────────────────────────────────────┘
```

---

## 🎯 Что нужно сделать

### **1. AcePoker Dealer - добавить USB Camera Scanner**

#### a) Скопировать файлы из USB Camera Streamer:
```
Из: USB Camera Streamer проект
В: AcePoker_Dealer/app/src/main/java/com/example/pokerdealer/scanner/

Файлы:
- QRBarcodeDecoder.kt
- CardImageMapper.kt (если нужны изображения карт)
```

#### b) Обновить dependencies в `build.gradle.kts`:
```kotlin
// Добавить:
implementation("org.uvccamera:lib:0.0.13")  // USB Camera
implementation("com.google.mlkit:barcode-scanning:17.2.0")  // QR Scanner
implementation("org.nanohttpd:nanohttpd:2.3.1")  // HTTP Server (опционально)
```

#### c) Создать новый Activity `CardScannerActivity`:
```
AcePoker_Dealer/app/src/main/java/com/example/pokerdealer/ui/CardScannerActivity.kt
```

**Функционал:**
- Запускает USB камеру (Logitech C270)
- Сканирует QR-коды на картах
- Конвертирует: `AS` → `Card(Suit.SPADES, Rank.ACE)`
- Возвращает результат в `TableActivity`

#### d) Интегрировать с TableActivity:
```kotlin
// В TableActivity.kt добавить кнопку "Scan Cards"
binding.btnScanCards.setOnClickListener {
    val intent = Intent(this, CardScannerActivity::class.java)
    scanCardsLauncher.launch(intent)
}

private val scanCardsLauncher = registerForActivityResult(
    ActivityResultContracts.StartActivityForResult()
) { result ->
    if (result.resultCode == RESULT_OK) {
        val scannedCards = result.data?.getStringArrayListExtra("SCANNED_CARDS")
        // Передаем карты в GameEngine
        dealScannedCards(scannedCards)
    }
}
```

---

### **2. AcePoker Players - заменить TensorFlow на QR Scanner (опционально)**

**Опция A: Игроки тоже сканируют свои карты**
- Заменить `CardDetectorHelper` (TensorFlow) на `QRBarcodeDecoder` (ML Kit)
- Использовать встроенную камеру телефона
- Игрок сканирует свои 2 карманные карты

**Опция B: Только дилер сканирует, игроки получают по сети**
- Дилер сканирует все карты
- Отправляет данные игрокам через `PokerServer`
- Игроки просто видят свои карты на экране

**Рекомендация:** **Опция B** - проще и быстрее!

---

### **3. Интеграция с GameEngine**

#### В `AcePoker_Dealer/app/src/main/java/com/example/pokerdealer/engine/GameEngine.kt`:

Добавить функцию для раздачи отсканированных карт:

```kotlin
fun dealScannedHoleCards(scannedCards: List<Card>) {
    // scannedCards = [AS, KH, QD, JC, ...] - отсканированные карты
    
    // Раздаем по 2 карты каждому игроку
    var cardIndex = 0
    for (player in playersInHand) {
        if (cardIndex + 1 < scannedCards.size) {
            player.hole.clear()
            player.hole.add(scannedCards[cardIndex])
            player.hole.add(scannedCards[cardIndex + 1])
            cardIndex += 2
        }
    }
    
    holeCardsDealt = true
    Log.d("GameEngine", "Hole cards dealt from scanner")
}

fun dealScannedFlop(scannedCards: List<Card>) {
    if (scannedCards.size >= 3) {
        board.clear()
        board.add(scannedCards[0])
        board.add(scannedCards[1])
        board.add(scannedCards[2])
        stage = GameStage.FLOP
    }
}

fun dealScannedTurn(card: Card) {
    if (board.size == 3) {
        board.add(card)
        stage = GameStage.TURN
    }
}

fun dealScannedRiver(card: Card) {
    if (board.size == 4) {
        board.add(card)
        stage = GameStage.RIVER
    }
}
```

---

### **4. Формат карт - конвертация**

#### QR-код → Card model:

```kotlin
// QR код: "AS" (A♠)
// Наш формат: Card(Suit.SPADES, Rank.ACE)

object CardConverter {
    fun qrToCard(qrCode: String): Card? {
        val rank = when (qrCode.first()) {
            'A' -> Rank.ACE
            'K' -> Rank.KING
            'Q' -> Rank.QUEEN
            'J' -> Rank.JACK
            'T', '1' -> Rank.TEN  // "10" или "T"
            '2' -> Rank.TWO
            '3' -> Rank.THREE
            '4' -> Rank.FOUR
            '5' -> Rank.FIVE
            '6' -> Rank.SIX
            '7' -> Rank.SEVEN
            '8' -> Rank.EIGHT
            '9' -> Rank.NINE
            else -> return null
        }
        
        val suit = when (qrCode.last()) {
            'S' -> Suit.SPADES
            'H' -> Suit.HEARTS
            'D' -> Suit.DIAMONDS
            'C' -> Suit.CLUBS
            else -> return null
        }
        
        return Card(suit, rank)
    }
}
```

---

## 🔧 Детали реализации

### **AndroidManifest.xml - добавить permissions:**

```xml
<!-- Для USB камеры -->
<uses-feature android:name="android.hardware.usb.host" />
<uses-permission android:name="android.permission.CAMERA" />

<!-- Для сканера -->
<activity
    android:name=".ui.CardScannerActivity"
    android:exported="false"
    android:screenOrientation="landscape" />
```

---

### **Workflow интеграции:**

```
1. Дилер нажимает "Start Hand"
2. Система показывает кнопку "Scan Hole Cards" (2 карты на каждого игрока)
3. Дилер подносит карты к USB камере (по очереди)
4. QR-сканер распознает: AS, KH, QD, ... (14 карт для 7 игроков)
5. Система раздает карты игрокам через PokerServer
6. Игроки видят свои карты на экранах телефонов
7. Дилер нажимает "Deal Flop"
8. Сканирует 3 карты флопа
9. Игроки видят флоп на экранах
10. И так далее для терна и ривера
```

---

## ✅ Преимущества QR-системы

1. **100% точность** - ML Kit гарантирует правильное распознавание
2. **Работает при любом освещении** - встроенная коррекция ошибок
3. **Быстро** - instant recognition
4. **Печать на ч/б принтере** - не нужен цветной
5. **Промышленный стандарт** - Google ML Kit

---

## 📦 Файлы для интеграции

### Скопировать из USB Camera Streamer:
1. `app/src/main/java/com/usbcamera/streamer/QRBarcodeDecoder.kt`
2. `app/src/main/java/com/usbcamera/streamer/CardImageMapper.kt`
3. `qr_codes/` - все 52 QR-кода для печати

### Создать новые в AcePoker_Dealer:
1. `CardScannerActivity.kt` - экран сканирования
2. `CardConverter.kt` - конвертер QR → Card
3. Обновить `TableActivity.kt` - добавить кнопки сканирования

---

## 🚀 Следующие шаги

Что делать дальше:
1. ✅ Проекты скопированы в Replit
2. 📝 Создать план интеграции (этот файл)
3. 🔧 Начать интеграцию в AcePoker_Dealer
4. 🧪 Протестировать
5. ✅ Запустить на планшете Samsung

Готов начать интеграцию? 😊
