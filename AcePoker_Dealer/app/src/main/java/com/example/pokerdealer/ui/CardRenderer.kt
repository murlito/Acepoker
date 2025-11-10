package com.example.pokerdealer.ui

import android.content.Context
import com.example.pokerdealer.R

object CardRenderer {
    fun getCardDrawable(context: Context, cardName: String): Int {
        val drawableName = "card_${cardName.lowercase()}"
        val id = context.resources.getIdentifier(drawableName, "drawable", context.packageName)
        return if (id == 0) R.drawable.card_back else id
    }
}