# 🐛 Руководство по отладке

## Проблема: Карты не детектируются

Если приложение запускается, но карты не обнаруживаются, следуйте этой инструкции.

---

## 📱 ШАГ 1: Проверьте Logcat в Android Studio

### Как открыть Logcat:
```
View → Tool Windows → Logcat
```

### Фильтр по CardDetectorYolo:
```
В строке поиска введите: CardDetectorYolo
```

---

## ✅ ЧТО ДОЛЖНО БЫТЬ В ЛОГАХ:

### При запуске приложения:
```
CardDetectorYolo: Loaded 52 card labels
CardDetectorYolo: YOLOv8 model initialized successfully
```

✅ Если видите это - модель загружена правильно!

### При работе камеры (каждые 10 кадров):
```
CardDetectorYolo: 📊 Detection #10, Output shape: [1, 84, 8400]
CardDetectorYolo: 📊 Detection #20, Output shape: [1, 84, 8400]
```

✅ Если видите это - детектор работает!

### Когда карты найдены:
```
CardDetectorYolo: 🎴 YOLOv8 detected 2 cards!
CardDetectorYolo:    📐 10C: 85% at (150,200)
CardDetectorYolo:    📐 AH: 92% at (400,250)
```

✅ Если видите это - всё работает идеально!

### Если карт нет в кадре (каждые 20 кадров):
```
CardDetectorYolo: ⚪ No cards detected (check #20)
CardDetectorYolo: ⚪ No cards detected (check #40)
```

✅ Это нормально если нет карт в кадре

---

## ❌ ПРОБЛЕМЫ И РЕШЕНИЯ:

### Проблема 1: "Interpreter not initialized"
```
CardDetectorYolo: ⚠️ Interpreter not initialized
```

**Причина:** Файлы модели не найдены

**Решение:**
1. Проверьте наличие файлов:
   ```
   app/src/main/assets/best.tflite (должен быть 16 MB)
   app/src/main/assets/labels.txt (должен быть 160 bytes)
   ```
2. Если файлов нет - скачайте с Replit и скопируйте в assets
3. Build → Rebuild Project

---

### Проблема 2: "Error initializing YOLOv8"
```
CardDetectorYolo: ❌ Error initializing YOLOv8
java.io.FileNotFoundException: best.tflite
```

**Причина:** Файл best.tflite отсутствует

**Решение:**
1. Скачайте best.tflite с Replit (app/src/main/assets/)
2. Скопируйте в app/src/main/assets/ вашего Android Studio проекта
3. Clean Project: Build → Clean Project
4. Rebuild Project: Build → Rebuild Project

---

### Проблема 3: Логи есть, но карты не детектируются
```
CardDetectorYolo: 📊 Detection #20, Output shape: [1, 84, 8400]
CardDetectorYolo: ⚪ No cards detected (check #20)
```

**Возможные причины:**

#### A. Плохое освещение
- Убедитесь что карты хорошо освещены
- Избегайте теней на картах
- Попробуйте при дневном свете

#### B. Карты слишком мелкие/крупные
- Покажите карту на расстоянии 20-50 см от камеры
- Карта должна занимать примерно 1/4 экрана

#### C. Карты под углом
- Держите карты параллельно камере
- Лицевая сторона карты должна быть видна целиком

#### D. Низкий порог уверенности
Попробуйте снизить CONFIDENCE_THRESHOLD:

В файле `CardDetectorYolo.kt`:
```kotlin
private const val CONFIDENCE_THRESHOLD = 0.15f  // было 0.25f
```

---

### Проблема 4: "Error detecting cards"
```
CardDetectorYolo: ❌ Error detecting cards
java.lang.IllegalArgumentException: Cannot convert between a TensorFlowLite...
```

**Причина:** Неправильный формат модели

**Решение:**
1. Убедитесь что используете файл best.tflite размером 16 MB
2. Если размер другой - скачайте правильную версию с Replit
3. Модель должна быть в формате Float32, не INT8

---

### Проблема 5: Камера не работает
```
MainActivity: Camera error: ...
```

**Решение:**
1. Проверьте подключение USB камеры
2. Попробуйте другой USB OTG адаптер
3. Убедитесь что дали разрешения на камеру
4. Посмотрите логи с фильтром "MainActivity"

---

## 🔧 ПАРАМЕТРЫ ДЛЯ НАСТРОЙКИ

Если хотите изменить чувствительность детектора:

### В CardDetectorYolo.kt:

```kotlin
// Минимальная уверенность для детекции (0.0 - 1.0)
private const val CONFIDENCE_THRESHOLD = 0.25f

// Порог для удаления дубликатов (0.0 - 1.0)
private const val IOU_THRESHOLD = 0.45f

// Размер входного изображения для модели
private const val INPUT_SIZE = 640
```

### Рекомендации:

**Если карты НЕ детектируются:**
- Уменьшите CONFIDENCE_THRESHOLD до 0.15
- Проверьте освещение

**Если слишком много ложных срабатываний:**
- Увеличьте CONFIDENCE_THRESHOLD до 0.35
- Увеличьте IOU_THRESHOLD до 0.5

**Если детекция медленная:**
- Уменьшите INPUT_SIZE до 320 (но точность упадет)
- В MainActivity.kt увеличьте detectionInterval до 300

---

## 📊 ТЕСТОВЫЙ СЦЕНАРИЙ:

### 1. Подготовка:
```
✓ USB камера подключена
✓ Приложение запущено
✓ Logcat открыт с фильтром "CardDetectorYolo"
```

### 2. Тест с одной картой:
```
1. Возьмите одну карту (например, 10♣)
2. Покажите её камере лицевой стороной
3. Держите на расстоянии 30 см
4. Смотрите на экран планшета
```

**Ожидаемый результат:**
- Зелёная рамка вокруг карты
- Текст "10C 85%" над картой
- В логах: "🎴 YOLOv8 detected 1 cards!"

### 3. Тест с несколькими картами:
```
1. Разложите 2-3 карты на столе
2. Направьте камеру на них
3. Убедитесь что все карты в кадре
```

**Ожидаемый результат:**
- Несколько зелёных рамок
- Каждая карта с названием
- В логах: "🎴 YOLOv8 detected 3 cards!"

---

## 📝 CHECKLIST ДЛЯ ПРОВЕРКИ:

- [ ] Файл best.tflite (16 MB) в app/src/main/assets/
- [ ] Файл labels.txt (160 bytes) в app/src/main/assets/
- [ ] Build Successful в Android Studio
- [ ] USB камера подключена и работает
- [ ] Хорошее освещение
- [ ] Logcat показывает инициализацию модели
- [ ] Logcat показывает "Detection #N" каждые 10 кадров
- [ ] Карты показаны лицевой стороной
- [ ] Расстояние до камеры 20-50 см

---

## 💡 ДОПОЛНИТЕЛЬНЫЕ СОВЕТЫ:

### Лучшие условия для детекции:
✅ Дневной свет или яркая лампа
✅ Белый или однотонный фон
✅ Карты без пластикового покрытия (без бликов)
✅ Расстояние 30-40 см от камеры

### Плохие условия:
❌ Тёмное помещение
❌ Пёстрый фон
❌ Глянцевые карты с бликами
❌ Карты слишком близко (<10 см)

---

## 🆘 Если ничего не помогает:

1. Проверьте все пункты Checklist выше
2. Сделайте скриншот Logcat
3. Проверьте размеры файлов:
   ```
   best.tflite должен быть ≈16 MB
   labels.txt должен быть 160 bytes (52 строки)
   ```
4. Попробуйте пересобрать проект:
   ```
   Build → Clean Project
   Build → Rebuild Project
   ```

---

**Успешной отладки! 🎴✨**
