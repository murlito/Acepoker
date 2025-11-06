package com.usbcamera.streamer

import android.content.Context
import android.graphics.BitmapFactory
import android.util.Log
import org.opencv.android.Utils
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc

class CardTemplate(
    val name: String,
    val template: Mat
) {
    companion object {
        private const val TAG = "CardTemplate"
        
        fun loadTemplatesFromAssets(context: Context): List<CardTemplate> {
            val templates = mutableListOf<CardTemplate>()
            
            try {
                val assetManager = context.assets
                val cardFiles = assetManager.list("cards") ?: emptyArray()
                
                Log.d(TAG, "Found ${cardFiles.size} card images in assets/cards/")
                
                for (filename in cardFiles) {
                    if (filename.endsWith(".jpg") || filename.endsWith(".png")) {
                        try {
                            val inputStream = assetManager.open("cards/$filename")
                            val bitmap = BitmapFactory.decodeStream(inputStream)
                            inputStream.close()
                            
                            if (bitmap != null) {
                                val mat = Mat()
                                Utils.bitmapToMat(bitmap, mat)
                                
                                val gray = Mat()
                                Imgproc.cvtColor(mat, gray, Imgproc.COLOR_BGR2GRAY)
                                
                                val resized = Mat()
                                Imgproc.resize(gray, resized, Size(100.0, 140.0))
                                
                                val cardName = filename.substringBeforeLast(".")
                                templates.add(CardTemplate(cardName, resized))
                                
                                Log.d(TAG, "✅ Loaded template: $cardName")
                                
                                mat.release()
                                gray.release()
                                bitmap.recycle()
                            }
                        } catch (e: Exception) {
                            Log.e(TAG, "Error loading template $filename", e)
                        }
                    }
                }
                
                Log.d(TAG, "📚 Total templates loaded: ${templates.size}")
                
            } catch (e: Exception) {
                Log.e(TAG, "Error loading templates from assets", e)
            }
            
            return templates
        }
    }
    
    fun release() {
        template.release()
    }
}
