package com.example.pokerdealer.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import com.example.pokerdealer.data.LuckPoint

class LuckTrendView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var dataPoints: List<LuckPoint> = emptyList()
    
    private val linePaint = Paint().apply {
        isAntiAlias = true
        strokeWidth = 4f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    
    private val positivePaint = Paint().apply {
        isAntiAlias = true
        strokeWidth = 4f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = Color.parseColor("#4CAF50")
    }
    
    private val negativePaint = Paint().apply {
        isAntiAlias = true
        strokeWidth = 4f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = Color.parseColor("#F44336")
    }
    
    private val zeroLinePaint = Paint().apply {
        isAntiAlias = true
        strokeWidth = 2f
        style = Paint.Style.STROKE
        color = Color.parseColor("#666666")
    }
    
    private val dotPaint = Paint().apply {
        isAntiAlias = true
        style = Paint.Style.FILL
    }
    
    private val backgroundPaint = Paint().apply {
        color = Color.parseColor("#1A1A2E")
        style = Paint.Style.FILL
    }

    fun setData(points: List<LuckPoint>) {
        dataPoints = points
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), backgroundPaint)
        
        if (dataPoints.isEmpty()) return
        
        val padding = 24f
        val chartWidth = width - 2 * padding
        val chartHeight = height - 2 * padding
        
        val minValue = dataPoints.minOfOrNull { it.cumulativeNetChips } ?: 0
        val maxValue = dataPoints.maxOfOrNull { it.cumulativeNetChips } ?: 0
        val range = (maxValue - minValue).coerceAtLeast(1)
        
        val zeroY = if (minValue < 0 && maxValue > 0) {
            padding + chartHeight * (maxValue.toFloat() / range)
        } else if (maxValue <= 0) {
            padding
        } else {
            height - padding
        }
        
        canvas.drawLine(padding, zeroY, width - padding, zeroY, zeroLinePaint)
        
        val xStep = chartWidth / (dataPoints.size - 1).coerceAtLeast(1)
        
        for (i in 0 until dataPoints.size - 1) {
            val p1 = dataPoints[i]
            val p2 = dataPoints[i + 1]
            
            val x1 = padding + i * xStep
            val x2 = padding + (i + 1) * xStep
            
            val y1 = padding + chartHeight * (1 - (p1.cumulativeNetChips - minValue).toFloat() / range)
            val y2 = padding + chartHeight * (1 - (p2.cumulativeNetChips - minValue).toFloat() / range)
            
            val paint = if (p1.cumulativeNetChips >= 0 && p2.cumulativeNetChips >= 0) {
                positivePaint
            } else if (p1.cumulativeNetChips < 0 && p2.cumulativeNetChips < 0) {
                negativePaint
            } else {
                if (p2.cumulativeNetChips >= 0) positivePaint else negativePaint
            }
            
            canvas.drawLine(x1, y1, x2, y2, paint)
        }
        
        for (i in dataPoints.indices) {
            val point = dataPoints[i]
            val x = padding + i * xStep
            val y = padding + chartHeight * (1 - (point.cumulativeNetChips - minValue).toFloat() / range)
            
            dotPaint.color = if (point.cumulativeNetChips >= 0) {
                Color.parseColor("#4CAF50")
            } else {
                Color.parseColor("#F44336")
            }
            
            canvas.drawCircle(x, y, 6f, dotPaint)
        }
    }
}
