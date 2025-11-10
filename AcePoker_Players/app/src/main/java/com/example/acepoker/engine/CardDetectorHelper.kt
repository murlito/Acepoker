package com.example.acepoker.engine

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import org.tensorflow.lite.support.image.ImageProcessor
import org.tensorflow.lite.support.image.TensorImage
import org.tensorflow.lite.support.image.ops.Rot90Op
import org.tensorflow.lite.task.core.BaseOptions
import org.tensorflow.lite.task.vision.detector.Detection
import org.tensorflow.lite.task.vision.detector.ObjectDetector

/**
 * Класс-помощник для детектора карт (YOLOv8)
 *
 * Этот класс использует TFLite Task Vision Library (ObjectDetector)
 * для упрощения предобработки, запуска и постобработки.
 */
class CardDetectorHelper(
    private val context: Context,
    private val modelName: String = "best_float32.tflite",
    private val labelName: String = "labels.txt", // Не используется ObjectDetector, но полезно
    private val confidenceThreshold: Float = 0.5f, // Порог уверенности (50%)
    private var listener: DetectorListener? = null
) {
    // --- НОВЫЙ КОД ---
    private var objectDetector: ObjectDetector? = null

    init {
        setupDetector()
    }

    /**
     * Инициализирует ObjectDetector
     */
    private fun setupDetector() {
        try {
            // Настройки детектора
            val optionsBuilder = ObjectDetector.ObjectDetectorOptions.builder()
                .setBaseOptions(BaseOptions.builder().build())
                .setMaxResults(5) // Ищем не более 5 карт на кадре
                .setScoreThreshold(confidenceThreshold)

            // ВАЖНО: Ваша модель .tflite НЕ включает файл меток.
            // Поэтому мы НЕ используем .setLabelAllowList() или .setLabelDenyList()
            // Мы будем использовать .getCategory().getLabel() как есть.

            // Создаем детектор
            objectDetector = ObjectDetector.createFromFileAndOptions(
                context,
                modelName,
                optionsBuilder.build()
            )

            Log.d(TAG, "ObjectDetector успешно создан.")

        } catch (e: Exception) {
            Log.e(TAG, "Ошибка инициализации ObjectDetector: ${e.message}", e)
            listener?.onError("Ошибка инициализации ObjectDetector: ${e.message}")
        }
    }

    /**
     * --- НОВАЯ ФУНКЦИЯ DETECT ---
     * Главная функция распознавания.
     */
    fun detect(image: Bitmap, imageRotation: Int) {
        if (objectDetector == null) {
            setupDetector() // Попытка пересоздать, если что-то пошло не так
            return
        }

        try {
            // 1. Создаем ImageProcessor для поворота изображения
            // Модель обучалась на "прямых" изображениях, а с камеры они могут прийти повернутыми
            val imageProcessor = ImageProcessor.Builder()
                .add(Rot90Op(-imageRotation / 90)) // Поворачиваем обратно
                .build()

            // 2. Создаем TensorImage и применяем процессор
            val tensorImage = imageProcessor.process(TensorImage.fromBitmap(image))

            // 3. Запускаем детекцию
            val results = objectDetector?.detect(tensorImage)

            // 4. Отправляем результат в Activity
            listener?.onResults(
                results,
                tensorImage.width, // Ширина повернутого/обработанного изображения
                tensorImage.height // Высота
            )

        } catch (e: Exception) {
            Log.e(TAG, "Ошибка во время детекции: ${e.message}", e)
            listener?.onError("Ошибка во время детекции: ${e.message}")
        }
    }

    /**
     * Очищает ресурсы
     */
    fun clear() {
        objectDetector?.close()
        objectDetector = null
        Log.d(TAG, "ObjectDetector очищен.")
    }

    /**
     * Интерфейс для отправки результатов обратно в Activity
     */
    interface DetectorListener {
        fun onError(error: String)
        fun onResults(
            results: List<Detection>?,
            imageWidth: Int,
            imageHeight: Int
        )
    }
    // --- КОНЕЦ НОВОГО КОДА ---

    companion object {
        private const val TAG = "CardDetectorHelper"
    }
}