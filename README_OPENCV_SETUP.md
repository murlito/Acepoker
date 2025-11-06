# OpenCV Setup for Card Detection

## ⚠️ ВАЖНО - ОБЯЗАТЕЛЬНАЯ УСТАНОВКА!

**Без OpenCV проект НЕ СКОМПИЛИРУЕТСЯ!**

Код детекции карт использует классы OpenCV. Вы **ДОЛЖНЫ** установить OpenCV **ДО** компиляции проекта.

## Решение - 2 варианта

---

### **ВАРИАНТ 1: Скачать OpenCV SDK (Рекомендуется)** ✅

#### Шаг 1: Скачайте OpenCV Android SDK
1. Перейдите на: https://opencv.org/releases/
2. Скачайте **OpenCV 4.8.0 Android SDK** (файл `opencv-4.8.0-android-sdk.zip`)
3. Распакуйте ZIP файл

#### Шаг 2: Импортируйте модуль в Android Studio
1. В Android Studio: **File → New → Import Module**
2. Выберите папку `opencv-4.8.0-android-sdk/sdk`
3. Назовите модуль: `opencv`
4. Нажмите **Finish**

#### Шаг 3: Добавьте зависимость
В файле `app/build.gradle.kts` добавьте:
```kotlin
dependencies {
    // ... existing dependencies ...
    
    implementation(project(":opencv"))
}
```

#### Шаг 4: Добавьте модуль в settings.gradle.kts
```kotlin
include(":app")
include(":opencv")
```

#### Шаг 5: Sync и Build
1. **File → Sync Project with Gradle Files**
2. **Build → Rebuild Project**
3. Готово!

---

### **ВАРИАНТ 2: Использовать готовый AAR файл** ⚡

#### Шаг 1: Скачайте OpenCV AAR
Скачайте уже собранный файл:
- URL: https://github.com/opencv/opencv/releases/download/4.8.0/opencv-4.8.0-android.aar

#### Шаг 2: Создайте папку libs
```
app/
  └── libs/
      └── opencv-4.8.0-android.aar
```

#### Шаг 3: Обновите app/build.gradle.kts
```kotlin
dependencies {
    // ... existing dependencies ...
    
    implementation(files("libs/opencv-4.8.0-android.aar"))
}
```

#### Шаг 4: Sync и Build
1. **File → Sync Project with Gradle Files**
2. **Build → Rebuild Project**
3. Готово!

---

## Проверка установки

После установки соберите APK и проверьте Logcat:

✅ **Успешно:** `OpenCV loaded successfully`  
❌ **Ошибка:** `OpenCV initialization failed` (повторите установку)

---

## Если возникли проблемы

### Problem: "Module ':opencv' not found"
**Решение:** Убедитесь что добавили `include(":opencv")` в `settings.gradle.kts`

### Problem: "OpenCVLoader.initDebug() returns false"
**Решение:** 
1. Проверьте что используете Android-совместимый OpenCV (не обычный Maven пакет)
2. Убедитесь что AAR файл содержит папки armeabi-v7a/arm64-v8a с .so файлами

### Problem: "UnsatisfiedLinkError"
**Решение:** 
1. В `app/build.gradle.kts` убедитесь что установлен фильтр ABI:
   ```kotlin
   ndk {
       abiFilters.addAll(listOf("armeabi-v7a"))
   }
   ```
2. Clean и Rebuild проекта

---

## Без OpenCV

Если не хотите устанавливать OpenCV, приложение будет работать **без детекции карт**:
- ✅ Камера работает
- ✅ Стриминг работает  
- ❌ Рамки вокруг карт НЕ показываются

Детекция карт активируется автоматически после установки OpenCV!
