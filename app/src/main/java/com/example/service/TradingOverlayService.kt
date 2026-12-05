package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.MainActivity
import com.example.R
import com.example.domain.model.ObservationPhase
import com.example.domain.model.SignalDirection
import com.example.domain.model.SignalStatus
import com.example.ui.components.CompactSignalCard
import com.example.ui.components.HdLogoEmblem
import com.example.ui.theme.HdBearishRed
import com.example.ui.theme.HdCyberMint
import com.example.ui.theme.HdNeonGreen
import com.example.ui.theme.HdWaitAmber
import com.example.ui.theme.HdTradingTheme
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.viewmodel.TradingSessionCoordinator
import kotlin.math.roundToInt

/**
 * Genuine Android SYSTEM_ALERT_WINDOW Foreground Service displaying a compact,
 * rock-steady draggable floating HD AI logo at the upper-right and an ultra-compact
 * Market Signal Card that never blocks your trading chart.
 */
class TradingOverlayService : Service(), LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {

    companion object {
        const val ACTION_START_OVERLAY = "com.example.action.START_OVERLAY"
        const val ACTION_ENABLE_PROJECTION = "com.example.action.ENABLE_PROJECTION"
        const val ACTION_STOP_OVERLAY = "com.example.action.STOP_OVERLAY"

        private const val CHANNEL_ID = "hd_trading_overlay_channel"
        private const val NOTIFICATION_ID = 7001

        fun startOverlay(context: Context) {
            val intent = Intent(context, TradingOverlayService::class.java).apply {
                action = ACTION_START_OVERLAY
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun notifyProjectionReady(context: Context) {
            val intent = Intent(context, TradingOverlayService::class.java).apply {
                action = ACTION_ENABLE_PROJECTION
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stopOverlay(context: Context) {
            context.stopService(Intent(context, TradingOverlayService::class.java))
        }
    }

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val savedStateRegistryController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry get() = savedStateRegistryController.savedStateRegistry

    private lateinit var windowManager: WindowManager
    private lateinit var coordinator: TradingSessionCoordinator
    private var overlayView: ComposeView? = null
    private var scanLineOverlayView: ComposeView? = null
    private var overlayParams: WindowManager.LayoutParams? = null

    override fun onCreate() {
        super.onCreate()
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)

        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        coordinator = TradingSessionCoordinator.getInstance(this)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_OVERLAY -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_ENABLE_PROJECTION -> {
                startServiceInForeground(withMediaProjection = true)
                val ok = MediaProjectionController.initializeProjection(this)
                coordinator.onProjectionInitResult(ok, MediaProjectionController.lastError.value)
            }
            else -> {
                startServiceInForeground(withMediaProjection = MediaProjectionController.hasPermission.value)
            }
        }

        if (Settings.canDrawOverlays(this)) {
            attachFloatingViewsIfNeeded()
            coordinator.setOverlayRunning(true)
        }
        return START_STICKY
    }

    private fun startServiceInForeground(withMediaProjection: Boolean) {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            var type = ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            if (withMediaProjection) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            startForeground(NOTIFICATION_ID, notification, type)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun attachFloatingViewsIfNeeded() {
        if (overlayView != null) return

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        // Full-screen non-touchable scan line overlay (only visible during 1-second capture scan)
        val scanParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )
        val scanView = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@TradingOverlayService)
            setViewTreeViewModelStoreOwner(this@TradingOverlayService)
            setViewTreeSavedStateRegistryOwner(this@TradingOverlayService)
            setContent {
                HdTradingTheme {
                    OverlayScanLineContent(coordinator = coordinator)
                }
            }
        }
        scanLineOverlayView = scanView
        windowManager.addView(scanView, scanParams)

        // Draggable floating HD Logo + Ultra-Compact Signal Card at upper-right
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = 16
            y = 110
        }
        overlayParams = params

        val mainView = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@TradingOverlayService)
            setViewTreeViewModelStoreOwner(this@TradingOverlayService)
            setViewTreeSavedStateRegistryOwner(this@TradingOverlayService)
            setContent {
                HdTradingTheme {
                    FloatingAssistantOverlayContent(
                        coordinator = coordinator,
                        onDrag = { dx, dy ->
                            val dm = resources.displayMetrics
                            // Clamp using the actual measured overlay dimensions so the
                            // slightly wider card remains reachable on narrow phones.
                            val viewWidth = this.width.takeIf { it > 0 } ?: 172
                            val viewHeight = this.height.takeIf { it > 0 } ?: 180
                            val maxX = (dm.widthPixels - viewWidth - 8).coerceAtLeast(8)
                            val maxY = (dm.heightPixels - viewHeight - 8).coerceAtLeast(48)
                            params.x = (params.x - dx.roundToInt()).coerceIn(8, maxX)
                            params.y = (params.y + dy.roundToInt()).coerceIn(48, maxY)
                            runCatching { windowManager.updateViewLayout(this, params) }
                        }
                    )
                }
            }
        }
        overlayView = mainView
        windowManager.addView(mainView, params)
    }

    override fun onDestroy() {
        super.onDestroy()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        overlayView?.let { runCatching { windowManager.removeView(it) } }
        scanLineOverlayView?.let { runCatching { windowManager.removeView(it) } }
        overlayView = null
        scanLineOverlayView = null
        coordinator.setOverlayRunning(false)
        MediaProjectionController.releaseResources()
        store.clear()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "HD Trading Pro Bot Overlay",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps the HD AI floating assistant and screen analyzer active"
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java)
        val pending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = Intent(this, TradingOverlayService::class.java).apply {
            action = ACTION_STOP_OVERLAY
        }
        val stopPending = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("HD TRADING PRO BOT")
            .setContentText("HD AI Floating Assistant Active")
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentIntent(pending)
            .addAction(0, "Stop Overlay", stopPending)
            .setOngoing(true)
            .build()
    }
}

@Composable
private fun FloatingAssistantOverlayContent(
    coordinator: TradingSessionCoordinator,
    onDrag: (Float, Float) -> Unit
) {
    val session by coordinator.sessionState.collectAsState()
    val settings by coordinator.userSettings.collectAsState()
    val hidden by coordinator.captureHidden.collectAsState()
    if (hidden) return
    val isScanning = session.phase == ObservationPhase.SCANNING

    val dir = session.latestAnalysis?.signalDirection
    val v81Status = session.signalStatus
    // V10: minimized pill uses the same 3-way consensus as the big card
    val consensus = remember(session) { com.example.domain.engine.ConsensusEngine.fromSession(session) }
    val confUp = consensus != null && consensus.confirmed && consensus.direction == com.example.domain.model.SignalDirection.UP
    val confDown = consensus != null && consensus.confirmed && consensus.direction == com.example.domain.model.SignalDirection.DOWN
    val badgeAccent = when {
        isScanning -> HdCyberMint
        confUp -> HdNeonGreen
        confDown -> HdBearishRed
        v81Status == SignalStatus.DATA_INVALID || v81Status == SignalStatus.INSUFFICIENT_DATA -> HdWaitAmber
        else -> HdCyberMint // Neutral/Original color for WAIT (never Green/Red unless CONFIRMED)
    }

    Column(
        horizontalAlignment = Alignment.End,
        modifier = Modifier.padding(2.dp)
    ) {
        // Compact, steady Draggable Circular HD Logo Badge (rotates smoothly when scanning)
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        onDrag(dragAmount.x, dragAmount.y)
                    }
                }
                .clickable {
                    if (!session.isPanelExpanded) {
                        coordinator.startScanSession(requireExternalScreenCapture = true)
                    } else {
                        coordinator.minimizePanel()
                    }
                }
        ) {
            HdLogoEmblem(
                size = settings.overlayBadgeSizeDp.coerceIn(36, 56).dp,
                isScanning = isScanning,
                accentColor = badgeAccent
            )
        }

        // Tiny 1-word status pill under logo when minimized (never jumps or expands width)
        if (!session.isPanelExpanded) {
            val pillText = when {
                isScanning -> "SCAN..."
                confUp -> "▲ UP ${consensus?.upPct ?: ""}%"
                confDown -> "▼ DOWN ${consensus?.downPct ?: ""}%"
                v81Status == SignalStatus.DATA_INVALID -> "NO DATA"
                else -> "WAIT"
            }
            Text(
                text = pillText,
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 8.sp,
                color = badgeAccent,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .background(Color.Black.copy(alpha = 0.78f), CircleShape)
                    .border(0.6.dp, badgeAccent.copy(alpha = 0.5f), CircleShape)
                    .padding(horizontal = 6.dp, vertical = 1.dp)
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Ultra-Compact Signal Card directly below the HD logo
        AnimatedVisibility(
            visible = session.isPanelExpanded,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            CompactSignalCard(
                sessionState = session,
                onAnalyze = { coordinator.startScanSession(requireExternalScreenCapture = true) },
                onToggleNextCandle = { coordinator.triggerNextCandleAnalysis() },
                onExplainBengali = { coordinator.explainCurrentAnalysisInBengali() },
                onScanAgain = { coordinator.startScanSession(requireExternalScreenCapture = true) },
                onMinimize = { coordinator.minimizePanel() },
                onClose = { coordinator.closeSession() },
                onWin = { coordinator.recordResult(true) },
                onLoss = { coordinator.recordResult(false) }
            )
        }
    }
}

@Composable
private fun OverlayScanLineContent(coordinator: TradingSessionCoordinator) {
    val session by coordinator.sessionState.collectAsState()
    val hidden by coordinator.captureHidden.collectAsState()
    if (hidden || session.phase != ObservationPhase.SCANNING) return

    val infiniteTransition = rememberInfiniteTransition(label = "overlay_laser")
    val yFrac by infiniteTransition.animateFloat(
        initialValue = 0.12f,
        targetValue = 0.82f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "laser_frac"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.22f))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val y = size.height * yFrac
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        HdNeonGreen.copy(alpha = 0.28f),
                        Color.Transparent
                    ),
                    startY = y - 24f,
                    endY = y + 24f
                ),
                topLeft = Offset(0f, y - 24f),
                size = androidx.compose.ui.geometry.Size(size.width, 48f)
            )
            drawLine(
                color = HdNeonGreen,
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 3f
            )
        }

        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "HD AI SCANNING...",
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                letterSpacing = 1.2.sp,
                color = HdNeonGreen,
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.72f), CircleShape)
                    .padding(horizontal = 14.dp, vertical = 5.dp)
            )
        }
    }
}
