package com.example.acepoker.ui

import android.content.Context
import android.util.Log

object CardRenderer {
    private const val TAG = "CardRenderer"
    
    /**
     * Converts card name (AS, 9D, KH, TC) to drawable resource ID (sa, d9, hk, ct)
     * 
     * Input format: [rank][suit] (AS, 9D, KH, TC)
     * File format: [suit][rank].jpg (sa, d9, hk, ct)
     * 
     * Examples:
     * - "AS" → sa.jpg (Ace of Spades)
     * - "9D" → d9.jpg (9 of Diamonds)
     * - "KH" → hk.jpg (King of Hearts)
     * - "TC" → ct.jpg (10 of Clubs)
     */
    fun getCardDrawable(context: Context, cardName: String): Int {
        if (cardName.length < 2) {
            Log.w(TAG, "⚠️ Invalid card name: '$cardName' (too short)")
            return 0
        }
        
        // Parse: "AS" → rank='A', suit='S'
        val rank = cardName[0]
        val suit = cardName[1]
        
        // Convert rank to lowercase, handle '10' → 't'
        val rankLower = when (rank.uppercaseChar()) {
            'T' -> 't'  // 10 → t
            else -> rank.lowercaseChar()
        }
        
        // Convert suit to lowercase
        val suitLower = suit.lowercaseChar()
        
        // Build filename: [suit][rank] (e.g., "sa", "d9", "hk", "ct")
        val fileName = "$suitLower$rankLower"
        
        // Find resource
        val resourceId = context.resources.getIdentifier(fileName, "drawable", context.packageName)
        
        if (resourceId == 0) {
            Log.e(TAG, "❌ Card drawable NOT found: '$cardName' → '$fileName'")
        } else {
            Log.d(TAG, "✅ Card drawable found: '$cardName' → '$fileName' (id=$resourceId)")
        }
        
        return resourceId
    }
}
