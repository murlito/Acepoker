package com.example.acepoker.sync

import android.util.Log

object ConnectionHolder {

    private var client: PokerClient? = null

    // Эта функция теперь просто создает и запускает клиент
    fun attachClient(c: PokerClient, cb: PokerClient.Callbacks) {
        client?.disconnect()
        client = c
        client?.callbacks = cb // Устанавливаем первоначального "слушателя"
        client?.connect()
        Log.d("ConnectionHolder", "Client ATTACHED")
    }

    // ИЗМЕНЕНИЕ: Новая функция для смены "слушателя"
    fun setListener(listener: PokerClient.Callbacks?) {
        client?.callbacks = listener
        Log.d("ConnectionHolder", "Listener SET")
    }

    fun getClient(): PokerClient? = client

    // --- ВОТ НОВАЯ ФУНКЦИЯ, КОТОРАЯ ИСПРАВИТ ОШИБКУ ---
    fun clearClient() {
        client?.disconnect() // Закрываем старое соединение
        client = null        // Очищаем ссылку
        Log.d("ConnectionHolder", "Client CLEARED")
    }
    // --------------------------------------------------
}