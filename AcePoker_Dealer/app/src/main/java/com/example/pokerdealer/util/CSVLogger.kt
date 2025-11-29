package com.example.pokerdealer.util

import android.content.Context
import android.os.Environment
import android.util.Log
import java.io.File
import java.io.FileWriter
import java.text.SimpleDateFormat
import java.util.*

class CSVLogger(private val context: Context) {

    companion object {
        private const val TAG = "CSVLogger"
        private const val FILENAME = "AcePoker_Dealer_Log.csv"
        private const val TIPS_FILENAME = "AcePoker_Tips_Log.csv"
    }

    fun logApproval(dealerLogin: String, playerLogin: String, amount: Int) {
        try {
            val file = getLogFile()
            val isNewFile = !file.exists()

            FileWriter(file, true).use { writer ->
                if (isNewFile) {
                    writer.append("Dealer Login,Date & Time,Player Login,Amount\n")
                }

                val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
                val timestamp = dateFormat.format(Date())

                writer.append("$dealerLogin,$timestamp,$playerLogin,$amount\n")
            }

            Log.i(TAG, "✅ CSV log saved: $dealerLogin approved $playerLogin with $amount")
            Log.i(TAG, "   File location: ${file.absolutePath}")

        } catch (e: Exception) {
            Log.e(TAG, "❌ Failed to log to CSV", e)
        }
    }
    
    fun logTip(dealerLogin: String, playerName: String, amount: Int, totalTips: Int) {
        try {
            val file = getTipsLogFile()
            val isNewFile = !file.exists()

            FileWriter(file, true).use { writer ->
                if (isNewFile) {
                    writer.append("Dealer Login,Date & Time,Player Name,Tip Amount,Total Tips\n")
                }

                val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
                val timestamp = dateFormat.format(Date())

                writer.append("$dealerLogin,$timestamp,$playerName,$amount,$totalTips\n")
            }

            Log.i(TAG, "🎁 Tip logged: $playerName gave $amount to $dealerLogin (total: $totalTips)")
            Log.i(TAG, "   File location: ${file.absolutePath}")

        } catch (e: Exception) {
            Log.e(TAG, "❌ Failed to log tip to CSV", e)
        }
    }

    private fun getLogFile(): File {
        val directory = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS)
            ?: context.filesDir
        
        directory.mkdirs()
        return File(directory, FILENAME)
    }
    
    private fun getTipsLogFile(): File {
        val directory = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS)
            ?: context.filesDir
        
        directory.mkdirs()
        return File(directory, TIPS_FILENAME)
    }
}
