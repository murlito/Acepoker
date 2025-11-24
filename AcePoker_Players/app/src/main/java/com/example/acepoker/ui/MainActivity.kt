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
import com.example.acepoker.R
import com.example.acepoker.admin.KioskAdminReceiver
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

    // --- КОНСТАНТЫ ДЛЯ ФИШЕК ---
    private val chipDrawables = mapOf(
        1000 to R.drawable.chip_100,
        500 to R.drawable.chip_100,
        100 to R.drawable.chip_100,
        25 to R.drawable.chip_25,
        5 to R.drawable.chip_5,
        1 to R.drawable.chip_1
    )
    private val chipDenominations = listOf(1000, 500, 100, 25, 5, 1)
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
    private lateinit var ivActionBlock: View
    private lateinit var btnAction: View
    private lateinit var tvActionLabel: TextView
    private lateinit var btnAdd: Button
    private lateinit var btn2x: Button
    private lateinit var btn3x: Button
    private lateinit var btn5x: Button
    private lateinit var btnPlus: Button
    private lateinit var btnMinus: Button
    private var isRaiseMode = false
    private var client: PokerClient? = null
    private var mySeat: Int = -1
    private var myName: String? = null
    private var lastState: NetState? = null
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
    private var currentRaiseAmount = 0
    // ----------------------------------------

    // --- ПЕРЕМЕННАЯ ДЛЯ ОТОБРАЖЕНИЯ ДЕЙСТВИЙ И ФИШЕК СТАВОК ---
    private val stackRevertRunnables = mutableMapOf<TextView, Runnable>()
    private val currentBetChipViews = mutableMapOf<Int, MutableList<View>>() // Ключ = viewSeat
    // ----------------------------------------

    // --- НОВАЯ ПЕРЕМЕННАЯ ДЛЯ ХРАНЕНИЯ МЕСТА ДИЛЕРА ---
    private var currentDealerSeat: Int = -1
    // ---------------------------------------------
    
    // --- USB QR SCANNER VARIABLES ---
    private lateinit var cameraContainer: View
    private lateinit var cameraPreview: android.view.TextureView
    private lateinit var tvScanningOverlay: TextView
    private var usbScannerController: com.example.acepoker.usb.USBScannerController? = null
    private var usbCameraService: com.example.acepoker.usb.USBCameraService? = null
    private var networkSwitcher: com.example.acepoker.network.NetworkSwitcher? = null
    private val detectedPocket = mutableListOf<com.example.acepoker.game.GCard>()
    private var shouldScan = false
    private var lastScannedStage: String? = null  // Stage когда были отсканированы карты
    // ---------------------------------------------
    
    // --- SECRET EXIT ZONE VARIABLES ---
    private lateinit var secretExitZone: View
    private var tapCount = 0
    private var lastTapTime = 0L
    private val TAP_TIMEOUT = 3000L
    private val REQUIRED_TAPS = 5
    // ---------------------------------------------

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Log.d(DEBUG_TAG, "--- MainActivity.kt ЗАПУЩЕНА (ВЕРСИЯ БЕЗ КАМЕРЫ, ИСПРАВЛЕНА ОШИBKА ДИЛЕРА) ---")
        setContentView(R.layout.activity_main)
        
        // ===== KIOSK MODE INITIALIZATION =====
        // ВАЖНО! Не включаем KIOSK режим пока не получено USB разрешение
        // Это позволит появиться диалогу USB разрешения при первом запуске
        val prefs = getSharedPreferences("acepoker_settings", Context.MODE_PRIVATE)
        val usbPermissionObtained = prefs.getBoolean("usb_permission_obtained", false)
        
        if (usbPermissionObtained) {
            Log.d(DEBUG_TAG, "✅ USB разрешение получено ранее - включаем KIOSK режим")
            setupKioskMode()
        } else {
            Log.d(DEBUG_TAG, "⏸️ USB разрешение ещё не получено - KIOSK режим ОТКЛЮЧЕН")
            Log.d(DEBUG_TAG, "   Диалог USB разрешения сможет появиться")
            Log.d(DEBUG_TAG, "   KIOSK режим включится автоматически после получения разрешения")
        }
        // =====================================

        try { rootLayout = findViewById(R.id.root) }
        catch (e: ClassCastException) { Log.e(DEBUG_TAG, "ОШИКА: R.id.root должен быть ConstraintLayout!", e); finish(); return }

        bindViews() // Инициализация переменных View
        
        // Setup secret exit zone (tap 5 times quickly)
        setupSecretExitZone()

        // Установка начальной видимости DOPO bindViews()
        pocketContainer.visibility = View.GONE
        communityContainer.visibility = View.INVISIBLE

        // ===== REQUEST CAMERA PERMISSION =====
        requestCameraPermission()
        // =====================================

        setupListeners()
        storeInitialCardPositions()
        setupActionBlock() // <-- Вызываем настройку анимации
        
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
                        // Update state only - NO UI manipulation
                        if (detectedPocket.size < totalScanned) {
                            detectedPocket.add(card)
                        }
                        
                        // Background scanning: silent operation, let safeUiUpdate handle UI
                        Log.d(DEBUG_TAG, "📷 Background scan: карта $totalScanned/2: ${card.short()}")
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
                            
                            // КРИТИЧНО: Показываем РУБАШКИ в pocketContainer
                            // Игрок сможет открыть карты через touch-and-hold
                            ivPocketA_image.setImageResource(R.drawable.card_back)
                            ivPocketA_image.visibility = View.VISIBLE
                            ivPocketB_image.setImageResource(R.drawable.card_back)
                            ivPocketB_image.visibility = View.VISIBLE
                            pocketContainer.visibility = View.VISIBLE
                            pocketShown = false  // false = РУБАШКИ (можно открыть через hold)
                            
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
                    
                    // ВАЖНО! Сохраняем что USB разрешение получено
                    val prefs = getSharedPreferences("acepoker_settings", Context.MODE_PRIVATE)
                    val alreadyObtained = prefs.getBoolean("usb_permission_obtained", false)
                    
                    if (!alreadyObtained) {
                        Log.d(DEBUG_TAG, "🎉 USB РАЗРЕШЕНИЕ ПОЛУЧЕНО ВПЕРВЫЕ!")
                        Log.d(DEBUG_TAG, "   Сохраняем флаг и включаем KIOSK режим...")
                        
                        prefs.edit().putBoolean("usb_permission_obtained", true).apply()
                        
                        runOnUiThread {
                            Toast.makeText(this@MainActivity, "✅ USB камера подключена!\n🔒 Включаем KIOSK режим...", Toast.LENGTH_LONG).show()
                            
                            // Включаем KIOSK режим теперь когда разрешение получено
                            setupKioskMode()
                        }
                    }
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
    } // Конец onCreate

    // =================== Callbacks ===================
    override fun onTableState(newState: NetState) { processStateUpdate(newState) }
    override fun onHoleCards(msg: HoleCards) {
        val currentState = lastState ?: return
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
            val waitingPlayers = newState.players.map { it.copy(cards = emptyList()) }
            val finalState = newState.copy(players = waitingPlayers, board = emptyList())
            val oldState = lastState; lastState = finalState
            runOnUiThread { safeUiUpdate(finalState, oldState) }
            return
        }

        val oldBySeat = lastState?.players?.associateBy { it.seat } ?: emptyMap()
        val myCardsToPreserve: List<String> = newHoleCards ?: oldBySeat[mySeat]?.cards ?: newState.players.firstOrNull { it.seat == mySeat }?.cards ?: emptyList()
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

        // КРИТИЧНО: БЕЗУСЛОВНО сбрасываем карты и stage при ЛЮБОЙ новой руке или окончании руки
        // Это гарантирует что старые карты НЕ будут считаться актуальными
        if (isNewHandStarting || handJustEnded) {
            detectedPocket.clear()
            lastScannedStage = null
            shouldScan = false
            pocketShown = false
            Log.d(DEBUG_TAG, "🔄 СБРОС КАРТ И STAGE: isNewHandStarting=$isNewHandStarting, handJustEnded=$handJustEnded")
        }
        
        // ВАЖНО: Если карты отсканированы НО stage ещё не установлен - устанавливаем ТЕКУЩИЙ stage
        // Это гарантирует что lastScannedStage соответствует АКТУАЛЬНОЙ раздаче
        if (detectedPocket.size >= 2 && lastScannedStage == null && isHandInProgress) {
            lastScannedStage = state.stage
            Log.d(DEBUG_TAG, "✅ Stage установлен после сканирования: ${lastScannedStage}")
        }

        if (isNewHandStarting) { clearAllBetChips() }

        tvPot.text = "Pot: ${state.pot}"

        updatePlayerBadges(state.players, state.activeSeat, oldState)
        updateCommunityCards(state)

        if (!haveMySeat) { hideAllHoleCards(); pocketContainer.visibility = View.GONE; return }

        val me = state.players.find { it.seat == mySeat }
        
        // =========================================================
        // QR SCANNER LOGIC - КАРТЫ ТОЛЬКО ИЗ QR СКАНИРОВАНИЯ!
        // =========================================================
        if (isNewHandStarting && me != null && !me.folded) {
            // Начинается новая рука - запуск камеры для сканирования
            // detectedPocket, lastScannedStage, pocketShown, shouldScan уже сброшены в начале safeUiUpdate
            Log.d(DEBUG_TAG, "🎬 START HAND - запуск камеры для сканирования")
            
            try {
                
                // Скрываем карты (они появятся ТОЛЬКО после сканирования)
                pocketContainer.visibility = View.GONE
                cameraContainer.visibility = View.GONE
                
                // Сброс позиций анимации и изображений
                hidePocketFan()
                ivPocketA.animate().cancel(); ivPocketB.animate().cancel()
                ivPocketA.x = 0f; ivPocketA.y = 0f
                ivPocketB.x = 0f; ivPocketB.y = 0f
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
                
                // Сброс состояния детектора
                usbScannerController?.reset()
                
                // Запуск камеры: ПРИНУДИТЕЛЬНО показываем контейнер
                shouldScan = true
                tvScanningOverlay.visibility = View.VISIBLE  // ← Показываем "SCANNING..."
                cameraContainer.visibility = View.VISIBLE    // ← ПРИНУДИТЕЛЬНО показываем (красный фон для теста)
                
                Log.d(DEBUG_TAG, "   📺 cameraContainer FORCED VISIBLE")
                Log.d(DEBUG_TAG, "   📺 cameraContainer size (before layout): ${cameraContainer.width}x${cameraContainer.height}")
                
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
                // ✅ ОДНА КАРТА - продолжаем сканирование (показываем SCANNING...)
                shouldScan = true
                tvScanningOverlay.visibility = View.VISIBLE  // ← Продолжаем показывать "SCANNING..."
                cameraContainer.visibility = View.VISIBLE    // ← Камера продолжает работать
                pocketContainer.visibility = View.GONE  // Прячем пока обе не отсканированы
                Log.d(DEBUG_TAG, "📷 Одна карта отсканирована - ждём вторую")
                
            } else {
                // ⏳ НЕТ ОТСКАНИРОВАННЫХ КАРТ - камера работает в background
                cameraContainer.visibility = View.GONE  // ← BACKGROUND MODE!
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
        if (isNewHandStarting) {
            animateDealHoleCards(state.players)
        } else {
            updatePlayerHoleCards(state.players, isHandInProgress)
        }
        // =================== КОНЕЦ ИСПРАВЛЕНИЯ ===================


        if (isHandInProgress && me != null && !me.folded) {
            val myBet = me.bet
            
            // НОВАЯ ЛОГИКА: Инициализация диапазона ставок при показе action block
            if (state.activeSeat == mySeat) {
                // ИСПРАВЛЕНИЕ: Минимум слайдера всегда = сумма для CALL
                val callAmount = (state.toCall - myBet).coerceAtLeast(0)
                minBetAmount = callAmount  // Минимум слайдера = call amount
                
                // Максимум = весь стек игрока + его текущая ставка
                maxBetAmount = (me.stack + myBet).coerceAtLeast(minBetAmount.coerceAtLeast(1))
                
                // Устанавливаем начальную позицию слайдера на минимум (CALL/CHECK)
                if (currentRaiseAmount < minBetAmount || currentRaiseAmount > maxBetAmount) {
                    currentRaiseAmount = minBetAmount
                    raiseSlider.progress = 0
                }
                
                // Обновляем текст кнопки (CALL/CHECK при progress==0, RAISE при progress>0)
                updateRaiseAmount(currentRaiseAmount)
                
                ivActionBlock.visibility = View.VISIBLE
                Log.d(DEBUG_TAG, "Action block shown: callAmount=$callAmount, min=$minBetAmount, max=$maxBetAmount, current=$currentRaiseAmount")
            } else {
                ivActionBlock.visibility = View.GONE
            }

            if (roundJustEnded) animateChipsToPot()
        } else {
            ivActionBlock.visibility = View.GONE
            if (handJustEnded) animateChipsToPot()
        }
    }

    // =================== Other code (UI helpers etc.) ===================

    override fun onResume() {
        super.onResume()
        
        // Restore fullscreen immersive mode
        enableFullscreenMode()
        
        // Check and restart Lock Task Mode if needed (only if Device Owner configured)
        val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
        if (dpm != null && dpm.isDeviceOwnerApp(packageName) && dpm.isLockTaskPermitted(packageName)) {
            try {
                val activityManager = getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                val lockTaskModeState = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    activityManager?.lockTaskModeState ?: ActivityManager.LOCK_TASK_MODE_NONE
                } else {
                    @Suppress("DEPRECATION")
                    if (activityManager?.isInLockTaskMode == true) ActivityManager.LOCK_TASK_MODE_LOCKED 
                    else ActivityManager.LOCK_TASK_MODE_NONE
                }
                
                if (lockTaskModeState == ActivityManager.LOCK_TASK_MODE_NONE) {
                    // Lock Task Mode not active - restart it
                    startLockTask()
                    Log.d(DEBUG_TAG, "🔒 Lock Task Mode restarted in onResume()")
                }
            } catch (e: IllegalStateException) {
                Log.e(DEBUG_TAG, "❌ Failed to restart Lock Task Mode in onResume(): ${e.message}", e)
            } catch (e: SecurityException) {
                Log.e(DEBUG_TAG, "❌ Security exception restarting Lock Task Mode: ${e.message}", e)
            }
        }
        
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
        } catch(e: Exception) {
            Log.e(DEBUG_TAG, "Error finding community card views in boardInclude!", e)
        }
        
        // Camera scanner views
        cameraContainer = findViewById(R.id.cameraContainer)
        cameraPreview = findViewById(R.id.cameraPreview)
        tvScanningOverlay = findViewById(R.id.tvScanningOverlay)
        ivActionBlock = findViewById(R.id.ivActionBlock)
        ivActionBlock.elevation = 16 * resources.displayMetrics.density
        ivActionBlock.isClickable = true
        btnAction = findViewById(R.id.button_action)
        tvActionLabel = findViewById(R.id.tv_action_label)
        btnAdd = findViewById(R.id.btn_add)
        btn2x = findViewById(R.id.btn_2x)
        btn3x = findViewById(R.id.btn_3x)
        btn5x = findViewById(R.id.btn_5x)
        btnPlus = findViewById(R.id.btn_plus)
        btnMinus = findViewById(R.id.btn_minus)
        raiseContainer = findViewById(R.id.raiseContainer)
        raiseSlider = findViewById(R.id.raiseSlider)
        chipStackContainer = findViewById(R.id.chipStackContainer)
        raiseAmountText = findViewById(R.id.raiseAmountText)
        
        // Secret exit zone
        secretExitZone = findViewById(R.id.secretExitZone)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupListeners() {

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

        // Старые кнопки (скрыты, для обратной совместимости)
        btnAdd.setOnClickListener {
            Log.d(DEBUG_TAG, "--- ADD BIG BLIND (OLD) ---")
            val state = lastState
            val bigBlind = state?.bigBlind ?: 50
            updateRaiseAmount(currentRaiseAmount + bigBlind)
        }

        btn3x.setOnClickListener {
            Log.d(DEBUG_TAG, "--- 3X POT (OLD) ---")
            val pot = lastState?.pot ?: 0
            updateRaiseAmount(pot * 3)
        }
        raiseSlider.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    val range = maxBetAmount - minBetAmount
                    currentRaiseAmount = minBetAmount + ((range * progress) / 100)
                    currentRaiseAmount = currentRaiseAmount.coerceIn(minBetAmount, maxBetAmount)
                    raiseAmountText.text = currentRaiseAmount.toString()
                    updateChipStack(currentRaiseAmount)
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


    override fun onHandStarted(msg: HandStarted) {
        Log.d(DEBUG_TAG, "Новая рука началась. Дилер на месте: ${msg.dealerSeat}")
        currentDealerSeat = msg.dealerSeat
    }

    private fun updateCommunityCards(state: NetState) {
        // --- ИСПРАВЛЕНИЕ: (Шаг 4) ---
        // Эта функция должна показывать общие карты (Флоп, Терн, Ривер)
        Log.d(DEBUG_TAG, "Updating community cards: ${state.board}")
        communityContainer.visibility = if (state.board.isNotEmpty()) View.VISIBLE else View.INVISIBLE

        communityCardViews.forEachIndexed { index, imageView ->
            if (imageView == null) return@forEachIndexed

            if (index < state.board.size) {
                // Есть карта для этого ImageView
                imageView.setImageResource(resolveCardRes(state.board[index]))
                imageView.visibility = View.VISIBLE
            } else {
                // Нет карты, прячем ImageView
                imageView.visibility = View.INVISIBLE
            }
        }
        // --- КОНЕЦ ИСПРАВЛЕНИЯ ---
    }
    private fun storeInitialCardPositions() { /* ... код без изменений ... */ }
    private fun storePlayerHoleCardPositions() { /* ... код без изменений ... */ }

    // ===============================================
    // --- ИСПРАВЛЕНИЕ: (Шаг 4) ---
    // ===============================================
    private fun animateDealHoleCards(players: List<NetPlayer>) {
        // Так как код анимации сложный и его нет,
        // мы просто вызовем 'updatePlayerHoleCards',
        // чтобы карты оппонентов сразу появились.
        Log.d(DEBUG_TAG, "animateDealHoleCards: Показываем карты для ${players.size} игроков.")
        updatePlayerHoleCards(players, true) // true = 'isHandInProgress'
    }
    // =================== КОНЕЦ ИСПРАВЛЕНИЯ ===================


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
        // ... (код без изменений) ...
        if (code.isNullOrBlank()) return R.drawable.card_back
        val correctResourceName = code.lowercase()
        val resourceId = resources.getIdentifier(correctResourceName, "drawable", packageName)
        if (resourceId == 0) {
            Log.w(DEBUG_TAG, "Card resource not found for code: '$code' (tried '$correctResourceName')")
            runOnUiThread {
                if (!missingCardErrors.contains(correctResourceName)) {
                    Toast.makeText(applicationContext, "Missing card file: ${correctResourceName}.jpg (or .png)", Toast.LENGTH_SHORT).show()
                    missingCardErrors.add(correctResourceName)
                }
            }
            return R.drawable.card_back
        }
        return resourceId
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
            try { badgeView?.findViewById<TextView>(R.id.tvTimer)?.visibility = View.GONE } catch (e: Exception) {}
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
                    val timerText = try { badgeView.findViewById<TextView>(R.id.tvTimer) } catch (e: Exception) { null }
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
                                betAmountForChips = player.bet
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


                            if (betAmountForChips > 0) {
                                showBetChips(viewSeat, betAmountForChips, badgeView)
                            } else {
                                clearBetChips(viewSeat)
                            }
                        } else {
                            if (player.bet > 0 && isHandInProgress && !player.folded) {
                                showBetChips(viewSeat, player.bet, badgeView)
                            } else if (!isHandInProgress || player.folded) {
                                clearBetChips(viewSeat)
                            }
                            it.text = player.stack.toString()
                        }
                    } ?: Log.e(DEBUG_TAG,"stackTextView is null for viewSeat $viewSeat")
                    val targetAlpha: Float
                    if (isHandInProgress && player.seat == activeSeat) {
                        targetAlpha = 1.0f
                        timerText?.visibility = View.VISIBLE
                        
                        // Таймер запускается ТОЛЬКО если:
                        // 1. Это НЕ наш ход (player.seat != mySeat) - запускаем таймер сразу
                        // 2. Это НАШ ход (player.seat == mySeat) - запускаем таймер ТОЛЬКО после сканирования карт
                        val isOurTurn = (player.seat == mySeat)
                        // ВАЖНО: Проверяем что lastScannedStage установлен (не null) - это значит карты отсканированы для ТЕКУЩЕЙ руки
                        // НЕ проверяем конкретный stage, потому что stage меняется (PREFLOP→FLOP→TURN→RIVER)
                        val haveScannedCards = (detectedPocket.size >= 2) && (lastScannedStage != null)
                        
                        if (!isOurTurn) {
                            // Ход другого игрока - запускаем таймер сразу
                            if (playerTimer == null) {
                                Log.d(DEBUG_TAG, "⏱️ Таймер: ход игрока seat=${player.seat} (НЕ наш ход)")
                                startPlayerTimer(timerText)
                            }
                        } else if (haveScannedCards) {
                            // Наш ход И карты отсканированы - запускаем таймер
                            if (playerTimer == null) {
                                Log.d(DEBUG_TAG, "⏱️ Таймер: НАШ ход, карты отсканированы (cards=${detectedPocket.size}, scannedStage=${lastScannedStage})")
                                startPlayerTimer(timerText)
                            }
                        } else {
                            // Наш ход НО карты ещё не отсканированы - НЕ запускаем таймер
                            // ВАЖНО: Останавливаем таймер если он почему-то запущен
                            if (playerTimer != null) {
                                Log.d(DEBUG_TAG, "⏹️ ОСТАНАВЛИВАЕМ таймер - карты НЕ отсканированы!")
                                stopPlayerTimer()
                            }
                            Log.d(DEBUG_TAG, "⏸️ Таймер НЕ запущен: НАШ ход, карты НЕ отсканированы (cards=${detectedPocket.size}/2, scannedStage=${lastScannedStage})")
                        }
                        
                        pulseAnimation?.let { badgeView.startAnimation(it) }
                    } else if (isHandInProgress && player.folded) {
                        targetAlpha = 0.4f
                        timerText?.visibility = View.GONE
                    } else {
                        targetAlpha = 1.0f
                        timerText?.visibility = View.GONE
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
        val playersByServerSeat = players.associateBy { it.seat }

        for (serverSeat in 0 until MAX_SEATS) {

            val player = playersByServerSeat[serverSeat]
            val viewSeat = mapServerSeatToViewSeat(serverSeat, mySeat)

            val a = holeA.getOrNull(viewSeat) // <-- Используем getOrNull
            val b = holeB.getOrNull(viewSeat) // <-- Используем getOrNull
            if (a == null || b == null) continue // View не найдено

            // Определяем, должны ли карты быть видны
            val shouldShow = isHandInProgress && player != null && !player.folded

            if (shouldShow) {

                // ВАЖНО: На badge ВСЕГДА показываем РУБАШКИ (даже для локального игрока)
                // Открытые карты игрок видит только в большом pocketContainer внизу экрана
                a.setImageResource(R.drawable.card_back)
                b.setImageResource(R.drawable.card_back)

                a.visibility = View.VISIBLE
                b.visibility = View.VISIBLE
            } else {
                // Прячем карты
                a.visibility = View.INVISIBLE
                b.visibility = View.INVISIBLE
            }
        }
    }

    private fun hideAllHoleCards() {
        for (i in 0 until MAX_SEATS) {
            holeA[i]?.visibility = View.INVISIBLE
            holeB[i]?.visibility = View.INVISIBLE
        }
        Log.d(DEBUG_TAG, "Все карты на столе (holeA/B) скрыты.")
    }

    // =================== КОНЕЦ ИЗМЕНЕНИЯ ===================


    // =================== ИСПРАВЛЕНИЕ: Авто-фолд по таймеру ===================
    private fun startPlayerTimer(timerTextView: TextView?) {
        if (timerTextView == null) return
        stopPlayerTimer()
        playerTimer = object : CountDownTimer(30000, 1000) {
            override fun onTick(millisUntilFinished: Long) {
                timerTextView.text = (millisUntilFinished / 1000).toString()
            }
            override fun onFinish() {
                timerTextView.text = "0"
                // --- ДОБАВЛЕНО: Отправляем FOLD, если мы все еще активный игрок ---
                if (ivActionBlock.visibility == View.VISIBLE && (lastState?.activeSeat == mySeat)) {
                    Log.i(DEBUG_TAG, "Таймер вышел! Отправка auto-fold.")
                    client?.fold()
                }
            }
        }.start()
    }
    // =================== КОНЕЦ ИСПРАВЛЕНИЯ ===================


    private fun stopPlayerTimer() {
        playerTimer?.cancel()
        playerTimer = null
    }

    // --- ФУНКЦИИ ДЛЯ СЛАЙДЕРА СТАВКИ ---
    private fun showRaiseSlider() {
        if (isRaiseMode) return
        
        val state = lastState
        val me = state?.players?.find { it.seat == mySeat }
        if (state == null || me == null) return
        
        val myBet = me.bet
        minBetAmount = (state.minRaise.takeIf { it > 0 } ?: (state.toCall + 50)).coerceAtLeast(state.toCall + 1)
        maxBetAmount = (me.stack + myBet).coerceAtLeast(minBetAmount)
        currentRaiseAmount = minBetAmount
        
        raiseSlider.progress = 0
        raiseAmountText.text = currentRaiseAmount.toString()
        updateChipStack(currentRaiseAmount)
        
        isRaiseMode = true
        raiseContainer.visibility = View.VISIBLE
        tvActionLabel.text = "RAISE\n$currentRaiseAmount"
        
        Log.d(DEBUG_TAG, "Raise slider shown: min=$minBetAmount, max=$maxBetAmount")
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
            } else {
                tvActionLabel.text = "CHECK"
            }
        }
        
        Log.d(DEBUG_TAG, "Raise slider hidden")
    }
    
    private fun updateRaiseAmount(amount: Int) {
        // ИСПРАВЛЕНИЕ: Зажимаем amount в допустимый диапазон
        currentRaiseAmount = amount.coerceIn(minBetAmount, maxBetAmount)
        
        // ИСПРАВЛЕНИЕ: Синхронизируем slider progress
        val progress = if (maxBetAmount > minBetAmount) {
            ((currentRaiseAmount - minBetAmount) * 100) / (maxBetAmount - minBetAmount)
        } else {
            0
        }
        raiseSlider.progress = progress
        
        // Обновляем отображение суммы
        raiseAmountText.text = currentRaiseAmount.toString()
        updateChipStack(currentRaiseAmount)
        
        // ИСПРАВЛЕНИЕ: Правильная логика определения действия
        val state = lastState
        val me = state?.players?.find { it.seat == mySeat }
        
        if (state != null && me != null) {
            val myBet = me.bet
            val toCall = state.toCall
            val callAmount = (toCall - myBet).coerceAtLeast(0)
            
            // Если currentRaiseAmount == callAmount (или minBetAmount == callAmount)
            // → это CALL или CHECK
            if (currentRaiseAmount == callAmount && callAmount > 0) {
                // Это CALL
                tvActionLabel.text = "CALL\n$callAmount"
                isRaiseMode = false
            } else if (currentRaiseAmount == callAmount && callAmount == 0) {
                // Это CHECK
                tvActionLabel.text = "CHECK"
                isRaiseMode = false
            } else if (currentRaiseAmount > callAmount) {
                // Это RAISE
                tvActionLabel.text = "RAISE\n$currentRaiseAmount"
                isRaiseMode = true
            } else {
                // Fallback: если сумма меньше call → это fold (не должно происходить)
                tvActionLabel.text = "FOLD"
                isRaiseMode = false
            }
        } else {
            tvActionLabel.text = "RAISE\n$currentRaiseAmount"
            isRaiseMode = true
        }
        
        Log.d(DEBUG_TAG, "Raise amount updated: $currentRaiseAmount (min=$minBetAmount, max=$maxBetAmount, mode: ${if(isRaiseMode) "RAISE" else "CALL/CHECK"})")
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

    // --- ФУНКЦИИ ДЛЯ ФИШЕК СТАВКИ (БЕЗ ИЗМЕНЕНИЙ) ---
    private fun showBetChips(viewSeat: Int, amount: Int, badgeView: View) { /* ... */ }
    private fun clearBetChips(viewSeat: Int) { /* ... */ }
    private fun clearAllBetChips() { /* ... */ }
    private fun animateChipsToPot() {
        // ... (код без изменений) ...
        var targetX = communityContainer.x + communityContainer.width / 2f
        var targetY = communityContainer.y + communityContainer.height / 2f
        val chipSizePx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, BET_CHIP_SIZE_DP, resources.displayMetrics)
        targetX -= (chipSizePx / 2f)
        targetY -= (chipSizePx / 2f)
        val seatsWithChips = currentBetChipViews.keys.toList()
        if (seatsWithChips.isEmpty()) return
        Log.d(DEBUG_TAG, "Animating chips to pot for seats: $seatsWithChips")
        seatsWithChips.forEach { viewSeat ->
            val chipViews = currentBetChipViews.remove(viewSeat) ?: return@forEach
            chipViews.forEachIndexed { index, chipView ->
                chipView.animate()
                    .x(targetX)
                    .y(targetY)
                    .alpha(0.0f)
                    .scaleX(0.5f)
                    .scaleY(0.5f)
                    .setDuration(400)
                    .setStartDelay(index * 20L)
                    .setListener(object : AnimatorListenerAdapter() {
                        override fun onAnimationEnd(animation: Animator) {
                            try { (chipView.parent as? ViewGroup)?.removeView(chipView) } catch (e: Exception) {}
                        }
                    })
                    .start()
            }
        }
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
    
    // ===================================================================
    // SECRET EXIT ZONE - Admin exit via hidden tap zone
    // ===================================================================
    
    private fun setupSecretExitZone() {
        secretExitZone.setOnClickListener {
            val currentTime = System.currentTimeMillis()
            
            // Reset counter if too much time passed since last tap
            if (currentTime - lastTapTime > TAP_TIMEOUT) {
                tapCount = 0
                Log.d(DEBUG_TAG, "🔄 Tap counter reset (timeout)")
            }
            
            tapCount++
            lastTapTime = currentTime
            
            Log.d(DEBUG_TAG, "👆 Secret zone tapped: $tapCount/$REQUIRED_TAPS")
            
            if (tapCount >= REQUIRED_TAPS) {
                // 5 taps detected - show admin password dialog
                Log.d(DEBUG_TAG, "🔓 5 taps detected - showing admin dialog")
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
        
        Log.d(DEBUG_TAG, "✅ Secret exit zone configured (top-right corner)")
    }

    // ===================================================================
    // KIOSK MODE FUNCTIONS - Keep Screen On + Lock Task Mode
    // ===================================================================
    
    private fun setupKioskMode() {
        Log.d(DEBUG_TAG, "🔒 Setting up Kiosk Mode...")
        
        // 1. KEEP SCREEN ALWAYS ON (prevents screen timeout)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        Log.d(DEBUG_TAG, "✅ Screen will stay on")
        
        // 2. UNLOCK SCREEN (if locked) - show activity over lockscreen
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            
            // Request dismiss keyguard (callback is optional)
            val keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            keyguardManager?.requestDismissKeyguard(this, null)
            Log.d(DEBUG_TAG, "✅ Keyguard dismiss requested")
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            )
        }
        Log.d(DEBUG_TAG, "✅ Screen unlock configured")
        
        // 3. LOCK TASK MODE SETUP (requires Device Owner setup via ADB)
        val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
        val adminName = ComponentName(this, KioskAdminReceiver::class.java)
        
        // Only attempt Lock Task Mode if Device Owner is properly configured
        if (dpm != null && dpm.isDeviceOwnerApp(packageName)) {
            Log.d(DEBUG_TAG, "✅ This app is Device Owner - enabling Lock Task Mode")
            
            try {
                // FIRST: Whitelist this app for Lock Task Mode
                dpm.setLockTaskPackages(adminName, arrayOf(packageName))
                Log.d(DEBUG_TAG, "✅ App added to Lock Task whitelist")
                
                // THEN: Check if already in Lock Task Mode BEFORE calling startLockTask()
                val activityManager = getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                val alreadyLocked = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    activityManager?.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE
                } else {
                    @Suppress("DEPRECATION")
                    activityManager?.isInLockTaskMode == true
                }
                
                if (!alreadyLocked) {
                    startLockTask()
                    Log.d(DEBUG_TAG, "✅ Lock Task Mode ENABLED - HOME/Recent buttons hidden")
                } else {
                    Log.d(DEBUG_TAG, "✅ Lock Task Mode already active")
                }
            } catch (e: IllegalStateException) {
                Log.e(DEBUG_TAG, "❌ Failed to start Lock Task Mode: ${e.message}", e)
            } catch (e: SecurityException) {
                Log.e(DEBUG_TAG, "❌ Security exception starting Lock Task Mode: ${e.message}", e)
            }
        } else {
            // Device Owner NOT configured - kiosk mode unavailable
            Log.w(DEBUG_TAG, "⚠️⚠️⚠️ NOT Device Owner - Lock Task Mode DISABLED ⚠️⚠️⚠️")
            Log.w(DEBUG_TAG, "⚠️ Tablets can EXIT via HOME/BACK buttons!")
            Log.w(DEBUG_TAG, "⚠️ Setup: adb shell dpm set-device-owner $packageName/.admin.KioskAdminReceiver")
            
            // Show visible warning to staff that kiosk mode is not active
            Toast.makeText(
                this, 
                "⚠️ KIOSK MODE DISABLED\nDevice Owner setup required!\nSee KIOSK_MODE_SETUP.md", 
                Toast.LENGTH_LONG
            ).show()
        }
        
        // 4. ENABLE FULLSCREEN IMMERSIVE MODE (hide system bars)
        enableFullscreenMode()
    }
    
    private fun enableFullscreenMode() {
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            or View.SYSTEM_UI_FLAG_FULLSCREEN
            or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
        )
        Log.d(DEBUG_TAG, "✅ Fullscreen immersive mode enabled")
    }
    
    override fun onBackPressed() {
        // Show password dialog for admin exit
        showAdminPasswordDialog()
    }
    
    private fun showAdminPasswordDialog() {
        val builder = android.app.AlertDialog.Builder(this)
        builder.setTitle("Выход из Kiosk Mode")
        builder.setMessage("Введите пароль администратора:")
        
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
                Log.d(DEBUG_TAG, "✅ Correct admin password - exiting Kiosk Mode")
                Toast.makeText(this, "✅ Выход разрешён", Toast.LENGTH_SHORT).show()
                
                // Stop Lock Task Mode
                try {
                    stopLockTask()
                    Log.d(DEBUG_TAG, "✅ Lock Task Mode stopped")
                } catch (e: IllegalStateException) {
                    Log.w(DEBUG_TAG, "⚠️ Not in Lock Task Mode: ${e.message}")
                }
                
                // Exit application
                finish()
            } else {
                Log.w(DEBUG_TAG, "❌ Incorrect admin password")
                Toast.makeText(this, "❌ Неверный пароль!", Toast.LENGTH_SHORT).show()
            }
            dialog.dismiss()
        }
        
        // Cancel button
        builder.setNegativeButton("Отмена") { dialog, _ ->
            Log.d(DEBUG_TAG, "🔒 Admin exit cancelled")
            dialog.dismiss()
        }
        
        builder.show()
    }
    
    override fun onKeyLongPress(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            // Long press also shows password dialog
            showAdminPasswordDialog()
            return true
        }
        return super.onKeyLongPress(keyCode, event)
    }
    
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            // Restore fullscreen immersive mode when window regains focus
            enableFullscreenMode()
        }
    }
    
    // ===================================================================
    // END KIOSK MODE FUNCTIONS
    // ===================================================================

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
}

