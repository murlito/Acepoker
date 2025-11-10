package com.example.acepoker.ui // <-- Убедитесь, что package name правильный

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import com.example.acepoker.R
import org.tensorflow.lite.task.vision.detector.Detection
import java.util.LinkedList
import kotlin.math.max

class OverlayView(context: Context?, attrs: AttributeSet?) : View(context, attrs) {

    private var results: List<Detection> = LinkedList<Detection>()
    private var boxPaint = Paint()
    private var textBackgroundPaint = Paint()
    private var textPaint = Paint()

    private var scaleFactor: Float = 1f

    private var bounds = Rect()

    init {
        initPaints()
    }

    fun clear() {
        results = LinkedList<Detection>()
        boxPaint.reset()
        textPaint.reset()
        textBackgroundPaint.reset()
        invalidate()
        initPaints()
    }

    private fun initPaints() {
        textBackgroundPaint.color = Color.BLACK
        textBackgroundPaint.style = Paint.Style.FILL
        textBackgroundPaint.textSize = 50f

        textPaint.color = Color.WHITE
        textPaint.style = Paint.Style.FILL
        textPaint.textSize = 50f
        textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)

        // Попытаемся использовать цвет btn_red. Если не получится, будет красный.
        try {
            boxPaint.color = ContextCompat.getColor(context!!, R.color.btn_red)
        } catch (e: Exception) {
            boxPaint.color = Color.RED
        }
        boxPaint.strokeWidth = 8F
        boxPaint.style = Paint.Style.STROKE
    }

    override fun draw(canvas: Canvas) {
        super.draw(canvas)

        for (result in results) {
            val boundingBox = result.boundingBox

            val top = boundingBox.top * scaleFactor
            val bottom = boundingBox.bottom * scaleFactor
            val left = boundingBox.left * scaleFactor
            val right = boundingBox.right * scaleFactor

            // Рисуем рамку
            val drawableRect = RectF(left, top, right, bottom)
            canvas.drawRect(drawableRect, boxPaint)

            // Рисуем лейбл (название карты)
            if (result.categories.isNotEmpty()) {
                val label = result.categories[0].label
                val confidence = (result.categories[0].score * 100).toInt()
                val text = "$label ($confidence%)"

                textPaint.getTextBounds(text, 0, text.length, bounds)
                val textWidth = bounds.width()
                val textHeight = bounds.height()

                canvas.drawRect(
                    left,
                    top - textHeight - 8F, // 8F - небольшой отступ
                    left + textWidth + 8F,
                    top,
                    textBackgroundPaint
                )

                // Рисуем текст поверх фона
                canvas.drawText(text, left + 4F, top - 4F, textPaint)
            }
        }
    }

    // Эта функция будет вызываться из MainActivity
    fun setResults(
        detectionResults: List<Detection>,
        imageHeight: Int,
        imageWidth: Int,
    ) {
        results = detectionResults

        // Рассчитываем, как смасштабировать рамки из модели (напр. 640x640)
        // под размер этого View.
        scaleFactor = max(width * 1f / imageWidth, height * 1f / imageHeight)

        // Запускаем перерисовку View
        invalidate()
    }
}