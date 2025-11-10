package com.example.acepoker.ui

import android.app.Activity
import android.content.Context
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import com.example.acepoker.R

/**
 * Overlay-бейдж игрока (не меняет layout экрана).
 *
 * Пример:
 *   SelfBadgeOverlay.attach(activity, playerName = "Ace", stack = 1000)
 *   SelfBadgeOverlay.detach(activity)
 */
object SelfBadgeOverlay {

    private const val TAG_SELF_BADGE = "self_badge_overlay_tag"

    fun attach(
        activity: Activity,
        playerName: String,
        stack: Int?,
        anchorContainer: ViewGroup? = null,
        gravity: Int = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL,
        bottomMarginDp: Int = 24
    ) {
        val parent: ViewGroup = anchorContainer ?: activity.findViewById(android.R.id.content)

        // Если уже есть — просто обновим тексты
        val existing = parent.findViewWithTag<View>(TAG_SELF_BADGE)
        if (existing != null) {
            updateTexts(existing, playerName, stack)
            return
        }

        val inflater = activity.getSystemService(Context.LAYOUT_INFLATER_SERVICE) as LayoutInflater
        // Используем твою чёрную плашку (можно заменить на right при желании)
        val badge = inflater.inflate(R.layout.view_player_badge_left, parent, false)
        badge.tag = TAG_SELF_BADGE

        updateTexts(badge, playerName, stack)

        val lp = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            gravity
        )
        lp.bottomMargin = (bottomMarginDp * activity.resources.displayMetrics.density).toInt()

        parent.addView(badge, lp)

        badge.alpha = 0f
        badge.animate().alpha(1f).setDuration(300).start()
    }

    fun detach(activity: Activity, anchorContainer: ViewGroup? = null) {
        val parent: ViewGroup = anchorContainer ?: activity.findViewById(android.R.id.content)
        parent.findViewWithTag<View>(TAG_SELF_BADGE)?.let { parent.removeView(it) }
    }

    // --- Внутреннее ---

    private fun updateTexts(root: View, playerName: String, stack: Int?) {
        val nameView = findTextViewByAnyId(
            root,
            "textName", "tvPlayerName", "tvName", "playerName"
        ) ?: findNthTextView(root, 0)

        val balanceView = findTextViewByAnyId(
            root,
            "textBalance", "tvPlayerInfo", "tvStack", "playerBalance", "balance", "stack"
        ) ?: findNthTextView(root, 1)

        nameView?.text = playerName
        stack?.let { balanceView?.text = it.toString() }
    }

    private fun findTextViewByAnyId(root: View, vararg names: String): TextView? {
        val ctx = root.context
        for (n in names) {
            val id = ctx.resources.getIdentifier(n, "id", ctx.packageName)
            if (id != 0) {
                (root.findViewById<View>(id) as? TextView)?.let { return it }
            }
        }
        return null
    }

    /** Возвращает N-й TextView внутри иерархии (0 — первый, 1 — второй...), если id неизвестны. */
    private fun findNthTextView(root: View, index: Int): TextView? {
        val list = ArrayList<TextView>(4)
        fun dfs(v: View) {
            if (v is TextView) list.add(v)
            if (v is ViewGroup) {
                for (i in 0 until v.childCount) dfs(v.getChildAt(i))
            }
        }
        dfs(root)
        return list.getOrNull(index)
    }
}
