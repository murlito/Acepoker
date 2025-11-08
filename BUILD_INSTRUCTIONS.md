# 🔧 Инструкция по сборке проекта

## ⚠️ ВАЖНО: Gradle кэш был полностью очищен!

Все папки `.gradle`, `build`, `.idea/libraries` были удалены из проекта.

---

## 📥 ШАГ 1: Скачайте проект

```
☰ Menu → Download as zip
```

---

## 📂 ШАГ 2: Откройте в Android Studio

1. **Распакуйте** ZIP файл
2. **Откройте Android Studio**
3. **File → Open** → выберите папку проекта

---

## 🔄 ШАГ 3: Gradle Sync (ОБЯЗАТЕЛЬНО!)

После открытия проекта **Android Studio автоматически начнёт Gradle Sync**.

Вы увидите внизу экрана:
```
Gradle Sync in progress...
```

**ПОДОЖДИТЕ** пока не появится:
```
✅ Gradle sync finished
```

---

## 🔨 ШАГ 4: Clean и Rebuild

```
Build → Clean Project
```

Подождите завершения, затем:

```
Build → Rebuild Project
```

---

## ✅ ДОЛЖНО ПОЛУЧИТЬСЯ:

```
BUILD SUCCESSFUL in Xs
```

**БЕЗ ОШИБОК** про `UVCCamera:2.4.6`!

---

## 🚀 ШАГ 5: Запуск

```
Run → Run 'app'
```

---

## 📊 ПРОВЕРЬТЕ LOGCAT:

Фильтр: `CardDetectorYolo`

Должны увидеть:
```
✅ Output buffer allocated (1881600 bytes)
🎴 YOLOv8 detected 3 cards!
✅ UI Updated! Text: 10H...
```

---

## 🎯 РЕЗУЛЬТАТ:

✅ Список карт справа обновляется каждые 500 мс  
✅ Нет крашей (OutOfMemory устранён)  
✅ Стабильная работа

---

## ❌ ЕСЛИ ОШИБКА ОСТАЛАСЬ:

Закройте Android Studio и удалите эти папки вручную:

```
C:\Users\YourName\.gradle\caches\
C:\TEMP\Poker_software\New_CARDS\UsbWebcamForSamsungTab\.gradle\
```

Затем откройте проект снова.
