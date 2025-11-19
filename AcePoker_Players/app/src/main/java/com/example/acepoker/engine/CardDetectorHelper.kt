package com.example.acepoker.engine

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.example.acepoker.game.GCard
import com.example.acepoker.scanner.CardConverter
import com.example.acepoker.scanner.QRBarcodeDecoder

class CardDetectorHelper(
    private val context: Context,
    private var listener: DetectorListener? = null
) {
    private val qrDecoder = QRBarcodeDecoder()
    private var detectCounter = 0
    
    fun detect(image: Bitmap, imageRotation: Int) {
        try {
            detectCounter++
            if (detectCounter % 10 == 1) {  // Every 10 frames
                Log.d(TAG, "🔍 ML Kit вызван ($detectCounter раз, rotation=$imageRotation°)")
            }
            
            val detectedBarcodes = qrDecoder.detectAndDecode(image, imageRotation)
            
            if (detectCounter % 10 == 1 && detectedBarcodes.isEmpty()) {
                Log.d(TAG, "   ⚠️ QR коды не найдены")
            }
            
            val cards = mutableListOf<GCard>()
            
            for (barcode in detectedBarcodes) {
                val card = CardConverter.qrToCard(barcode.rawValue)
                
                if (card != null) {
                    cards.add(card)
                    Log.d(TAG, "✅ Карта распознана: ${barcode.cardName} (${barcode.rawValue}) → $card")
                }
            }
            
            listener?.onResults(cards, image.width, image.height)
            
        } catch (e: Exception) {
            Log.e(TAG, "❌ Ошибка во время детекции: ${e.message}", e)
            listener?.onError("Ошибка во время детекции: ${e.message}")
        }
    }
    
    fun clear() {
        qrDecoder.release()
        Log.d(TAG, "QRBarcodeDecoder очищен.")
    }
    
    interface DetectorListener {
        fun onError(error: String)
        fun onResults(
            results: List<GCard>,
            imageWidth: Int,
            imageHeight: Int
        )
    }
    
    companion object {
        private const val TAG = "CardDetectorHelper"
    }
}
