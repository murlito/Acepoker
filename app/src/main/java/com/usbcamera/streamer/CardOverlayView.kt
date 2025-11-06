package com.usbcamera.streamer

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.util.AttributeSet
import android.view.View

class CardOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {
    
    private val paint = Paint().apply {
        style = Paint.Style.STROKE
        strokeWidth = 5f
        isAntiAlias = true
    }
    
    private val textPaint = Paint().apply {
        color = Color.WHITE
        textSize = 32f
        isAntiAlias = true
        style = Paint.Style.FILL
        setShadowLayer(4f, 2f, 2f, Color.BLACK)
    }
    
    private var detectedCards: List<CardDetector.DetectedCard> = emptyList()
    private var scaleX = 1f
    private var scaleY = 1f
    
    fun updateCards(cards: List<CardDetector.DetectedCard>, videoWidth: Int, videoHeight: Int) {
        detectedCards = cards
        
        scaleX = width.toFloat() / videoWidth.toFloat()
        scaleY = height.toFloat() / videoHeight.toFloat()
        
        invalidate()
    }
    
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        
        for (card in detectedCards) {
            val scaledRect = Rect(
                (card.bounds.left * scaleX).toInt(),
                (card.bounds.top * scaleY).toInt(),
                (card.bounds.right * scaleX).toInt(),
                (card.bounds.bottom * scaleY).toInt()
            )
            
            val color = when {
                card.confidence > 0.8f -> Color.GREEN
                card.confidence > 0.5f -> Color.YELLOW
                else -> Color.RED
            }
            paint.color = color
            
            canvas.drawRect(scaledRect, paint)
            
            val cornerRadius = 12f
            canvas.drawCircle(scaledRect.left.toFloat(), scaledRect.top.toFloat(), cornerRadius, paint)
            canvas.drawCircle(scaledRect.right.toFloat(), scaledRect.top.toFloat(), cornerRadius, paint)
            canvas.drawCircle(scaledRect.left.toFloat(), scaledRect.bottom.toFloat(), cornerRadius, paint)
            canvas.drawCircle(scaledRect.right.toFloat(), scaledRect.bottom.toFloat(), cornerRadius, paint)
            
            val displayText = if (card.cardName != null) {
                "${card.cardName} ${(card.matchScore * 100).toInt()}%"
            } else {
                "${(card.confidence * 100).toInt()}%"
            }
            
            canvas.drawText(
                displayText,
                scaledRect.left.toFloat() + 10f,
                scaledRect.top.toFloat() - 10f,
                textPaint
            )
        }
    }
}
