# 🎴 YOLOv8 Распознавание Игральных Карт для Android

Нативное Android приложение для Samsung планшетов, которое определяет и распознает игральные карты в реальном времени с помощью YOLOv8 machine learning модели.

---

## ✨ Возможности

- ✅ **Распознавание всех 52 карт** с помощью YOLOv8 TensorFlow Lite
- ✅ **Зелёные рамки** вокруг обнаруженных карт
- ✅ **Названия карт** с процентом уверенности (например, "10C 85%")
- ✅ **USB webcam поддержка** (Logitech C270)
- ✅ **MJPEG streaming** на порту 8080
- ✅ **Non-Maximum Suppression** для удаления дубликатов

---

## 📋 Требования

### Оборудование:
- Samsung планшет с Android 7.0+ (32-bit armeabi-v7a)
- Logitech C270 USB веб-камера
- USB OTG адаптер

### Программное обеспечение:
- Android Studio (Hedgehog 2023.1.1 или новее)
- JDK 17 или JDK 20
- Gradle 8.5

---

## 📥 Установка

### 1. Скачайте проект с Replit

```
☰ Меню → Download as ZIP
```

Распакуйте архив на вашем компьютере.

### 2. Откройте в Android Studio

```
File → Open → Выберите папку проекта
```

### 3. Настройте JDK (если нужно)

```
File → Settings → Build Tools → Gradle
Gradle JDK: Выберите JDK 17 или JDK 20
```

### 4. Синхронизируйте Gradle

```
File → Sync Project with Gradle Files
```

Дождитесь "BUILD SUCCESSFUL"

### 5. Соберите проект

```
Build → Rebuild Project
```

---

## 🚀 Запуск

### 1. Подготовьте Samsung планшет

```
Настройки → О планшете → Нажмите "Номер сборки" 7 раз
Настройки → Параметры разработчика → USB отладка ✓
```

### 2. Подключите планшет к компьютеру

USB кабель → Android Studio должен увидеть устройство

### 3. Запустите приложение

```
Run → Run 'app' (или Shift+F10)
```

### 4. Подключите USB камеру

USB OTG адаптер → Logitech C270 → Samsung планшет

### 5. Покажите карты!

Держите карты перед камерой - появятся зелёные рамки!

---

## 🎯 Формат карт

Модель распознает все 52 карты в формате: **Ранг + Масть**

### Масти:
- **C** = Clubs (♣ Трефы)
- **D** = Diamonds (♦ Бубны)
- **H** = Hearts (♥ Черви)
- **S** = Spades (♠ Пики)

### Примеры:
```
10C = Десятка Треф
AH  = Туз Червей
KS  = Король Пик
2D  = Двойка Бубен
```

### Все 52 карты:
```
2C 2D 2H 2S   (Двойки)
3C 3D 3H 3S   (Тройки)
...
10C 10D 10H 10S (Десятки)
JC JD JH JS   (Валеты)
QC QD QH QS   (Дамы)
KC KD KH KS   (Короли)
AC AD AH AS   (Тузы)
```

---

## 🐛 Отладка

### Если карты не детектируются:

**1. Проверьте Logcat в Android Studio:**

```
View → Tool Windows → Logcat
Фильтр: CardDetectorYolo
```

**Что должно быть в логах:**

```
✅ YOLOv8 model initialized successfully
✅ 📊 Detection #10, Output shape: [1, 84, 8400]
✅ 🎴 YOLOv8 detected 2 cards!
```

Если видите "⚪ No cards detected" - детектор работает, но нужно:
- Улучшить освещение
- Держать карты на расстоянии 20-50 см
- Показывать лицевую сторону

**2. Смотрите подробное руководство:**

📖 **[DEBUGGING_GUIDE.md](DEBUGGING_GUIDE.md)** - полное руководство по отладке

---

## 📂 Структура проекта

```
app/
├── src/main/
│   ├── assets/
│   │   ├── best.tflite         ← YOLOv8 модель (16 MB)
│   │   └── labels.txt          ← 52 названия карт
│   ├── java/.../streamer/
│   │   ├── CardDetectorYolo.kt ← YOLOv8 детектор
│   │   ├── MainActivity.kt     ← Главная активность
│   │   ├── CardOverlayView.kt  ← Зелёные рамки
│   │   └── StreamingServer.kt  ← MJPEG сервер
│   └── res/
│       └── layout/
│           └── activity_main.xml
└── build.gradle.kts            ← Зависимости
```

---

## 🔧 Параметры настройки

В файле `CardDetectorYolo.kt`:

```kotlin
// Минимальная уверенность (0.0 - 1.0)
private const val CONFIDENCE_THRESHOLD = 0.25f

// Порог для NMS (0.0 - 1.0)  
private const val IOU_THRESHOLD = 0.45f

// Размер входа модели
private const val INPUT_SIZE = 640
```

### Если карты не детектируются:
→ Уменьшите CONFIDENCE_THRESHOLD до 0.15

### Если слишком много ложных срабатываний:
→ Увеличьте CONFIDENCE_THRESHOLD до 0.35

---

## 📚 Документация

- **[BUILD_INSTRUCTIONS.md](BUILD_INSTRUCTIONS.md)** - Инструкции по сборке
- **[DEBUGGING_GUIDE.md](DEBUGGING_GUIDE.md)** - Руководство по отладке
- **[YOLO_INTEGRATION.md](YOLO_INTEGRATION.md)** - Технические детали YOLOv8
- **[replit.md](replit.md)** - История проекта

---

## ⚙️ Технологии

- **Kotlin** - основной язык
- **YOLOv8** - модель распознавания
- **TensorFlow Lite 2.13.0** - инференс на Android
- **UVCCamera** - поддержка USB камер
- **NanoHTTPD** - MJPEG streaming сервер

---

## 📱 Совместимость

### ✅ Поддерживается:
- Samsung планшеты с **32-bit** процессором (armeabi-v7a)
- Android 7.0 (API 24) и выше
- USB камеры (UVC совместимые)

### ❌ НЕ поддерживается:
- **64-bit** планшеты (arm64-v8a) - из-за ограничений UVCCamera
- Встроенные камеры планшетов
- Камеры не поддерживающие UVC

---

## 🎯 Лучшие условия для детекции

### ✅ Хорошо:
- Дневной свет или яркая лампа
- Белый/однотонный фон
- Расстояние 30-40 см от камеры
- Карты лицевой стороной к камере

### ❌ Плохо:
- Тёмное помещение
- Пёстрый фон
- Глянцевые карты с бликами
- Слишком близко/далеко от камеры

---

## 🆘 Проблемы?

### Ошибка: "Null extracted folder for artifact: opencv.aar"
**Решение:** Скачайте обновленный проект с Replit - OpenCV удалён.

### Ошибка: "Java compiler deprecated support for version 8"
**Решение:** Скачайте обновленный проект - теперь используется Java 11.

### Карты не детектируются
**Решение:** См. [DEBUGGING_GUIDE.md](DEBUGGING_GUIDE.md)

---

## 📞 Поддержка

Если что-то не работает:

1. ✅ Проверьте [DEBUGGING_GUIDE.md](DEBUGGING_GUIDE.md)
2. ✅ Посмотрите Logcat в Android Studio
3. ✅ Проверьте наличие файлов best.tflite и labels.txt
4. ✅ Убедитесь что Build Successful

---

## 🎉 Готово к использованию!

Приложение полностью функционально и готово к тестированию на вашем Samsung планшете!

**Успешного распознавания карт! 🎴✨**

---

## 📄 Лицензия

Этот проект создан для образовательных целей.

YOLOv8 модель обучена на публичных датасетах игральных карт.
