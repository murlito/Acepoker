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
import android.view.LayoutInflater
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.lifecycle.lifecycleScope
import com.example.pokerdealer.R
import com.example.pokerdealer.data.PlayerAnalyticsCalculator
import com.example.pokerdealer.data.PlayerStyle
import com.example.pokerdealer.sync.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.net.Inet4Address
import java.net.NetworkInterface
import android.Manifest
import android.content.pm.PackageManager
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class TableActivity : AppCompatActivity(), PokerServer.DealerCallbacks {

    // --- ОБЪЯВЛЕНИЕ ПЕРЕМЕННЫХ ---
    private lateinit var rootLayout: ConstraintLayout
    private lateinit var tvDealer: TextView
    private lateinit var tvTotalTips: TextView
    private lateinit var tvPot: TextView
    private lateinit var potChipStack: ChipStackView
    private lateinit var btnPrimary: Button
    private lateinit var btnBlinds: Button
    private lateinit var tableImage: View // tableImageBackground

    // seats & cards
    private lateinit var seatsLayer: View
    private val seatBadges = arrayOfNulls<View>(7)
    private val holeA = arrayOfNulls<ImageView>(7)
    private val holeB = arrayOfNulls<ImageView>(7)
    private val chipStacks = arrayOfNulls<ChipStackView>(7)

    // community
    private lateinit var communityLayer: View
    private lateinit var ivFlop1: ImageView
    private lateinit var ivFlop2: ImageView
    private lateinit var ivFlop3: ImageView
    private lateinit var ivTurn: ImageView
    private lateinit var ivRiver: ImageView
    private var tvCombinationName: TextView? = null
    private val communityCardViews = arrayOfNulls<ImageView>(5)

    // join panel
    private lateinit var joinPanel: View
    private lateinit var tvRequestInfoView: TextView
    private lateinit var tvPlayerInitial: TextView
    private lateinit var tvWaitingCount: TextView
    private lateinit var etStackAmount: android.widget.EditText
    private lateinit var btnApproveView: Button
    private lateinit var btnRejectView: Button
    private val pendingQueue = ArrayDeque<JoinRequest>()  // ОЧЕРЕДЬ запросов вместо одного
    private var currentRequest: JoinRequest? = null  // Текущий отображаемый запрос
    
    // CSV logger
    private var dealerLogin: String = ""  // Логин дилера (передаётся из SignUpActivity)
    private lateinit var csvLogger: com.example.pokerdealer.util.CSVLogger

    // USB QR Scanner
    private lateinit var cameraContainer: View
    private lateinit var cameraPreview: android.view.TextureView
    private lateinit var tvScanProgress: TextView
    private lateinit var btnCancelScan: Button
    private var usbScannerController: com.example.pokerdealer.usb.USBScannerController? = null
    private val scannedCommunityCards = mutableListOf<com.example.pokerdealer.game.GCard>()
    private var requiredScanCount = 0
    
    // DEBUG: Camera preview window
    private lateinit var debugCameraContainer: FrameLayout
    private lateinit var debugCameraPreview: android.view.TextureView
    private lateinit var debugCameraStatus: TextView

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
    
    // --- SECRET EXIT ZONE VARIABLES ---
    private lateinit var secretExitZone: View
    private var tapCount = 0
    private var lastTapTime = 0L
    private val TAP_TIMEOUT = 3000L
    private val REQUIRED_TAPS = 5
    private val CAMERA_PERMISSION_REQUEST_CODE = 1001
    // ---------------------------------------------

    // --- TAG для логов ---
    companion object { private const val TAG = "TableActivity" }


    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_table)

        // --- findViewById ---
        rootLayout = findViewById(R.id.rootTableLayout)
        tvDealer   = findViewById(R.id.tvDealer)
        tvTotalTips = findViewById(R.id.tvTotalTips)
        tvPot = findViewById(R.id.tvPot)
        potChipStack = findViewById(R.id.potChipStack)
        btnPrimary = findViewById(R.id.btnPrimary)
        btnBlinds = findViewById(R.id.btnBlinds)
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
        tvCombinationName = findViewById(R.id.tvCombinationName)
        communityCardViews[0] = ivFlop1
        communityCardViews[1] = ivFlop2
        communityCardViews[2] = ivFlop3
        communityCardViews[3] = ivTurn
        communityCardViews[4] = ivRiver

        // join panel
        joinPanel         = findViewById(R.id.joinRequestPanel)
        tvRequestInfoView = findViewById(R.id.tvRequestInfo)
        tvPlayerInitial   = findViewById(R.id.tvPlayerInitial)
        tvWaitingCount    = findViewById(R.id.tvWaitingCount)
        etStackAmount     = findViewById(R.id.etStackAmount)
        btnApproveView    = findViewById(R.id.btnApprove)
        btnRejectView     = findViewById(R.id.btnReject)
        joinPanel.visibility = View.GONE

        // camera scanner
        cameraContainer = findViewById(R.id.cameraContainer)
        cameraPreview = findViewById(R.id.cameraPreview)
        tvScanProgress = findViewById(R.id.tvScanProgress)
        btnCancelScan = findViewById(R.id.btnCancelScan)
        cameraContainer.visibility = View.GONE
        
        // DEBUG: Camera preview window (created programmatically)
        createDebugCameraPreview()
        
        // secret exit zone
        secretExitZone = findViewById(R.id.secretExitZone)
        setupSecretExitZone()
        // --- КОНЕЦ findViewById ---

        // Join request handlers
        btnApproveView.setOnClickListener {
            currentRequest?.let { req -> 
                val stackAmountText = etStackAmount.text.toString().trim()
                
                if (stackAmountText.isEmpty()) {
                    Toast.makeText(this, "⚠️ Please enter stack amount", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                
                val approvedStack = stackAmountText.toIntOrNull()
                if (approvedStack == null || approvedStack <= 0) {
                    Toast.makeText(this, "⚠️ Invalid amount. Must be positive number", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                
                server?.approveRequest(req, approvedStack)
                
                lifecycleScope.launch(Dispatchers.IO) {
                    try {
                        csvLogger.logApproval(
                            dealerLogin = dealerLogin,
                            playerLogin = req.name,
                            amount = approvedStack
                        )
                    } catch (e: Exception) {
                        launch(Dispatchers.Main) {
                            Toast.makeText(this@TableActivity, "⚠️ Failed to log to CSV", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                
                Log.d(TAG, "✅ Запрос от ${req.name} одобрен с суммой $approvedStack (CSV logging in background)")
            }
            currentRequest = null
            etStackAmount.text.clear()
            showNextRequest()
        }
        btnRejectView.setOnClickListener {
            currentRequest?.let { req -> 
                server?.declineRequest(req)
                Log.d(TAG, "❌ Запрос от ${req.name} отклонён")
            }
            currentRequest = null
            showNextRequest()  // Показываем следующий запрос из очереди
        }

        // USB Scanner initialization - using DEBUG preview window
        usbScannerController = com.example.pokerdealer.usb.USBScannerController(
            context = this,
            lifecycleOwner = this,
            textureView = debugCameraPreview,  // DEBUG: using visible preview
            listener = object : com.example.pokerdealer.usb.USBScannerController.Listener {
                override fun onCardsDetected(cards: List<com.example.pokerdealer.game.GCard>) {
                    runOnUiThread {
                        Log.d(TAG, "✅ Отсканировано ${cards.size} карт: ${cards.joinToString { it.short() }}")
                        debugCameraStatus.text = "Found: ${cards.joinToString { it.short() }}"
                        handleScannedCards(cards)
                    }
                }

                override fun onCardScanned(card: com.example.pokerdealer.game.GCard, totalScanned: Int) {
                    runOnUiThread {
                        tvScanProgress.text = "Сканирование: $totalScanned/$requiredScanCount"
                        debugCameraStatus.text = "Scan: ${card.short()} ($totalScanned)"
                        Log.d(TAG, "📷 Карта $totalScanned/$requiredScanCount: ${card.short()}")
                    }
                }

                override fun onCameraReady() {
                    runOnUiThread {
                        debugCameraStatus.text = "Camera: READY"
                        Log.d(TAG, "📷 DEBUG: Camera is ready")
                    }
                }

                override fun onError(error: String) {
                    runOnUiThread {
                        debugCameraStatus.text = "Error: $error"
                        Toast.makeText(this@TableActivity, "❌ Камера: $error", Toast.LENGTH_LONG).show()
                        btnPrimary.isEnabled = true
                    }
                }
            }
        )

        // Cancel scan button (не используется в background mode, но оставляем для совместимости)
        btnCancelScan.setOnClickListener {
            usbScannerController?.pauseScanning()
            btnPrimary.isEnabled = true  // Re-enable primary button
            Toast.makeText(this, "Сканирование приостановлено", Toast.LENGTH_SHORT).show()
        }

        // blinds settings button
        btnBlinds.setOnClickListener { showBlindsDialog() }

        // одна кнопка
        btnPrimary.setOnClickListener { handlePrimaryClick() }

        // init UI
        hideAllHoleCards(); hideCommunity()
        seatsLayer.visibility = View.GONE

        // server
        dealerLogin = intent.getStringExtra("DEALER_NAME") ?: "Dealer"
        tvDealer.text = dealerLogin
        val port = intent.getIntExtra("PORT", 49377)
        
        // CSV logger initialization
        csvLogger = com.example.pokerdealer.util.CSVLogger(this)

        val ipToBroadcast = localIp()
        Log.i(TAG, "Мой локальный IP для трансляции: $ipToBroadcast")
        if (ipToBroadcast == null) {
            Log.e(TAG, "IP-адрес не найден! Клиенты не смогут подключиться. Проверьте Wi-Fi!")
        }

        server = PokerServer(port).also { it.callbacks = this; it.start() }
        broadcaster = DiscoveryBroadcaster(ipToBroadcast ?: "0.0.0.0", port).also { it.start() }

        // Auto-request camera permission
        checkAndRequestCameraPermission()
    }

    private fun checkAndRequestCameraPermission() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) 
            != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.CAMERA),
                CAMERA_PERMISSION_REQUEST_CODE
            )
        } else {
            Log.d(TAG, "Camera permission already granted")
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == CAMERA_PERMISSION_REQUEST_CODE) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                Log.d(TAG, "Camera permission granted")
                Toast.makeText(this, "Camera ready", Toast.LENGTH_SHORT).show()
            } else {
                Log.w(TAG, "Camera permission denied")
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        
        // USB Scanner cleanup
        usbScannerController?.shutdown()
        usbScannerController = null
        
        // Server cleanup
        broadcaster?.stop()
        server?.close()
        stopPlayerTimer()
    }

    // === callbacks ===

    override fun onJoinRequest(req: JoinRequest) {
        runOnUiThread {
            Log.d(TAG, "📩 Получен join request от ${req.name} (${req.stack})")
            pendingQueue.add(req)  // Добавляем в очередь
            Log.d(TAG, "   Всего запросов в очереди: ${pendingQueue.size}")
            
            // Если сейчас не показываем запрос - показываем этот
            if (currentRequest == null) {
                showNextRequest()
            }
        }
    }

    override fun onAddStackRequest(req: AddStackRequest, playerSeat: Int, playerName: String) {
        Log.d(TAG, "💰 [CALLBACK] Add stack request from '$playerName' (seat $playerSeat): ${req.amount}")
        runOnUiThread {
            showAddStackApprovalDialog(req, playerSeat, playerName)
        }
    }
    
    override fun onTipRequest(req: TipRequest, playerSeat: Int, playerName: String) {
        Log.d(TAG, "🎁 [CALLBACK] Tip request from '$playerName' (seat $playerSeat): ${req.amount}")
        runOnUiThread {
            showTipApprovalDialog(req, playerSeat, playerName)
        }
    }
    
    override fun onTipApproved(playerName: String, amount: Int, totalTips: Int) {
        Log.d(TAG, "🎁 [CALLBACK] Tip approved from '$playerName': $amount. Total: $totalTips")
        runOnUiThread {
            tvTotalTips.text = "🎁 Tips: $totalTips"
            Toast.makeText(this, "🎁 $playerName оставил чаевые: $amount", Toast.LENGTH_SHORT).show()
            
            // Log to CSV
            csvLogger.logTip(dealerLogin, playerName, amount, totalTips)
        }
    }
    
    // Показать следующий запрос из очереди
    private fun showNextRequest() {
        if (pendingQueue.isEmpty()) {
            // Очередь пуста - скрываем панель
            joinPanel.visibility = View.GONE
            currentRequest = null
            etStackAmount.text.clear()
            Log.d(TAG, "✅ Очередь запросов пуста")
        } else {
            // Берём следующий запрос из очереди
            currentRequest = pendingQueue.removeFirst()
            val playerName = currentRequest?.name ?: "Unknown"
            val requestedStack = currentRequest?.stack ?: 1000
            val waitingCount = pendingQueue.size
            
            // Заполняем новый дизайн
            tvPlayerInitial.text = playerName.firstOrNull()?.uppercaseChar()?.toString() ?: "?"
            tvRequestInfoView.text = playerName
            tvWaitingCount.text = if (waitingCount > 0) "$waitingCount more waiting" else ""
            tvWaitingCount.visibility = if (waitingCount > 0) View.VISIBLE else View.GONE
            etStackAmount.setText(requestedStack.toString())
            
            joinPanel.visibility = View.VISIBLE
            Log.d(TAG, "👀 Показываем запрос от $playerName, осталось в очереди: $waitingCount")
        }
    }

    override fun onTableState(state: NetState) {
        runOnUiThread {
            val oldState = lastState
            lastState = state
            val isHandInProgress = state.stage != "WAITING" && !state.stage.isNullOrBlank()

            updatePlayerBadges(state.players, state.activeSeat, isHandInProgress)
            updatePotDisplay(state.pot, isHandInProgress)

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

                val positionText = badgeView.findViewById<TextView>(R.id.tvPosition)
                positionText?.let { tv ->
                    when (seat) {
                        server?.getDealerSeat() -> {
                            tv.text = "D"
                            tv.visibility = View.VISIBLE
                        }
                        server?.getSbSeat() -> {
                            tv.text = "SB"
                            tv.visibility = View.VISIBLE
                        }
                        server?.getBbSeat() -> {
                            tv.text = "BB"
                            tv.visibility = View.VISIBLE
                        }
                        else -> tv.visibility = View.GONE
                    }
                }
                
                // Show chip stacks for bets
                chipStacks[seat]?.let { chipStack ->
                    if (isHandInProgress && player.bet > 0) {
                        chipStack.setAmount(player.bet)
                    } else {
                        chipStack.setAmount(0)
                    }
                }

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
    
    private fun updatePotDisplay(pot: Int, isHandInProgress: Boolean) {
        if (isHandInProgress && pot > 0) {
            potChipStack.setAmount(pot)
            tvPot.text = "POT: $pot"
            tvPot.visibility = View.VISIBLE
        } else {
            potChipStack.setAmount(0)
            tvPot.visibility = View.GONE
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


    private fun updateHoleCardsVisibility(state: NetState) {
        val playersBySeat = state.players.associateBy { it.seat }
        val showdownInfoBySeat = state.showdownInfo?.associateBy { it.seat } ?: emptyMap()
        val isHandInProgress = state.stage != "WAITING" && !state.stage.isNullOrBlank()
        val isShowdown = state.stage == "SHOWDOWN"

        for (i in 0..6) {
            val player = playersBySeat[i]
            val showdownInfo = showdownInfoBySeat[i]
            val shouldShow = isHandInProgress && (player != null) && (!player.folded)
            
            val holeCardA = holeA.getOrNull(i)
            val holeCardB = holeB.getOrNull(i)
            
            if (shouldShow && player != null) {
                holeCardA?.visibility = View.VISIBLE
                holeCardB?.visibility = View.VISIBLE
                
                if (isShowdown) {
                    // Предпочитаем showdownInfo.holeCards (более надёжный источник)
                    val cards = if (showdownInfo != null && showdownInfo.holeCards.size >= 2) {
                        showdownInfo.holeCards
                    } else {
                        player.cards
                    }
                    
                    if (cards.size >= 2) {
                        holeCardA?.setImageResource(resolveCardRes(cards[0]))
                        holeCardB?.setImageResource(resolveCardRes(cards[1]))
                        val comboText = showdownInfo?.combinationName ?: ""
                        val winnerMark = if (showdownInfo?.isWinner == true) " 🏆" else ""
                        Log.d(TAG, "SHOWDOWN: Seat $i cards=${cards}$winnerMark $comboText")
                    } else {
                        holeCardA?.setImageResource(R.drawable.card_back)
                        holeCardB?.setImageResource(R.drawable.card_back)
                    }
                } else {
                    holeCardA?.setImageResource(R.drawable.card_back)
                    holeCardB?.setImageResource(R.drawable.card_back)
                }
            } else {
                holeCardA?.visibility = View.INVISIBLE
                holeCardB?.visibility = View.INVISIBLE
                holeCardA?.setImageResource(R.drawable.card_back)
                holeCardB?.setImageResource(R.drawable.card_back)
            }
        }
        
        // Показываем информацию о победителе при SHOWDOWN
        if (isShowdown && state.showdownInfo != null) {
            showWinnerInfo(state.showdownInfo!!, state.board)
        } else if (!isShowdown) {
            hideCombinationLabel()
        }
    }
    
    private var lastWinnerToastShown: Long = 0
    
    private fun showWinnerInfo(showdownInfo: List<ShowdownInfo>, board: List<String>) {
        val now = System.currentTimeMillis()
        
        val winners = showdownInfo.filter { it.isWinner }
        if (winners.isEmpty()) {
            hideCombinationLabel()
            return
        }
        
        val winner = winners.first()
        
        // Показываем название комбинации под общими картами
        showCombinationLabel(winner.combinationName)
        
        // Подсвечиваем карты, входящие в комбинацию
        highlightWinningCards(winner.bestFiveCards, board)
        
        // Toast только раз в 5 секунд
        if (now - lastWinnerToastShown < 5000) return
        lastWinnerToastShown = now
        
        val winnerText = winners.joinToString("\n") { w ->
            "🏆 ${w.playerName}: ${w.combinationName}" +
                if (w.winAmount > 0) " (+${w.winAmount})" else ""
        }
        
        Toast.makeText(this, winnerText, Toast.LENGTH_LONG).show()
        Log.i(TAG, "Winner(s): $winnerText")
    }
    
    private fun showCombinationLabel(combinationName: String) {
        tvCombinationName?.let { tv ->
            tv.text = combinationName.uppercase()
            tv.visibility = View.VISIBLE
            tv.alpha = 0f
            tv.animate()
                .alpha(1f)
                .setDuration(300)
                .start()
        }
    }
    
    private fun hideCombinationLabel() {
        tvCombinationName?.visibility = View.GONE
        clearCardHighlights()
    }
    
    private fun highlightWinningCards(bestFiveCards: List<String>, board: List<String>) {
        clearCardHighlights()
        
        for (i in board.indices) {
            val boardCard = board[i]
            if (bestFiveCards.contains(boardCard)) {
                communityCardViews.getOrNull(i)?.let { cardView ->
                    cardView.foreground = resources.getDrawable(R.drawable.card_highlight_border, theme)
                    Log.d(TAG, "✨ Highlighting board card $i: $boardCard")
                }
            }
        }
    }
    
    private fun clearCardHighlights() {
        communityCardViews.forEach { cardView ->
            cardView?.foreground = null
        }
    }

    private fun showBlindsDialog() {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_blinds_settings, null)
        val dialog = AlertDialog.Builder(this, R.style.TransparentDialog)
            .setView(dialogView)
            .create()
        
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        
        val etSmallBlind = dialogView.findViewById<EditText>(R.id.etSmallBlind)
        val etBigBlind = dialogView.findViewById<EditText>(R.id.etBigBlind)
        val btnCancel = dialogView.findViewById<Button>(R.id.btnCancel)
        val btnSave = dialogView.findViewById<Button>(R.id.btnSave)
        
        etSmallBlind.setText(server?.getSmallBlind()?.toString() ?: "25")
        etBigBlind.setText(server?.getBigBlind()?.toString() ?: "50")
        
        btnCancel.setOnClickListener { dialog.dismiss() }
        
        btnSave.setOnClickListener {
            val sbText = etSmallBlind.text.toString().trim()
            val bbText = etBigBlind.text.toString().trim()
            
            val sb = sbText.toIntOrNull()
            val bb = bbText.toIntOrNull()
            
            when {
                sb == null || sb < 1 -> {
                    etSmallBlind.error = "Enter valid number (min 1)"
                    return@setOnClickListener
                }
                bb == null || bb < 1 -> {
                    etBigBlind.error = "Enter valid number (min 1)"
                    return@setOnClickListener
                }
                bb < sb * 2 -> {
                    etBigBlind.error = "BB must be at least 2x SB"
                    return@setOnClickListener
                }
                sb > 10000 || bb > 20000 -> {
                    Toast.makeText(this, "Blinds too high", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                else -> {
                    server?.setBlinds(sb, bb)
                    val actualSb = server?.getSmallBlind() ?: sb
                    val actualBb = server?.getBigBlind() ?: bb
                    Toast.makeText(this, "Blinds: $actualSb / $actualBb", Toast.LENGTH_SHORT).show()
                    dialog.dismiss()
                }
            }
        }
        
        dialog.show()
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
                    Log.d(TAG, "Запуск background сканирования FLOP (3 карты)...")
                    requiredScanCount = 3
                    scannedCommunityCards.clear()
                    runOnUiThread { 
                        // FLOP: нет существующих карт на борде
                        usbScannerController?.startBackgroundScanning(3, emptyList())
                        btnPrimary.isEnabled = false  // Отключаем кнопку пока не отсканируем
                    }
                }

                // Если FLOP закончился, сканируем TURN (1 карта)
                stage == "FLOP" && activeSeat == -1 -> {
                    Log.d(TAG, "Запуск background сканирования TURN (1 карта)...")
                    requiredScanCount = 1
                    scannedCommunityCards.clear()
                    val existingBoard = state.board ?: emptyList()
                    runOnUiThread { 
                        // TURN: передаём 3 карты флопа для дедупликации
                        usbScannerController?.startBackgroundScanning(1, existingBoard)
                        btnPrimary.isEnabled = false
                    }
                }

                // Если TURN закончился, сканируем RIVER (1 карта)
                stage == "TURN" && activeSeat == -1 -> {
                    Log.d(TAG, "Запуск background сканирования RIVER (1 карта)...")
                    requiredScanCount = 1
                    scannedCommunityCards.clear()
                    val existingBoard = state.board ?: emptyList()
                    runOnUiThread { 
                        // RIVER: передаём 4 карты (флоп + терн) для дедупликации
                        usbScannerController?.startBackgroundScanning(1, existingBoard)
                        btnPrimary.isEnabled = false
                    }
                }

                // Если RIVER закончился → запускаем showdown
                stage == "RIVER" && activeSeat == -1 -> {
                    Log.d(TAG, "Отправка команды forceShowdown на сервер...")
                    server?.forceShowdown()
                }
                
                // Если SHOWDOWN завершён → начинаем новую раздачу
                stage == "SHOWDOWN" -> {
                    Log.d(TAG, "Отправка команды newHand на сервер...")
                    server?.newHand()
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
        
        Log.d(TAG, "updatePrimaryButton: stage=$stage, activeSeat=$activeSeat, isPlayerTurn=$isPlayerTurn")

        // При RIVER или SHOWDOWN кнопка всегда видна для дилера
        if (stage == "RIVER" || stage == "SHOWDOWN") {
            btnPrimary.visibility = View.VISIBLE
            // Продолжаем к when блоку
        } else if (isPlayerTurn) {
            // Для других стадий: если сейчас ход игрока, дилер не может ничего нажать
            Log.d(TAG, "Кнопка скрыта - ход игрока на месте $activeSeat")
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
                btnPrimary.text = "Showdown"
                btnPrimary.isEnabled = true
                btnPrimary.alpha = 1.0f
                Log.d(TAG, "RIVER: Кнопка Showdown активирована, activeSeat=$activeSeat")
            }
            "SHOWDOWN" -> {
                btnPrimary.text = "New Hand"
                btnPrimary.isEnabled = true
                btnPrimary.alpha = 1.0f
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
            chipStacks[0] = findViewById(R.id.chipStack1)
            chipStacks[1] = findViewById(R.id.chipStack2)
            chipStacks[2] = findViewById(R.id.chipStack3)
            chipStacks[3] = findViewById(R.id.chipStack4)
            chipStacks[4] = findViewById(R.id.chipStack5)
            chipStacks[5] = findViewById(R.id.chipStack6)
            chipStacks[6] = findViewById(R.id.chipStack7)
            
            seatBadges.forEachIndexed { seat, badge ->
                badge?.setOnClickListener {
                    showPlayerAnalyticsPanel(seat)
                }
            }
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
        holeA.forEach { 
            it?.visibility = View.INVISIBLE
            it?.setImageResource(R.drawable.card_back)
        }
        holeB.forEach { 
            it?.visibility = View.INVISIBLE
            it?.setImageResource(R.drawable.card_back)
        }
    }
    private fun hideHoleCardsForSeat(seat: Int) {
        holeA.getOrNull(seat)?.apply { 
            visibility = View.INVISIBLE
            setImageResource(R.drawable.card_back)
        }
        holeB.getOrNull(seat)?.apply { 
            visibility = View.INVISIBLE
            setImageResource(R.drawable.card_back)
        }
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
    
    private fun handleScannedCards(cards: List<com.example.pokerdealer.game.GCard>) {
        scannedCommunityCards.clear()
        scannedCommunityCards.addAll(cards)
        
        // Re-enable primary button
        btnPrimary.isEnabled = true
        
        // Convert GCard to PokerServer format (e.g., "sa", "hk", "d10")
        // Format: suit (lowercase) + rank (lowercase), TEN = "t"
        val cardCodes = cards.map { 
            val s = when (it.suit) {
                com.example.pokerdealer.game.GSuit.SPADES -> "s"
                com.example.pokerdealer.game.GSuit.HEARTS -> "h"
                com.example.pokerdealer.game.GSuit.DIAMONDS -> "d"
                com.example.pokerdealer.game.GSuit.CLUBS -> "c"
            }
            val r = when (it.rank) {
                com.example.pokerdealer.game.GRank.ACE -> "a"
                com.example.pokerdealer.game.GRank.KING -> "k"
                com.example.pokerdealer.game.GRank.QUEEN -> "q"
                com.example.pokerdealer.game.GRank.JACK -> "j"
                com.example.pokerdealer.game.GRank.TEN -> "t"
                else -> it.rank.v.toString()
            }
            "$s$r"  // suit FIRST, then rank (PokerServer format)
        }
        
        Log.d(TAG, "✅ Карты готовы для передачи в PokerServer: $cardCodes")
        
        // Передаем отсканированные карты в server
        val lastState = this.lastState
        when (lastState?.stage) {
            "PREFLOP" -> {
                if (cardCodes.size == 3) {
                    server?.dealFlop(cardCodes)
                    Log.i(TAG, "✅ Flop отсканирован и передан: $cardCodes")
                } else {
                    Log.w(TAG, "⚠️ Для Flop требуется 3 карты, отсканировано: ${cardCodes.size}")
                }
            }
            "FLOP" -> {
                if (cardCodes.size == 1) {
                    server?.dealTurn(cardCodes[0])
                    Log.i(TAG, "✅ Turn отсканирован и передан: ${cardCodes[0]}")
                } else {
                    Log.w(TAG, "⚠️ Для Turn требуется 1 карта, отсканировано: ${cardCodes.size}")
                }
            }
            "TURN" -> {
                if (cardCodes.size == 1) {
                    server?.dealRiver(cardCodes[0])
                    Log.i(TAG, "✅ River отсканирован и передан: ${cardCodes[0]}")
                } else {
                    Log.w(TAG, "⚠️ Для River требуется 1 карта, отсканировано: ${cardCodes.size}")
                }
            }
            else -> Log.w(TAG, "⚠️ Неожиданный stage для сканирования: ${lastState?.stage}")
        }
    }
    
    // ===================================================================
    // DEBUG CAMERA PREVIEW - Created programmatically to avoid R.id issues
    // ===================================================================
    
    private fun createDebugCameraPreview() {
        val rootLayout = findViewById<androidx.constraintlayout.widget.ConstraintLayout>(R.id.rootTableLayout)
        
        // Create container FrameLayout
        debugCameraContainer = FrameLayout(this).apply {
            layoutParams = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams(
                (200 * resources.displayMetrics.density).toInt(),
                (150 * resources.displayMetrics.density).toInt()
            ).apply {
                bottomToBottom = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.PARENT_ID
                endToEnd = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.PARENT_ID
                bottomMargin = (16 * resources.displayMetrics.density).toInt()
                marginEnd = (16 * resources.displayMetrics.density).toInt()
            }
            setBackgroundColor(android.graphics.Color.BLACK)
            elevation = 30f
        }
        
        // Create TextureView for camera preview
        debugCameraPreview = android.view.TextureView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        
        // Create status TextView
        debugCameraStatus = TextView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = android.view.Gravity.TOP
            }
            setBackgroundColor(0x80000000.toInt())
            setPadding(
                (4 * resources.displayMetrics.density).toInt(),
                (4 * resources.displayMetrics.density).toInt(),
                (4 * resources.displayMetrics.density).toInt(),
                (4 * resources.displayMetrics.density).toInt()
            )
            text = "Camera: waiting..."
            setTextColor(android.graphics.Color.WHITE)
            textSize = 10f
        }
        
        // Add views to container
        debugCameraContainer.addView(debugCameraPreview)
        debugCameraContainer.addView(debugCameraStatus)
        
        // Add container to root layout
        rootLayout.addView(debugCameraContainer)
        debugCameraContainer.visibility = View.VISIBLE
        
        Log.d(TAG, "✅ Debug camera preview created programmatically")
    }
    
    // ===================================================================
    // SECRET EXIT ZONE - Admin exit via hidden tap zone
    // ===================================================================
    
    private fun setupSecretExitZone() {
        secretExitZone.setOnClickListener {
            val currentTime = System.currentTimeMillis()
            
            // Reset counter if too much time passed since last tap
            if (currentTime - lastTapTime > TAP_TIMEOUT) {
                tapCount = 0
                Log.d(TAG, "🔄 Tap counter reset (timeout)")
            }
            
            tapCount++
            lastTapTime = currentTime
            
            Log.d(TAG, "👆 Secret zone tapped: $tapCount/$REQUIRED_TAPS")
            
            if (tapCount >= REQUIRED_TAPS) {
                // 5 taps detected - show admin password dialog
                Log.d(TAG, "🔓 5 taps detected - showing admin dialog")
                tapCount = 0 // Reset counter
                showAdminPasswordDialog()
            } else {
                // Show subtle feedback (optional - can comment out)
                Toast.makeText(
                    this, 
                    "👆 ${tapCount}/${REQUIRED_TAPS}", 
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
        
        Log.d(TAG, "✅ Secret exit zone configured (top-right corner)")
    }
    
    private fun showAdminPasswordDialog() {
        Log.d(TAG, "🔐 showAdminPasswordDialog() called")
        
        val builder = android.app.AlertDialog.Builder(this)
        builder.setTitle("Выход из приложения")
        builder.setMessage("Введите пароль администратора:")
        builder.setCancelable(false) // Prevent dismissal by touching outside
        
        // Create password input field
        val input = android.widget.EditText(this)
        input.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
        input.hint = "Пароль"
        builder.setView(input)
        
        // OK button - check password
        builder.setPositiveButton("OK") { dialog, _ ->
            val enteredPassword = input.text.toString()
            
            // Admin password (можно изменить на свой)
            val ADMIN_PASSWORD = "admin123"
            
            if (enteredPassword == ADMIN_PASSWORD) {
                Log.d(TAG, "✅ Correct admin password - exiting application")
                Toast.makeText(this, "✅ Выход разрешён", Toast.LENGTH_SHORT).show()
                
                // Exit application
                finishAffinity() // Close all activities
            } else {
                Log.w(TAG, "❌ Incorrect admin password")
                Toast.makeText(this, "❌ Неверный пароль!", Toast.LENGTH_SHORT).show()
            }
            dialog.dismiss()
        }
        
        // Cancel button
        builder.setNegativeButton("Отмена") { dialog, _ ->
            Log.d(TAG, "🔒 Admin exit cancelled")
            dialog.dismiss()
        }
        
        try {
            val dialog = builder.create()
            dialog.show()
            Log.d(TAG, "✅ Admin password dialog shown")
        } catch (e: Exception) {
            Log.e(TAG, "❌ Failed to show dialog: ${e.message}", e)
            Toast.makeText(this, "Ошибка показа диалога: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun showAddStackApprovalDialog(req: AddStackRequest, playerSeat: Int, playerName: String) {
        val dialogView = layoutInflater.inflate(R.layout.dialog_add_stack, null)
        val dialog = androidx.appcompat.app.AlertDialog.Builder(this, R.style.TransparentDialog)
            .setView(dialogView)
            .setCancelable(false)
            .create()
        
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        val tvInitial = dialogView.findViewById<TextView>(R.id.tvPlayerInitial)
        val tvName = dialogView.findViewById<TextView>(R.id.tvPlayerName)
        val etAmount = dialogView.findViewById<android.widget.EditText>(R.id.etAmount)
        val btnReject = dialogView.findViewById<Button>(R.id.btnReject)
        val btnApprove = dialogView.findViewById<Button>(R.id.btnApprove)

        tvInitial.text = playerName.firstOrNull()?.uppercaseChar()?.toString() ?: "?"
        tvName.text = playerName
        etAmount.setText(req.amount.toString())
        etAmount.selectAll()

        btnApprove.setOnClickListener {
            val amountText = etAmount.text.toString().trim()
            if (amountText.isEmpty()) {
                Toast.makeText(this, "Please enter amount", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val approvedAmount = amountText.toIntOrNull()
            if (approvedAmount == null || approvedAmount <= 0) {
                Toast.makeText(this, "Invalid amount", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val success = server?.approveStackRequest(req.id, approvedAmount) ?: false
            if (success) {
                lifecycleScope.launch(Dispatchers.IO) {
                    try {
                        csvLogger.logApproval(dealerLogin = dealerLogin, playerLogin = playerName, amount = approvedAmount)
                    } catch (e: Exception) {
                        launch(Dispatchers.Main) {
                            Toast.makeText(this@TableActivity, "Failed to log", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                Toast.makeText(this, "Stack added: +$approvedAmount to $playerName", Toast.LENGTH_SHORT).show()
                Log.d(TAG, "Stack request approved: +$approvedAmount to $playerName")
            } else {
                Toast.makeText(this, "Failed to approve", Toast.LENGTH_SHORT).show()
            }
            dialog.dismiss()
        }

        btnReject.setOnClickListener {
            val success = server?.declineStackRequest(req.id) ?: false
            if (success) {
                Toast.makeText(this, "Stack request declined", Toast.LENGTH_SHORT).show()
                Log.d(TAG, "Stack request declined for $playerName")
            }
            dialog.dismiss()
        }

        try {
            dialog.show()
            Log.d(TAG, "Showing add stack approval dialog for $playerName")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to show add stack dialog: ${e.message}", e)
        }
    }
    
    private fun showTipApprovalDialog(req: TipRequest, playerSeat: Int, playerName: String) {
        val dialogView = layoutInflater.inflate(R.layout.dialog_tip_request, null)
        val dialog = androidx.appcompat.app.AlertDialog.Builder(this, R.style.TransparentDialog)
            .setView(dialogView)
            .setCancelable(false)
            .create()
        
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        val tvInitial = dialogView.findViewById<TextView>(R.id.tvPlayerInitial)
        val tvName = dialogView.findViewById<TextView>(R.id.tvPlayerName)
        val tvAmount = dialogView.findViewById<TextView>(R.id.tvTipAmount)
        val btnDecline = dialogView.findViewById<Button>(R.id.btnDecline)
        val btnAccept = dialogView.findViewById<Button>(R.id.btnAccept)

        tvInitial.text = playerName.firstOrNull()?.uppercaseChar()?.toString() ?: "?"
        tvName.text = playerName
        tvAmount.text = "${req.amount}"

        btnAccept.setOnClickListener {
            val success = server?.approveTipRequest(req.id, req.amount) ?: false
            if (success) {
                Log.d(TAG, "Tip accepted: ${req.amount} from $playerName")
            } else {
                Toast.makeText(this, "Failed to accept tip", Toast.LENGTH_SHORT).show()
            }
            dialog.dismiss()
        }

        btnDecline.setOnClickListener {
            val success = server?.declineTipRequest(req.id) ?: false
            if (success) {
                Toast.makeText(this, "Tip declined", Toast.LENGTH_SHORT).show()
                Log.d(TAG, "Tip declined from $playerName")
            }
            dialog.dismiss()
        }

        try {
            dialog.show()
            Log.d(TAG, "Showing tip approval dialog for $playerName")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to show tip dialog: ${e.message}", e)
        }
    }
    
    private fun showPlayerInfoDialog(seat: Int) {
        val player = server?.getPlayerBySeat(seat)
        if (player == null) {
            Log.d(TAG, "No player at seat $seat")
            return
        }
        
        val info = server?.getPlayerInfo(seat)
        val initialStack = info?.initialStack ?: player.stack
        val joinTime = info?.joinTimeMillis ?: System.currentTimeMillis()
        
        val playTimeMs = System.currentTimeMillis() - joinTime
        val minutes = (playTimeMs / 60000).toInt()
        val hours = minutes / 60
        val mins = minutes % 60
        val playTimeStr = if (hours > 0) "${hours}h ${mins}m" else "${mins}m"
        val profitLoss = player.stack - initialStack

        val dialogView = layoutInflater.inflate(R.layout.dialog_player_info, null)
        val dialog = androidx.appcompat.app.AlertDialog.Builder(this, R.style.TransparentDialog)
            .setView(dialogView)
            .setCancelable(true)
            .create()
        
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        val tvInitial = dialogView.findViewById<TextView>(R.id.tvPlayerInitial)
        val tvName = dialogView.findViewById<TextView>(R.id.tvPlayerName)
        val tvSeat = dialogView.findViewById<TextView>(R.id.tvSeatNumber)
        val tvInitialStack = dialogView.findViewById<TextView>(R.id.tvInitialStack)
        val tvCurrentStack = dialogView.findViewById<TextView>(R.id.tvCurrentStack)
        val tvProfitLoss = dialogView.findViewById<TextView>(R.id.tvProfitLoss)
        val tvPlayTime = dialogView.findViewById<TextView>(R.id.tvPlayTime)
        val btnKick = dialogView.findViewById<Button>(R.id.btnKick)
        val btnClose = dialogView.findViewById<Button>(R.id.btnClose)

        tvInitial.text = player.name.firstOrNull()?.uppercaseChar()?.toString() ?: "?"
        tvName.text = player.name
        tvSeat.text = "Seat $seat"
        tvInitialStack.text = initialStack.toString()
        tvCurrentStack.text = player.stack.toString()
        tvProfitLoss.text = if (profitLoss >= 0) "+$profitLoss" else "$profitLoss"
        tvProfitLoss.setTextColor(if (profitLoss >= 0) 0xFF4CAF50.toInt() else 0xFFF44336.toInt())
        tvPlayTime.text = playTimeStr

        btnClose.setOnClickListener { dialog.dismiss() }

        btnKick.setOnClickListener {
            dialog.dismiss()
            showKickConfirmDialog(seat, player.name)
        }

        try {
            dialog.show()
            Log.d(TAG, "Showing player info dialog for ${player.name} (seat $seat)")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to show player info dialog: ${e.message}", e)
        }
    }
    
    private fun showPlayerAnalyticsPanel(seat: Int) {
        val player = server?.getPlayerBySeat(seat)
        if (player == null) {
            Log.d(TAG, "No player at seat $seat")
            return
        }
        
        val info = server?.getPlayerInfo(seat)
        val initialStack = info?.initialStack ?: player.stack
        val stacksCount = 1
        
        val calculator = PlayerAnalyticsCalculator()
        val stats = calculator.calculateStats(
            playerName = player.name,
            seat = seat,
            currentStack = player.stack,
            initialStack = initialStack,
            stacksCount = stacksCount
        )
        
        val dialogView = layoutInflater.inflate(R.layout.dialog_player_analytics, null)
        val dialog = AlertDialog.Builder(this, R.style.TransparentDialog)
            .setView(dialogView)
            .setCancelable(true)
            .create()
        
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        
        val tvPlayerInitial = dialogView.findViewById<TextView>(R.id.tvPlayerInitial)
        val tvPlayerName = dialogView.findViewById<TextView>(R.id.tvPlayerName)
        val tvSeatNumber = dialogView.findViewById<TextView>(R.id.tvSeatNumber)
        val tvStylePill = dialogView.findViewById<TextView>(R.id.tvStylePill)
        val btnClose = dialogView.findViewById<android.widget.ImageButton>(R.id.btnClose)
        
        val tvHandsPlayed = dialogView.findViewById<TextView>(R.id.tvHandsPlayed)
        val tvSessionResult = dialogView.findViewById<TextView>(R.id.tvSessionResult)
        val tvStacksCount = dialogView.findViewById<TextView>(R.id.tvStacksCount)
        val tvWrongDecisions = dialogView.findViewById<TextView>(R.id.tvWrongDecisions)
        
        val luckTrendView = dialogView.findViewById<LuckTrendView>(R.id.luckTrendView)
        val tvBestStreak = dialogView.findViewById<TextView>(R.id.tvBestStreak)
        val tvWorstDownswing = dialogView.findViewById<TextView>(R.id.tvWorstDownswing)
        
        val tvStyleIcon = dialogView.findViewById<TextView>(R.id.tvStyleIcon)
        val tvStyleName = dialogView.findViewById<TextView>(R.id.tvStyleName)
        val tvVpip = dialogView.findViewById<TextView>(R.id.tvVpip)
        val tvPfr = dialogView.findViewById<TextView>(R.id.tvPfr)
        val tvAf = dialogView.findViewById<TextView>(R.id.tvAf)
        
        val tvWrongDecisionsBig = dialogView.findViewById<TextView>(R.id.tvWrongDecisionsBig)
        val progressWrongDecisions = dialogView.findViewById<android.widget.ProgressBar>(R.id.progressWrongDecisions)
        
        tvPlayerInitial.text = stats.playerName.firstOrNull()?.uppercaseChar()?.toString() ?: "?"
        tvPlayerName.text = stats.playerName
        tvSeatNumber.text = "Seat ${stats.seatNumber}"
        
        when (stats.playerStyle) {
            PlayerStyle.AGGRESSIVE -> {
                tvStylePill.text = "AGGRESSIVE"
                tvStylePill.setBackgroundResource(R.drawable.style_pill_aggressive)
                tvStyleIcon.text = "🔥"
                tvStyleName.text = "Aggressive Player"
            }
            PlayerStyle.SOLID -> {
                tvStylePill.text = "SOLID"
                tvStylePill.setBackgroundResource(R.drawable.style_pill_solid)
                tvStyleIcon.text = "🎯"
                tvStyleName.text = "Solid Player"
            }
            PlayerStyle.CALM_PASSIVE -> {
                tvStylePill.text = "CALM"
                tvStylePill.setBackgroundResource(R.drawable.style_pill_calm)
                tvStyleIcon.text = "🧘"
                tvStyleName.text = "Calm/Passive Player"
            }
        }
        
        tvHandsPlayed.text = stats.totalHands.toString()
        
        val resultText = if (stats.sessionNetChips >= 0) "+${stats.sessionNetChips}" else "${stats.sessionNetChips}"
        tvSessionResult.text = resultText
        tvSessionResult.setTextColor(if (stats.sessionNetChips >= 0) 0xFF4CAF50.toInt() else 0xFFF44336.toInt())
        
        tvStacksCount.text = stats.stacksCount.toString()
        tvWrongDecisions.text = stats.wrongDecisionsCount.toString()
        
        luckTrendView.setData(stats.luckTimeline)
        tvBestStreak.text = stats.bestWinningStreakText
        tvWorstDownswing.text = stats.worstDownswingText
        
        tvVpip.text = String.format("%.1f%%", stats.vpip)
        tvPfr.text = String.format("%.1f%%", stats.pfr)
        tvAf.text = String.format("%.1f", stats.aggressionFactor)
        
        tvWrongDecisionsBig.text = String.format("%.0f%%", stats.wrongDecisionsPercentage)
        progressWrongDecisions.progress = stats.wrongDecisionsPercentage.toInt()
        
        btnClose.setOnClickListener { dialog.dismiss() }
        
        try {
            dialog.show()
            Log.d(TAG, "Showing player analytics for ${player.name} (seat $seat)")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to show player analytics: ${e.message}", e)
        }
    }
    
    private fun showKickConfirmDialog(seat: Int, playerName: String) {
        val dialogView = layoutInflater.inflate(R.layout.dialog_kick_confirm, null)
        val dialog = androidx.appcompat.app.AlertDialog.Builder(this, R.style.TransparentDialog)
            .setView(dialogView)
            .setCancelable(true)
            .create()
        
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        val tvInitial = dialogView.findViewById<TextView>(R.id.tvPlayerInitial)
        val tvName = dialogView.findViewById<TextView>(R.id.tvPlayerName)
        val btnCancel = dialogView.findViewById<Button>(R.id.btnCancel)
        val btnKick = dialogView.findViewById<Button>(R.id.btnKick)

        tvInitial.text = playerName.firstOrNull()?.uppercaseChar()?.toString() ?: "?"
        tvName.text = playerName

        btnCancel.setOnClickListener { dialog.dismiss() }

        btnKick.setOnClickListener {
            val success = server?.kickPlayer(seat) ?: false
            if (success) {
                Toast.makeText(this, "$playerName has been removed", Toast.LENGTH_SHORT).show()
                Log.d(TAG, "Player $playerName kicked from seat $seat")
            } else {
                Toast.makeText(this, "Failed to kick player", Toast.LENGTH_SHORT).show()
            }
            dialog.dismiss()
        }

        try {
            dialog.show()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to show kick confirm dialog: ${e.message}", e)
        }
    }
    
}
