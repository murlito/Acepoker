package com.example.pokerdealer.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.VideoView
import androidx.appcompat.app.AppCompatActivity
import com.example.pokerdealer.R

class SplashActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)

        val videoView = findViewById<VideoView>(R.id.videoView)

        // Указываем путь к нашему видео в папке res/raw
        val videoPath = "android.resource://" + packageName + "/" + R.raw.ace_poker_logo
        val uri = Uri.parse(videoPath)
        videoView.setVideoURI(uri)

        // Устанавливаем слушатель, который сработает, когда видео закончится
        videoView.setOnCompletionListener {
            // Видео закончилось, переходим на главный экран
            // ЗАМЕНИТЕ MainActivity::class.java на ваш главный экран (возможно, это SignUpActivity или LobbyActivity)
            startActivity(Intent(this, SignUpDealerActivity::class.java)) // <--- ЗАМЕНИТЕ ЗДЕСЬ

            // Закрываем этот экран, чтобы пользователь не мог на него вернуться кнопкой "назад"
            finish()
        }

        // Запускаем видео
        videoView.start()
    }
}