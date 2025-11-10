package com.example.acepoker.ui

import android.app.Activity
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import com.example.acepoker.R

/**
 * Тестовый менеджер оверлеев-бейджей (поддерживает несколько бейджей по тегам).
 * Макет: res/layout/view_player_badge_test.xml (должен иметь tvName, tvStack).
 */
object SelfBadgeTestOverlay {

    fun attachAt(
        activity: Activity,
        tag: String,
        name: String,
        stack: Int,
        gravity: Int,
        marginXDp: Int = 16,
        marginYDp: Int = 28
    ) {
        val parent = activity.findViewById<ViewGroup>(android.R.id.content)
        val existing = parent.findViewWithTag<View>(tag)
        val dm = activity.resources.displayMetrics

        val lp = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            gravity
        )
        val mx = (marginXDp * dm.density).toInt()
        val my = (marginYDp * dm.density).toInt()
        when {
            gravity and Gravity.TOP == Gravity.TOP -> lp.topMargin = my
            gravity and Gravity.BOTTOM == Gravity.BOTTOM -> lp.bottomMargin = my
        }
        when {
            gravity and Gravity.START == Gravity.START || gravity and Gravity.LEFT == Gravity.LEFT -> lp.marginStart = mx
            gravity and Gravity.END == Gravity.END || gravity and Gravity.RIGHT == Gravity.RIGHT -> lp.marginEnd = mx
        }

        val badge = existing ?: LayoutInflater.from(activity)
            .inflate(R.layout.view_player_badge_test, parent, false)
            .also {
                it.tag = tag
                parent.addView(it, lp)
                it.alpha = 0f
                it.animate().alpha(1f).setDuration(250).start()
            }

        updateView(badge, name, stack)

        if (existing != null) {
            (badge.layoutParams as? FrameLayout.LayoutParams)?.let { cur ->
                cur.gravity = gravity
                cur.topMargin = lp.topMargin
                cur.bottomMargin = lp.bottomMargin
                cur.marginStart = lp.marginStart
                cur.marginEnd = lp.marginEnd
                badge.layoutParams = cur
            }
        }
    }

    fun attachBottomCenter(activity: Activity, tag: String, name: String, stack: Int) =
        attachAt(activity, tag, name, stack, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)

    fun attachTopLeft(activity: Activity, tag: String, name: String, stack: Int) =
        attachAt(activity, tag, name, stack, Gravity.TOP or Gravity.START)

    fun attachTopRight(activity: Activity, tag: String, name: String, stack: Int) =
        attachAt(activity, tag, name, stack, Gravity.TOP or Gravity.END)

    fun attachBottomLeft(activity: Activity, tag: String, name: String, stack: Int) =
        attachAt(activity, tag, name, stack, Gravity.BOTTOM or Gravity.START)

    fun attachBottomRight(activity: Activity, tag: String, name: String, stack: Int) =
        attachAt(activity, tag, name, stack, Gravity.BOTTOM or Gravity.END)

    fun update(activity: Activity, tag: String, name: String, stack: Int) {
        val parent = activity.findViewById<ViewGroup>(android.R.id.content)
        parent.findViewWithTag<View>(tag)?.let { updateView(it, name, stack) }
    }

    fun detach(activity: Activity, tag: String) {
        val parent = activity.findViewById<ViewGroup>(android.R.id.content)
        parent.findViewWithTag<View>(tag)?.let { parent.removeView(it) }
    }

    fun detachAll(activity: Activity) {
        val parent = activity.findViewById<ViewGroup>(android.R.id.content)
        val toRemove = ArrayList<View>()
        for (i in 0 until parent.childCount) {
            val v = parent.getChildAt(i)
            val t = v.tag
            if (t is String && t.startsWith("badge_")) toRemove.add(v)
        }
        toRemove.forEach { parent.removeView(it) }
    }

    private fun updateView(badge: View, name: String, stack: Int) {
        badge.findViewById<TextView>(R.id.tvName)?.text = name
        badge.findViewById<TextView>(R.id.tvStack)?.text = stack.toString()
    }
}
