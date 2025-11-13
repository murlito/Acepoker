package com.example.pokerdealer.ui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.os.Bundle
import android.os.CountDownTimer
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.view.animation.Animation
import android.view.animation.AnimationUtils
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.lifecycle.lifecycleScope
import com.example.pokerdealer.R
import com.example.pokerdealer.sync.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.net.Inet4Address
import java.net.NetworkInterface

class TableActivity : AppCompatActivity(), PokerServer.DealerCallbacks {

    // --- ОБЪЯВЛЕНИЕ ПЕРЕМЕННЫХ ---
    private lateinit var rootLayout: ConstraintLayout
    private lateinit var tvDealer: TextView
    private lateinit var btnPrimary: Button
    private lateinit var tableImage: View // tableImageBackground

    // seats & cards
    private lateinit var seatsLayer: View
    private val seatBadges = arrayOfNulls<View>(7)
    private val holeA = arrayOfNulls<ImageView>(7)
    private val holeB = arrayOfNulls<ImageView>(7)

    // community
    private lateinit var communityLayer: View
    private lateinit var ivFlop1: ImageView
    private lateinit var ivFlop2: ImageView
    private lateinit var ivFlop3: ImageView
    private lateinit var ivTurn: ImageView
    private lateinit var ivRiver: ImageView

    // join panel
    private lateinit var joinPanel: View
    private lateinit var tvRequestInfoView: TextView
    private lateinit var btnApproveView: Button
    private lateinit var btnRejectView: Button
    private var pendingCurrent: JoinRequest? = null

    // USB QR Scanner
    private lateinit var cameraContainer: View
    private lateinit var cameraPreview: android.view.TextureView
    private lateinit var tvScanProgress: TextView
    private lateinit var btnCancelScan: Button
    private var usbScannerController: com.example.pokerdealer.usb.USBScannerController? = null
    private val scannedCommunityCards = mutableListOf<com.example.pokerdealer.game.GCard>()
    private var requiredScanCount = 0

    // net
    private var server: PokerServer? = null
    private var broadcaster: DiscoveryBroadcaster? = null

    // cache
    private var lastState: NetState? = null

    // --- Таймер ---
    private var playerTimer: CountDownTimer? = null
    // -----------------

    // --- Анимация пульсации ---
    private var pulseAnimation: Animation? = null
    // --------------------------

    /** Сиды, которым в этой раздаче реально раздали карты (теперь используется только для анимации). */
    private val seatsDealtThisHand = mutableSetOf<Int>()

    // --- TAG для логов ---
    companion object { private const val TAG = "TableActivity" }


    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_table)

        // --- findViewById ---
        rootLayout = findViewById(R.id.rootTableLayout)
        tvDealer   = findViewById(R.id.tvDealer)
        btnPrimary = findViewById(R.id.btnPrimary)
        tableImage = findViewById(R.id.tableImageBackground)

        // seats
        seatsLayer = findViewById(R.id.seatsLayer)
        bindSeatViews()

        // community
        communityLayer = findViewById(R.id.communityLayer)
        ivFlop1 = findViewById(R.id.ivFlop1)
        ivFlop2 = findViewById(R.id.ivFlop2)
        ivFlop3 = findViewById(R.id.ivFlop3)
        ivTurn  = findViewById(R.id.ivTurn)
        ivRiver = findViewById(R.id.ivRiver)

        // join panel
        joinPanel         = findViewById(R.id.joinRequestPanel)
        tvRequestInfoView = findViewById(R.id.tvRequestInfo)
        btnApproveView    = findViewById(R.id.btnApprove)
        btnRejectView     = findViewById(R.id.btnReject)
        joinPanel.visibility = View.GONE

        // camera scanner
        cameraContainer = findViewById(R.id.cameraContainer)
        cameraPreview = findViewById(R.id.cameraPreview)
        tvScanProgress = findViewById(R.id.tvScanProgress)
        btnCancelScan = findViewById(R.id.btnCancelScan)
        cameraContainer.visibility = View.GONE
        // --- КОНЕЦ findViewById ---

        btnApproveView.setOnClickListener {
            pendingCurrent?.let { req -> server?.approveRequest(req) } // Вызываем @Synchronized функцию
            pendingCurrent = null
            joinPanel.visibility = View.GONE

        // camera scanner
        cameraContainer = findViewById(R.id.cameraContainer)
        cameraPreview = findViewById(R.id.cameraPreview)
        tvScanProgress = findViewById(R.id.tvScanProgress)
        btnCancelScan = findViewById(R.id.btnCancelScan)
        cameraContainer.visibility = View.GONE
        }
        btnRejectView.setOnClickListener {

        // USB Scanner initialization
        usbScannerController = com.example.pokerdealer.usb.USBScannerController(
            context = this,
            lifecycleOwner = this,
            textureView = cameraPreview,
            listener = object : com.example.pokerdealer.usb.USBScannerController.Listener {
                override fun onCardsDetected(cards: List<com.example.pokerdealer.game.GCard>) {
                    runOnUiThread {
                        Log.d(TAG, "✅ Отсканировано ${cards.size} карт: ${cards.joinToString { it.short() }}")
                        handleScannedCards(cards)
                    }
                }

                override fun onCardScanned(card: com.example.pokerdealer.game.GCard, totalScanned: Int) {
                    runOnUiThread {
                        tvScanProgress.text = "Сканирование: $totalScanned/$requiredScanCount"
                        Log.d(TAG, "📷 Карта $totalScanned/$requiredScanCount: ${card.short()}")
                    }
                }

                override fun onCameraReady() {
                    runOnUiThread {
                        Toast.makeText(this@TableActivity, "📷 Камера готова! Отсканируйте карты", Toast.LENGTH_SHORT).show()
                    }
                }

                override fun onError(error: String) {
                    runOnUiThread {
                        Toast.makeText(this@TableActivity, "❌ $error", Toast.LENGTH_LONG).show()
                        hideCameraOverlay()
                    }
                }
            }
        )

        // Cancel scan button
        btnCancelScan.setOnClickListener {
            usbScannerController?.stopPreview()
            hideCameraOverlay()
            Toast.makeText(this, "Сканирование отменено", Toast.LENGTH_SHORT).show()
        }
            pendingCurrent?.let { req -> server?.declineRequest(req) } // Вызываем @Synchronized функцию

        // USB Scanner initialization
        usbScannerController = com.example.pokerdealer.usb.USBScannerController(
            context = this,
            lifecycleOwner = this,
            textureView = cameraPreview,
            listener = object : com.example.pokerdealer.usb.USBScannerController.Listener {
                override fun onCardsDetected(cards: List<com.example.pokerdealer.game.GCard>) {
                    runOnUiThread {
                        Log.d(TAG, "✅ Отсканировано ${cards.size} карт: ${cards.joinToString { it.short() }}")
                        handleScannedCards(cards)
                    }
                }

                override fun onCardScanned(card: com.example.pokerdealer.game.GCard, totalScanned: Int) {
                    runOnUiThread {
                        tvScanProgress.text = "Сканирование: $totalScanned/$requiredScanCount"
                        Log.d(TAG, "📷 Карта $totalScanned/$requiredScanCount: ${card.short()}")
                    }
                }

                override fun onCameraReady() {
                    runOnUiThread {
                        Toast.makeText(this@TableActivity, "📷 Камера готова! Отсканируйте карты", Toast.LENGTH_SHORT).show()
                    }
                }

                override fun onError(error: String) {
                    runOnUiThread {
                        Toast.makeText(this@TableActivity, "❌ $error", Toast.LENGTH_LONG).show()
                        hideCameraOverlay()
                    }
                }
            }
        )

        // Cancel scan button
        btnCancelScan.setOnClickListener {
            usbScannerController?.stopPreview()
            hideCameraOverlay()
            Toast.makeText(this, "Сканирование отменено", Toast.LENGTH_SHORT).show()
        }
            pendingCurrent = null

        // USB Scanner initialization
        usbScannerController = com.example.pokerdealer.usb.USBScannerController(
            context = this,
            lifecycleOwner = this,
            textureView = cameraPreview,
            listener = object : com.example.pokerdealer.usb.USBScannerController.Listener {
                override fun onCardsDetected(cards: List<com.example.pokerdealer.game.GCard>) {
                    runOnUiThread {
                        Log.d(TAG, "✅ Отсканировано ${cards.size} карт: ${cards.joinToString { it.short() }}")
                        handleScannedCards(cards)
                    }
                }

                override fun onCardScanned(card: com.example.pokerdealer.game.GCard, totalScanned: Int) {
                    runOnUiThread {
                        tvScanProgress.text = "Сканирование: $totalScanned/$requiredScanCount"
                        Log.d(TAG, "📷 Карта $totalScanned/$requiredScanCount: ${card.short()}")
                    }
                }

                override fun onCameraReady() {
                    runOnUiThread {
                        Toast.makeText(this@TableActivity, "📷 Камера готова! Отсканируйте карты", Toast.LENGTH_SHORT).show()
                    }
                }

                override fun onError(error: String) {
                    runOnUiThread {
                        Toast.makeText(this@TableActivity, "❌ $error", Toast.LENGTH_LONG).show()
                        hideCameraOverlay()
                    }
                }
            }
        )

        // Cancel scan button
        btnCancelScan.setOnClickListener {
            usbScannerController?.stopPreview()
            hideCameraOverlay()
            Toast.makeText(this, "Сканирование отменено", Toast.LENGTH_SHORT).show()
        }
            joinPanel.visibility = View.GONE

        // USB Scanner initialization
        usbScannerController = com.example.pokerdealer.usb.USBScannerController(
            context = this,
            lifecycleOwner = this,
            textureView = cameraPreview,
            listener = object : com.example.pokerdealer.usb.USBScannerController.Listener {
                override fun onCardsDetected(cards: List<com.example.pokerdealer.game.GCard>) {
                    runOnUiThread {
                        Log.d(TAG, "✅ Отсканировано ${cards.size} карт: ${cards.joinToString { it.short() }}")
                        handleScannedCards(cards)
                    }
                }

                override fun onCardScanned(card: com.example.pokerdealer.game.GCard, totalScanned: Int) {
                    runOnUiThread {
                        tvScanProgress.text = "Сканирование: $totalScanned/$requiredScanCount"
                        Log.d(TAG, "📷 Карта $totalScanned/$requiredScanCount: ${card.short()}")
                    }
                }

                override fun onCameraReady() {
                    runOnUiThread {
                        Toast.makeText(this@TableActivity, "📷 Камера готова! Отсканируйте карты", Toast.LENGTH_SHORT).show()
                    }
                }

                override fun onError(error: String) {
                    runOnUiThread {
                        Toast.makeText(this@TableActivity, "❌ $error", Toast.LENGTH_LONG).show()
                        hideCameraOverlay()
                    }
                }
            }
        )

        // Cancel scan button
        btnCancelScan.setOnClickListener {
            usbScannerController?.stopPreview()
            hideCameraOverlay()
            Toast.makeText(this, "Сканирование отменено", Toast.LENGTH_SHORT).show()
        }


        // USB Scanner initialization
        usbScannerController = com.example.pokerdealer.usb.USBScannerController(
            context = this,
            lifecycleOwner = this,
            textureView = cameraPreview,
            listener = object : com.example.pokerdealer.usb.USBScannerController.Listener {
                override fun onCardsDetected(cards: List<com.example.pokerdealer.game.GCard>) {
                    runOnUiThread {
                        Log.d(TAG, "✅ Отсканировано ${cards.size} карт: ${cards.joinToString { it.short() }}")
                        handleScannedCards(cards)
                    }
                }

                override fun onCardScanned(card: com.example.pokerdealer.game.GCard, totalScanned: Int) {
                    runOnUiThread {
                        tvScanProgress.text = "Сканирование: $totalScanned/$requiredScanCount"
                        Log.d(TAG, "📷 Карта $totalScanned/$requiredScanCount: ${card.short()}")
                    }
                }

                override fun onCameraReady() {
                    runOnUiThread {
                        Toast.makeText(this@TableActivity, "📷 Камера готова! Отсканируйте карты", Toast.LENGTH_SHORT).show()
                    }
                }

                override fun onError(error: String) {
                    runOnUiThread {
                        Toast.makeText(this@TableActivity, "❌ $error", Toast.LENGTH_LONG).show()
                        hideCameraOverlay()
                    }
                }
            }
        )

        // Cancel scan button
        btnCancelScan.setOnClickListener {
            usbScannerController?.stopPreview()
            hideCameraOverlay()
            Toast.makeText(this, "Сканирование отменено", Toast.LENGTH_SHORT).show()
        }
        // camera scanner

        // USB Scanner initialization
        usbScannerController = com.example.pokerdealer.usb.USBScannerController(
            context = this,
            lifecycleOwner = this,
            textureView = cameraPreview,
            listener = object : com.example.pokerdealer.usb.USBScannerController.Listener {
                override fun onCardsDetected(cards: List<com.example.pokerdealer.game.GCard>) {
                    runOnUiThread {
                        Log.d(TAG, "✅ Отсканировано ${cards.size} карт: ${cards.joinToString { it.short() }}")
                        handleScannedCards(cards)
                    }
                }

                override fun onCardScanned(card: com.example.pokerdealer.game.GCard, totalScanned: Int) {
                    runOnUiThread {
                        tvScanProgress.text = "Сканирование: $totalScanned/$requiredScanCount"
                        Log.d(TAG, "📷 Карта $totalScanned/$requiredScanCount: ${card.short()}")
                    }
                }

                override fun onCameraReady() {
                    runOnUiThread {
                        Toast.makeText(this@TableActivity, "📷 Камера готова! Отсканируйте карты", Toast.LENGTH_SHORT).show()
                    }
                }

                override fun onError(error: String) {
                    runOnUiThread {
                        Toast.makeText(this@TableActivity, "❌ $error", Toast.LENGTH_LONG).show()
                        hideCameraOverlay()
                    }
                }
            }
        )

        // Cancel scan button
        btnCancelScan.setOnClickListener {
            usbScannerController?.stopPreview()
            hideCameraOverlay()
            Toast.makeText(this, "Сканирование отменено", Toast.LENGTH_SHORT).show()
        }
        cameraContainer = findViewById(R.id.cameraContainer)

        // USB Scanner initialization
        usbScannerController = com.example.pokerdealer.usb.USBScannerController(
            context = this,
            lifecycleOwner = this,
            textureView = cameraPreview,
            listener = object : com.example.pokerdealer.usb.USBScannerController.Listener {
                override fun onCardsDetected(cards: List<com.example.pokerdealer.game.GCard>) {
                    runOnUiThread {
                        Log.d(TAG, "✅ Отсканировано ${cards.size} карт: ${cards.joinToString { it.short() }}")
                        handleScannedCards(cards)
                    }
                }

                override fun onCardScanned(card: com.example.pokerdealer.game.GCard, totalScanned: Int) {
                    runOnUiThread {
                        tvScanProgress.text = "Сканирование: $totalScanned/$requiredScanCount"
                        Log.d(TAG, "📷 Карта $totalScanned/$requiredScanCount: ${card.short()}")
                    }
                }

                override fun onCameraReady() {
                    runOnUiThread {
                        Toast.makeText(this@TableActivity, "📷 Камера готова! Отсканируйте карты", Toast.LENGTH_SHORT).show()
                    }
                }

                override fun onError(error: String) {
                    runOnUiThread {
                        Toast.makeText(this@TableActivity, "❌ $error", Toast.LENGTH_LONG).show()
                        hideCameraOverlay()
                    }
                }
            }
        )

        // Cancel scan button
        btnCancelScan.setOnClickListener {
            usbScannerController?.stopPreview()
            hideCameraOverlay()
            Toast.makeText(this, "Сканирование отменено", Toast.LENGTH_SHORT).show()
        }
        cameraPreview = findViewById(R.id.cameraPreview)

        // USB Scanner initialization
        usbScannerController = com.example.pokerdealer.usb.USBScannerController(
            context = this,
            lifecycleOwner = this,
            textureView = cameraPreview,
            listener = object : com.example.pokerdealer.usb.USBScannerController.Listener {
                override fun onCardsDetected(cards: List<com.example.pokerdealer.game.GCard>) {
                    runOnUiThread {
                        Log.d(TAG, "✅ Отсканировано ${cards.size} карт: ${cards.joinToString { it.short() }}")
                        handleScannedCards(cards)
                    }
                }

                override fun onCardScanned(card: com.example.pokerdealer.game.GCard, totalScanned: Int) {
                    runOnUiThread {
                        tvScanProgress.text = "Сканирование: $totalScanned/$requiredScanCount"
                        Log.d(TAG, "📷 Карта $totalScanned/$requiredScanCount: ${card.short()}")
                    }
                }

                override fun onCameraReady() {
                    runOnUiThread {
                        Toast.makeText(this@TableActivity, "📷 Камера готова! Отсканируйте карты", Toast.LENGTH_SHORT).show()
                    }
                }

                override fun onError(error: String) {
                    runOnUiThread {
                        Toast.makeText(this@TableActivity, "❌ $error", Toast.LENGTH_LONG).show()
                        hideCameraOverlay()
                    }
                }
            }
        )

        // Cancel scan button
        btnCancelScan.setOnClickListener {
            usbScannerController?.stopPreview()
            hideCameraOverlay()
            Toast.makeText(this, "Сканирование отменено", Toast.LENGTH_SHORT).show()
        }
        tvScanProgress = findViewById(R.id.tvScanProgress)

        // USB Scanner initialization
        usbScannerController = com.example.pokerdealer.usb.USBScannerController(
            context = this,
            lifecycleOwner = this,
            textureView = cameraPreview,
            listener = object : com.example.pokerdealer.usb.USBScannerController.Listener {
                override fun onCardsDetected(cards: List<com.example.pokerdealer.game.GCard>) {
                    runOnUiThread {
                        Log.d(TAG, "✅ Отсканировано ${cards.size} карт: ${cards.joinToString { it.short() }}")
                        handleScannedCards(cards)
                    }
                }

                override fun onCardScanned(card: com.example.pokerdealer.game.GCard, totalScanned: Int) {
                    runOnUiThread {
                        tvScanProgress.text = "Сканирование: $totalScanned/$requiredScanCount"
                        Log.d(TAG, "📷 Карта $totalScanned/$requiredScanCount: ${card.short()}")
                    }
                }

                override fun onCameraReady() {
                    runOnUiThread {
                        Toast.makeText(this@TableActivity, "📷 Камера готова! Отсканируйте карты", Toast.LENGTH_SHORT).show()
                    }
                }

                override fun onError(error: String) {
                    runOnUiThread {
                        Toast.makeText(this@TableActivity, "❌ $error", Toast.LENGTH_LONG).show()
                        hideCameraOverlay()
                    }
                }
            }
        )

        // Cancel scan button
        btnCancelScan.setOnClickListener {
            usbScannerController?.stopPreview()
            hideCameraOverlay()
            Toast.makeText(this, "Сканирование отменено", Toast.LENGTH_SHORT).show()
        }
        btnCancelScan = findViewById(R.id.btnCancelScan)

        // USB Scanner initialization
        usbScannerController = com.example.pokerdealer.usb.USBScannerController(
            context = this,
            lifecycleOwner = this,
            textureView = cameraPreview,
            listener = object : com.example.pokerdealer.usb.USBScannerController.Listener {
                override fun onCardsDetected(cards: List<com.example.pokerdealer.game.GCard>) {
                    runOnUiThread {
                        Log.d(TAG, "✅ Отсканировано ${cards.size} карт: ${cards.joinToString { it.short() }}")
                        handleScannedCards(cards)
                    }
                }

                override fun onCardScanned(card: com.example.pokerdealer.game.GCard, totalScanned: Int) {
                    runOnUiThread {
                        tvScanProgress.text = "Сканирование: $totalScanned/$requiredScanCount"
                        Log.d(TAG, "📷 Карта $totalScanned/$requiredScanCount: ${card.short()}")
                    }
                }

                override fun onCameraReady() {
                    runOnUiThread {
                        Toast.makeText(this@TableActivity, "📷 Камера готова! Отсканируйте карты", Toast.LENGTH_SHORT).show()
                    }
                }

                override fun onError(error: String) {
                    runOnUiThread {
                        Toast.makeText(this@TableActivity, "❌ $error", Toast.LENGTH_LONG).show()
                        hideCameraOverlay()
                    }
                }
            }
        )

        // Cancel scan button
        btnCancelScan.setOnClickListener {
            usbScannerController?.stopPreview()
            hideCameraOverlay()
            Toast.makeText(this, "Сканирование отменено", Toast.LENGTH_SHORT).show()
        }
        cameraContainer.visibility = View.GONE

        // USB Scanner initialization
        usbScannerController = com.example.pokerdealer.usb.USBScannerController(
            context = this,
            lifecycleOwner = this,
            textureView = cameraPreview,
            listener = object : com.example.pokerdealer.usb.USBScannerController.Listener {
                override fun onCardsDetected(cards: List<com.example.pokerdealer.game.GCard>) {
                    runOnUiThread {
                        Log.d(TAG, "✅ Отсканировано ${cards.size} карт: ${cards.joinToString { it.short() }}")
                        handleScannedCards(cards)
                    }
                }

                override fun onCardScanned(card: com.example.pokerdealer.game.GCard, totalScanned: Int) {
                    runOnUiThread {
                        tvScanProgress.text = "Сканирование: $totalScanned/$requiredScanCount"
                        Log.d(TAG, "📷 Карта $totalScanned/$requiredScanCount: ${card.short()}")
                    }
                }

                override fun onCameraReady() {
                    runOnUiThread {
                        Toast.makeText(this@TableActivity, "📷 Камера готова! Отсканируйте карты", Toast.LENGTH_SHORT).show()
                    }
                }

                override fun onError(error: String) {
                    runOnUiThread {
                        Toast.makeText(this@TableActivity, "❌ $error", Toast.LENGTH_LONG).show()
                        hideCameraOverlay()
                    }
                }
            }
        )

        // Cancel scan button
        btnCancelScan.setOnClickListener {
            usbScannerController?.stopPreview()
            hideCameraOverlay()
            Toast.makeText(this, "Сканирование отменено", Toast.LENGTH_SHORT).show()
        }
        }

        // USB Scanner initialization
        usbScannerController = com.example.pokerdealer.usb.USBScannerController(
            context = this,
            lifecycleOwner = this,
            textureView = cameraPreview,
            listener = object : com.example.pokerdealer.usb.USBScannerController.Listener {
                override fun onCardsDetected(cards: List<com.example.pokerdealer.game.GCard>) {
                    runOnUiThread {
                        Log.d(TAG, "✅ Отсканировано ${cards.size} карт: ${cards.joinToString { it.short() }}")
                        handleScannedCards(cards)
                    }
                }

                override fun onCardScanned(card: com.example.pokerdealer.game.GCard, totalScanned: Int) {
                    runOnUiThread {
                        tvScanProgress.text = "Сканирование: $totalScanned/$requiredScanCount"
                        Log.d(TAG, "📷 Карта $totalScanned/$requiredScanCount: ${card.short()}")
                    }
                }

                override fun onCameraReady() {
                    runOnUiThread {
                        Toast.makeText(this@TableActivity, "📷 Камера готова! Отсканируйте карты", Toast.LENGTH_SHORT).show()
                    }
                }

                override fun onError(error: String) {
                    runOnUiThread {
                        Toast.makeText(this@TableActivity, "❌ $error", Toast.LENGTH_LONG).show()
                        hideCameraOverlay()
                    }
                }
            }
        )

        // Cancel scan button
        btnCancelScan.setOnClickListener {
            usbScannerController?.stopPreview()
            hideCameraOverlay()
            Toast.makeText(this, "Сканирование отменено", Toast.LENGTH_SHORT).show()
        }

        // одна кнопка
        btnPrimary.setOnClickListener { handlePrimaryClick() }

        // init UI
        hideAllHoleCards(); hideCommunity()
        seatsLayer.visibility = View.GONE

        // server
        tvDealer.text = intent.getStringExtra("DEALER_NAME") ?: "Dealer"
        val port = intent.getIntExtra("PORT", 49377)

        val ipToBroadcast = localIp()
        Log.i(TAG, "Мой локальный IP для трансляции: $ipToBroadcast")
        if (ipToBroadcast == null) {
            Log.e(TAG, "IP-адрес не найден! Клиенты не смогут подключиться. Проверьте Wi-Fi!")
        }

        server = PokerServer(port).also { it.callbacks = this; it.start() }
        broadcaster = DiscoveryBroadcaster(ipToBroadcast ?: "0.0.0.0", port).also { it.start() }
    }

    override fun onDestroy() {
        super.onDestroy()
        broadcaster?.stop()
        server?.close()
        stopPlayerTimer()
    }

    // === callbacks ===

    override fun onJoinRequest(req: JoinRequest) {
        runOnUiThread {
            pendingCurrent = req
            tvRequestInfoView.text = "Player '${req.name}' (${req.stack}) wants to join..."
            joinPanel.visibility = View.VISIBLE
        }
    }

    override fun onTableState(state: NetState) {
        runOnUiThread {
            val oldState = lastState
            lastState = state
            val isHandInProgress = state.stage != "WAITING" && !state.stage.isNullOrBlank()

            updatePlayerBadges(state.players, state.activeSeat, isHandInProgress)

            val isNewHand = (state.stage == "DEALING" && oldState?.stage == "WAITING")

            if (state.stage == "WAITING") {
                hideAllHoleCards(); hideCommunity()
            } else if (isNewHand) {
                seatsDealtThisHand.clear()
                state.players.forEach { seatsDealtThisHand.add(it.seat) }
                animateHoleCardDealing(state.players)
            } else {
                updateHoleCardsVisibility(state)
            }

            // --- ВЫЗЫВАЕМ ОБНОВЛЕНИЕ КАРТ ---
            updateCommunityCards(state, oldState)

            // --- ВЫЗЫВАЕМ ОБНОВЛЕНИЕ КНОПКИ ---
            updatePrimaryButton(state)
        }
    }


    // --- Обновление бейджей ---
    private fun updatePlayerBadges(players: List<NetPlayer>, activeSeat: Int, isHandInProgress: Boolean) {
        stopPlayerTimer()
        seatsLayer.visibility = if (players.isNotEmpty()) View.VISIBLE else View.GONE

        if (pulseAnimation == null) {
            try {
                pulseAnimation = AnimationUtils.loadAnimation(this, R.anim.pulsate)
            } catch (e: Exception) { Log.e("TableActivity", "Не удалось загрузить pulsate animation", e) }
        }

        val activeSeatsInState = players.map { it.seat }
        seatBadges.forEachIndexed { index, badgeView ->
            badgeView?.animate()?.cancel()
            badgeView?.clearAnimation()
            badgeView?.scaleX = 1.0f; badgeView?.scaleY = 1.0f

            if (index !in activeSeatsInState) {
                badgeView?.visibility = View.INVISIBLE
            } else {
                badgeView?.alpha = 1.0f
            }
            try { badgeView?.findViewById<TextView>(R.id.tvTimer)?.visibility = View.GONE } catch (e: Exception) {}
        }

        players.forEach { player ->
            val seat = player.seat
            if (seat !in 0..6) return@forEach
            seatBadges[seat]?.let { badgeView ->
                badgeView.visibility = View.VISIBLE
                badgeView.findViewById<TextView>(R.id.tvName)?.text = player.name
                badgeView.findViewById<TextView>(R.id.tvStack)?.text = player.stack.toString()

                val timerText: TextView? = try { badgeView.findViewById<TextView>(R.id.tvTimer) } catch (e: Exception) { null }

                val targetAlpha: Float
                if (isHandInProgress && player.seat == activeSeat) {
                    targetAlpha = 1.0f
                    timerText?.visibility = View.VISIBLE
                    startPlayerTimer(timerText)
                    pulseAnimation?.let { badgeView.startAnimation(it) }
                } else if (isHandInProgress && player.folded) {
                    targetAlpha = 0.4f
                    timerText?.visibility = View.GONE
                } else { // Неактивный или ожидание
                    targetAlpha = 1.0f
                    timerText?.visibility = View.GONE
                }
                if (badgeView.alpha != targetAlpha) badgeView.animate().alpha(targetAlpha).setDuration(150).start()
                else badgeView.alpha = targetAlpha
            }
        }
    }

    // ===============================================
    // --- ИСПРАВЛЕНИЕ: updateCommunityCards (Шаг 5) ---
    // ===============================================
    private fun updateCommunityCards(state: NetState, oldState: NetState?) {
        val stage = state.stage
        val oldStage = oldState?.stage ?: ""

        val codes = getCommunityCardCodes(state)

        // --- ИСПРАВЛЕНИЕ: Мы всегда будем обновлять карты напрямую,
        // --- чтобы избежать рассинхронизации анимации

        if (stage != "WAITING") {
            // Если карты есть, показываем
            communityLayer.visibility = View.VISIBLE
            ivFlop1.visibility = if(codes.size >= 1) { ivFlop1.setImageResource(resolveCardRes(codes[0])); View.VISIBLE } else View.GONE
            ivFlop2.visibility = if(codes.size >= 2) { ivFlop2.setImageResource(resolveCardRes(codes[1])); View.VISIBLE } else View.GONE
            ivFlop3.visibility = if(codes.size >= 3) { ivFlop3.setImageResource(resolveCardRes(codes[2])); View.VISIBLE } else View.GONE
            ivTurn.visibility = if(codes.size >= 4) { ivTurn.setImageResource(resolveCardRes(codes[3])); View.VISIBLE } else View.GONE
            ivRiver.visibility = if(codes.size >= 5) { ivRiver.setImageResource(resolveCardRes(codes[4])); View.VISIBLE } else View.GONE
        } else {
            // Если ждем, прячем
            hideCommunity()
        }

        // --- Старая логика с анимацией (удалена) ---
        // if (stage == "FLOP" && oldStage != "FLOP") {
        //    animateFlopDealing(state) // <-- ВЫЗЫВАЛО ЗАДЕРЖКУ
        // } else if (stage == "TURN" && oldStage != "TURN") {
        //    animateTurnDealing(state)
        // } else if (stage == "RIVER" && oldStage != "RIVER") {
        //    animateRiverDealing(state)
        // } else if (stage != "WAITING") { ... }
    }
    // =================== КОНЕЦ ИСПРАВЛЕНИЯ ===================


    // --- Обновление видимости карманных карт ---
    private fun updateHoleCardsVisibility(state: NetState) {
        val playersBySeat = state.players.associateBy { it.seat }
        val isHandInProgress = state.stage != "WAITING" && !state.stage.isNullOrBlank()

        for (i in 0..6) {
            val player = playersBySeat[i]
            val shouldShow = isHandInProgress && (player != null) && (!player.folded)
            holeA.getOrNull(i)?.visibility = if (shouldShow) View.VISIBLE else View.INVISIBLE
            holeB.getOrNull(i)?.visibility = if (shouldShow) View.VISIBLE else View.INVISIBLE
        }
    }

    // --- (handlePrimaryClick и updatePrimaryButton - без изменений) ---
    private fun handlePrimaryClick() {
        Log.d(TAG, "Клик по основной кнопке")
        val state = lastState ?: return
        val stage = state.stage ?: "WAITING"
        val activeSeat = state.activeSeat

        // Запускаем корутину в IO-потоке для всех действий сервера
        lifecycleScope.launch(Dispatchers.IO) {
            when {
                // Если игра не идет, начинаем ее
                stage == "WAITING" && state.canStart -> {
                    Log.d(TAG, "Отправка команды startHand на сервер...")
                    server?.startHand()
                }

                // Если PREFLOP закончился (игроки походили), сканируем FLOP (3 карты)
                stage == "PREFLOP" && activeSeat == -1 -> {
                    Log.d(TAG, "Запуск сканирования FLOP (3 карты)...")
                    runOnUiThread { showCameraOverlay(3) }
                }

                // Если FLOP закончился, сканируем TURN (1 карта)
                stage == "FLOP" && activeSeat == -1 -> {
                    Log.d(TAG, "Запуск сканирования TURN (1 карта)...")
                    runOnUiThread { showCameraOverlay(1) }
                }

                // Если TURN закончился, сканируем RIVER (1 карта)
                stage == "TURN" && activeSeat == -1 -> {
                    Log.d(TAG, "Запуск сканирования RIVER (1 карта)...")
                    runOnUiThread { showCameraOverlay(1) }
                }

                // Если RIVER закончился, показываем карты (пока просто начинаем новую руку)
                stage == "RIVER" && activeSeat == -1 -> {
                    Log.d(TAG, "Отправка команды newHand (Showdown) на сервер...")
                    server?.newHand() // TODO: Позже заменить на showdown
                }

                else -> {
                    Log.w(TAG, "Клик по кнопке в необработанном состоянии: Stage=$stage, Active=$activeSeat")
                }
            }
        }
    }

    private fun updatePrimaryButton(state: NetState) {
        val stage = state.stage ?: "WAITING"
        val activeSeat = state.activeSeat
        val isPlayerTurn = activeSeat != -1

        // Если сейчас ход игрока, дилер не может ничего нажать
        if (isPlayerTurn) {
            btnPrimary.visibility = View.GONE
            return
        }

        // Если ход не игрока (activeSeat == -1), показываем дилеру нужную кнопку
        btnPrimary.visibility = View.VISIBLE
        btnPrimary.isEnabled = true
        btnPrimary.alpha = 1.0f

        when (stage) {
            "WAITING" -> {
                btnPrimary.text = "Start Hand"
                // Кнопка активна, если state.canStart == true
                btnPrimary.isEnabled = state.canStart
                btnPrimary.alpha = if (state.canStart) 1.0f else 0.5f
            }
            "PREFLOP" -> {
                btnPrimary.text = "Deal Flop"
            }
            "FLOP" -> {
                btnPrimary.text = "Deal Turn"
            }
            "TURN" -> {
                btnPrimary.text = "Deal River"
            }
            "RIVER" -> {
                btnPrimary.text = "Showdown / New Hand"
            }
            else -> {
                // Все остальные промежуточные состояния (DEALING и т.д.)
                btnPrimary.visibility = View.GONE
            }
        }
    }


    // === COMMUNITY: открытые карты ===

    private fun getCommunityCardCodes(state: NetState): List<String> {
        return state.board
    }

    // --- (Функции анимации пока оставляем пустыми) ---
    private fun animateFlopDealing(state: NetState) { Log.d(TAG, "animateFlopDealing (Пропущено)") }
    private fun animateTurnDealing(state: NetState) { Log.d(TAG, "animateTurnDealing (Пропущено)") }
    private fun animateRiverDealing(state: NetState) { Log.d(TAG, "animateRiverDealing (Пропущено)") }
    private fun animateCommunityCardTo(root: ConstraintLayout, cardCode: String, targetView: ImageView, delay: Long) { /* ... */ }

    // === CARD UTILS ===

    private fun resolveCardRes(codeAny: String?): Int {
        if (codeAny.isNullOrBlank()) return R.drawable.card_back

        // --- ИСПРАВЛЕНИЕ: (Шаг 5) ---
        // Убираем подчеркивания и приводим к нижнему регистру
        // 'd_j' -> 'dj', 's10' -> 's10', 'H10' -> 'h10'
        val resourceName = codeAny.trim().replace("_", "").lowercase()
        // --- КОНЕЦ ИСПРАВЛЕНИЯ ---

        if (resourceName.length < 2) return R.drawable.card_back

        val id = resources.getIdentifier(resourceName, "drawable", packageName)
        if (id != 0) return id

        val fallbackName = "card_$resourceName"
        val fallbackId = resources.getIdentifier(fallbackName, "drawable", packageName)
        if (fallbackId != 0) return fallbackId

        Log.w("DealerResolveCard", "Card resource not found for code: '$codeAny' (tried '$resourceName' and '$fallbackName')")
        return R.drawable.card_back
    }

    // === UI helpers ===

    private fun bindSeatViews() {
        try {
            seatBadges[0] = findViewById(R.id.toggle1)
            seatBadges[1] = findViewById(R.id.toggle2)
            seatBadges[2] = findViewById(R.id.toggle3)
            seatBadges[3] = findViewById(R.id.toggle4)
            seatBadges[4] = findViewById(R.id.toggle5)
            seatBadges[5] = findViewById(R.id.toggle6)
            seatBadges[6] = findViewById(R.id.toggle7)
            holeA[0] = findViewById(R.id.hole1_a); holeB[0] = findViewById(R.id.hole1_b)
            holeA[1] = findViewById(R.id.hole2_a); holeB[1] = findViewById(R.id.hole2_b)
            holeA[2] = findViewById(R.id.hole3_a); holeB[2] = findViewById(R.id.hole3_b)
            holeA[3] = findViewById(R.id.hole4_a); holeB[3] = findViewById(R.id.hole4_b)
            holeA[4] = findViewById(R.id.hole5_a); holeB[4] = findViewById(R.id.hole5_b)
            holeA[5] = findViewById(R.id.hole6_a); holeB[5] = findViewById(R.id.hole6_b)
            holeA[6] = findViewById(R.id.hole7_a); holeB[6] = findViewById(R.id.hole7_b)
        } catch (e: Exception) {
            Log.e(TAG, "Ошибка привязки view_player_badge", e)
        }
    }
    private fun hideAllSeats() {
        seatBadges.forEach { it?.visibility = View.INVISIBLE }
    }
    private fun showSeat(seat: Int) {
        seatBadges.getOrNull(seat)?.visibility = View.VISIBLE
    }
    private fun setSeatName(seat: Int, name: String?) {
        seatBadges.getOrNull(seat)?.findViewById<TextView>(R.id.tvName)?.text = name
    }
    private fun hideAllHoleCards() {
        holeA.forEach { it?.visibility = View.INVISIBLE }
        holeB.forEach { it?.visibility = View.INVISIBLE }
    }
    private fun hideHoleCardsForSeat(seat: Int) {
        holeA.getOrNull(seat)?.visibility = View.INVISIBLE
        holeB.getOrNull(seat)?.visibility = View.INVISIBLE
    }
    private fun hideCommunity() {
        communityLayer.visibility = View.GONE
        ivFlop1.visibility = View.GONE
        ivFlop2.visibility = View.GONE
        ivFlop3.visibility = View.GONE
        ivTurn.visibility = View.GONE
        ivRiver.visibility = View.GONE
    }

    // --- (Анимация раздачи карт игрокам) ---
    private fun animateHoleCardDealing(players: List<NetPlayer>) {
        Log.d(TAG, "animateHoleCardDealing (Пропущено)")
        // Просто показываем карты сразу
        updateHoleCardsVisibility(lastState!!)
    }
    private fun dealAnimatedCard(root: ConstraintLayout, startX: Float, startY: Float, targetX: Float, targetY: Float, delayMs: Long, cardRes: Int, onEnd: () -> Unit) { /* ... */ }


    private fun localIp(): String? {
        try {
            val ifaces = NetworkInterface.getNetworkInterfaces()
            while (ifaces.hasMoreElements()) {
                val nif = ifaces.nextElement()
                val addrs = nif.inetAddresses
                while (addrs.hasMoreElements()) {
                    val a = addrs.nextElement()
                    if (!a.isLoopbackAddress && a is Inet4Address) return a.hostAddress
                }
            }
        } catch (_: Exception) { }
        return null
    }

    // --- Функции таймера (время уже 30 сек) ---
    private fun startPlayerTimer(timerTextView: TextView?) {
        if (timerTextView == null) return
        stopPlayerTimer()
        playerTimer = object : CountDownTimer(30000, 1000) {
            override fun onTick(millisUntilFinished: Long) { timerTextView.text = (millisUntilFinished / 1000).toString() }
            override fun onFinish() { timerTextView.text = "0" }
        }.start()
    }
    private fun stopPlayerTimer() {
        playerTimer?.cancel()
        playerTimer = null
    }


    // === USB SCANNER HELPER METHODS ===
    
    private fun showCameraOverlay(cardCount: Int) {
        requiredScanCount = cardCount
        scannedCommunityCards.clear()
        
        cameraContainer.visibility = View.VISIBLE
        tvScanProgress.text = "Сканирование: 0/$cardCount"
        
        usbScannerController?.reset()
        usbScannerController?.startScan(cardCount, 30000)
        
        // Disable primary button during scan
        btnPrimary.isEnabled = false
        
        Log.d(TAG, "📷 Camera overlay показан, ожидаем $cardCount карт")
    }
    
    private fun hideCameraOverlay() {
        cameraContainer.visibility = View.GONE
        usbScannerController?.stopPreview()
        
        // Re-enable primary button
        btnPrimary.isEnabled = true
        
        Log.d(TAG, "📷 Camera overlay скрыт")
    }
    
    private fun handleScannedCards(cards: List<com.example.pokerdealer.game.GCard>) {
        scannedCommunityCards.clear()
        scannedCommunityCards.addAll(cards)
        
        hideCameraOverlay()
        
        // Convert GCard to String (e.g., "AS", "KH")
        val cardCodes = cards.map { 
            val r = when (it.rank) {
                com.example.pokerdealer.game.GRank.ACE -> "A"
                com.example.pokerdealer.game.GRank.KING -> "K"
                com.example.pokerdealer.game.GRank.QUEEN -> "Q"
                com.example.pokerdealer.game.GRank.JACK -> "J"
                com.example.pokerdealer.game.GRank.TEN -> "10"
                else -> it.rank.v.toString()
            }
            val s = when (it.suit) {
                com.example.pokerdealer.game.GSuit.SPADES -> "S"
                com.example.pokerdealer.game.GSuit.HEARTS -> "H"
                com.example.pokerdealer.game.GSuit.DIAMONDS -> "D"
                com.example.pokerdealer.game.GSuit.CLUBS -> "C"
            }
            "$r$s"
        }
        
        Log.d(TAG, "✅ Карты готовы для передачи в PokerServer: $cardCodes")
        
        // TODO: Call server?.submitCommunityCards() when implemented
        // For now, just call the regular deal methods
        val lastState = this.lastState
        when (lastState?.stage) {
            "PREFLOP" -> server?.dealFlop()
            "FLOP" -> server?.dealTurn()
            "TURN" -> server?.dealRiver()
            else -> Log.w(TAG, "⚠️ Неожиданный stage для сканирования: ${lastState?.stage}")
        }
    }
    
    override fun onStart() {
        super.onStart()
        // USB scanner lifecycle handled automatically by USBScannerController
    }
    
    override fun onStop() {
        super.onStop()
        usbScannerController?.stopPreview()
    }
    
    override fun onDestroy() {
        super.onDestroy()
        usbScannerController?.shutdown()
        usbScannerController = null
        
        server?.stop()
        broadcaster?.stop()
    }
}
