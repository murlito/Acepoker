# 🚀 QUICK START - Быстрый старт

## ⚡ Минимальная установка (БЕЗ детекции карт)

Если хотите **быстро протестировать** приложение БЕЗ функции детекции карт:

### Шаг 1: Удалите файлы детекции карт
Удалите или переименуйте эти файлы:
```
app/src/main/java/com/usbcamera/streamer/CardDetector.kt → .bak
app/src/main/java/com/usbcamera/streamer/CardOverlayView.kt → .bak
```

### Шаг 2: Закомментируйте импорт OpenCV в MainActivity.kt
Найдите строку:
```kotlin
import org.opencv.android.OpenCVLoader
```
Закомментируйте её:
```kotlin
// import org.opencv.android.OpenCVLoader
```

### Шаг 3: Закомментируйте код инициализации OpenCV
В методе `onCreate` закомментируйте блок:
```kotlin
/*
if (OpenCVLoader.initDebug()) {
    Log.d(TAG, "OpenCV loaded successfully")
    cardDetector = CardDetector()
} else {
    Log.e(TAG, "OpenCV initialization failed")
    Toast.makeText(this, "Card detection not available", Toast.LENGTH_SHORT).show()
}
*/
```

### Шаг 4: Закомментируйте код детекции в IFrameCallback
Закомментируйте весь блок детекции:
```kotlin
/*
val currentTime = System.currentTimeMillis()
if (cardDetector != null && currentTime - lastDetectionTime > detectionInterval) {
    ... весь блок ...
}
*/
```

### Шаг 5: Удалите CardOverlayView из layout
В `activity_main.xml` удалите:
```xml
<com.usbcamera.streamer.CardOverlayView
    android:id="@+id/cardOverlay"
    android:layout_width="match_parent"
    android:layout_height="match_parent" />
```

### Шаг 6: Build и Run!
Теперь можете собрать APK - приложение будет работать:
- ✅ Камера Logitech C270
- ✅ Видео превью
- ✅ MJPEG стриминг
- ❌ Детекция карт (отключена)

---

## 🎴 Полная установка (С детекцией карт)

Если хотите **функцию детекции карт** - следуйте инструкциям в:
**`README_OPENCV_SETUP.md`**

Это займёт 10-15 минут, но даст полную функциональность!
