package com.example.acepoker.ui

import android.content.Context
import android.graphics.Canvas
import android.util.AttributeSet
import android.view.View
import android.widget.FrameLayout
import com.example.acepoker.R

/**
 * Контейнер, который держит одну «дизайн»-сцену фиксированного размера
 * (например 1920x1080) и равномерно масштабирует её под фактический размер
 * контейнера, сохраняя соотношение сторон. Внутри держите ВЕСЬ стол.
 */
class FitSystemLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    private var designW = 1920
    private var designH = 1080

    private var scale = 1f
    private var dx = 0f
    private var dy = 0f

    init {
        val a = context.obtainStyledAttributes(attrs, R.styleable.FitSystemLayout)
        designW = a.getInteger(R.styleable.FitSystemLayout_designWidth, 1920)
        designH = a.getInteger(R.styleable.FitSystemLayout_designHeight, 1080)
        a.recycle()

        // Чтобы наши дети могли рисоваться «как есть»
        setWillNotDraw(false)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        // контейнер — во всю доступную область
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        setMeasuredDimension(w, h)

        // меряем первого/единственного ребёнка ровно под дизайн-размер
        val child = if (childCount > 0) getChildAt(0) else null
        val cw = MeasureSpec.makeMeasureSpec(designW, MeasureSpec.EXACTLY)
        val ch = MeasureSpec.makeMeasureSpec(designH, MeasureSpec.EXACTLY)
        child?.measure(cw, ch)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        // размещаем дизайн-сцену в (0,0) — её всё равно будем масштабировать в dispatchDraw
        if (childCount > 0) {
            val c = getChildAt(0)
            c.layout(0, 0, designW, designH)
        }
        recalcTransform()
    }

    private fun recalcTransform() {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) {
            scale = 1f; dx = 0f; dy = 0f; return
        }
        val sx = w / designW
        val sy = h / designH
        scale = kotlin.math.min(sx, sy)
        val sw = designW * scale
        val sh = designH * scale
        dx = (w - sw) / 2f
        dy = (h - sh) / 2f
    }

    override fun dispatchDraw(canvas: Canvas) {
        val save = canvas.save()
        canvas.translate(dx, dy)
        canvas.scale(scale, scale)
        super.dispatchDraw(canvas)
        canvas.restoreToCount(save)
    }

    /** Позволяет программно поменять базовый размер, если понадобится. */
    fun setDesignSize(w: Int, h: Int) {
        designW = w; designH = h
        requestLayout()
    }
}
