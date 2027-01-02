package com.pill.island.overlay

import android.accessibilityservice.AccessibilityService
import android.app.ActivityOptions
import android.app.KeyguardManager
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Region
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.text.format.DateFormat
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.IntSize
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.pill.island.ServiceStatus
import com.pill.island.charging.ChargingMonitor
import com.pill.island.island.IslandAction
import com.pill.island.island.IslandItem
import com.pill.island.island.IslandState
import com.pill.island.islandState
import com.pill.island.pillSettings
import com.pill.island.settings.PillAdjustment
import com.pill.island.ui.PillTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalTime
import kotlin.math.max
import kotlin.math.min

/** Owns the one overlay window: where it is, how big it is, and when it is on screen. */
class OverlayController(private val service: AccessibilityService) : IslandHost {
    private val windowManager = service.getSystemService(WindowManager::class.java)
    private val keyguard = service.getSystemService(KeyguardManager::class.java)
    private val repository = service.pillSettings
    private val island = service.islandState
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val owner = OverlayOwner()

    private val screen = MutableStateFlow(screenOf(service.resources.configuration))
    private val locked = MutableStateFlow(
        keyguard.isKeyguardLocked ||
            !service.getSystemService(PowerManager::class.java).isInteractive,
    )
    private val metrics = MutableStateFlow<IslandMetrics?>(null)

    /** False from the moment something appears until the pill has shrunk back to idle. */
    private val restingIdle = MutableStateFlow(true)

    /** True while the window is enlarged for an animation. */
    private var isCanvas = false

    /** When the phone was last unlocked or turned. */
    private var returnedAt = 0L

    private val params = LayoutParams(
        0,
        0,
        LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        IDLE_FLAGS,
        PixelFormat.TRANSLUCENT,
    ).apply {
        title = "Pill"
        gravity = Gravity.TOP or Gravity.LEFT
        layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        // Otherwise the system would push the window below the status bar.
        fitInsetsTypes = 0
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            // The pill animates itself. The system must not slide the window as well.
            setCanPlayMoveAnimation(false)
        }
    }

    private val smoothBars = repository.settings.map { it.smoothBars }.distinctUntilChanged()

    private val view = ComposeView(service).apply {
        setViewTreeLifecycleOwner(owner)
        setViewTreeSavedStateRegistryOwner(owner)
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        visibility = View.GONE
        setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_OUTSIDE) island.collapse()
            false
        }
        setContent {
            val current by metrics.collectAsStateWithLifecycle()
            val state by island.state.collectAsStateWithLifecycle()
            val calibrating by repository.calibrating.collectAsStateWithLifecycle()
            val smooth by smoothBars.collectAsStateWithLifecycle(false)
            PillTheme {
                CompositionLocalProvider(LocalSmoothBars provides smooth) {
                    current?.let { Island(state, it, calibrating, this@OverlayController) }
                }
            }
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            locked.value = when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> true
                Intent.ACTION_USER_PRESENT -> false
                else -> keyguard.isKeyguardLocked
            }
        }
    }

    fun start() {
        windowManager.addView(view, params)
        ContextCompat.registerReceiver(
            service,
            screenReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        scope.launch {
            locked.collect { locked ->
                returnedAt = SystemClock.uptimeMillis()
                island.setCanShow(!locked)
            }
        }
        scope.launch {
            screen.collect {
                returnedAt = SystemClock.uptimeMillis()
                island.setLandscape(!it.portrait)
            }
        }
        scope.launch { repository.calibrating.collect(island::setPositioning) }
        scope.launch {
            repository.settings.map { it.showCharging }.distinctUntilChanged().collectLatest { on ->
                if (on) ChargingMonitor(service, island).run()
            }
        }
        scope.launch {
            island.state.collect { state ->
                if (state == IslandState.Idle) return@collect
                restingIdle.value = false
                metrics.update { it?.copy(shortClock = isClockShort()) }
            }
        }
        scope.launch {
            val wanted = combine(repository.calibrating, restingIdle) { calibrating, resting ->
                calibrating || !resting
            }
            combine(repository.settings, wanted, screen, locked) { settings, wanted, screen, locked ->
                // Idle only makes sense around the camera, so never in landscape.
                val visible = !locked && (wanted || (screen.portrait && settings.showWhenIdle))
                if (visible) Scene(settings.adjustment, screen) else null
            }.distinctUntilChanged().collect(::render)
        }
        ServiceStatus.overlayRunning.value = true
    }

    fun onConfigurationChanged(configuration: Configuration) {
        screen.value = screenOf(configuration)
    }

    fun stop() {
        ServiceStatus.overlayRunning.value = false
        scope.cancel()
        service.unregisterReceiver(screenReceiver)
        owner.destroy()
        windowManager.removeViewImmediate(view)
    }

    /** The parts of the configuration that decide where the pill goes. */
    private data class Screen(val portrait: Boolean, val densityDpi: Int)

    private data class Scene(val adjustment: PillAdjustment, val screen: Screen)

    /** Null hides the pill. A GONE root releases its surface, so a hidden pill costs nothing. */
    private fun render(scene: Scene?) {
        if (scene == null) {
            view.visibility = View.GONE
            owner.setVisible(false)
            return
        }
        val density = service.resources.displayMetrics.density
        val bounds = windowManager.maximumWindowMetrics.bounds
        val updated = if (scene.screen.portrait) {
            val hole = CameraLocator.locate(service)
            IslandMetrics.portrait(
                idle = PillGeometry.bounds(
                    hole, scene.adjustment, density, min(bounds.width(), bounds.height()),
                ),
                cameraDiameter = hole.diameter,
                screenWidth = min(bounds.width(), bounds.height()),
                density = density,
            )
        } else {
            IslandMetrics.landscape(max(bounds.width(), bounds.height()), density)
        }
        val moved = metrics.value?.landscape != updated.landscape
        metrics.value = updated.copy(shortClock = isClockShort())
        if (moved) isCanvas = false
        place(if (moved) updated.rest else IntSize(params.width, params.height), params.flags)
        owner.setVisible(true)
        view.visibility = View.VISIBLE
    }

    override fun onTransitionStart(from: IntSize, to: IntSize): Boolean {
        val metrics = metrics.value ?: return true
        val canvas = metrics.canvas(from, to)
        isCanvas = true
        place(canvas, flagsFor(island.state.value))
        // While the window is bigger than the pill, only the pill's final area takes touches.
        val left = metrics.offsetInWindow(canvas.width, to.width)
        view.rootSurfaceControl
            ?.setTouchableRegion(Region(Rect(left, 0, left + to.width, to.height)))
        val justReturned = SystemClock.uptimeMillis() - returnedAt < SNAP_AFTER_RETURN_MILLIS
        return repository.calibrating.value || justReturned
    }

    override fun onSettled(size: IntSize) {
        val state = island.state.value
        isCanvas = false
        place(size, flagsFor(state))
        view.rootSurfaceControl?.setTouchableRegion(null)
        view.importantForAccessibility = if (state == IslandState.Idle) {
            View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        } else {
            View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        }
        if (state == IslandState.Idle) restingIdle.value = true
    }

    override fun onOpen(item: IslandItem) {
        val opened = item.open?.let(::send) ?: false
        // With nothing to open, showing the full text is the next best thing.
        if (!opened && !launchApp(item.packageName)) return island.expand()
        if (opened && item.clearsWhenOpened) island.clearNotification?.invoke(item.key)
        island.used(item)
    }

    override fun onAction(item: IslandItem, action: IslandAction) {
        if (send(action.intent)) island.used(item)
    }

    override fun onExpand() = island.expand()

    override fun onDismiss() = island.dismiss()

    /** Moves and resizes the window in one step. */
    private fun place(size: IntSize, flags: Int) {
        val metrics = metrics.value ?: return
        val x = metrics.windowLeft(size.width, isCanvas)
        val y = metrics.top
        if (params.x == x && params.y == y && params.width == size.width &&
            params.height == size.height && params.flags == flags
        ) {
            return
        }
        params.x = x
        params.y = y
        params.width = size.width
        params.height = size.height
        params.flags = flags
        windowManager.updateViewLayout(view, params)
    }

    private fun flagsFor(state: IslandState): Int = when {
        state !is IslandState.Active -> IDLE_FLAGS
        state.expanded -> BASE_FLAGS or LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
        else -> BASE_FLAGS
    }

    /**
     * Android 14+ only lets a background app open a screen if the sender says so explicitly.
     * Android 16 renames the constant, but this one is the right one for Android 15.
     */
    @Suppress("DEPRECATION")
    private fun send(intent: PendingIntent): Boolean = try {
        val options = ActivityOptions.makeBasic()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            options.setPendingIntentBackgroundActivityStartMode(
                ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED,
            )
        }
        intent.send(service, 0, null, null, null, null, options.toBundle())
        true
    } catch (_: PendingIntent.CanceledException) {
        false
    }

    private fun launchApp(packageName: String): Boolean {
        val intent = service.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        return try {
            service.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    /** HyperOS writes 9:41, not 09:41. */
    private fun isClockShort(): Boolean {
        val hour = LocalTime.now().hour
        val shown = if (DateFormat.is24HourFormat(service)) hour else (hour + 11) % 12 + 1
        return shown < 10
    }

    private fun screenOf(configuration: Configuration) = Screen(
        portrait = configuration.orientation != Configuration.ORIENTATION_LANDSCAPE,
        densityDpi = configuration.densityDpi,
    )

    private companion object {
        const val BASE_FLAGS = LayoutParams.FLAG_NOT_FOCUSABLE or
            LayoutParams.FLAG_NOT_TOUCH_MODAL or
            LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            LayoutParams.FLAG_LAYOUT_IN_SCREEN

        /** An idle pill has nothing to tap, so swiping down on it still opens the shade. */
        const val IDLE_FLAGS = BASE_FLAGS or LayoutParams.FLAG_NOT_TOUCHABLE
        const val SNAP_AFTER_RETURN_MILLIS = 150L
    }
}
