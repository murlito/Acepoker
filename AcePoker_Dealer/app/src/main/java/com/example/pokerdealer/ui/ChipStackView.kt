package com.example.pokerdealer.ui

import android.content.Context
import android.util.AttributeSet
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.example.pokerdealer.R

class ChipStackView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    private val chipContainer: LinearLayout
    private val amountLabel: TextView
    private var currentAmount = -1  // Initialize to -1 so first setAmount(0) triggers visibility update

    companion object {
        private val DENOMINATIONS = listOf(5000, 1000, 500, 100, 25)
        private val CHIP_DRAWABLES = mapOf(
            25 to R.drawable.chip_25,
            100 to R.drawable.chip_100,
            500 to R.drawable.chip_500,
            1000 to R.drawable.chip_1000,
            5000 to R.drawable.chip_5000
        )
        private const val CHIP_SIZE_DP = 36  // Увеличенный размер для лучшей видимости
        private const val CHIP_OVERLAP_DP = 5
        private const val MAX_CHIPS_PER_STACK = 5
    }

    init {
        chipContainer = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        addView(chipContainer, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.CENTER
        })

        amountLabel = TextView(context).apply {
            setTextColor(0xFFFFD700.toInt())
            textSize = 11f
            setShadowLayer(3f, 1f, 1f, 0xFF000000.toInt())
            gravity = Gravity.CENTER
        }
        addView(amountLabel, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM
            bottomMargin = dpToPx(-2)
        })
    }

    fun setAmount(amount: Int) {
        if (amount == currentAmount) return
        currentAmount = amount

        chipContainer.removeAllViews()

        if (amount <= 0) {
            visibility = GONE
            return
        }

        visibility = VISIBLE
        amountLabel.text = amount.toString()

        val chipBreakdown = breakdownToChips(amount)
        
        chipBreakdown.forEach { (denomination, count) ->
            if (count > 0) {
                addChipStack(denomination, minOf(count, MAX_CHIPS_PER_STACK))
            }
        }
    }

    private fun breakdownToChips(amount: Int): List<Pair<Int, Int>> {
        val result = mutableListOf<Pair<Int, Int>>()
        var remaining = amount

        for (denom in DENOMINATIONS) {
            if (remaining >= denom) {
                val count = remaining / denom
                result.add(denom to count)
                remaining %= denom
            }
        }

        if (remaining > 0 && result.isEmpty()) {
            result.add(25 to 1)
        }

        return result
    }

    private fun addChipStack(denomination: Int, count: Int) {
        val stackFrame = FrameLayout(context)
        val chipSize = dpToPx(CHIP_SIZE_DP)
        val overlap = dpToPx(CHIP_OVERLAP_DP)
        
        val stackHeight = chipSize + (count - 1) * overlap
        stackFrame.layoutParams = LinearLayout.LayoutParams(chipSize, stackHeight).apply {
            marginEnd = dpToPx(2)
        }

        for (i in 0 until count) {
            val chipView = ImageView(context).apply {
                setImageResource(CHIP_DRAWABLES[denomination] ?: R.drawable.chip_25)
                scaleType = ImageView.ScaleType.FIT_CENTER
            }
            
            val chipParams = LayoutParams(chipSize, chipSize).apply {
                topMargin = i * overlap
            }
            stackFrame.addView(chipView, chipParams)
        }

        chipContainer.addView(stackFrame)
    }

    private fun dpToPx(dp: Int): Int {
        return (dp * context.resources.displayMetrics.density).toInt()
    }
}
