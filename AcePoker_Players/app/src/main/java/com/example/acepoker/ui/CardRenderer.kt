package com.example.acepoker.ui

import android.content.Context

object CardRenderer {
    fun getCardDrawable(context: Context, cardName: String): Int {
        val name = "card_${cardName.lowercase()}"
        return context.resources.getIdentifier(name, "drawable", context.packageName)
    }
}