package com.example.acepoker.ui

import android.content.Context
import android.content.SharedPreferences
import com.example.acepoker.R

data class TableStyle(
    val id: Int,
    val name: String,
    val drawableResId: Int
)

object TableStyleManager {
    private const val PREFS_NAME = "table_prefs"
    private const val KEY_SELECTED_STYLE = "selected_table_style"
    
    val availableStyles = listOf(
        TableStyle(1, "Red Velvet Gold", R.drawable.table_style_1_red),
        TableStyle(2, "Midnight Blue", R.drawable.table_style_2_blue),
        TableStyle(3, "Emerald Green", R.drawable.table_style_3_green),
        TableStyle(4, "Royal Purple", R.drawable.table_style_4_purple)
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
    
    fun getSelectedStyle(context: Context): TableStyle {
        val styleId = getSelectedStyleId(context)
        return availableStyles.find { it.id == styleId } ?: availableStyles[0]
    }
    
    fun getStyleDrawable(context: Context): Int {
        return getSelectedStyle(context).drawableResId
    }
}
