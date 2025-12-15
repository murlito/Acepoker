package com.example.acepoker.ui

import android.animation.Animator
import android.Manifest
import android.content.pm.PackageManager
import android.animation.AnimatorListenerAdapter
import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.KeyguardManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.os.CountDownTimer
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent // <-- Раскомментировано
import android.view.View
import android.view.WindowManager
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.animation.Animation
import android.view.animation.AnimationUtils
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.constraintlayout.widget.ConstraintLayout // <-- Убедитесь, что R.id.root - это ConstraintLayout
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.core.view.setPadding
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.acepoker.R
import com.example.acepoker.admin.AcePokerDeviceAdmin
import com.example.acepoker.ui.ChipStackView
import com.example.acepoker.sync.*
import com.google.gson.Gson
import kotlin.math.min


@SuppressLint("ClickableViewAccessibility")
class MainActivity : AppCompatActivity(), PokerClient.Callbacks {

    // --- CONSTANTS ---
    private val MAX_SEATS = 7
    private val MY_VIEW_SEAT = 4 // <-- Используется для центрирования
    private val DEBUG_TAG = "POKER_DEBUG"
    private val LEFT_SIDE_SEATS = listOf(0, 5, 6)
    private val ACTION_DISPLAY_DURATION = 2000L // 2 секунды для показа действия

    // Camera permission constants
    private val CAMERA_PERMISSION = Manifest.permission.CAMERA
    private val CAMERA_REQUEST_CODE = 100
    
    // Kiosk security flag
    private var isExitingApp = false  // true when user entered correct PIN
    private var isLockTaskActive = false  // true when Lock Task Mode is active
    private var devicePolicyManager: DevicePolicyManager? = null
    private var adminComponentName: ComponentName? = null

    // --- КОНСТАНТЫ ДЛЯ ФИШЕК ---
    private val chipDrawables = mapOf(
        5000 to R.drawable.chip_5000,
        1000 to R.drawable.chip_1000,
        500 to R.drawable.chip_500,
        100 to R.drawable.chip_100,
        25 to R.drawable.chip_25
    )
    private val chipDenominations = listOf(5000, 1000, 500, 100, 25)
    private val CHIP_STACK_OVERLAP_DP = 12f
    // --- НОВЫЕ КОНСТАНТЫ ДЛЯ ФИШЕК СТАВКИ ---
    private val BET_CHIP_SIZE_DP = 30f // Размер фишек ставки (в dp)
    private val BET_CHIP_OVERLAP_DP = 15f // Перекрытие фишек ставки (в dp)
    private val MAX_BET_CHIPS_TO_SHOW = 8 // Макс. фишек ставки для показа
    // ----------------------------------------


    // (остальные переменные)
    private lateinit var rootLayout: ConstraintLayout
    private lateinit var tvTitle: TextView
    private lateinit var tvPot: TextView
    private lateinit var tvBlinds: TextView
    private lateinit var btnLeave: Button
    private val seatViews = arrayOfNulls<View>(7)
    private val holeA = arrayOfNulls<ImageView>(7)
    private val holeB = arrayOfNulls<ImageView>(7)
    private lateinit var pocketContainer: View
    private lateinit var ivPocketA: View
    private lateinit var ivPocketB: View
    private lateinit var ivPocketA_image: ImageView
    private lateinit var ivPocketB_image: ImageView
    private lateinit var communityContainer: View
    private val communityCardViews = arrayOfNulls<ImageView>(5)
    private val communityCardContainers = arrayOfNulls<View>(5)
    private var tvCombinationName: TextView? = null
    private lateinit var ivActionBlock: View
    private lateinit var btnAction: View
    private lateinit var tvActionLabel: TextView
    private lateinit var tvBetAmountDisplay: TextView  // Shows current bet/raise amount in action panel
    private lateinit var callChipsView: ChipStackView  // Shows chips for call amount
    private lateinit var imgTableBackground: ImageView  // Table background for style selection
    private lateinit var btnAdd: Button
    private lateinit var btnAddStack: Button
    private lateinit var btnTip: Button
    private lateinit var btn2x: Button
    private lateinit var btn3x: Button
    private lateinit var btn5x: Button
    private lateinit var btnPlus: Button
    private lateinit var btnMinus: Button
    private lateinit var btnFold: View
    private lateinit var btnCallCheck: View
    private lateinit var btnRaise: View
    private var isRaiseMode = false
    private var client: PokerClient? = null
    private var mySeat: Int = -1
    private var myName: String? = null
    private var lastState: NetState? = null
    private var lastAnimatedStageTransition: String? = null  // Prevents duplicate chip animations
    private val gson = Gson()
    private var pocketShown = false // <-- Остается для логики flipCard
    private var initialARotation = 0f
    private var initialATranslationX = 0f
    private var initialATranslationY = 0f
    private var initialBRotation = 0f
    private var initialBTranslationX = 0f
    private var initialBTranslationY = 0f
    private var playerTimer: CountDownTimer? = null
    private var pulseAnimation: Animation? = null

    private var areLeftOffsetsStored = false
    private var areRightOffsetsStored = false
    private var relativeAX_Left = 0f; private var relativeAY_Left = 0f
    private var relativeBX_Left = 0f; private var relativeBY_Left = 0f
    private var relativeAX_Right = 0f; private var relativeAY_Right = 0f
    private var relativeBX_Right = 0f; private var relativeBY_Right = 0f

    // --- ПЕРЕМЕННЫЕ ДЛЯ СЛАЙДЕРА СТАВКИ ---
    private lateinit var raiseContainer: View
    private lateinit var raiseSlider: SeekBar
    private lateinit var chipStackContainer: FrameLayout
    private lateinit var raiseAmountText: TextView
    private var isRaiseSliderVisible = false
    private var minBetAmount = 50
    private var maxBetAmount = 1000
    private var minRaiseAmount = 100
    private var currentRaiseAmount = 0
    // ----------------------------------------

    // --- ПЕРЕМЕННАЯ ДЛЯ ОТОБРАЖЕНИЯ ДЕЙСТВИЙ И ФИШЕК СТАВОК ---
    private val stackRevertRunnables = mutableMapOf<TextView, Runnable>()
    private val currentBetChipViews = mutableMapOf<Int, MutableList<View>>() // Ключ = viewSeat
    private val betChipContainers = arrayOfNulls<View>(7) // betChip1-7 containers
    private var potChipsTarget: View? = null // anchor for chip animation to pot
    private var previousStage: String? = null // для определения смены stage
    // ----------------------------------------

    // --- НОВАЯ ПЕРЕМЕННАЯ ДЛЯ ХРАНЕНИЯ МЕСТА ДИЛЕРА ---
    private var currentDealerSeat: Int = -1
    // ---------------------------------------------
    
    // --- ПЕРЕМЕННЫЕ ДЛЯ АНИМАЦИИ КАРТ ---
    private var lastShownBoardSize = 0  // Для анимации переворота community cards
    private var dealAnimationInProgress = false  // Для анимации раздачи
    // ---------------------------------------------
    
    // --- USB QR SCANNER VARIABLES ---
    private lateinit var cameraContainer: View
    private lateinit var cameraPreview: android.view.TextureView
    private lateinit var tvScanningOverlay: TextView
    private var usbScannerController: com.example.acepoker.usb.USBScannerController? = null
    
    // --- WINNER OVERLAY (показ комбинации победителя при SHOWDOWN) ---
    private lateinit var winnerOverlay: View
    private lateinit var tvWinnerTitle: TextView
    private lateinit var tvWinnerName: TextView
    private lateinit var tvWinnerCombination: TextView
    private lateinit var tvWinnerAmount: TextView
    // ------------------------------------------------------------------
    private var usbCameraService: com.example.acepoker.usb.USBCameraService? = null
    private var networkSwitcher: com.example.acepoker.network.NetworkSwitcher? = null
    private val detectedPocket = mutableListOf<com.example.acepoker.game.GCard>()
    private var shouldScan = false
    private var lastScannedStage: String? = null  // Stage когда были отсканированы карты
    private var currentHandId: String? = null  // КРИТИЧНО: Для определения новой раздачи по handId
    // ---------------------------------------------
    
    // --- SWIPE BLOCKER ---
    private lateinit var swipeBlocker: View
    // ---------------------
    
    // KIOSK MODE УДАЛЕН - все переменные и функции убраны

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Log.d(DEBUG_TAG, "--- MainActivity.kt ЗАПУЩЕНА (ВЕРСИЯ БЕЗ КАМЕРЫ, ИСПРАВЛЕНА ОШИBKА ДИЛЕРА) ---")
        setContentView(R.layout.activity_main)
        
        Log.d(DEBUG_TAG, "✅ MainActivity started - KIOSK MODE DISABLED")

        try { rootLayout = findViewById(R.id.root) }
        catch (e: ClassCastException) { Log.e(DEBUG_TAG, "ОШИКА: R.id.root должен быть ConstraintLayout!", e); finish(); return }

        bindViews() // Инициализация переменных View

        // Установка начальной видимости DOPO bindViews()
        pocketContainer.visibility = View.GONE
        communityContainer.visibility = View.INVISIBLE

        // ===== REQUEST CAMERA PERMISSION =====
        requestCameraPermission()
        // =====================================

        setupListeners()
        storeInitialCardPositions()
        setupActionBlock() // <-- Вызываем настройку анимации
        setupBadgeClickListeners() // <-- Клик на бейдж для выбора стиля
        applyBadgeStyleToMyBadge() // <-- Применяем сохранённый стиль
        setupTableClickListener() // <-- Долгое нажатие на стол для выбора стиля
        applyTableStyle() // <-- Применяем сохранённый стиль стола
        
        // Setup kiosk security (prevent exit via Home/Recent Apps)
        setupKioskSecurity()
        
        // Initialize USB Camera Service
        usbCameraService = com.example.acepoker.usb.USBCameraService(this)
        
        // Initialize Network Switcher для автоматического переключения WiFi → LAN
        networkSwitcher = com.example.acepoker.network.NetworkSwitcher(this)
        
        // Initialize USB QR scanner
        cameraContainer.visibility = View.GONE
        usbScannerController = com.example.acepoker.usb.USBScannerController(
            context = this,
            lifecycleOwner = this,
            textureView = cameraPreview,
            listener = object : com.example.acepoker.usb.USBScannerController.Listener {
                override fun onCardScanned(card: com.example.acepoker.game.GCard, totalScanned: Int) {
                    runOnUiThread {
                        // ВАЖНО: Не используем этот callback! Используем только onCardsDetected
                        // Этот callback может сработать МЕЖДУ clear() и новой раздачей (race condition)
                        Log.d(DEBUG_TAG, "📷 Background scan: карта $totalScanned/2 отсканирована: ${card.short()} (игнорируем, ждём onCardsDetected)")
                    }
                }
                
                override fun onCardsDetected(cards: List<com.example.acepoker.game.GCard>) {
                    runOnUiThread {
                        if (cards.size >= 2) {
                            // Update detectedPocket state
                            detectedPocket.clear()
                            detectedPocket.addAll(cards.take(2))
                            shouldScan = false
                            // НЕ сохраняем stage здесь! Сохраним в safeUiUpdate после обновления state
                            
                            // СКРЫВАЕМ "SCANNING..." и камеру - сканирование завершено
                            tvScanningOverlay.visibility = View.GONE
                            cameraContainer.visibility = View.GONE
                            
                            Log.d(DEBUG_TAG, "✅ Background scan: обе карты ${cards[0].short()}, ${cards[1].short()}")
                            
                            // ОТПРАВЛЯЕМ ОТСКАНИРОВАННЫЕ КАРТЫ НА СЕРВЕР
                            // Сервер сохранит их и передаст всем при SHOWDOWN
                            val cardCodes = cards.take(2).map { it.short() }
                            client?.sendScannedCards(cardCodes)
                            Log.d(DEBUG_TAG, "📤 Отправлены карты на сервер: $cardCodes")
                            
                            // КРИТИЧНО: Показываем РУБАШКИ в pocketContainer
                            // Игрок сможет открыть карты через touch-and-hold
                            ivPocketA_image.setImageResource(R.drawable.card_back)
                            ivPocketA_image.visibility = View.VISIBLE
                            ivPocketB_image.setImageResource(R.drawable.card_back)
                            ivPocketB_image.visibility = View.VISIBLE
                            pocketContainer.visibility = View.VISIBLE
                            pocketShown = false  // false = РУБАШКИ (можно открыть через hold)
                            
                            // 🔍 ОТЛАДКА ВИДИМОСТИ КАРТ
                            Log.d(DEBUG_TAG, "🃏 POCKET UI DEBUG:")
                            Log.d(DEBUG_TAG, "   pocketContainer.visibility = ${if (pocketContainer.visibility == View.VISIBLE) "VISIBLE" else if (pocketContainer.visibility == View.GONE) "GONE" else "INVISIBLE"}")
                            Log.d(DEBUG_TAG, "   pocketContainer size = ${pocketContainer.width}x${pocketContainer.height}")
                            Log.d(DEBUG_TAG, "   ivPocketA.visibility = ${if (ivPocketA.visibility == View.VISIBLE) "VISIBLE" else if (ivPocketA.visibility == View.GONE) "GONE" else "INVISIBLE"}")
                            Log.d(DEBUG_TAG, "   ivPocketA size = ${ivPocketA.width}x${ivPocketA.height}, pos = (${ivPocketA.x}, ${ivPocketA.y})")
                            Log.d(DEBUG_TAG, "   ivPocketB.visibility = ${if (ivPocketB.visibility == View.VISIBLE) "VISIBLE" else if (ivPocketB.visibility == View.GONE) "GONE" else "INVISIBLE"}")
                            Log.d(DEBUG_TAG, "   ivPocketB size = ${ivPocketB.width}x${ivPocketB.height}, pos = (${ivPocketB.x}, ${ivPocketB.y})")
                            Log.d(DEBUG_TAG, "   ivPocketA_image.visibility = ${if (ivPocketA_image.visibility == View.VISIBLE) "VISIBLE" else if (ivPocketA_image.visibility == View.GONE) "GONE" else "INVISIBLE"}")
                            Log.d(DEBUG_TAG, "   ivPocketB_image.visibility = ${if (ivPocketB_image.visibility == View.VISIBLE) "VISIBLE" else if (ivPocketB_image.visibility == View.GONE) "GONE" else "INVISIBLE"}")
                            
                            // Обновляем badge игрока - показываем отсканированные карты
                            val currentPlayers = lastState?.players ?: emptyList()
                            val isHandInProgress = lastState?.stage != "WAITING" && !lastState?.stage.isNullOrBlank()
                            updatePlayerHoleCards(currentPlayers, isHandInProgress)
                            
                            // ВАЖНО: Вызываем safeUiUpdate чтобы таймер запустился через правильную логику
                            // (updatePlayerBadges проверит все условия и запустит таймер если нужно)
                            lastState?.let { safeUiUpdate(it, lastState) }
                        }
                    }
                }
                
                override fun onCameraReady() {
                    // Камера работает в background - не показываем уведомления
                    Log.d(DEBUG_TAG, "✅ Камера РЕАЛЬНО включена (background mode)")
                }
                
                override fun onError(error: String) {
                    runOnUiThread {
                        Toast.makeText(this@MainActivity, error, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
        
        // 🔧 НАСТРОЙКА ROTATION ДЛЯ USB КАМЕРЫ
        // Попробуйте разные значения: 0, 90, 180, 270
        // Если QR коды не сканируются, измените значение и перезапустите приложение
        usbScannerController?.cameraRotation = 90  // Поменял на 90 для USB камер (часто требуется)

        client = ConnectionHolder.getClient()
        client?.callbacks = this

        if (savedInstanceState == null) {
            mySeat = intent.getIntExtra("MY_SEAT", -1)
            val initialStateJson = intent.getStringExtra("INITIAL_STATE")
            if (initialStateJson != null) {
                try {
                    val initialState = gson.fromJson(initialStateJson, NetState::class.java)
                    lastState = initialState
                    // currentDealerSeat = initialState.dealerSeat ?: -1
                    runOnUiThread { safeUiUpdate(initialState, null) }
                } catch (e: Exception) {
                    Log.e(DEBUG_TAG, "Failed to parse initial state", e)
                    Toast.makeText(this, "Error parsing table state. Returning.", Toast.LENGTH_LONG).show()
                    goToSignUp()
                }
            }
        }
        
        // 🔒 ENABLE IMMERSIVE MODE (Hide system UI, request password to exit)
        setupImmersiveMode()
        Log.d(DEBUG_TAG, "🔒 Immersive mode enabled - Password required to exit")
    } // Конец onCreate

    // =================== Callbacks ===================
    override fun onTableState(newState: NetState) { processStateUpdate(newState) }
    override fun onHoleCards(msg: HoleCards) {
        val currentState = lastState ?: return
        
        // КРИТИЧНО: Проверяем изменение handId - это ГАРАНТИРОВАННЫЙ признак новой раздачи!
        val isNewHand = currentHandId != null && currentHandId != msg.handId
        if (isNewHand) {
            Log.d(DEBUG_TAG, "🆕 НОВЫЙ HAND ID ОБНАРУЖЕН: ${currentHandId} → ${msg.handId}")
            Log.d(DEBUG_TAG, "🔄 ПРИНУДИТЕЛЬНЫЙ СБРОС КАМЕРЫ ПО HANDID!")
            
            // Сбрасываем камеру
            usbScannerController?.reset()
            
            // Очищаем старые карты
            detectedPocket.clear()
            lastScannedStage = null
            shouldScan = false
            pocketShown = false
        }
        
        // Обновляем текущий handId
        currentHandId = msg.handId
        Log.d(DEBUG_TAG, "📋 Current handId: $currentHandId")
        
        processStateUpdate(currentState, newHoleCards = msg.cards)
    }
    override fun onJoinApproved(seat: Int, state: NetState) {
        mySeat = seat
        myName = state.players.firstOrNull { it.seat == seat }?.name
        lastState = state
        
        // 🔄 АВТОМАТИЧЕСКОЕ ПЕРЕКЛЮЧЕНИЕ WiFi → LAN после подтверждения от дилера
        runOnUiThread {
            networkSwitcher?.let { switcher ->
                val currentNetwork = switcher.getCurrentNetworkType()
                Log.d(DEBUG_TAG, "📡 Текущая сеть: $currentNetwork")
                
                if (currentNetwork == "WiFi") {
                    Log.d(DEBUG_TAG, "🔄 Попытка переключения WiFi → LAN (современный подход)...")
                    
                    // Используем новый API с callbacks
                    switcher.switchToLAN(
                        onSuccess = {
                            runOnUiThread {
                                Toast.makeText(
                                    this,
                                    "✅ Переключено на LAN. WiFi остается как fallback.",
                                    Toast.LENGTH_LONG
                                ).show()
                                Log.d(DEBUG_TAG, "✅ Процесс привязан к LAN. WebSocket автоматически переключен.")
                            }
                        },
                        onFailure = { error ->
                            runOnUiThread {
                                Toast.makeText(
                                    this,
                                    "⚠️ LAN недоступен: $error. Продолжаем на WiFi.",
                                    Toast.LENGTH_LONG
                                ).show()
                                Log.w(DEBUG_TAG, "⚠️ Переключение не удалось: $error")
                            }
                        }
                    )
                } else if (currentNetwork == "LAN/Ethernet") {
                    Log.d(DEBUG_TAG, "✅ Уже подключен к LAN")
                    Toast.makeText(
                        this,
                        "✅ Подключено через LAN",
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    Log.d(DEBUG_TAG, "ℹ️ Текущая сеть: $currentNetwork (не WiFi и не LAN)")
                }
            }
            
            safeUiUpdate(state, null)
        }
    }
    private fun processStateUpdate(newState: NetState, newHoleCards: List<String>? = null) {
        myName?.let { name ->
            val foundSeat = newState.players.firstOrNull { it.name == name }?.seat
            if (foundSeat != null && foundSeat != mySeat) { mySeat = foundSeat }
        }

        if (newState.stage == "WAITING" || newState.stage.isNullOrBlank()) {
            val waitingPlayers = newState.players.map { it.copy(cards = emptyList(), bet = 0) }
            val finalState = newState.copy(players = waitingPlayers, board = emptyList(), pot = 0)
            val oldState = lastState; lastState = finalState
            runOnUiThread { 
                clearAllBetChips()  // Принудительно очищаем все фишки ставок в режиме WAITING
                safeUiUpdate(finalState, oldState) 
            }
            return
        }

        // КРИТИЧНО: Определяем началась ли НОВАЯ рука (stage изменился на новый или dealer сменился)
        val isNewHandStarting = (lastState?.stage == "WAITING" || lastState?.stage.isNullOrBlank()) && 
                                 (newState.stage != "WAITING" && !newState.stage.isNullOrBlank())
        
        val oldBySeat = lastState?.players?.associateBy { it.seat } ?: emptyMap()
        
        // ИСПРАВЛЕНИЕ: НЕ сохраняем старые карты при новой раздаче!
        val myCardsToPreserve: List<String> = when {
            newHoleCards != null -> newHoleCards  // Новые карты от сервера
            isNewHandStarting -> emptyList()  // НОВАЯ РУКА - очищаем старые карты!
            else -> oldBySeat[mySeat]?.cards ?: newState.players.firstOrNull { it.seat == mySeat }?.cards ?: emptyList()
        }
        val mergedPlayers = newState.players.map { newP ->
            val oldP = oldBySeat[newP.seat]
            val cards = when {
                newP.seat == mySeat && newHoleCards != null -> newHoleCards
                newP.seat == mySeat && !myCardsToPreserve.isNullOrEmpty() -> myCardsToPreserve
                !newP.cards.isNullOrEmpty() -> newP.cards
                oldP != null && oldP.cards.isNotEmpty() -> oldP.cards // Сохраняем карты других игроков из старого состояния
                else -> emptyList()
            }
            newP.copy(cards = cards, folded = newP.folded, bet = newP.bet, stack = newP.stack)
        }.sortedBy { it.seat }
        val finalState = newState.copy(players = mergedPlayers)
        val oldState = lastState; lastState = finalState
        runOnUiThread { safeUiUpdate(finalState, oldState) }
    }


    // =================================================================
    // === ФУНКЦИЯ safeUiUpdate (Версия БЕЗ камеры) ===
    // =================================================================
    private fun safeUiUpdate(state: NetState, oldState: NetState?) { // Принимаем oldState
        val haveMySeat = mySeat != -1
        val isHandInProgress = state.stage != "WAITING" && !state.stage.isNullOrBlank()
        val wasHandInProgress = oldState?.stage != "WAITING" && !oldState?.stage.isNullOrBlank()
        val isNewHandStarting = isHandInProgress && !wasHandInProgress
        val roundJustEnded = isHandInProgress && state.activeSeat == -1 && oldState?.activeSeat != -1
        val handJustEnded = !isHandInProgress && wasHandInProgress
        
        // ДОПОЛНИТЕЛЬНАЯ ПРОВЕРКА: Переход В PREFLOP = НОВАЯ РАЗДАЧА!
        val isPreflopStart = state.stage == "PREFLOP" && oldState?.stage != "PREFLOP"
        
        Log.d(DEBUG_TAG, "📊 STATE CHECK: stage=${state.stage}, oldStage=${oldState?.stage}, " +
            "isNewHandStarting=$isNewHandStarting, isPreflopStart=$isPreflopStart, handJustEnded=$handJustEnded")

        // КРИТИЧНО: БЕЗУСЛОВНО сбрасываем карты и stage при ЛЮБОЙ новой руке или окончании руки
        // Это гарантирует что старые карты НЕ будут считаться актуальными
        if (handJustEnded) {
            // КРИТИЧНО: Сбрасываем камеру ПЕРЕД очисткой detectedPocket!
            // Это гарантирует что isResultSent=false и камера готова к новому сканированию
            usbScannerController?.reset()
            Log.d(DEBUG_TAG, "🔄 КАМЕРА СБРОШЕНА (handJustEnded) - isResultSent теперь false")
            
            // 🏆 АНИМАЦИЯ ФИШЕК К ПОБЕДИТЕЛЮ: Определяем победителя по изменению стека
            if (oldState != null) {
                animatePotToWinner(state, oldState)
            }
            
            detectedPocket.clear()
            lastScannedStage = null
            shouldScan = false
            pocketShown = false
            Log.d(DEBUG_TAG, "🔄 СБРОС КАРТ И STAGE: handJustEnded=$handJustEnded")
        } else if (isNewHandStarting || isPreflopStart) {
            // КРИТИЧНО: Сбрасываем камеру ПЕРЕД началом новой раздачи!
            // Это гарантирует что isResultSent=false и камера готова к сканированию
            usbScannerController?.reset()
            Log.d(DEBUG_TAG, "🔄 КАМЕРА СБРОШЕНА (isNewHandStarting=$isNewHandStarting, isPreflopStart=$isPreflopStart) - isResultSent теперь false")
            
            // При начале новой раздачи НЕ очищаем detectedPocket если камера уже начала сканирование
            // НО если это вторая+ раздача, мы должны очистить старые карты
            if (detectedPocket.isNotEmpty()) {
                Log.d(DEBUG_TAG, "🔄 Очищаем старые карты из detectedPocket: ${detectedPocket.size} cards")
                detectedPocket.clear()
            }
            
            lastScannedStage = null
            shouldScan = false
            pocketShown = false
            Log.d(DEBUG_TAG, "🔄 НОВАЯ РАЗДАЧА: isNewHandStarting=$isNewHandStarting, isPreflopStart=$isPreflopStart")
        }
        
        // Управление видимостью кнопок ADD STACK и TIP
        if (!isHandInProgress) {
            // Между раздачами (stage=WAITING) - показываем кнопки
            btnAddStack.visibility = View.VISIBLE
            btnTip.visibility = View.VISIBLE
        } else {
            // Во время раздачи - скрываем кнопки
            btnAddStack.visibility = View.GONE
            btnTip.visibility = View.GONE
        }
        
        // ВАЖНО: Если карты отсканированы НО stage ещё не установлен - устанавливаем ТЕКУЩИЙ stage
        // Это гарантирует что lastScannedStage соответствует АКТУАЛЬНОЙ раздаче
        if (detectedPocket.size >= 2 && lastScannedStage == null && isHandInProgress) {
            lastScannedStage = state.stage
            Log.d(DEBUG_TAG, "✅ Stage установлен после сканирования: ${lastScannedStage}")
        }

        if (isNewHandStarting || isPreflopStart) { 
            clearAllBetChips()
            lastAnimatedStageTransition = null  // Reset for new hand
        }
        
        // 🎰 АНИМАЦИЯ ФИШЕК К ПОТУ: При смене stage (раунд ставок закончился)
        val stageChanged = state.stage != null && oldState?.stage != null && state.stage != oldState?.stage
        val isStreetTransition = stageChanged && 
            (oldState?.stage in listOf("PREFLOP", "FLOP", "TURN", "RIVER")) &&
            (state.stage in listOf("FLOP", "TURN", "RIVER", "SHOWDOWN"))
        
        // 🏆 SHOWDOWN: Логируем когда наступает SHOWDOWN
        if (state.stage == "SHOWDOWN" && oldState?.stage != "SHOWDOWN") {
            Log.i(DEBUG_TAG, "🏆🏆🏆 SHOWDOWN НАЧАЛСЯ! 🏆🏆🏆")
            Log.i(DEBUG_TAG, "🃏 Мои карты (detectedPocket): ${detectedPocket.map { it.short() }}")
            for (p in state.players) {
                Log.i(DEBUG_TAG, "🃏 Игрок ${p.name} (seat ${p.seat}): cards=${p.cards}, folded=${p.folded}")
            }
            // Показываем overlay с победителем и его комбинацией
            showWinnerOverlay(state)
        }
        
        // Скрываем overlay победителя при переходе от SHOWDOWN к WAITING
        if (state.stage == "WAITING" && oldState?.stage == "SHOWDOWN") {
            hideWinnerOverlay()
        }
        
        // Guard против повторных анимаций для того же перехода
        val transitionKey = "${oldState?.stage}->${state.stage}"
        if (isStreetTransition && lastAnimatedStageTransition != transitionKey) {
            lastAnimatedStageTransition = transitionKey
            Log.d(DEBUG_TAG, "🎰 Смена улицы: ${oldState?.stage} → ${state.stage} - фишки остаются на месте!")
            // НЕ анимируем фишки к поту - они остаются перед игроками до конца раздачи
        }

        tvPot.text = "Pot: ${state.pot}"
        
        // Обновляем tvTitle с актуальными данными
        val activeName = if (state.activeSeat >= 0) {
            state.players.find { it.seat == state.activeSeat }?.name ?: "—"
        } else "—"
        tvTitle.text = "Pot: ${state.pot} | Bet: ${state.toCall} | Turn: $activeName"

        updatePlayerBadges(state.players, state.activeSeat, oldState)
        updateCommunityCards(state)

        if (!haveMySeat) { hideAllHoleCards(); pocketContainer.visibility = View.GONE; return }

        val me = state.players.find { it.seat == mySeat }
        
        // =========================================================
        // QR SCANNER LOGIC - КАРТЫ ТОЛЬКО ИЗ QR СКАНИРОВАНИЯ!
        // =========================================================
        // КРИТИЧНО: Если карты УЖЕ отсканированы - НЕ запускаем камеру снова!
        val cardsAlreadyScanned = detectedPocket.size >= 2
        if (cardsAlreadyScanned && (isNewHandStarting || isPreflopStart)) {
            Log.d(DEBUG_TAG, "⏭️ ПРОПУСКАЕМ запуск камеры - карты УЖЕ отсканированы: ${detectedPocket.map { it.short() }}")
        }
        if ((isNewHandStarting || isPreflopStart) && me != null && !me.folded && !cardsAlreadyScanned) {
            // Начинается новая рука - запуск камеры для сканирования
            // detectedPocket, lastScannedStage, pocketShown, shouldScan уже сброшены в начале safeUiUpdate
            Log.d(DEBUG_TAG, "🎬 START HAND - запуск камеры для сканирования (isNewHandStarting=$isNewHandStarting, isPreflopStart=$isPreflopStart)")
            
            try {
                
                // Скрываем карты (они появятся ТОЛЬКО после сканирования)
                pocketContainer.visibility = View.GONE
                cameraContainer.visibility = View.GONE
                
                // Сброс позиций анимации и изображений
                hidePocketFan()
                ivPocketA.animate().cancel(); ivPocketB.animate().cancel()
                // ИСПРАВЛЕНО: Используем translationX/Y чтобы сбросить ТОЛЬКО анимационные смещения
                // НЕ трогаем x/y - они перезаписывают layout margins!
                ivPocketA.translationX = 0f; ivPocketA.translationY = 0f
                ivPocketB.translationX = 0f; ivPocketB.translationY = 0f
                ivPocketA_image.setImageDrawable(null)
                ivPocketA_image.visibility = View.INVISIBLE
                ivPocketB_image.setImageDrawable(null)
                ivPocketB_image.visibility = View.INVISIBLE
                
                // ПРОВЕРКА: Есть ли USB камера?
                val hasUSBCamera = usbCameraService?.hasUSBCamera() ?: false
                Log.d(DEBUG_TAG, "========================================")
                Log.d(DEBUG_TAG, "📷 ДИАГНОСТИКА USB КАМЕРЫ:")
                Log.d(DEBUG_TAG, "   usbCameraService=$usbCameraService")
                Log.d(DEBUG_TAG, "   hasUSBCamera=$hasUSBCamera")
                Log.d(DEBUG_TAG, "   usbScannerController=$usbScannerController")
                Log.d(DEBUG_TAG, "   cameraContainer.visibility=${if(cameraContainer.visibility == View.VISIBLE) "VISIBLE" else "GONE"}")
                Log.d(DEBUG_TAG, "   cameraPreview.isAvailable=${cameraPreview.isAvailable}")
                Log.d(DEBUG_TAG, "========================================")
                
                // ТЕСТ: Пропускаем проверку hasUSBCamera - всегда пытаемся запустить
                Log.d(DEBUG_TAG, "✅ Попытка запуска USB камеры (ТЕСТ БЕЗ ПРОВЕРКИ)")
                
                // КРИТИЧНО: Полный перезапуск камеры!
                if (shouldScan) {
                    usbScannerController?.stopPreview()
                    Log.d(DEBUG_TAG, "   ⏹️ Камера была активна - остановлена")
                }
                
                // ПРИМЕЧАНИЕ: reset() УЖЕ вызван в начале safeUiUpdate (handJustEnded или isNewHandStarting)
                // Не нужно вызывать дважды!
                
                // Запуск камеры: показываем только надпись SCANNING, камера работает в background
                shouldScan = true
                tvScanningOverlay.visibility = View.VISIBLE  // ← Показываем "SCANNING..."
                cameraContainer.visibility = View.VISIBLE    // ← VISIBLE нужен для TextureView!
                cameraContainer.alpha = 0f                   // ← alpha=0 скрывает preview но камера работает
                
                Log.d(DEBUG_TAG, "   📺 Камера VISIBLE с alpha=0 (preview скрыт, но TextureView работает)")
                
                // КРИТИЧНО! Дожидаемся когда cameraContainer получит реальные размеры после layout
                cameraContainer.viewTreeObserver.addOnGlobalLayoutListener(object : android.view.ViewTreeObserver.OnGlobalLayoutListener {
                    override fun onGlobalLayout() {
                        // Удаляем listener чтобы вызвался только один раз
                        cameraContainer.viewTreeObserver.removeOnGlobalLayoutListener(this)
                        
                        if (cameraContainer.width > 0 && cameraContainer.height > 0) {
                            Log.d(DEBUG_TAG, "   ✅ Layout готов! cameraContainer size: ${cameraContainer.width}x${cameraContainer.height}")
                            Log.d(DEBUG_TAG, "   ▶️ USB камера запускается (ждём onCameraReady)...")
                            usbScannerController?.start()
                            Toast.makeText(this@MainActivity, "🎬 Запуск камеры...", Toast.LENGTH_SHORT).show()
                        } else {
                            Log.e(DEBUG_TAG, "   ❌ Layout прошел, но размер все еще 0x0!")
                            Toast.makeText(this@MainActivity, "❌ Камера: контейнер 0x0", Toast.LENGTH_LONG).show()
                        }
                    }
                })
            } catch (e: Exception) {
                Log.e(DEBUG_TAG, "❌ ОШИБКА: ${e.message}", e)
                Toast.makeText(this, "❌ ОШИБКА: ${e.message}", Toast.LENGTH_LONG).show()
            }
            
        } else if (isHandInProgress && me != null && !me.folded) {
            // Рука в процессе - управляем видимостью на основе detectedPocket
            
            if (detectedPocket.size >= 2) {
                // ✅ ОБЕ КАРТЫ ОТСКАНИРОВАНЫ - показываем РУБАШКИ и скрываем камеру
                shouldScan = false
                cameraContainer.visibility = View.GONE
                pocketContainer.visibility = View.VISIBLE
                pocketShown = false  // false = РУБАШКИ (не открытые карты!)
                updatePocketImages()
                Log.d(DEBUG_TAG, "✅ Обе карты отсканированы - показываем РУБАШКИ, скрываем камеру")
                
            } else if (detectedPocket.size == 1) {
                // ✅ ОДНА КАРТА - продолжаем сканирование (показываем только SCANNING...)
                shouldScan = true
                tvScanningOverlay.visibility = View.VISIBLE  // ← Продолжаем показывать "SCANNING..."
                cameraContainer.visibility = View.VISIBLE    // ← VISIBLE для TextureView
                cameraContainer.alpha = 0f                   // ← alpha=0 скрывает preview
                pocketContainer.visibility = View.GONE  // Прячем пока обе не отсканированы
                Log.d(DEBUG_TAG, "📷 Одна карта отсканирована - ждём вторую")
                
            } else {
                // ⏳ НЕТ ОТСКАНИРОВАННЫХ КАРТ - камера работает в background
                cameraContainer.visibility = View.VISIBLE    // ← VISIBLE для TextureView
                cameraContainer.alpha = 0f                   // ← alpha=0 скрывает preview
                pocketContainer.visibility = View.GONE
                Log.d(DEBUG_TAG, "⏳ Сканирование в background...")
            }
            
        } else {
            // Рука закончилась ИЛИ игрок сфолдил
            if (shouldScan || detectedPocket.isNotEmpty()) {
                // Сканирование активно или карты есть - НЕ скрываем
                Log.d(DEBUG_TAG, "⏸️ Рука закончена но карты/камера остаются (shouldScan=$shouldScan, cards=${detectedPocket.size})")
            } else {
                // Полная очистка
                shouldScan = false
                pocketContainer.visibility = View.GONE
                cameraContainer.visibility = View.GONE
                usbScannerController?.stopPreview()
                Log.d(DEBUG_TAG, "📴 Камера остановлена, карты скрыты")
            }
        }


        // --- OnClickListener удален отсюда ---


        // ===============================================
        // --- ИСПРАВЛЕНИЕ: (Шаг 4) ---
        // ===============================================
        // Вызываем 'animate' или 'update' в зависимости от состояния
        if (isNewHandStarting || isPreflopStart) {
            animateDealHoleCards(state.players)
        } else {
            updatePlayerHoleCards(state.players, isHandInProgress)
        }
        // =================== КОНЕЦ ИСПРАВЛЕНИЯ ===================


        if (isHandInProgress && me != null && !me.folded) {
            val myBet = me.bet
            
            if (state.activeSeat == mySeat) {
                val callAmount = (state.toCall - myBet).coerceAtLeast(0)
                
                val serverMinRaise = state.minRaise.takeIf { it > 0 } ?: (state.toCall + 50)
                minRaiseAmount = serverMinRaise.coerceAtLeast(callAmount + 1)
                
                minBetAmount = callAmount
                maxBetAmount = (me.stack + myBet).coerceAtLeast(minRaiseAmount.coerceAtLeast(1))
                
                currentRaiseAmount = minBetAmount
                raiseSlider.progress = 0
                isRaiseMode = false
                raiseContainer.visibility = View.GONE
                
                updateRaiseAmount(currentRaiseAmount)
                
                // Update call chips display
                callChipsView.setAmount(callAmount)
                
                ivActionBlock.visibility = View.VISIBLE
                Log.d(DEBUG_TAG, "Action block: call=$callAmount, minRaise=$minRaiseAmount, max=$maxBetAmount, stack=${me.stack}")
            } else {
                ivActionBlock.visibility = View.GONE
            }

            // roundJustEnded - фишки остаются на месте, НЕ анимируем
        } else {
            ivActionBlock.visibility = View.GONE
            // handJustEnded - анимация к победителю будет запущена из showWinnerOverlay
        }
    }

    // =================== Other code (UI helpers etc.) ===================

    override fun onResume() {
        super.onResume()
        
        // КРИТИЧНО: Восстанавливаем immersive mode при возврате в приложение
        setupImmersiveMode()
        
        // Only start scanner if USB camera is connected and shouldScan is true
        if (shouldScan && usbCameraService?.hasUSBCamera() == true) {
            usbScannerController?.start()
        } else if (shouldScan && usbCameraService?.hasUSBCamera() == false) {
            // USB camera disconnected - reset scan state
            shouldScan = false
            cameraContainer.visibility = View.GONE
            Toast.makeText(this, "⚠️ USB камера отключена", Toast.LENGTH_SHORT).show()
        }
    }
    
    override fun onPause() {
        super.onPause()
        // НЕ останавливаем камеру во время активного сканирования (фоновая камера)
        // Останавливаем только если сканирование не нужно
        if (!shouldScan) {
            usbScannerController?.stopPreview()
        }
    }
    

    override fun onDestroy() {
        super.onDestroy()
        stopPlayerTimer()
        stackRevertRunnables.forEach { (_, runnable) -> rootLayout.removeCallbacks(runnable) }
        stackRevertRunnables.clear()
        clearAllBetChips()

        // --- ДОБАВЛЕНО: Чистим клиент при уничтожении Activity ---
        client?.callbacks = null
        client = null
        ConnectionHolder.clearClient()
        
        // Shutdown scanner
        usbScannerController?.shutdown()
        usbScannerController = null
        
        // Cleanup network switcher (освобождаем NetworkCallback)
        networkSwitcher?.cleanup()
        networkSwitcher = null
        // ---------------------------------------------------
    }

    private fun bindViews() {
        // ... (все тот же код bindViews, без изменений) ...
        rootLayout = findViewById(R.id.root)
        tvTitle = findViewById(R.id.tvTitle)
        tvPot = findViewById(R.id.tvPot)
        tvBlinds = findViewById(R.id.tvBlinds)
        btnLeave = findViewById(R.id.btnLeave)


        for (i in 0 until MAX_SEATS) {
            val seatId = resources.getIdentifier("seat${i + 1}", "id", packageName)
            if (seatId != 0) seatViews[i] = findViewById(seatId) else Log.e(DEBUG_TAG,"Seat view not found for index $i")
            val holeAId = resources.getIdentifier("hole${i + 1}_a", "id", packageName)
            if (holeAId != 0) holeA[i] = findViewById(holeAId) else Log.e(DEBUG_TAG,"Hole A view not found for index $i")
            val holeBId = resources.getIdentifier("hole${i + 1}_b", "id", packageName)
            if (holeBId != 0) holeB[i] = findViewById(holeBId) else Log.e(DEBUG_TAG,"Hole B view not found for index $i")
        }

        // ==========================================================
        // --- ИЗМЕНЕНИЕ: (Задача 1: Z-order) ---
        // Переносим все бэйджи (seatViews) на самый верхний слой (поверх карт).
        Log.d(DEBUG_TAG, "Вызов bringToFront() для всех seatViews...")
        for (i in 0 until MAX_SEATS) {
            seatViews[i]?.bringToFront()
        }
        // --- КОНЕЦ ИЗМЕНЕНИЯ ---
        // ==========================================================


        pocketContainer = findViewById(R.id.pocketContainer)
        ivPocketA = findViewById(R.id.ivPocketA)
        ivPocketB = findViewById(R.id.ivPocketB)
        ivPocketA_image = findViewById(R.id.ivPocketA_image)
        ivPocketB_image = findViewById(R.id.ivPocketB_image)
        communityContainer = findViewById(R.id.boardInclude)
        try {
            communityCardViews[0] = communityContainer.findViewById(R.id.ivFlop1)
            communityCardViews[1] = communityContainer.findViewById(R.id.ivFlop2)
            communityCardViews[2] = communityContainer.findViewById(R.id.ivFlop3)
            communityCardViews[3] = communityContainer.findViewById(R.id.ivTurn)
            communityCardViews[4] = communityContainer.findViewById(R.id.ivRiver)
            communityCardContainers[0] = communityContainer.findViewById(R.id.flop1Container)
            communityCardContainers[1] = communityContainer.findViewById(R.id.flop2Container)
            communityCardContainers[2] = communityContainer.findViewById(R.id.flop3Container)
            communityCardContainers[3] = communityContainer.findViewById(R.id.turnContainer)
            communityCardContainers[4] = communityContainer.findViewById(R.id.riverContainer)
            tvCombinationName = communityContainer.findViewById(R.id.tvCombinationName)
        } catch(e: Exception) {
            Log.e(DEBUG_TAG, "Error finding community card views in boardInclude!", e)
        }
        
        // Camera scanner views
        cameraContainer = findViewById(R.id.cameraContainer)
        cameraPreview = findViewById(R.id.cameraPreview)
        tvScanningOverlay = findViewById(R.id.tvScanningOverlay)
        
        // Winner overlay (показ комбинации победителя при SHOWDOWN)
        winnerOverlay = findViewById(R.id.winnerOverlay)
        tvWinnerTitle = findViewById(R.id.tvWinnerTitle)
        tvWinnerName = findViewById(R.id.tvWinnerName)
        tvWinnerCombination = findViewById(R.id.tvWinnerCombination)
        tvWinnerAmount = findViewById(R.id.tvWinnerAmount)
        
        imgTableBackground = findViewById(R.id.imgTableBackground)
        
        ivActionBlock = findViewById(R.id.ivActionBlock)
        ivActionBlock.elevation = 16 * resources.displayMetrics.density
        ivActionBlock.isClickable = true
        btnAction = findViewById(R.id.button_action)
        tvActionLabel = findViewById(R.id.tv_action_label)
        btnAdd = findViewById(R.id.btn_add)
        btnAddStack = findViewById(R.id.btnAddStack)
        btnTip = findViewById(R.id.btnTip)
        btn2x = findViewById(R.id.btn_2x)
        btn3x = findViewById(R.id.btn_3x)
        btn5x = findViewById(R.id.btn_5x)
        btnPlus = findViewById(R.id.btn_plus)
        btnMinus = findViewById(R.id.btn_minus)
        raiseContainer = findViewById(R.id.raiseContainer)
        raiseSlider = findViewById(R.id.raiseSlider)
        chipStackContainer = findViewById(R.id.chipStackContainer)
        raiseAmountText = findViewById(R.id.raiseAmountText)
        tvBetAmountDisplay = findViewById(R.id.tvBetAmount)  // Main bet display in action panel
        callChipsView = findViewById(R.id.callChipsView)  // Chips display for call amount
        btnFold = findViewById(R.id.btnFold)
        btnCallCheck = findViewById(R.id.btnCallCheck)
        btnRaise = findViewById(R.id.btnRaise)
        
        // Swipe blocker (invisible view at top)
        swipeBlocker = findViewById(R.id.swipeBlocker)
        
        // Bet chip containers (for player bets animation)
        // ПРЯМОЙ ПОИСК - betChip1-7 в корневом FrameLayout
        betChipContainers[0] = findViewById<View>(R.id.betChip1)
        betChipContainers[1] = findViewById<View>(R.id.betChip2)
        betChipContainers[2] = findViewById<View>(R.id.betChip3)
        betChipContainers[3] = findViewById<View>(R.id.betChip4)
        betChipContainers[4] = findViewById<View>(R.id.betChip5)
        betChipContainers[5] = findViewById<View>(R.id.betChip6)
        betChipContainers[6] = findViewById<View>(R.id.betChip7)
        for (i in 0 until 7) {
            Log.d(DEBUG_TAG, "💰 betChipContainers[$i] = ${if (betChipContainers[i] != null) "FOUND (${betChipContainers[i]?.javaClass?.simpleName})" else "NULL"}")
        }
        val seatsLayer = findViewById<androidx.constraintlayout.widget.ConstraintLayout>(R.id.seatsLayer)
        potChipsTarget = try { seatsLayer?.findViewById(R.id.potChipsTarget) ?: findViewById(R.id.potChipsTarget) } catch (e: Exception) { null }
        Log.d(DEBUG_TAG, "💰 Инициализация bet chips: ${betChipContainers.count { it != null }}/7 контейнеров найдено, potChipsTarget=${if (potChipsTarget != null) "OK" else "NULL"}")
        
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupListeners() {

        // ===============================================
        // --- SWIPE BLOCKER: Block notification panel swipe ---
        // ===============================================
        // ИСПРАВЛЕНИЕ: В режиме Device Owner swipeBlocker НЕ НУЖЕН!
        // Lock Task Mode уже блокирует notification panel на системном уровне.
        // swipeBlocker только мешает кнопкам LEAVE и ADD STACK.
        val isDeviceOwner = (getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager)
            ?.isDeviceOwnerApp(packageName) ?: false
        
        if (isDeviceOwner) {
            // Device Owner - отключаем swipeBlocker, Lock Task Mode уже блокирует свайпы
            swipeBlocker.visibility = View.GONE
            swipeBlocker.isClickable = false
            swipeBlocker.isFocusable = false
            Log.d(DEBUG_TAG, "🔓 Swipe blocker DISABLED - Device Owner Lock Task handles it")
        } else {
            // Не Device Owner - используем swipeBlocker для блокировки notification panel
            swipeBlocker.setOnTouchListener { _, event ->
                // Intercept ALL touch events at the top - block notification panel swipe
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        Log.d(DEBUG_TAG, "🚫 Swipe blocked - touch intercepted at top")
                        true // Consume the event - don't let it propagate
                    }
                    MotionEvent.ACTION_MOVE -> {
                        // Block swipe gesture
                        true
                    }
                    MotionEvent.ACTION_UP -> {
                        // Show subtle feedback (optional)
                        Toast.makeText(this, "🔒 Свайп заблокирован", Toast.LENGTH_SHORT).show()
                        true
                    }
                    else -> true
                }
            }
            Log.d(DEBUG_TAG, "🔒 Swipe blocker configured - notification panel swipe blocked")
        }
        // =================== END SWIPE BLOCKER ===================

        // ===============================================
        // --- ИСПРАВЛЕНИЕ: Логика кнопки "LEAVE" ---
        // ===============================================
        btnLeave.setOnClickListener {
            val isHandInProgress = lastState?.stage != "WAITING" && lastState?.stage != null
            if (isHandInProgress) {
                Toast.makeText(this, "Cannot leave during a hand.", Toast.LENGTH_SHORT).show()
            } else {
                // Инициируем отключение.
                // onDisconnected() (см. ниже) обработает переход на SignUp.
                client?.disconnect()
            }
        }
        // =================== КОНЕЦ ИСПРАВЛЕНИЯ ===================

        // ==========================================================
        // --- ИЗМЕНЕНИЕ 3: Логика "Нажать и Удерживать" для карт ---
        pocketContainer.setOnTouchListener { _, event ->
            // Получаем текущее состояние
            val me = lastState?.players?.find { it.seat == mySeat }
            val isHandInProgress = lastState?.stage != "WAITING" && !lastState?.stage.isNullOrBlank()
            // ✅ ИСПОЛЬЗУЕМ ОТСКАНИРОВАННЫЕ КАРТЫ (detectedPocket), НЕ me.cards!
            val canShow = isHandInProgress && me != null && !me.folded && detectedPocket.size >= 2

            if (canShow) {
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        if (!pocketShown) {
                            showPocketFan() // Показываем карты при нажатии
                        }
                        true // Сообщаем, что мы обработали это событие
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        if (pocketShown) {
                            hidePocketFan() // Скрываем карты, когда отпустили
                        }
                        true // Сообщаем, что мы обработали это событие
                    }
                    else -> false // Другие события (e.g., MOVE) нас не интересуют
                }
            } else {
                // Если карты нельзя показать (например, рука не идет), не обрабатываем событие
                false
            }
        }
        // --- КОНЕЦ ИЗМЕНЕНИЯ 3 ---
        // ==========================================================


        ivActionBlock.setOnClickListener { /* Пустой */ }
        rootLayout.setOnClickListener { if (isRaiseMode) { hideRaiseSlider() } }

        btnAction.setOnClickListener {
            Log.d(DEBUG_TAG, "--- ACTION BUTTON CLICKED ---")
            val state = lastState
            val me = state?.players?.find { it.seat == mySeat }
            
            if (state == null || me == null) {
                Log.e(DEBUG_TAG, "State or me is null!")
                return@setOnClickListener
            }

            if (isRaiseMode) {
                Log.d(DEBUG_TAG, "--- RAISE CONFIRMED: $currentRaiseAmount ---")
                hideRaiseSlider()
                client?.raise(currentRaiseAmount) ?: Log.e(DEBUG_TAG, "Client is null!")
            } else {
                val myBet = me.bet
                val actionText = tvActionLabel.text.toString()
                
                when {
                    actionText.startsWith("FOLD") -> {
                        Log.d(DEBUG_TAG, "--- FOLD ---")
                        client?.fold() ?: Log.e(DEBUG_TAG, "Client is null!")
                    }
                    actionText.startsWith("CALL") -> {
                        Log.d(DEBUG_TAG, "--- CALL ---")
                        client?.call() ?: Log.e(DEBUG_TAG, "Client is null!")
                    }
                    actionText.startsWith("CHECK") -> {
                        Log.d(DEBUG_TAG, "--- CHECK ---")
                        client?.check() ?: Log.e(DEBUG_TAG, "Client is null!")
                    }
                }
            }
        }
        
        // НОВЫЙ ДИЗАЙН: Long-press больше не нужен, слайдер всегда виден
        btnAction.setOnLongClickListener {
            // Ничего не делаем - интерфейс управления ставками всегда доступен
            true
        }

        // Кнопка + (увеличить ставку на Big Blind)
        btnPlus.setOnClickListener {
            Log.d(DEBUG_TAG, "--- PLUS: Increase by BB ---")
            val state = lastState
            val bigBlind = state?.bigBlind ?: 50
            updateRaiseAmount(currentRaiseAmount + bigBlind)
        }

        // Кнопка - (уменьшить ставку на Big Blind)
        btnMinus.setOnClickListener {
            Log.d(DEBUG_TAG, "--- MINUS: Decrease by BB ---")
            val state = lastState
            val bigBlind = state?.bigBlind ?: 50
            updateRaiseAmount(currentRaiseAmount - bigBlind)
        }

        // Кнопка 2.0x (умножить текущую ставку на 2)
        btn2x.setOnClickListener {
            Log.d(DEBUG_TAG, "--- 2.0X: Multiply by 2 ---")
            updateRaiseAmount(currentRaiseAmount * 2)
        }

        // Кнопка 5.0x (умножить текущую ставку на 5)
        btn5x.setOnClickListener {
            Log.d(DEBUG_TAG, "--- 5.0X: Multiply by 5 ---")
            updateRaiseAmount(currentRaiseAmount * 5)
        }

        // КНОПКА FOLD - отдельная красная кнопка для фолда
        btnAdd.setOnClickListener {
            Log.d(DEBUG_TAG, "--- FOLD BUTTON PRESSED ---")
            client?.fold() ?: Log.e(DEBUG_TAG, "Client is null!")
        }

        // КНОПКА ADD STACK - запрос на пополнение стека (видна только когда stage=WAITING)
        btnAddStack.setOnClickListener {
            Log.d(DEBUG_TAG, "--- ADD STACK BUTTON PRESSED ---")
            showAddStackDialog()
        }

        // КНОПКА TIP - чаевые дилеру (видна только когда stage=WAITING)
        btnTip.setOnClickListener {
            Log.d(DEBUG_TAG, "--- TIP BUTTON PRESSED ---")
            showTipDialog()
        }

        btn3x.setOnClickListener {
            Log.d(DEBUG_TAG, "--- 3X POT (OLD) ---")
            val pot = lastState?.pot ?: 0
            updateRaiseAmount(pot * 3)
        }

        // ========== HEXAGON BUTTONS ==========
        btnFold.setOnClickListener {
            Log.d(DEBUG_TAG, "--- HEXAGON FOLD CLICKED ---")
            client?.fold() ?: Log.e(DEBUG_TAG, "Client is null!")
        }

        btnCallCheck.setOnClickListener {
            Log.d(DEBUG_TAG, "--- HEXAGON CALL/CHECK CLICKED ---")
            val state = lastState
            val me = state?.players?.find { it.seat == mySeat }
            if (state != null && me != null) {
                val amountToCall = (state.toCall - me.bet).coerceAtLeast(0)
                if (amountToCall > 0) {
                    Log.d(DEBUG_TAG, "--- CALL $amountToCall ---")
                    client?.call() ?: Log.e(DEBUG_TAG, "Client is null!")
                } else {
                    Log.d(DEBUG_TAG, "--- CHECK ---")
                    client?.check() ?: Log.e(DEBUG_TAG, "Client is null!")
                }
            }
        }

        btnRaise.setOnClickListener {
            Log.d(DEBUG_TAG, "--- HEXAGON RAISE CLICKED ---")
            if (currentRaiseAmount > 0) {
                client?.raise(currentRaiseAmount) ?: Log.e(DEBUG_TAG, "Client is null!")
            } else {
                Log.e(DEBUG_TAG, "Raise amount is 0!")
            }
        }
        // ========== END HEXAGON BUTTONS ==========

        raiseSlider.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    val state = lastState
                    val me = state?.players?.find { it.seat == mySeat }
                    val callAmount = if (state != null && me != null) {
                        (state.toCall - me.bet).coerceAtLeast(0)
                    } else 0
                    
                    if (progress == 0) {
                        currentRaiseAmount = callAmount
                    } else {
                        val raiseRange = maxBetAmount - minRaiseAmount
                        currentRaiseAmount = minRaiseAmount + ((raiseRange * progress) / 100)
                        currentRaiseAmount = currentRaiseAmount.coerceIn(minRaiseAmount, maxBetAmount)
                    }
                    
                    updateRaiseAmount(currentRaiseAmount)
                    Log.d(DEBUG_TAG, "Slider: progress=$progress, amount=$currentRaiseAmount, minRaise=$minRaiseAmount")
                }
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
    }

    private fun setupActionBlock() {
        ivActionBlock.visibility = View.GONE
        raiseContainer.visibility = View.GONE
        Log.d(DEBUG_TAG, "Action block setup complete")
    }

    private fun showBadgeStyleSelector() {
        val dialogView = layoutInflater.inflate(R.layout.dialog_badge_selector, null)
        val recyclerView = dialogView.findViewById<RecyclerView>(R.id.rvBadgeStyles)
        
        val dialog = AlertDialog.Builder(this)
            .setView(dialogView)
            .create()
        
        recyclerView.layoutManager = LinearLayoutManager(this)
        recyclerView.adapter = BadgeStyleAdapter(
            BadgeStyleManager.availableStyles,
            BadgeStyleManager.getSelectedStyleId(this)
        ) { selectedStyle ->
            BadgeStyleManager.setSelectedStyleId(this, selectedStyle.id)
            applyBadgeStyleToMyBadge()
            dialog.dismiss()
            Toast.makeText(this, "Стиль: ${selectedStyle.name}", Toast.LENGTH_SHORT).show()
        }
        
        dialog.show()
    }
    
    private fun applyBadgeStyleToMyBadge() {
        val myViewSeat = 0
        seatViews[myViewSeat]?.let { badgeView ->
            val badgeRoot = badgeView.findViewById<View>(R.id.badgeRoot)
            badgeRoot?.setBackgroundResource(BadgeStyleManager.getStyleDrawable(this))
        }
    }
    
    private fun setupBadgeClickListeners() {
        seatViews[0]?.setOnClickListener {
            if (mySeat >= 0) {
                showBadgeStyleSelector()
            }
        }
    }
    
    private fun showTableStyleSelector() {
        val dialogView = layoutInflater.inflate(R.layout.dialog_table_selector, null)
        val recyclerView = dialogView.findViewById<RecyclerView>(R.id.rvTableStyles)
        
        val dialog = AlertDialog.Builder(this)
            .setView(dialogView)
            .create()
        
        recyclerView.layoutManager = LinearLayoutManager(this)
        recyclerView.adapter = TableStyleAdapter(
            TableStyleManager.availableStyles,
            TableStyleManager.getSelectedStyleId(this)
        ) { selectedStyle ->
            TableStyleManager.setSelectedStyleId(this, selectedStyle.id)
            applyTableStyle()
            dialog.dismiss()
            Toast.makeText(this, "Стол: ${selectedStyle.name}", Toast.LENGTH_SHORT).show()
        }
        
        dialog.show()
    }
    
    private fun applyTableStyle() {
        imgTableBackground.setImageResource(TableStyleManager.getStyleDrawable(this))
    }
    
    private fun setupTableClickListener() {
        imgTableBackground.setOnLongClickListener {
            showTableStyleSelector()
            true
        }
    }

    override fun onHandStarted(msg: HandStarted) {
        Log.d(DEBUG_TAG, "Новая рука началась. Дилер на месте: ${msg.dealerSeat}")
        currentDealerSeat = msg.dealerSeat
    }

    private fun updateCommunityCards(state: NetState) {
        Log.d(DEBUG_TAG, "Updating community cards: ${state.board}, lastShownBoardSize=$lastShownBoardSize")
        
        // Сброс при новой раздаче (stage = WAITING или пустой board)
        if (state.stage == "WAITING" || state.board.isEmpty()) {
            lastShownBoardSize = 0
            communityContainer.visibility = View.INVISIBLE
            communityCardViews.forEach { it?.visibility = View.INVISIBLE }
            return
        }
        
        communityContainer.visibility = View.VISIBLE
        val currentBoardSize = state.board.size
        
        communityCardViews.forEachIndexed { index, imageView ->
            if (imageView == null) return@forEachIndexed

            if (index < currentBoardSize) {
                val cardCode = state.board[index]
                
                if (index >= lastShownBoardSize) {
                    // НОВАЯ карта - анимация переворота с задержкой
                    val delayMs = (index - lastShownBoardSize) * 200L  // 200ms между картами
                    animateCommunityCardFlip(imageView, cardCode, delayMs)
                    Log.d(DEBUG_TAG, "🃏 Flip animation for card $index: $cardCode, delay=${delayMs}ms")
                } else {
                    // Уже показанная карта - просто убедиться что видна
                    imageView.setImageResource(resolveCardRes(cardCode))
                    imageView.visibility = View.VISIBLE
                }
            } else {
                imageView.visibility = View.INVISIBLE
            }
        }
        
        lastShownBoardSize = currentBoardSize
    }
    
    private fun animateCommunityCardFlip(imageView: ImageView, cardCode: String, delayMs: Long) {
        // Сначала показываем рубашку
        imageView.setImageResource(R.drawable.card_back)
        imageView.visibility = View.VISIBLE
        imageView.alpha = 0f
        imageView.scaleX = 0.5f
        imageView.scaleY = 0.5f
        imageView.rotationY = 0f
        
        // Анимация появления карты (slide in + scale)
        imageView.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(150)
            .setStartDelay(delayMs)
            .withEndAction {
                // Затем анимация переворота
                imageView.animate()
                    .rotationY(90f)
                    .setDuration(150)
                    .withEndAction {
                        // Меняем изображение на карту
                        imageView.setImageResource(resolveCardRes(cardCode))
                        imageView.rotationY = -90f
                        // Завершаем переворот
                        imageView.animate()
                            .rotationY(0f)
                            .setDuration(150)
                            .start()
                    }.start()
            }.start()
    }
    private fun storeInitialCardPositions() { /* ... код без изменений ... */ }
    private fun storePlayerHoleCardPositions() { /* ... код без изменений ... */ }

    // ===============================================
    // --- АНИМАЦИЯ РАЗДАЧИ КАРТ ---
    // ===============================================
    private fun animateDealHoleCards(players: List<NetPlayer>) {
        if (dealAnimationInProgress) {
            Log.d(DEBUG_TAG, "animateDealHoleCards: Анимация уже в процессе, пропускаем")
            return
        }
        
        val activePlayers = players.filter { !it.folded }.sortedBy { it.seat }
        if (activePlayers.isEmpty()) {
            Log.d(DEBUG_TAG, "animateDealHoleCards: Нет активных игроков")
            return
        }
        
        dealAnimationInProgress = true
        Log.d(DEBUG_TAG, "🎴 animateDealHoleCards: Раздаем карты ${activePlayers.size} игрокам")
        
        // Сначала скрываем все hole cards
        hideAllHoleCards()
        
        // Получаем центр стола (от куда летят карты)
        val centerX = communityContainer.x + communityContainer.width / 2
        val centerY = communityContainer.y + communityContainer.height / 2
        
        // Раздаем по 2 карты каждому игроку с задержкой
        var cardIndex = 0
        for (round in 0..1) {  // 2 раунда раздачи (по 1 карте)
            for (player in activePlayers) {
                val viewSeat = mapServerSeatToViewSeat(player.seat, mySeat)
                val holeCard = if (round == 0) holeA.getOrNull(viewSeat) else holeB.getOrNull(viewSeat)
                
                if (holeCard != null) {
                    val delayMs = cardIndex * 80L  // 80ms между картами
                    animateSingleCardDeal(holeCard, centerX, centerY, delayMs)
                    cardIndex++
                }
            }
        }
        
        // После всех анимаций сбрасываем флаг
        val totalAnimationTime = cardIndex * 80L + 400L  // время анимации + буфер
        rootLayout.postDelayed({
            dealAnimationInProgress = false
            Log.d(DEBUG_TAG, "🎴 Анимация раздачи завершена")
        }, totalAnimationTime)
    }
    
    private fun animateSingleCardDeal(cardView: ImageView, startX: Float, startY: Float, delayMs: Long) {
        // Сохраняем конечную позицию
        val endX = cardView.x
        val endY = cardView.y
        
        // Устанавливаем начальное положение (центр стола)
        cardView.x = startX
        cardView.y = startY
        cardView.alpha = 0f
        cardView.scaleX = 0.3f
        cardView.scaleY = 0.3f
        cardView.rotation = -15f + (Math.random() * 30).toFloat()  // Случайный наклон
        cardView.setImageResource(R.drawable.card_back)
        cardView.visibility = View.VISIBLE
        
        // Анимация полёта карты к игроку
        cardView.animate()
            .x(endX)
            .y(endY)
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .rotation(0f)
            .setDuration(250)
            .setStartDelay(delayMs)
            .setInterpolator(android.view.animation.DecelerateInterpolator())
            .start()
    }
    // =================== КОНЕЦ АНИМАЦИИ РАЗДАЧИ ===================


    private fun showPocketFan() {
        // ✅ ИСПОЛЬЗУЕМ ОТСКАНИРОВАННЫЕ КАРТЫ (detectedPocket), НЕ me.cards!
        if (pocketShown) return
        if (detectedPocket.size < 2) return
        
        val cardA = detectedPocket[0]
        val cardB = detectedPocket[1]
        
        flipCard(ivPocketA_image, CardRenderer.getCardDrawable(this, cardA.short()))
        flipCard(ivPocketB_image, CardRenderer.getCardDrawable(this, cardB.short()))
        pocketShown = true
    }
    private fun hidePocketFan() {
        // Закрываем карты (показываем рубашки), НЕ прячем pocketContainer!
        if (!pocketShown) return
        flipCard(ivPocketA_image, R.drawable.card_back)
        flipCard(ivPocketB_image, R.drawable.card_back)
        pocketShown = false
        Log.d(DEBUG_TAG, "🙈 Карты закрыты (рубашки)")
    }


    private fun flipCard(image: ImageView, newRes: Int) {
        // ... (код без изменений) ...
        image.animate().rotationY(90f).setDuration(150).withEndAction {
            image.setImageResource(newRes)
            image.rotationY = -90f
            image.animate().rotationY(0f).setDuration(150).start()
        }.start()
    }


    override fun onConnected() {}
    override fun onJoinDeclined(reason: String) {}

    override fun onStackApproved(newStack: Int) {
        Log.d(DEBUG_TAG, "✅ MainActivity.onStackApproved called with newStack: $newStack")
        
        // Defensive check: validate newStack
        if (newStack <= 0) {
            Log.e(DEBUG_TAG, "❌❌❌ CRITICAL ERROR: Invalid newStack received: $newStack (expected positive value)")
            Log.e(DEBUG_TAG, "This means JSON parsing failed! Check PokerClient logs for RAW JSON.")
            runOnUiThread {
                Toast.makeText(this, "⚠️ Error: Invalid stack value from server (parsing failed)", Toast.LENGTH_LONG).show()
            }
            // DO NOT crash - just log and show error
            return
        }
        
        Log.d(DEBUG_TAG, "✅ Stack validation passed, showing success toast")
        runOnUiThread {
            Toast.makeText(this, "✅ Stack approved! New stack: $newStack", Toast.LENGTH_LONG).show()
        }
        // Table state will be updated via broadcast, no need to manually update UI here
    }

    override fun onStackDeclined(reason: String) {
        Log.w(DEBUG_TAG, "❌ Stack request declined: $reason")
        runOnUiThread {
            Toast.makeText(this, "❌ Stack request declined: $reason", Toast.LENGTH_LONG).show()
        }
    }
    
    override fun onTipApproved(approved: Boolean, amount: Int) {
        Log.d(DEBUG_TAG, "🎁 Tip response: approved=$approved, amount=$amount")
        runOnUiThread {
            if (approved) {
                Toast.makeText(this, "🎁 Tip $amount accepted by dealer!", Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(this, "❌ Tip was declined by dealer", Toast.LENGTH_SHORT).show()
            }
        }
    }
    
    override fun onKicked(reason: String) {
        Log.w(DEBUG_TAG, "👢 Kicked by dealer: $reason")
        client?.callbacks = null
        client = null
        ConnectionHolder.clearClient()
        
        usbScannerController?.shutdown()
        usbScannerController = null
        runOnUiThread {
            Toast.makeText(this, "👢 $reason", Toast.LENGTH_LONG).show()
            goToSignUp()
        }
    }

    // ===============================================
    // --- ИСПРАВЛЕНИЕ: onDisconnected ---
    // ===============================================
    override fun onDisconnected() {
        Log.d(DEBUG_TAG, "Client disconnected. Returning to signup.")
        client?.callbacks = null // <-- Важно, чтобы избежать утечек
        client = null
        ConnectionHolder.clearClient()
        
        // Shutdown scanner
        usbScannerController?.shutdown()
        usbScannerController = null
        runOnUiThread {
            goToSignUp()
        }
    }
    // =================== КОНЕЦ ИСПРАВЛЕНИЯ ===================

    // ===============================================
    // --- ИСПРАВЛЕНИЕ: onError ---
    // ===============================================
    override fun onError(t: Throwable) {
        Log.e(DEBUG_TAG, "Client Error. Returning to signup.", t)
        client?.callbacks = null
        client = null
        ConnectionHolder.clearClient()
        
        // Shutdown scanner
        usbScannerController?.shutdown()
        usbScannerController = null
        runOnUiThread {
            Toast.makeText(this, "Connection Error: ${t.message}", Toast.LENGTH_LONG).show()
            goToSignUp()
        }
    }
    // =================== КОНЕЦ ИСПРАВЛЕНИЯ ===================

    private fun resolveCardRes(code: String?): Int {
        if (code.isNullOrBlank()) return R.drawable.card_back
        val lowerCode = code.lowercase().trim()
        
        // Пробуем исходный формат (например "c2", "sa")
        var resourceId = resources.getIdentifier(lowerCode, "drawable", packageName)
        if (resourceId != 0) return resourceId
        
        // Если не нашли, пробуем перевернутый формат (2c -> c2, as -> sa)
        // Формат QR: ранг+масть (2c, as, th), файлы: масть+ранг (c2, sa, ht)
        if (lowerCode.length >= 2) {
            val reversed = lowerCode.last() + lowerCode.dropLast(1)
            resourceId = resources.getIdentifier(reversed, "drawable", packageName)
            if (resourceId != 0) return resourceId
        }
        
        Log.w(DEBUG_TAG, "Card resource not found for code: '$code' (tried '$lowerCode' and reversed)")
        return R.drawable.card_back
    }
    private val missingCardErrors = HashSet<String>()

    // ===============================================
    // --- ИСПРАВЛЕНИЕ: goToSignUp ---
    // ===============================================
    private fun goToSignUp() {
        // ПРИМЕЧАНИЕ: Если твой главный класс называется не SignUpActivity,
        // а, например, DiscoveryActivity, измени SignUpActivity::class.java
        // на DiscoveryActivity::class.java
        val intent = Intent(this, SignUpActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(intent)
        finish()
    }
    // =================== КОНЕЦ ИСПРАВЛЕНИЯ ===================

    // --- Эта функция больше не используется, но мы ее оставляем ---
    private fun showLeaveConfirmationDialog() {
        AlertDialog.Builder(this)
            .setTitle("Leave Table")
            .setMessage("Are you sure you want to leave the table?")
            .setPositiveButton("Leave") { _, _ ->
                client?.disconnect() // onDisconnected() обработает переход
            }
            .setNegativeButton("Cancel", null)
            .show()
    }


    private fun mapServerSeatToViewSeat(serverSeat: Int, heroSeat: Int): Int {
        // ... (код без изменений) ...
        if (heroSeat == -1) return serverSeat
        val offset = heroSeat - MY_VIEW_SEAT
        return (serverSeat - offset + MAX_SEATS) % MAX_SEATS
    }


    private fun updatePlayerBadges(players: List<NetPlayer>, activeSeat: Int, oldState: NetState?) {
        // ... (твой код updatePlayerBadges, без изменений) ...
        val isHandInProgress = lastState?.stage != "WAITING" && !lastState?.stage.isNullOrBlank()
        stopPlayerTimer()
        val oldPlayersMap = oldState?.players?.associateBy { it.seat } ?: emptyMap()
        val justActedSeatServer = oldState?.activeSeat
        val lastToCall = oldState?.toCall ?: 0
        if (pulseAnimation == null) {
            try { pulseAnimation = AnimationUtils.loadAnimation(this, R.animator.pulsate) }
            catch (e: Exception) { Log.e(DEBUG_TAG, "Не удалось загрузить pulsate animation", e)}
        }
        val activeViewSeatsInState = players.map { mapServerSeatToViewSeat(it.seat, mySeat) }
        seatViews.forEachIndexed { viewSeatIndex, badgeView ->
            badgeView?.animate()?.cancel()
            badgeView?.clearAnimation()
            badgeView?.scaleX = 1.0f
            badgeView?.scaleY = 1.0f
            if (viewSeatIndex !in activeViewSeatsInState) {
                badgeView?.visibility = View.INVISIBLE
                clearBetChips(viewSeatIndex) // <-- ПРАВИЛЬНО
            } else {
                badgeView?.alpha = 1.0f
            }
            try { badgeView?.findViewById<ProgressBar>(R.id.timerProgress)?.visibility = View.GONE } catch (e: Exception) {}
            try { badgeView?.findViewById<TextView>(R.id.tvRoleIndicator)?.visibility = View.GONE } catch (e: Exception) {}
        }
        val dealerSeatServer = currentDealerSeat
        var sbSeatServer = -1
        var bbSeatServer = -1
        if (isHandInProgress && dealerSeatServer != -1) {
            val activePlayers = players.filter { !it.folded }
            val activeSeats = activePlayers.map { it.seat }.sorted()
            if (activeSeats.size >= 2) {
                val dealerIndexInActive = activeSeats.indexOf(dealerSeatServer)
                if(activeSeats.size == 2) {
                    sbSeatServer = dealerSeatServer
                    bbSeatServer = activeSeats.first { it != dealerSeatServer }
                } else {
                    if (dealerIndexInActive != -1) {
                        sbSeatServer = activeSeats[(dealerIndexInActive + 1) % activeSeats.size]
                        bbSeatServer = activeSeats[(dealerIndexInActive + 2) % activeSeats.size]
                    } else {
                        var nextSeat = (dealerSeatServer + 1) % MAX_SEATS
                        var foundSB = false
                        for (i in 0 until MAX_SEATS) {
                            if (activeSeats.contains(nextSeat)) {
                                if (!foundSB) { sbSeatServer = nextSeat; foundSB = true }
                                else { bbSeatServer = nextSeat; break }
                            }
                            nextSeat = (nextSeat + 1) % MAX_SEATS
                        }
                    }
                }
            }
        }
        players.forEach { player ->
            val viewSeat = mapServerSeatToViewSeat(player.seat, mySeat)
            if (viewSeat in 0 until MAX_SEATS) {
                seatViews[viewSeat]?.let { badgeView ->
                    badgeView.visibility = View.VISIBLE
                    val nameTextView = badgeView.findViewById<TextView>(R.id.tvName)
                    val stackTextView = badgeView.findViewById<TextView>(R.id.tvStack)
                    val timerProgress = try { badgeView.findViewById<ProgressBar>(R.id.timerProgress) } catch (e: Exception) { null }
                    val roleIndicator = try { badgeView.findViewById<TextView>(R.id.tvRoleIndicator) } catch (e: Exception) { null }
                    nameTextView?.text = player.name
                    
                    stackTextView?.let {
                        stackRevertRunnables[it]?.let { runnable -> rootLayout.removeCallbacks(runnable) }
                        stackRevertRunnables.remove(it)
                        val oldPlayer = oldPlayersMap[player.seat]
                        var actionText: String? = null
                        var betAmountForChips = 0
                        if (player.seat == justActedSeatServer && player.seat != activeSeat && oldPlayer != null) {
                            if (player.folded && !oldPlayer.folded) { actionText = "FOLD" }
                            else if (player.bet > oldPlayer.bet) {
                                betAmountForChips = player.frontChips // Используем frontChips для отображения
                                val previousMaxBet = oldState?.players?.filter { it.seat != player.seat }?.maxOfOrNull { it.bet } ?: 0
                                if(player.bet > previousMaxBet && player.bet >= (oldState?.minRaise ?: (lastToCall + 50)) ) {
                                    actionText = "RAISE ${player.bet}"
                                } else {
                                    actionText = "CALL ${player.bet}"
                                }
                            } else if (player.bet == oldPlayer.bet && lastToCall == 0 && !player.folded) {
                                actionText = "CHECK"
                                betAmountForChips = 0
                            }
                        }
                        if (actionText != null) {
                            it.text = actionText
                            val newStackValue = player.stack.toString()
                            val runnable = Runnable { it.text = newStackValue }
                            stackRevertRunnables[it] = runnable


                            rootLayout.postDelayed(runnable, ACTION_DISPLAY_DURATION)


                            // Показываем фишки: при CHECK используем frontChips если есть
                            val chipsToShow = if (betAmountForChips > 0) betAmountForChips else player.frontChips
                            if (chipsToShow > 0 && isHandInProgress && !player.folded) {
                                showBetChips(viewSeat, chipsToShow, badgeView)
                            }
                            // Не очищаем фишки при CHECK - они остаются от предыдущих ставок
                        } else {
                            Log.d(DEBUG_TAG, "💰 Проверка фишек: player=${player.name}, frontChips=${player.frontChips}, isHandInProgress=$isHandInProgress, folded=${player.folded}, viewSeat=$viewSeat")
                            if (player.frontChips > 0 && isHandInProgress && !player.folded) {
                                Log.d(DEBUG_TAG, "💰 Вызов showBetChips: viewSeat=$viewSeat, frontChips=${player.frontChips}, player=${player.name}")
                                showBetChips(viewSeat, player.frontChips, badgeView)
                            } else if (!isHandInProgress || player.folded) {
                                Log.d(DEBUG_TAG, "💰 Очистка фишек: viewSeat=$viewSeat (isHandInProgress=$isHandInProgress, folded=${player.folded})")
                                clearBetChips(viewSeat)
                            }
                            it.text = player.stack.toString()
                        }
                    } ?: Log.e(DEBUG_TAG,"stackTextView is null for viewSeat $viewSeat")
                    val targetAlpha: Float
                    if (isHandInProgress && player.seat == activeSeat) {
                        targetAlpha = 1.0f
                        timerProgress?.visibility = View.VISIBLE
                        
                        val isOurTurn = (player.seat == mySeat)
                        val haveScannedCards = (detectedPocket.size >= 2) && (lastScannedStage != null)
                        
                        if (!isOurTurn) {
                            if (playerTimer == null) {
                                Log.d(DEBUG_TAG, "⏱️ Таймер: ход игрока seat=${player.seat} (НЕ наш ход)")
                                startPlayerTimer(timerProgress)
                            }
                        } else if (haveScannedCards) {
                            if (playerTimer == null) {
                                Log.d(DEBUG_TAG, "⏱️ Таймер: НАШ ход, карты отсканированы")
                                startPlayerTimer(timerProgress)
                            }
                        } else {
                            if (playerTimer != null) {
                                Log.d(DEBUG_TAG, "⏹️ ОСТАНАВЛИВАЕМ таймер - карты НЕ отсканированы!")
                                stopPlayerTimer()
                            }
                            timerProgress?.progress = 100
                        }
                        
                        pulseAnimation?.let { badgeView.startAnimation(it) }
                    } else if (isHandInProgress && player.folded) {
                        targetAlpha = 0.4f
                        timerProgress?.visibility = View.GONE
                    } else {
                        targetAlpha = 1.0f
                        timerProgress?.visibility = View.GONE
                    }
                    if (badgeView.alpha != targetAlpha) {
                        badgeView.animate().alpha(targetAlpha).setDuration(150).start()
                    } else {
                        badgeView.alpha = targetAlpha
                    }
                    if (isHandInProgress && roleIndicator != null) {
                        when (player.seat) {
                            dealerSeatServer -> { roleIndicator.text = "D"; roleIndicator.visibility = View.VISIBLE }
                            sbSeatServer -> { roleIndicator.text = "SB"; roleIndicator.visibility = View.VISIBLE }
                            bbSeatServer -> { roleIndicator.text = "BB"; roleIndicator.visibility = View.VISIBLE }
                            else -> { roleIndicator.visibility = View.GONE }
                        }
                    } else {
                        roleIndicator?.visibility = View.GONE
                    }
                    
                    val tvPosition = badgeView.findViewById<TextView>(R.id.tvPosition)
                    tvPosition?.let { tv ->
                        val state = lastState
                        if (state != null && isHandInProgress) {
                            when (player.seat) {
                                state.dealerSeat -> {
                                    tv.text = "D"
                                    tv.visibility = View.VISIBLE
                                }
                                state.sbSeat -> {
                                    tv.text = "SB"
                                    tv.visibility = View.VISIBLE
                                }
                                state.bbSeat -> {
                                    tv.text = "BB"
                                    tv.visibility = View.VISIBLE
                                }
                                else -> tv.visibility = View.GONE
                            }
                        } else {
                            tv.visibility = View.GONE
                        }
                    }
                }
            }
        }
        if (!areLeftOffsetsStored || !areRightOffsetsStored) {
            rootLayout.post {
                updatePlayerHoleCards(lastState?.players ?: emptyList(),
                    lastState?.stage != "WAITING" && !lastState?.stage.isNullOrBlank())
            }
        }
    }


    // ===============================================
    // --- ИЗМЕНЕНИЕ: ЛОГИКА ОТОБРАЖЕНИЯ КАРТ ИГРОКА ---
    // ===============================================

    private fun updatePlayerHoleCards(players: List<NetPlayer>, isHandInProgress: Boolean) {
        val stage = lastState?.stage
        val isShowdown = stage == "SHOWDOWN"
        val playersByServerSeat = players.associateBy { it.seat }
        val showdownInfoBySeat = lastState?.showdownInfo?.associateBy { it.seat } ?: emptyMap()
        
        Log.d(DEBUG_TAG, "🃏 updatePlayerHoleCards: mySeat=$mySeat, detectedPocket=${detectedPocket.map { it.short() }}, stage=$stage, hasShowdownInfo=${showdownInfoBySeat.isNotEmpty()}")

        for (serverSeat in 0 until MAX_SEATS) {

            val player = playersByServerSeat[serverSeat]
            val viewSeat = mapServerSeatToViewSeat(serverSeat, mySeat)
            val showdownInfo = showdownInfoBySeat[serverSeat]
            
            if (player != null) {
                Log.d(DEBUG_TAG, "   seat $serverSeat (view=$viewSeat): ${player.name}, cards=${player.cards}, showdownCards=${showdownInfo?.holeCards}, isMySeat=${serverSeat == mySeat}")
            }

            val a = holeA.getOrNull(viewSeat)
            val b = holeB.getOrNull(viewSeat)
            if (a == null || b == null) continue

            // Определяем, должны ли карты быть видны
            val shouldShow = isHandInProgress && player != null && !player.folded

            if (shouldShow) {
                if (isShowdown && player != null) {
                    // SHOWDOWN: Показываем карты с анимацией переворота
                    // Для СВОЕГО игрока используем отсканированные карты (detectedPocket)
                    // Для других игроков используем showdownInfo.holeCards или player.cards
                    val cardA: String?
                    val cardB: String?
                    
                    if (serverSeat == mySeat && detectedPocket.size >= 2) {
                        // Свои карты - из сканера
                        cardA = detectedPocket[0].short()
                        cardB = detectedPocket[1].short()
                        Log.d(DEBUG_TAG, "🃏 SHOWDOWN: Свои карты из сканера: $cardA, $cardB")
                    } else if (showdownInfo != null && showdownInfo.holeCards.size >= 2) {
                        // Предпочитаем showdownInfo (содержит отсканированные карты с сервера)
                        cardA = showdownInfo.holeCards[0]
                        cardB = showdownInfo.holeCards[1]
                        Log.d(DEBUG_TAG, "🃏 SHOWDOWN: Карты ${player.name} из showdownInfo: $cardA, $cardB (${showdownInfo.combinationName})")
                    } else if (player.cards.size >= 2) {
                        // Fallback: карты от сервера (отсканированные ими)
                        cardA = player.cards[0]
                        cardB = player.cards[1]
                        Log.d(DEBUG_TAG, "🃏 SHOWDOWN: Карты игрока ${player.name} от player.cards: $cardA, $cardB")
                    } else {
                        // Карты не получены - показываем рубашки (игрок не отсканировал)
                        cardA = null
                        cardB = null
                        Log.w(DEBUG_TAG, "⚠️ SHOWDOWN: Карты игрока ${player.name} НЕ ПОЛУЧЕНЫ")
                    }
                    
                    if (cardA != null && cardB != null) {
                        // Анимация переворота карт
                        if (a.tag != cardA) {
                            flipHoleCard(a, cardA)
                            a.tag = cardA
                        }
                        if (b.tag != cardB) {
                            flipHoleCard(b, cardB)
                            b.tag = cardB
                        }
                    } else {
                        // Fallback: показываем рубашки если карты не получены
                        a.setImageResource(R.drawable.card_back)
                        b.setImageResource(R.drawable.card_back)
                        a.tag = null
                        b.tag = null
                    }
                    
                    // Карты всегда видны при SHOWDOWN
                    a.visibility = View.VISIBLE
                    b.visibility = View.VISIBLE
                } else {
                    // Обычный режим (не SHOWDOWN)
                    // ВСЕ карты закрыты (рубашки) до SHOWDOWN - включая свои!
                    a.setImageResource(R.drawable.card_back)
                    b.setImageResource(R.drawable.card_back)
                    a.tag = null
                    b.tag = null
                }

                a.visibility = View.VISIBLE
                b.visibility = View.VISIBLE
            } else {
                // Прячем карты
                a.visibility = View.INVISIBLE
                b.visibility = View.INVISIBLE
                a.tag = null
                b.tag = null
            }
        }
    }
    
    private fun flipHoleCard(imageView: ImageView, cardCode: String) {
        // Анимация переворота карты на бейдже
        imageView.animate()
            .rotationY(90f)
            .setDuration(150)
            .withEndAction {
                imageView.setImageResource(resolveCardRes(cardCode))
                imageView.rotationY = -90f
                imageView.animate()
                    .rotationY(0f)
                    .setDuration(150)
                    .start()
            }.start()
    }

    private fun hideAllHoleCards() {
        for (i in 0 until MAX_SEATS) {
            holeA[i]?.visibility = View.INVISIBLE
            holeB[i]?.visibility = View.INVISIBLE
        }
        Log.d(DEBUG_TAG, "Все карты на столе (holeA/B) скрыты.")
    }
    
    /**
     * Показывает overlay с комбинацией победителя(ей) при SHOWDOWN
     * + название комбинации под общими картами
     * + подсветка карт, входящих в комбинацию
     */
    private fun showWinnerOverlay(state: NetState) {
        val showdownInfo = state.showdownInfo
        if (showdownInfo.isNullOrEmpty()) {
            Log.d(DEBUG_TAG, "showWinnerOverlay: showdownInfo is null or empty")
            winnerOverlay.visibility = View.GONE
            hideCombinationLabel()
            return
        }
        
        // Находим победителей
        val winners = showdownInfo.filter { it.isWinner }
        if (winners.isEmpty()) {
            Log.d(DEBUG_TAG, "showWinnerOverlay: no winners in showdownInfo")
            winnerOverlay.visibility = View.GONE
            hideCombinationLabel()
            return
        }
        
        // Показываем первого победителя (если несколько - можно расширить)
        val winner = winners.first()
        
        tvWinnerTitle.text = "🏆 WINNER"
        tvWinnerName.text = winner.playerName
        tvWinnerCombination.text = winner.combinationName
        tvWinnerAmount.text = if (winner.winAmount > 0) "Wins: ${winner.winAmount}" else ""
        
        winnerOverlay.visibility = View.VISIBLE
        winnerOverlay.alpha = 0f
        winnerOverlay.animate()
            .alpha(1f)
            .setDuration(300)
            .start()
        
        // Показываем название комбинации под общими картами
        showCombinationLabel(winner.combinationName)
        
        // Подсвечиваем карты, входящие в комбинацию
        highlightWinningCards(winner.bestFiveCards, state.board)
        
        Log.i(DEBUG_TAG, "🏆 Showing winner: ${winner.playerName} with ${winner.combinationName}, wins ${winner.winAmount}")
        Log.d(DEBUG_TAG, "🃏 bestFiveCards: ${winner.bestFiveCards}, board: ${state.board}")
        
        // 🎰 Анимация фишек к победителю
        animateChipsToWinner(winner.seat, state.players)
    }
    
    /**
     * Показывает название комбинации под общими картами
     */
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
    
    /**
     * Скрывает название комбинации
     */
    private fun hideCombinationLabel() {
        tvCombinationName?.visibility = View.GONE
        clearCardHighlights()
    }
    
    /**
     * Подсвечивает карты на столе, входящие в выигрышную комбинацию
     */
    private fun highlightWinningCards(bestFiveCards: List<String>, board: List<String>) {
        // Очищаем предыдущую подсветку
        clearCardHighlights()
        
        // Находим карты из борда, которые входят в bestFiveCards
        for (i in board.indices) {
            val boardCard = board[i]
            if (bestFiveCards.contains(boardCard)) {
                // Эта карта входит в комбинацию - подсвечиваем
                communityCardContainers.getOrNull(i)?.let { container ->
                    container.foreground = resources.getDrawable(R.drawable.card_highlight_border, theme)
                    Log.d(DEBUG_TAG, "✨ Highlighting board card $i: $boardCard")
                }
            }
        }
    }
    
    /**
     * Убирает подсветку со всех карт
     */
    private fun clearCardHighlights() {
        communityCardContainers.forEach { container ->
            container?.foreground = null
        }
    }
    
    /**
     * Скрывает overlay победителя
     */
    private fun hideWinnerOverlay() {
        if (winnerOverlay.visibility == View.VISIBLE) {
            winnerOverlay.animate()
                .alpha(0f)
                .setDuration(200)
                .withEndAction {
                    winnerOverlay.visibility = View.GONE
                }
                .start()
        }
        hideCombinationLabel()
    }

    // =================== КОНЕЦ ИЗМЕНЕНИЯ ===================


    private fun startPlayerTimer(progressBar: ProgressBar?) {
        if (progressBar == null) return
        stopPlayerTimer()
        progressBar.max = 100
        progressBar.progress = 100
        
        playerTimer = object : CountDownTimer(30000, 100) {
            override fun onTick(millisUntilFinished: Long) {
                val progress = ((millisUntilFinished.toFloat() / 30000f) * 100).toInt()
                progressBar.progress = progress
            }
            override fun onFinish() {
                progressBar.progress = 0
                if (ivActionBlock.visibility == View.VISIBLE && (lastState?.activeSeat == mySeat)) {
                    Log.i(DEBUG_TAG, "Таймер вышел! Отправка auto-fold.")
                    client?.fold()
                }
            }
        }.start()
    }


    private fun stopPlayerTimer() {
        playerTimer?.cancel()
        playerTimer = null
    }

    private fun showRaiseSlider() {
        if (isRaiseMode) return
        
        val state = lastState
        val me = state?.players?.find { it.seat == mySeat }
        if (state == null || me == null) return
        
        currentRaiseAmount = minRaiseAmount
        
        raiseSlider.progress = 1
        raiseAmountText.text = currentRaiseAmount.toString()
        tvBetAmountDisplay.text = "$$currentRaiseAmount"  // Update main display
        updateChipStack(currentRaiseAmount)
        
        isRaiseMode = true
        raiseContainer.visibility = View.VISIBLE
        tvActionLabel.text = "RAISE\n$currentRaiseAmount"
        
        Log.d(DEBUG_TAG, "Raise slider shown: minRaise=$minRaiseAmount, max=$maxBetAmount")
    }
    
    private fun hideRaiseSlider() {
        if (!isRaiseMode) return
        
        isRaiseMode = false
        raiseContainer.visibility = View.GONE
        
        val state = lastState
        val me = state?.players?.find { it.seat == mySeat }
        if (state != null && me != null) {
            val myBet = me.bet
            if (state.toCall > myBet) {
                val amountToCall = state.toCall - myBet
                tvActionLabel.text = "CALL\n$amountToCall"
                tvBetAmountDisplay.text = "$$amountToCall"  // Show call amount
                callChipsView.setAmount(amountToCall)  // Update chips display
            } else {
                tvActionLabel.text = "CHECK"
                tvBetAmountDisplay.text = "$0"  // Check = no bet
                callChipsView.setAmount(0)  // Hide chips for check
            }
        }
        
        Log.d(DEBUG_TAG, "Raise slider hidden")
    }
    
    private fun updateRaiseAmount(amount: Int) {
        val state = lastState
        val me = state?.players?.find { it.seat == mySeat }
        val callAmount = if (state != null && me != null) {
            (state.toCall - me.bet).coerceAtLeast(0)
        } else 0
        
        currentRaiseAmount = when {
            amount <= callAmount -> callAmount
            amount < minRaiseAmount -> minRaiseAmount.coerceAtMost(maxBetAmount)
            else -> amount.coerceIn(minRaiseAmount, maxBetAmount)
        }
        
        val progress = when {
            currentRaiseAmount <= callAmount -> 0
            maxBetAmount > minRaiseAmount -> {
                1 + ((currentRaiseAmount - minRaiseAmount) * 99) / (maxBetAmount - minRaiseAmount).coerceAtLeast(1)
            }
            else -> 1
        }
        raiseSlider.progress = progress.coerceIn(0, 100)
        
        raiseAmountText.text = currentRaiseAmount.toString()
        tvBetAmountDisplay.text = "$$currentRaiseAmount"  // Update main display with current amount
        updateChipStack(currentRaiseAmount)
        
        when {
            currentRaiseAmount <= callAmount && callAmount > 0 -> {
                tvActionLabel.text = "CALL\n$callAmount"
                isRaiseMode = false
            }
            currentRaiseAmount <= callAmount && callAmount == 0 -> {
                tvActionLabel.text = "CHECK"
                isRaiseMode = false
            }
            else -> {
                tvActionLabel.text = "RAISE\n$currentRaiseAmount"
                isRaiseMode = true
            }
        }
        
        Log.d(DEBUG_TAG, "Raise: amount=$currentRaiseAmount, call=$callAmount, minRaise=$minRaiseAmount, mode=${if(isRaiseMode) "RAISE" else "CALL/CHECK"}")
    }
    
    private fun updateChipStack(amount: Int) {
        chipStackContainer.removeAllViews()
        
        var remaining = amount
        val chipCounts = mutableMapOf<Int, Int>()
        
        for (denom in chipDenominations) {
            if (remaining >= denom) {
                val count = remaining / denom
                chipCounts[denom] = count
                remaining %= denom
            }
        }
        
        val overlapPx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, CHIP_STACK_OVERLAP_DP, resources.displayMetrics)
        var currentY = 0f
        
        chipCounts.forEach { (denom, count) ->
            val drawable = chipDrawables[denom] ?: return@forEach
            repeat(count.coerceAtMost(5)) {
                val chipView = ImageView(this).apply {
                    setImageResource(drawable)
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.WRAP_CONTENT,
                        FrameLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        topMargin = currentY.toInt()
                    }
                }
                chipStackContainer.addView(chipView)
                currentY += overlapPx
            }
        }
    }

    // --- ФУНКЦИИ ДЛЯ ФИШЕК СТАВКИ ---
    private fun showBetChips(viewSeat: Int, amount: Int, badgeView: View) {
        if (viewSeat < 0 || viewSeat >= 7) {
            Log.e(DEBUG_TAG, "💰 ОШИБКА: viewSeat=$viewSeat вне диапазона 0-6")
            return
        }
        val container = betChipContainers[viewSeat]
        if (container == null) {
            Log.e(DEBUG_TAG, "💰 ОШИБКА: betChipContainers[$viewSeat] = NULL! Контейнер не найден!")
            return
        }
        
        // Показываем контейнер
        container.visibility = View.VISIBLE
        container.alpha = 1f
        container.scaleX = 1f
        container.scaleY = 1f
        container.translationX = 0f
        container.translationY = 0f
        
        // ВАЖНО: Ищем tvBetAmount и ivChip РЕКУРСИВНО в дочерних элементах
        // При использовании <include> структура: FrameLayout -> FrameLayout -> views
        val tvBetAmount = findViewByIdRecursive(container, R.id.tvBetAmount, TextView::class.java)
        val ivChip = findViewByIdRecursive(container, R.id.ivChip, ImageView::class.java)
        
        if (tvBetAmount == null) {
            Log.e(DEBUG_TAG, "💰 ОШИБКА: tvBetAmount НЕ НАЙДЕН в контейнере $viewSeat!")
        } else {
            tvBetAmount.text = amount.toString()
            tvBetAmount.visibility = View.VISIBLE
            Log.d(DEBUG_TAG, "💰 tvBetAmount установлен: $amount")
        }
        
        if (ivChip == null) {
            Log.e(DEBUG_TAG, "💰 ОШИБКА: ivChip НЕ НАЙДЕН в контейнере $viewSeat!")
        } else {
            // Выбираем подходящую фишку по сумме
            val chipDrawable = when {
                amount >= 5000 -> R.drawable.chip_5000
                amount >= 1000 -> R.drawable.chip_1000
                amount >= 500 -> R.drawable.chip_500
                amount >= 100 -> R.drawable.chip_100
                else -> R.drawable.chip_25
            }
            ivChip.setImageResource(chipDrawable)
            ivChip.visibility = View.VISIBLE
            Log.d(DEBUG_TAG, "💰 ivChip установлен: drawable для $amount")
        }
        
        // Сохраняем для анимации
        if (!currentBetChipViews.containsKey(viewSeat)) {
            currentBetChipViews[viewSeat] = mutableListOf()
        }
        currentBetChipViews[viewSeat]?.clear()
        currentBetChipViews[viewSeat]?.add(container)
        
        Log.d(DEBUG_TAG, "💰 Показана фишка ставки: seat=$viewSeat, amount=$amount, tvBetAmount=${tvBetAmount != null}, ivChip=${ivChip != null}")
    }
    
    // Рекурсивный поиск view по ID (для вложенных include layouts)
    @Suppress("UNCHECKED_CAST")
    private fun <T : View> findViewByIdRecursive(parent: View, id: Int, clazz: Class<T>): T? {
        val direct = parent.findViewById<View>(id)
        if (direct != null && clazz.isInstance(direct)) return direct as T
        
        // Если не найдено напрямую, ищем в дочерних ViewGroup
        if (parent is ViewGroup) {
            for (i in 0 until parent.childCount) {
                val child = parent.getChildAt(i)
                val found = findViewByIdRecursive(child, id, clazz)
                if (found != null) return found
            }
        }
        return null
    }
    
    private fun clearBetChips(viewSeat: Int) {
        if (viewSeat < 0 || viewSeat >= 7) return
        val container = betChipContainers[viewSeat]
        container?.visibility = View.GONE
        currentBetChipViews.remove(viewSeat)
    }
    
    private fun clearAllBetChips() {
        for (i in 0 until 7) {
            clearBetChips(i)
        }
        Log.d(DEBUG_TAG, "🧹 Все фишки ставок очищены")
    }
    private fun animateChipsToPot() {
        val targetView = potChipsTarget ?: communityContainer
        
        // Defer animation until layout is complete (communityContainer has dimensions)
        if (targetView.width == 0 || targetView.height == 0) {
            Log.d(DEBUG_TAG, "🎰 communityContainer не имеет размеров, откладываем анимацию")
            targetView.post { animateChipsToPotInternal(targetView) }
        } else {
            animateChipsToPotInternal(targetView)
        }
    }
    
    private fun animateChipsToPotInternal(targetView: View) {
        val targetX = targetView.x + targetView.width / 2f
        val targetY = targetView.y + targetView.height / 2f
        
        // Собираем все видимые фишки ставок
        val visibleChipSeats = mutableListOf<Int>()
        for (i in 0 until 7) {
            val container = betChipContainers.getOrNull(i)
            if (container?.visibility == View.VISIBLE) {
                visibleChipSeats.add(i)
            }
        }
        
        if (visibleChipSeats.isEmpty()) {
            Log.d(DEBUG_TAG, "🎰 Нет видимых фишек для анимации к поту")
            return
        }
        
        Log.d(DEBUG_TAG, "🎰 Анимация фишек к поту: seats=$visibleChipSeats, target=($targetX, $targetY)")
        
        visibleChipSeats.forEachIndexed { index, viewSeat ->
            val container = betChipContainers[viewSeat] ?: return@forEachIndexed
            
            // Вычисляем относительное смещение от текущей позиции к центру
            val startX = container.x
            val startY = container.y
            val deltaX = targetX - startX - container.width / 2f
            val deltaY = targetY - startY - container.height / 2f
            
            container.animate()
                .translationXBy(deltaX)
                .translationYBy(deltaY)
                .alpha(0.0f)
                .scaleX(0.5f)
                .scaleY(0.5f)
                .setDuration(400)
                .setStartDelay(index * 30L)
                .setListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        container.visibility = View.GONE
                        container.alpha = 1f
                        container.scaleX = 1f
                        container.scaleY = 1f
                        container.translationX = 0f
                        container.translationY = 0f
                    }
                })
                .start()
        }
        
        currentBetChipViews.clear()
    }
    
    /**
     * Анимация фишек от всех игроков к победителю при SHOWDOWN
     */
    private fun animateChipsToWinner(winnerSeat: Int, players: List<NetPlayer>) {
        // Конвертируем серверный seat в viewSeat
        val winnerViewSeat = mapServerSeatToViewSeat(winnerSeat, mySeat)
        if (winnerViewSeat < 0 || winnerViewSeat >= 7) {
            Log.e(DEBUG_TAG, "🎰 animateChipsToWinner: невалидный winnerViewSeat=$winnerViewSeat")
            clearAllBetChips()
            return
        }
        
        // Получаем View места победителя для определения координат
        val winnerSeatView = seatViews.getOrNull(winnerViewSeat)
        if (winnerSeatView == null) {
            Log.e(DEBUG_TAG, "🎰 animateChipsToWinner: не найден seatContainer для winnerViewSeat=$winnerViewSeat")
            clearAllBetChips()
            return
        }
        
        val targetX = winnerSeatView.x + winnerSeatView.width / 2f
        val targetY = winnerSeatView.y + winnerSeatView.height / 2f
        
        // Собираем все видимые фишки ставок (кроме фишек победителя)
        val visibleChipSeats = mutableListOf<Int>()
        for (i in 0 until 7) {
            val container = betChipContainers.getOrNull(i)
            if (container?.visibility == View.VISIBLE) {
                visibleChipSeats.add(i)
            }
        }
        
        if (visibleChipSeats.isEmpty()) {
            Log.d(DEBUG_TAG, "🎰 Нет видимых фишек для анимации к победителю")
            return
        }
        
        Log.d(DEBUG_TAG, "🎰 Анимация фишек к победителю: winnerSeat=$winnerSeat, winnerViewSeat=$winnerViewSeat, chips=$visibleChipSeats")
        
        visibleChipSeats.forEachIndexed { index, viewSeat ->
            val container = betChipContainers[viewSeat] ?: return@forEachIndexed
            
            // Вычисляем относительное смещение от текущей позиции к победителю
            val startX = container.x
            val startY = container.y
            val deltaX = targetX - startX - container.width / 2f
            val deltaY = targetY - startY - container.height / 2f
            
            container.animate()
                .translationXBy(deltaX)
                .translationYBy(deltaY)
                .alpha(0.3f)
                .scaleX(0.7f)
                .scaleY(0.7f)
                .setDuration(600)
                .setStartDelay(500 + index * 50L) // Задержка 500ms чтобы игрок увидел комбинацию
                .setListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        container.visibility = View.GONE
                        container.alpha = 1f
                        container.scaleX = 1f
                        container.scaleY = 1f
                        container.translationX = 0f
                        container.translationY = 0f
                    }
                })
                .start()
        }
        
        currentBetChipViews.clear()
    }
    
    private fun animatePotToWinner(newState: NetState, oldState: NetState) {
        val oldPlayersMap = oldState.players.associateBy { it.seat }
        
        var winnerSeat = -1
        var maxGain = 0
        
        for (player in newState.players) {
            val oldPlayer = oldPlayersMap[player.seat]
            if (oldPlayer != null) {
                val gain = player.stack - oldPlayer.stack
                if (gain > maxGain) {
                    maxGain = gain
                    winnerSeat = player.seat
                }
            }
        }
        
        if (winnerSeat == -1 || maxGain <= 0) {
            Log.d(DEBUG_TAG, "🏆 Победитель не определен (нет изменений в стеке)")
            return
        }
        
        val viewSeat = mapServerSeatToViewSeat(winnerSeat, mySeat)
        val targetBadge = seatViews.getOrNull(viewSeat)
        
        if (targetBadge == null) {
            Log.d(DEBUG_TAG, "🏆 Badge победителя не найден: viewSeat=$viewSeat")
            return
        }
        
        Log.d(DEBUG_TAG, "🏆 ПОБЕДИТЕЛЬ: seat=$winnerSeat (viewSeat=$viewSeat), выигрыш=$maxGain")
        
        val sourceView = potChipsTarget ?: communityContainer
        val potAmount = oldState.pot
        
        if (potAmount <= 0) {
            Log.d(DEBUG_TAG, "🏆 Пот пустой, пропускаем анимацию")
            return
        }
        
        val chipSize = (36 * resources.displayMetrics.density).toInt()
        val chipImage = ImageView(this).apply {
            setImageResource(when {
                potAmount >= 5000 -> R.drawable.chip_5000
                potAmount >= 1000 -> R.drawable.chip_1000
                potAmount >= 500 -> R.drawable.chip_500
                potAmount >= 100 -> R.drawable.chip_100
                else -> R.drawable.chip_25
            })
            layoutParams = FrameLayout.LayoutParams(chipSize, chipSize)
        }
        
        val startX = sourceView.x + sourceView.width / 2f - chipSize / 2f
        val startY = sourceView.y + sourceView.height / 2f - chipSize / 2f
        
        chipImage.x = startX
        chipImage.y = startY
        chipImage.alpha = 0f
        chipImage.scaleX = 0.5f
        chipImage.scaleY = 0.5f
        
        rootLayout.addView(chipImage)
        
        val targetX = targetBadge.x + targetBadge.width / 2f - chipSize / 2f
        val targetY = targetBadge.y + targetBadge.height / 2f - chipSize / 2f
        
        chipImage.animate()
            .alpha(1f)
            .scaleX(1.2f)
            .scaleY(1.2f)
            .setDuration(200)
            .setListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    chipImage.animate()
                        .x(targetX)
                        .y(targetY)
                        .alpha(0f)
                        .scaleX(0.3f)
                        .scaleY(0.3f)
                        .setDuration(500)
                        .setListener(object : AnimatorListenerAdapter() {
                            override fun onAnimationEnd(animation: Animator) {
                                rootLayout.removeView(chipImage)
                            }
                        })
                        .start()
                }
            })
            .start()
    }

    private fun updatePocketImages() {
        if (detectedPocket.size >= 2) {
            val cardA = detectedPocket[0]
            val cardB = detectedPocket[1]
            
            // БЕЗОПАСНОСТЬ: Показываем РУБАШКИ, не открытые карты!
            ivPocketA_image.setImageResource(R.drawable.card_back)
            ivPocketA_image.visibility = View.VISIBLE
            ivPocketB_image.setImageResource(R.drawable.card_back)
            ivPocketB_image.visibility = View.VISIBLE
            
            pocketShown = false  // Карты закрыты (рубашки)
            Log.d(DEBUG_TAG, "✅ Карты отсканированы (рубашки): ${cardA.short()}, ${cardB.short()}")
        }
    }

    // ===================================================================
    // CAMERA PERMISSION REQUEST
    // ===================================================================
    
    private fun requestCameraPermission() {
        if (ContextCompat.checkSelfPermission(
                this,
                CAMERA_PERMISSION
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            // Permission is not granted - request it
            Log.d(DEBUG_TAG, "📷 Запрашиваю разрешение на камеру")
            ActivityCompat.requestPermissions(
                this,
                arrayOf(CAMERA_PERMISSION),
                CAMERA_REQUEST_CODE
            )
        } else {
            // Permission already granted
            Log.d(DEBUG_TAG, "✅ Разрешение на камеру уже дано")
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == CAMERA_REQUEST_CODE) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                Log.d(DEBUG_TAG, "✅ Camera permission granted")
                Toast.makeText(this, "Camera permission granted", Toast.LENGTH_SHORT).show()
            } else {
                Log.w(DEBUG_TAG, "❌ Camera permission denied")
                Toast.makeText(this, "Camera permission denied - scanning won't work", Toast.LENGTH_LONG).show()
            }
        }
    }

    // ===================================================================
    // ADD STACK FUNCTIONALITY
    // ===================================================================
    
    private fun showAddStackDialog() {
        val builder = AlertDialog.Builder(this)
        builder.setTitle("💰 Add Stack")
        builder.setMessage("Enter amount to add:")
        builder.setCancelable(true)
        
        val input = android.widget.EditText(this)
        input.inputType = android.text.InputType.TYPE_CLASS_NUMBER
        input.hint = "Amount (e.g. 1000)"
        builder.setView(input)
        
        builder.setPositiveButton("SEND REQUEST") { dialog, _ ->
            val amountText = input.text.toString().trim()
            if (amountText.isEmpty()) {
                Toast.makeText(this, "⚠️ Please enter amount", Toast.LENGTH_SHORT).show()
                return@setPositiveButton
            }
            
            val amount = amountText.toIntOrNull()
            if (amount == null || amount <= 0) {
                Toast.makeText(this, "⚠️ Invalid amount. Must be positive number", Toast.LENGTH_SHORT).show()
                return@setPositiveButton
            }
            
            sendAddStackRequest(amount)
            dialog.dismiss()
        }
        
        builder.setNegativeButton("CANCEL") { dialog, _ ->
            dialog.dismiss()
        }
        
        try {
            val dialog = builder.create()
            dialog.show()
        } catch (e: Exception) {
            Log.e(DEBUG_TAG, "❌ Failed to show add stack dialog: ${e.message}", e)
            Toast.makeText(this, "Error: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun showTipDialog() {
        val myStack = lastState?.players?.find { it.seat == mySeat }?.stack ?: 0
        
        val builder = AlertDialog.Builder(this)
        builder.setTitle("🎁 Tip Dealer")
        builder.setMessage("Your stack: $myStack\nEnter tip amount:")
        builder.setCancelable(true)
        
        val input = android.widget.EditText(this)
        input.inputType = android.text.InputType.TYPE_CLASS_NUMBER
        input.hint = "Amount (e.g. 5, 10, 25)"
        builder.setView(input)
        
        builder.setPositiveButton("SEND TIP") { dialog, _ ->
            val amountText = input.text.toString().trim()
            if (amountText.isEmpty()) {
                Toast.makeText(this, "⚠️ Please enter amount", Toast.LENGTH_SHORT).show()
                return@setPositiveButton
            }
            
            val amount = amountText.toIntOrNull()
            if (amount == null || amount <= 0) {
                Toast.makeText(this, "⚠️ Invalid amount. Must be positive number", Toast.LENGTH_SHORT).show()
                return@setPositiveButton
            }
            
            if (amount > myStack) {
                Toast.makeText(this, "⚠️ Not enough chips! Your stack: $myStack", Toast.LENGTH_SHORT).show()
                return@setPositiveButton
            }
            
            sendTipRequest(amount)
            dialog.dismiss()
        }
        
        builder.setNegativeButton("CANCEL") { dialog, _ ->
            dialog.dismiss()
        }
        
        try {
            val dialog = builder.create()
            dialog.show()
        } catch (e: Exception) {
            Log.e(DEBUG_TAG, "❌ Failed to show tip dialog: ${e.message}", e)
            Toast.makeText(this, "Error: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun sendTipRequest(amount: Int) {
        Log.d(DEBUG_TAG, "🎁 Sending TIP request: amount=$amount")
        val json = """{"type":"tip","amount":$amount}"""
        client?.sendRaw(json)
        Toast.makeText(this, "🎁 Tip $amount sent to dealer!", Toast.LENGTH_SHORT).show()
    }
    
    private fun sendAddStackRequest(amount: Int) {
        Log.d(DEBUG_TAG, "📤 Sending add stack request: $amount")
        
        try {
            client?.requestAddStack(amount)
            Toast.makeText(this, "✅ Request sent! Waiting for dealer approval...", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Log.e(DEBUG_TAG, "❌ Failed to send add stack request", e)
            Toast.makeText(this, "❌ Failed to send request", Toast.LENGTH_SHORT).show()
        }
    }
    
    // ===================================================================
    // IMMERSIVE MODE + PASSWORD LOCK (NO DEVICE OWNER REQUIRED)
    // ===================================================================
    
    private fun setupImmersiveMode() {
        // КРИТИЧНО: Используем максимально "липкий" immersive mode
        // Это предотвращает выход при свайпе снизу вверх
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            // Android 11+ (API 30+) - новый API
            window.setDecorFitsSystemWindows(false)
            window.insetsController?.let { controller ->
                controller.hide(
                    android.view.WindowInsets.Type.statusBars() 
                    or android.view.WindowInsets.Type.navigationBars()
                )
                controller.systemBarsBehavior = android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
            Log.d(DEBUG_TAG, "🔒 Immersive mode (API 30+): System UI hidden")
        } else {
            // Android 10 и ниже - старый API
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                or View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
            )
            Log.d(DEBUG_TAG, "🔒 Immersive mode (legacy): System UI hidden")
        }
    }
    
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // КРИТИЧНО: Мгновенно восстанавливаем immersive mode при любой потере фокуса
        if (hasFocus) {
            setupImmersiveMode()
        }
    }
    
    private fun setupKioskSecurity() {
        Log.d(DEBUG_TAG, "🔒 Setting up Kiosk security...")
        
        devicePolicyManager = getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
        adminComponentName = AcePokerDeviceAdmin.getComponentName(this)
        
        val isDeviceOwner = devicePolicyManager?.isDeviceOwnerApp(packageName) ?: false
        Log.d(DEBUG_TAG, "   📱 Is Device Owner: $isDeviceOwner")
        
        if (isDeviceOwner) {
            setupDeviceOwnerLockTask()
        } else {
            Log.d(DEBUG_TAG, "   - Immersive mode: ON (hides system UI)")
            Log.d(DEBUG_TAG, "   - Back button: Password protected (PIN: 1234)")
            Log.d(DEBUG_TAG, "   - Recent apps: Hidden (excludeFromRecents)")
            Log.d(DEBUG_TAG, "   ⚠️  Home/Recent buttons cannot be fully blocked without Device Owner")
            Log.d(DEBUG_TAG, "   ℹ️  For full kiosk mode, run: adb shell dpm set-device-owner com.example.acepoker/.admin.AcePokerDeviceAdmin")
        }
    }
    
    private fun setupDeviceOwnerLockTask() {
        val dpm = devicePolicyManager ?: return
        val admin = adminComponentName ?: return
        
        try {
            // КРИТИЧНО: Whitelist наше приложение И SystemUI для USB диалогов!
            val packagesToWhitelist = arrayOf(
                packageName,                    // Наше приложение
                "com.android.systemui"          // Разрешает USB permission диалоги!
            )
            
            dpm.setLockTaskPackages(admin, packagesToWhitelist)
            Log.d(DEBUG_TAG, "✅ Lock Task packages whitelisted: ${packagesToWhitelist.joinToString()}")
            
            // Отключаем ограничение на создание окон (чтобы USB диалог работал)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                try {
                    dpm.clearUserRestriction(admin, android.os.UserManager.DISALLOW_CREATE_WINDOWS)
                    Log.d(DEBUG_TAG, "✅ DISALLOW_CREATE_WINDOWS cleared - USB dialogs allowed")
                } catch (e: Exception) {
                    Log.w(DEBUG_TAG, "⚠️ Could not clear DISALLOW_CREATE_WINDOWS: ${e.message}")
                }
            }
            
            // Запускаем Lock Task Mode
            startLockTask()
            isLockTaskActive = true
            
            Log.d(DEBUG_TAG, "🔒 DEVICE OWNER KIOSK MODE ACTIVATED!")
            Log.d(DEBUG_TAG, "   ✅ Home button: BLOCKED")
            Log.d(DEBUG_TAG, "   ✅ Recent Apps: BLOCKED")
            Log.d(DEBUG_TAG, "   ✅ USB dialogs: ALLOWED (SystemUI whitelisted)")
            Log.d(DEBUG_TAG, "   ✅ Exit: Only via PIN (1234)")
            
        } catch (e: Exception) {
            Log.e(DEBUG_TAG, "❌ Failed to setup Lock Task Mode: ${e.message}", e)
            Toast.makeText(this, "❌ Ошибка Lock Task: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
    
    private fun stopLockTaskIfActive() {
        if (isLockTaskActive) {
            try {
                stopLockTask()
                isLockTaskActive = false
                Log.d(DEBUG_TAG, "🔓 Lock Task Mode stopped")
            } catch (e: Exception) {
                Log.e(DEBUG_TAG, "❌ Failed to stop Lock Task: ${e.message}", e)
            }
        }
    }
    
    /**
     * Снимает Device Owner статус и полностью разблокирует планшет.
     * Используется при вводе ADMIN PIN (0000).
     * После этого приложение можно удалить обычным способом.
     */
    private fun clearDeviceOwnerAndExit() {
        try {
            val devicePolicyManager = getSystemService(Context.DEVICE_POLICY_SERVICE) as android.app.admin.DevicePolicyManager
            
            // Проверяем что мы Device Owner
            if (devicePolicyManager.isDeviceOwnerApp(packageName)) {
                Log.d(DEBUG_TAG, "🔓 Clearing Device Owner status...")
                
                // Сначала останавливаем Lock Task
                stopLockTaskIfActive()
                
                // Снимаем Lock Task packages
                val componentName = android.content.ComponentName(this, com.example.acepoker.admin.AcePokerDeviceAdmin::class.java)
                try {
                    devicePolicyManager.setLockTaskPackages(componentName, arrayOf())
                    Log.d(DEBUG_TAG, "   ✅ Lock Task packages cleared")
                } catch (e: Exception) {
                    Log.w(DEBUG_TAG, "   ⚠️ Could not clear Lock Task packages: ${e.message}")
                }
                
                // Снимаем Device Owner статус
                devicePolicyManager.clearDeviceOwnerApp(packageName)
                
                Log.d(DEBUG_TAG, "✅ DEVICE OWNER CLEARED! Tablet is now unlocked.")
                Toast.makeText(this, "✅ Планшет разблокирован!\nТеперь можно удалить приложение.", Toast.LENGTH_LONG).show()
                
                // Выходим из приложения
                isExitingApp = true
                client?.disconnect()
                finishAffinity()
            } else {
                Log.d(DEBUG_TAG, "ℹ️ App is not Device Owner - just exiting normally")
                Toast.makeText(this, "ℹ️ Приложение не является Device Owner", Toast.LENGTH_SHORT).show()
                
                // Обычный выход
                isExitingApp = true
                stopLockTaskIfActive()
                client?.disconnect()
                goToSignUp()
            }
        } catch (e: Exception) {
            Log.e(DEBUG_TAG, "❌ Failed to clear Device Owner: ${e.message}", e)
            Toast.makeText(this, "❌ Ошибка снятия Device Owner: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
    
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // Intercept Back button - show password dialog instead of exiting
        Log.d(DEBUG_TAG, "⚠️ Back button pressed - showing exit password dialog")
        showExitPasswordDialog()
    }
    
    private fun showExitPasswordDialog() {
        val builder = AlertDialog.Builder(this)
        builder.setTitle("🔒 Выход из игры")
        builder.setMessage("Введите PIN код для выхода:")
        builder.setCancelable(true) // Allow dismissal by touching outside or Back
        
        // Create PIN input field
        val input = android.widget.EditText(this)
        input.inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD
        input.hint = "PIN код"
        builder.setView(input)
        
        // EXIT button - check PIN
        builder.setPositiveButton("ВЫЙТИ") { dialog, _ ->
            val enteredPin = input.text.toString()
            
            // PIN CODE (можно изменить на свой)
            val CORRECT_PIN = "1234"
            val ADMIN_PIN = "0000"  // Специальный PIN для снятия Device Owner
            
            if (enteredPin == ADMIN_PIN) {
                // ADMIN PIN - снимаем Device Owner и разблокируем планшет полностью
                Log.d(DEBUG_TAG, "🔓 ADMIN PIN entered - clearing Device Owner!")
                clearDeviceOwnerAndExit()
            } else if (enteredPin == CORRECT_PIN) {
                Log.d(DEBUG_TAG, "✅ Correct PIN - allowing exit")
                Toast.makeText(this, "✅ Выход разрешен", Toast.LENGTH_SHORT).show()
                
                // Set flag to allow app exit
                isExitingApp = true
                
                // Stop Lock Task Mode if active
                stopLockTaskIfActive()
                
                // Disconnect from server and return to SignUp
                client?.disconnect()
                goToSignUp()
            } else {
                Log.w(DEBUG_TAG, "❌ Incorrect PIN: $enteredPin")
                Toast.makeText(this, "❌ Неверный PIN код!", Toast.LENGTH_SHORT).show()
            }
            dialog.dismiss()
        }
        
        // CANCEL button
        builder.setNegativeButton("ОТМЕНА") { dialog, _ ->
            Log.d(DEBUG_TAG, "🔒 Exit cancelled - staying in game")
            dialog.dismiss()
        }
        
        try {
            val dialog = builder.create()
            dialog.show()
            Log.d(DEBUG_TAG, "✅ Exit password dialog shown")
        } catch (e: Exception) {
            Log.e(DEBUG_TAG, "❌ Failed to show exit dialog: ${e.message}", e)
            Toast.makeText(this, "Ошибка показа диалога: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
}

