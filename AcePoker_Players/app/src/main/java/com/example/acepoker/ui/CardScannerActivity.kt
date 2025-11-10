package com.example.acepoker.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraMetadata
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.example.acepoker.databinding.ActivityCardScannerBinding
import com.example.acepoker.engine.CardDetectorHelper
import com.example.acepoker.game.GCard
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class CardScannerActivity : AppCompatActivity(), CardDetectorHelper.DetectorListener {

    private lateinit var binding: ActivityCardScannerBinding
    private lateinit var cameraExecutor: ExecutorService
    private lateinit var cardDetectorHelper: CardDetectorHelper
    private lateinit var yuvToRgbConverter: YuvToRgbConverter
    private var imageAnalyzer: ImageAnalysis? = null
    private var cameraProvider: ProcessCameraProvider? = null

    private var stableFrameCounter = 0
    private var lastDetectedCards: List<String>? = null
    private var isResultSent = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCardScannerBinding.inflate(layoutInflater)
        setContentView(binding.root)

        cameraExecutor = Executors.newSingleThreadExecutor()
        cardDetectorHelper = CardDetectorHelper(context = this, listener = this)
        yuvToRgbConverter = YuvToRgbConverter(this)

        if (allPermissionsGranted()) {
            startCamera()
        } else {
            ActivityCompat.requestPermissions(
                this, REQUIRED_PERMISSIONS, REQUEST_CODE_PERMISSIONS
            )
        }
    }

    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
        cameraProviderFuture.addListener({
            cameraProvider = cameraProviderFuture.get()

            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(binding.cameraPreview.surfaceProvider)
            }

            val hasExternalCamera = cameraProvider?.availableCameraInfos?.any {
                it.lensFacing == CameraMetadata.LENS_FACING_EXTERNAL
            } ?: false

            val cameraSelector: CameraSelector = if (hasExternalCamera) {
                Log.d(TAG, "Найдена внешняя камера, используем ее.")
                CameraSelector.Builder()
                    .requireLensFacing(CameraMetadata.LENS_FACING_EXTERNAL)
                    .build()
            } else {
                Log.d(TAG, "Внешняя камера не найдена. Используем заднюю.")
                CameraSelector.DEFAULT_BACK_CAMERA
            }

            imageAnalyzer = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
                .also {
                    it.setAnalyzer(cameraExecutor, ::detectCards)
                }

            try {
                cameraProvider?.unbindAll()
                cameraProvider?.bindToLifecycle(
                    this, cameraSelector, preview, imageAnalyzer
                )
            } catch (exc: Exception) {
                Log.e(TAG, "Не удалось привязать CameraX", exc)
                Toast.makeText(this, "Не удалось запустить камеру", Toast.LENGTH_SHORT).show()
            }

        }, ContextCompat.getMainExecutor(this))
    }

    @SuppressLint("UnsafeOptInUsageError")
    private fun detectCards(imageProxy: ImageProxy) {
        val bitmap = imageProxy.image?.let { yuvToRgbConverter.toBitmap(it) }

        if (bitmap != null) {
            cardDetectorHelper.detect(bitmap, imageProxy.imageInfo.rotationDegrees)
        }

        imageProxy.close()
    }

    override fun onError(error: String) {
        runOnUiThread {
            Toast.makeText(this, error, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onResults(
        results: List<GCard>,
        imageWidth: Int,
        imageHeight: Int
    ) {
        if (isResultSent) return

        val currentCards = results.map { it.short().uppercase() }.sorted()

        if (currentCards.size == REQUIRED_CARD_COUNT) {
            if (currentCards == lastDetectedCards) {
                stableFrameCounter++
            } else {
                stableFrameCounter = 1
                lastDetectedCards = currentCards
            }

            if (stableFrameCounter >= STABLE_FRAMES_REQUIRED) {
                isResultSent = true
                sendResultsAndFinish(currentCards)
            }
        } else {
            stableFrameCounter = 0
            lastDetectedCards = null
        }

        runOnUiThread {
            Toast.makeText(this, "Найдено карт: ${results.size}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun sendResultsAndFinish(cards: List<String>) {
        Log.d(TAG, "Отправка результата: $cards")
        val resultIntent = Intent()
        resultIntent.putStringArrayListExtra(EXTRA_DETECTED_CARDS, ArrayList(cards))
        setResult(Activity.RESULT_OK, resultIntent)

        runOnUiThread {
            cameraProvider?.unbindAll()
            finish()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        cameraExecutor.shutdown()
        cardDetectorHelper.clear()
    }

    private fun allPermissionsGranted() = REQUIRED_PERMISSIONS.all {
        ContextCompat.checkSelfPermission(
            baseContext, it
        ) == PackageManager.PERMISSION_GRANTED
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_CODE_PERMISSIONS) {
            if (allPermissionsGranted()) {
                startCamera()
            } else {
                Toast.makeText(this,
                    "Разрешение на камеру не предоставлено.",
                    Toast.LENGTH_SHORT).show()
                finish()
            }
        }
    }

    companion object {
        private const val TAG = "AcePoker-Scanner"
        private const val REQUEST_CODE_PERMISSIONS = 10
        private val REQUIRED_PERMISSIONS = arrayOf(Manifest.permission.CAMERA)

        const val EXTRA_DETECTED_CARDS = "EXTRA_DETECTED_CARDS"
        private const val REQUIRED_CARD_COUNT = 2
        private const val STABLE_FRAMES_REQUIRED = 5
    }
}
