package com.example.acepoker.ui

import android.content.Context
import android.content.SharedPreferences
import com.example.acepoker.R

data class BadgeStyle(
    val id: Int,
    val name: String,
    val drawableResId: Int
)

object BadgeStyleManager {
    private const val PREFS_NAME = "badge_prefs"
    private const val KEY_SELECTED_STYLE = "selected_badge_style"
    
    val availableStyles = listOf(
        BadgeStyle(1, "Classic Gold", R.drawable.badge_style_1_classic_gold),
        BadgeStyle(2, "Neon Cyan", R.drawable.badge_style_2_neon_cyan),
        BadgeStyle(3, "Royal Purple", R.drawable.badge_style_3_royal_purple),
        BadgeStyle(4, "Carbon Racing", R.drawable.badge_style_4_carbon_racing),
        BadgeStyle(5, "Art Deco", R.drawable.badge_style_5_art_deco),
        BadgeStyle(6, "Frosted Glass", R.drawable.badge_style_6_frosted_glass),
        BadgeStyle(7, "Black Marble", R.drawable.badge_style_7_black_marble)
    )
    
    private fun getPrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }
    
    fun getSelectedStyleId(context: Context): Int {
        return getPrefs(context).getInt(KEY_SELECTED_STYLE, 1)
    }
    
    fun setSelectedStyleId(context: Context, styleId: Int) {
        getPrefs(context).edit().putInt(KEY_SELECTED_STYLE, styleId).apply()
    }
    
    fun getSelectedStyle(context: Context): BadgeStyle {
        val styleId = getSelectedStyleId(context)
        return availableStyles.find { it.id == styleId } ?: availableStyles[0]
    }
    
    fun getStyleDrawable(context: Context): Int {
        return getSelectedStyle(context).drawableResId
    }
}
