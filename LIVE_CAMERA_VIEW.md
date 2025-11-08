# 📹 Live Camera View - Прямая Трансляция

## ✅ ЧТО ИЗМЕНЕНО:

Теперь приложение показывает **ПРЯМУЮ ТРАНСЛЯЦИЮ с камеры** вместо детекции карт!

### Как это работает:
```
┌──────────────────────────────────────┐
│       🖤 ЧЕРНЫЙ ЭКРАН 🖤            │
│                                      │
│   ┌────────┐      ┌────────┐       │
│   │        │      │        │       │
│   │ ЛЕВАЯ  │      │ ПРАВАЯ │       │
│   │ПОЛОВИНА│      │ПОЛОВИНА│       │ ← ЖИВОЕ ВИДЕО!
│   │ КАМЕРЫ │      │ КАМЕРЫ │       │
│   └────────┘      └────────┘       │
│                                      │
│                        [кнопки]     │
└──────────────────────────────────────┘
```

---

## 🔧 Технические изменения:

### 1. Убрал YOLO детекцию
- ❌ Больше НЕ загружается модель best.tflite
- ✅ Приложение запускается **быстрее**
- ✅ Меньше использует память

### 2. Новая функция: `updateLiveCameraView()`
```kotlin
private fun updateLiveCameraView(yuvData: ByteArray, width: Int, height: Int) {
    val bitmap = yuvToBitmap(yuvData, width, height) ?: return
    
    val halfWidth = bitmap.width / 2
    
    // Левая половина кадра → Ячейка 1
    val leftHalf = Bitmap.createBitmap(bitmap, 0, 0, halfWidth, bitmap.height)
    binding.card1Image.setImageBitmap(leftHalf)
    
    // Правая половина кадра → Ячейка 2  
    val rightHalf = Bitmap.createBitmap(bitmap, halfWidth, 0, halfWidth, bitmap.height)
    binding.card2Image.setImageBitmap(rightHalf)
    
    bitmap.recycle()
}
```

### 3. Обновление каждые 500мс
- Каждые **0.5 секунды** обновляется изображение
- Плавная видеотрансляция

---

## 📥 ЧТО ДЕЛАТЬ:

### 1️⃣ Скачайте обновлённый проект
```
☰ Меню → Download as ZIP
```

### 2️⃣ Откройте в Android Studio
- Распакуйте в новую папку
- `File → Open`

### 3️⃣ Rebuild
```
Build → Clean Project
Build → Rebuild Project
```

### 4️⃣ Запустите на планшете
```
Run → Run 'app'
```

---

## 🎯 ЧТО ДОЛЖНО ПРОИЗОЙТИ:

1. **Приложение запустится** - появится сообщение "Live Camera View Mode 📹"

2. **Подключите камеру** - лампочка загорится 🔴

3. **НА ЭКРАНЕ:**
   - Чёрный фон
   - **2 ячейки с ЖИВЫМ ВИДЕО с камеры**
   - Левая ячейка = левая половина кадра
   - Правая ячейка = правая половина кадра

4. **Видео обновляется** каждые 0.5 секунды

---

## 💡 КАК ЭТО ВЫГЛЯДИТ:

Если вы держите руку перед камерой:
- **Левая половина** вашей руки видна в левой ячейке
- **Правая половина** вашей руки видна в правой ячейке

Как будто вырезали **2 прямоугольных прорези** в чёрной бумаге!

---

## 🔍 Возможные улучшения (если нужно):

### Вариант 1: Показывать одинаковый центр
Обе ячейки показывают центральную область кадра:
```kotlin
val centerX = bitmap.width / 2
val centerY = bitmap.height / 2
val cropWidth = bitmap.width / 3
val cropHeight = (cropWidth * 1.4).toInt()

val center = Bitmap.createBitmap(
    bitmap, 
    centerX - cropWidth/2, 
    centerY - cropHeight/2, 
    cropWidth, 
    cropHeight
)
```

### Вариант 2: Верхняя и нижняя половина
```kotlin
val halfHeight = bitmap.height / 2
val topHalf = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, halfHeight)
val bottomHalf = Bitmap.createBitmap(bitmap, 0, halfHeight, bitmap.width, halfHeight)
```

### Вариант 3: Разные масштабы
Левая ячейка - крупный план, правая - общий план

---

## 📸 ПРИШЛИТЕ МНЕ:

1. **Скриншот** с работающим Live View
2. **Работает ли?** Видно ли изображение с камеры?
3. **Что хотите изменить?** (если что-то не так)

---

**Теперь это НАСТОЯЩАЯ прямая трансляция!** 📹✨
