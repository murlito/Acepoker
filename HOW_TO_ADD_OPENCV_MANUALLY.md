# Как добавить OpenCV вручную для детекции карт

## ⚠️ Текущее состояние

Детекция карт **временно отключена** из-за проблем с автоматической установкой OpenCV через Maven.

Приложение **полностью работает**:
✅ Обнаружение USB камеры Logitech C270
✅ Предпросмотр видео 640x480
✅ MJPEG стриминг на порт 8080
✅ Цифровой зум (Z+/Z-)
✅ Компактный UI (400x300dp)

❌ Детекция карт с прямоугольниками - **выключена**

---

## 📦 Как добавить OpenCV и включить детекцию карт

### Метод 1: Скачать готовый AAR файл (РЕКОМЕНДУЕТСЯ)

#### Шаг 1: Скачайте OpenCV AAR

Скачайте один из файлов:

**Вариант A - OpenCV 4.8.0:**
```
https://github.com/opencv/opencv/releases/download/4.8.0/opencv-4.8.0-android-sdk.zip
```

**Вариант B - Готовый AAR (проще):**
```
https://github.com/QuickBirdEng/opencv-android/releases
```

#### Шаг 2: Создайте папку libs

В Android Studio:
1. В папке `app` создайте папку `libs` (если её нет)
2. Путь: `C:\TEMP\USBCameraStreamer\app\libs\`

#### Шаг 3: Скопируйте AAR файл

Если скачали SDK (вариант A):
1. Распакуйте ZIP
2. Найдите файл: `opencv-4.8.0-android-sdk/sdk/opencv-release.aar`
   (или собранный AAR в `sdk/build/outputs/aar/`)
3. Скопируйте в `app/libs/opencv.aar`

Если скачали готовый AAR (вариант B):
1. Переименуйте в `opencv.aar`
2. Скопируйте в `app/libs/opencv.aar`

#### Шаг 4: Добавьте нативные библиотеки

Из распакованного SDK скопируйте:
```
opencv-4.8.0-android-sdk/sdk/native/libs/armeabi-v7a/libopencv_java4.so
```

В папку проекта:
```
app/src/main/jniLibs/armeabi-v7a/libopencv_java4.so
```

(Создайте папки `jniLibs/armeabi-v7a` если их нет)

#### Шаг 5: Обновите build.gradle.kts

В файле `app/build.gradle.kts` раскомментируйте:

```kotlin
dependencies {
    // ... другие зависимости ...
    
    // OpenCV AAR файл
    implementation(files("libs/opencv.aar"))
}
```

#### Шаг 6: Включите код детекции карт

В файле `app/src/main/java/com/usbcamera/streamer/MainActivity.kt`:

1. Раскомментируйте строку:
```kotlin
import org.opencv.android.OpenCVLoader
```

2. Раскомментируйте переменную:
```kotlin
private var cardDetector: CardDetector? = null
```

3. Раскомментируйте инициализацию OpenCV в `onCreate()`:
```kotlin
if (OpenCVLoader.initDebug()) {
    Log.d(TAG, "OpenCV loaded successfully")
    cardDetector = CardDetector()
} else {
    Log.e(TAG, "OpenCV initialization failed")
    Toast.makeText(this, "Card detection not available", Toast.LENGTH_SHORT).show()
}
```

4. Раскомментируйте код детекции в `mIFrameCallback`:
```kotlin
val currentTime = System.currentTimeMillis()
if (cardDetector != null && currentTime - lastDetectionTime > detectionInterval) {
    // ... весь блок детекции
}
```

#### Шаг 7: Соберите проект

1. File → Sync Project with Gradle Files
2. Build → Rebuild Project
3. Запустите на планшете

---

### Метод 2: Импортировать модуль OpenCV

#### Шаг 1: Скачайте OpenCV SDK

```
https://github.com/opencv/opencv/releases/download/4.8.0/opencv-4.8.0-android-sdk.zip
```

#### Шаг 2: Импортируйте модуль

1. В Android Studio: File → New → Import Module
2. Выберите папку: `opencv-4.8.0-android-sdk/sdk`
3. Module name: `opencv`
4. Finish

#### Шаг 3: Обновите настройки

В `settings.gradle.kts` раскомментируйте:
```kotlin
include(":app")
include(":opencv")
```

В `app/build.gradle.kts`:
```kotlin
dependencies {
    implementation(project(":opencv"))
    // ... другие
}
```

#### Шаг 4: Включите код (как в Шаге 6 выше)

---

## 🎯 После установки OpenCV

Детекция карт будет работать автоматически:

1. **Зелёные прямоугольники** вокруг обнаруженных карт
2. Обнаружение в реальном времени (каждые 200ms)
3. Фильтрация по пропорциям покерных карт (0.71 ± 0.15)

---

## 🔍 Проверка работы

После сборки проверьте logcat:
```
OpenCV loaded successfully
```

Если видите это - **детекция карт работает!** 🎴✨

---

## 📝 Текущие файлы детекции (готовы к использованию)

✅ `CardDetector.kt` - алгоритм детекции контуров
✅ `CardOverlayView.kt` - отображение прямоугольников
✅ Код интегрирован в MainActivity

Нужно только **добавить OpenCV библиотеку**!
