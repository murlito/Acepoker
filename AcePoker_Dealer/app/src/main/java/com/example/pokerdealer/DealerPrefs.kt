package com.example.pokerdealer.ui

import android.content.Context
import android.content.SharedPreferences

/**
 * Хранение имени дилера и пароля в SharedPreferences.
 */
object DealerPrefs {
    private const val PREFS = "dealer_prefs"
    private const val KEY_NAME = "name"
    private const val KEY_PASSWORD = "password"

    private fun prefs(ctx: Context): SharedPreferences =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun setName(ctx: Context, value: String) {
        prefs(ctx).edit().putString(KEY_NAME, value).apply()
    }

    fun getName(ctx: Context): String =
        prefs(ctx).getString(KEY_NAME, "") ?: ""

    fun setPassword(ctx: Context, value: String) {
        prefs(ctx).edit().putString(KEY_PASSWORD, value).apply()
    }

    fun getPassword(ctx: Context): String =
        prefs(ctx).getString(KEY_PASSWORD, "") ?: ""

    fun clear(ctx: Context) {
        prefs(ctx).edit().clear().apply()
    }
}
