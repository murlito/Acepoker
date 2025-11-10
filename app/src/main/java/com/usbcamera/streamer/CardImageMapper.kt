package com.usbcamera.streamer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log

/**
 * Маппер для загрузки изображений карт из assets
 * 
 * Конвертирует название карты (A♠, K♥) в имя файла (sa.jpg, hk.jpg)
 */
object CardImageMapper {
    
    private const val TAG = "CardImageMapper"
    
    /**
     * Загружает изображение карты по её названию
     * 
     * @param context Контекст приложения
     * @param cardName Название карты (например, "A♠", "K♥", "10♣")
     * @return Bitmap изображения или null если не найдено
     */
    fun loadCardImage(context: Context, cardName: String): Bitmap? {
        try {
            val fileName = convertCardNameToFileName(cardName)
            Log.d(TAG, "Loading card: $cardName → cards/$fileName")
            
            val inputStream = context.assets.open("cards/$fileName")
            val bitmap = BitmapFactory.decodeStream(inputStream)
            inputStream.close()
            
            if (bitmap != null) {
                Log.d(TAG, "✅ Card image loaded: $fileName (${bitmap.width}x${bitmap.height})")
            } else {
                Log.e(TAG, "❌ Failed to decode: $fileName")
            }
            
            return bitmap
            
        } catch (e: Exception) {
            Log.e(TAG, "❌ Error loading card image for $cardName: ${e.message}")
            return null
        }
    }
    
    /**
     * Конвертирует название карты в имя файла
     * 
     * Примеры:
     * - "A♠" → "sa.jpg"
     * - "K♥" → "hk.jpg"
     * - "10♣" → "ct.jpg"
     * - "2♦" → "d2.jpg"
     */
    private fun convertCardNameToFileName(cardName: String): String {
        // Разбираем название на ранг и масть
        val rank: String
        val suitSymbol: String
        
        if (cardName.startsWith("10")) {
            rank = "10"
            suitSymbol = cardName.substring(2)
        } else if (cardName.length >= 2) {
            rank = cardName.substring(0, cardName.length - 1)
            suitSymbol = cardName.substring(cardName.length - 1)
        } else {
            throw IllegalArgumentException("Invalid card name: $cardName")
        }
        
        // Конвертируем символ масти в букву
        val suitLetter = when (suitSymbol) {
            "♠" -> "s"  // spades
            "♥" -> "h"  // hearts
            "♦" -> "d"  // diamonds
            "♣" -> "c"  // clubs
            else -> throw IllegalArgumentException("Unknown suit: $suitSymbol")
        }
        
        // Конвертируем ранг в формат файла
        val rankLetter = when (rank) {
            "A" -> "a"
            "K" -> "k"
            "Q" -> "q"
            "J" -> "j"
            "10" -> "t"
            else -> rank  // 2-9 остаются как есть
        }
        
        // Формат: [масть][ранг].jpg
        return "$suitLetter$rankLetter.jpg"
    }
}
