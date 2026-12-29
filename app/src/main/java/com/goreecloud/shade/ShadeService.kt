// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.shade

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.AbstractComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Holds the shade, the status bar and the lock page above other apps. It never looks at what is on the screen.
 * If it stops for any reason, Android takes its own shade and bar back by itself.
 */
class ShadeService : AccessibilityService(), LifecycleOwner, SavedStateRegistryOwner {
    private val registry = LifecycleRegistry(this)
    private val saved = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = saved.savedStateRegistry

    private lateinit var windows: WindowManager
    private lateinit var device: Device
    private var edge: StatusBar? = null
    private val bar = mutableStateOf(BarState())
    private val holes = mutableStateOf(emptyList<IntRange>())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var watch: Job? = null
    private var look: Job? = null
    private var unlocking: Job? = null
    private lateinit var keyguard: KeyguardManager
    private lateinit var power: PowerManager
    /** The own lock page, in front of Android's lock screen. */
    private var page: View? = null
    private var guard: Job? = null
    /** Until this moment the page stays away, because Shade itself just opened something in front of the lock. */
    private var awayUntil = 0L
    private var unsure = 0
    private var shown: View? = null
    /** False while the shade is on its way out. The window goes away after the movement. */
    private val open = mutableStateOf(false)

    override fun onCreate() {
        super.onCreate()
        saved.performRestore(null)
        registry.currentState = Lifecycle.State.CREATED
    }

    override fun onServiceConnected() {
        windows = getSystemService(WindowManager::class.java)
        device = Device(this)
        keyguard = getSystemService(KeyguardManager::class.java)
        power = getSystemService(PowerManager::class.java)
        LockGate.arrived = { removePage() }
        LockGate.gone = { checkPageSoon() }
        runCatching { keyguard.addKeyguardLockedStateListener(mainExecutor, locked) }.onFailure { Log.w(TAG, "no word about the lock: ${it.javaClass.simpleName}") }
        registry.currentState = Lifecycle.State.RESUMED
        registerReceiver(screen, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_USER_PRESENT); addAction(Intent.ACTION_CLOSE_SYSTEM_DIALOGS)
        }, RECEIVER_NOT_EXPORTED)
        scope.launch { combine(NotificationReader.entries, NotificationReader.quietNow) { _, _ -> }.collect { if (watch != null || page != null) readBar() } }
        follow()
        Log.i(TAG, "started")
    }

    private val locked = KeyguardManager.KeyguardLockedStateListener { now -> if (!now) removePage(); follow() }

    private val screen = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != Intent.ACTION_SCREEN_ON && intent.action != Intent.ACTION_USER_PRESENT) remove()
            if (intent.action == Intent.ACTION_CLOSE_SYSTEM_DIALOGS) return
            follow()
            if (intent.action == Intent.ACTION_SCREEN_ON && guard != null) checkPageSoon()
            // Android says that the person is there a moment before the lock is really gone, so one look is not enough.
            unlocking?.cancel()
            if (intent.action != Intent.ACTION_SCREEN_OFF) unlocking = scope.launch { while (edge == null) { delay(300); if (!keyguard.isKeyguardLocked) follow() } }
        }
    }

    /** On the lock screen Android's own shade and bar stay, behind the lock page. Everywhere else ours take their place. */
    private fun follow() {
        val locked = keyguard.isKeyguardLocked
        val ours = !locked && android(off = true)
        if (locked) android(off = false)
        if (ours && edge == null) addEdge()
        if (!ours) { edge?.let { runCatching { windows.removeView(it) } }; edge = null }
        if (edge != null && watch == null) watch = scope.launch {
            // Slow on purpose: new pages, notifications and calls are noticed at once in other ways.
            while (true) { readHoles(); readBehind(); readBar(); delay(1500) }
        }
        if (edge == null) { watch?.cancel(); watch = null; look?.cancel(); bar.value = bar.value.copy(behind = null) }
        if (!locked) { guard?.cancel(); guard = null; removePage() }
        else if (guard == null) guard = scope.launch {
            while (true) { checkPage(); if (page != null) readBar(); delay(if (power.isInteractive) 1000 else 5000) }
        }
    }

    // ---- The lock page ----

    /** Shows the page only while Android's lock is really in front. In doubt it goes away, and Android's own lock screen is there. */
    private suspend fun checkPage() {
        // While the screen is off nobody sees it, so the page may wait there already. Then Android's lock screen does not flash up first.
        val top = if (power.isInteractive) withContext(Dispatchers.IO) { WindowReport.lockIsOnTop() } else true
        unsure = if (top == null) unsure + 1 else 0
        if (!keyguard.isKeyguardLocked || LockGate.open || SystemClock.elapsedRealtime() < awayUntil) removePage()
        else if (top == true) addPage()
        else if (top == false || unsure > 3) removePage()
    }

    private fun checkPageSoon() {
        look?.cancel()
        look = scope.launch { for (wait in longArrayOf(0, 120, 250, 400)) { delay(wait); checkPage() } }
    }

    private fun addPage() {
        if (page != null) return
        readHoles()
        val view = object : AbstractComposeView(this) {
            override fun dispatchTouchEvent(event: MotionEvent): Boolean {
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> lockProof("page touch down")
                    MotionEvent.ACTION_UP -> lockProof("page touch up")
                    MotionEvent.ACTION_CANCEL -> lockProof("page touch cancelled")
                }
                return super.dispatchTouchEvent(event)
            }
            @Composable override fun Content() = LockPage(device, bar, holes, barHeight(), object : LockActions {
                override fun unlock(key: String?) {
                    val started = LockGate.start(this@ShadeService, key)
                    lockProof("gate start=$started")
                    if (!started) removePage()
                }
                override fun camera() { awayUntil = SystemClock.elapsedRealtime() + 2500; if (device.camera()) removePage() else awayUntil = 0 }
            })
        }
        view.setViewTreeLifecycleOwner(this)
        view.setViewTreeSavedStateRegistryOwner(this)
        runCatching { windows.addView(view, place(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE).apply { title = "Shade lock page" }) }
            .onSuccess { page = view; lockProof("page added"); scope.launch { readBar() } }
            .onFailure { Log.w(TAG, "no place for the lock page: ${it.javaClass.simpleName}") }
    }

    private fun removePage() { page?.let { lockProof("page removed"); runCatching { windows.removeViewImmediate(it) } }; page = null }

    private suspend fun readBar() {
        val new = withContext(Dispatchers.Default) { device.forBar() }
        bar.value = new.copy(behind = bar.value.behind)
    }

    private suspend fun readBehind() {
        val old = bar.value.behind
        val new = withContext(Dispatchers.IO) { WindowReport.read() }
        if (new == old || edge == null) return
        bar.value = bar.value.copy(behind = new)
        // Android's bar goes away only when ours can stand in its place.
        if ((new == null) != (old == null)) android(off = true)
        if (new?.shown != old?.shown) edge?.let { runCatching { windows.updateViewLayout(it, stripPlace()) } }
    }

    /** Another page came to the front. The bar looks a few times, because pages fade in. */
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (guard != null) { checkPageSoon(); return }
        if (watch == null) return
        look?.cancel()
        look = scope.launch { for (wait in longArrayOf(0, 220, 500)) { delay(wait); readBehind() } }
    }

    /** A hidden call. Without it Android's shade would open together with ours, and two status bars would lie on top of each other. */
    @SuppressLint("WrongConstant", "PrivateApi", "BlockedPrivateApi")
    private fun android(off: Boolean): Boolean = runCatching {
        val service = getSystemService("statusbar") ?: return false
        service.javaClass.getMethod("disable", Int::class.javaPrimitiveType).invoke(service, if (!off) 0 else if (bar.value.behind == null) NO_SHADE else NO_SHADE or NO_BAR)
        true
    }.getOrElse { Log.w(TAG, "Android's shade could not be changed: ${(it.cause ?: it).javaClass.simpleName}"); false }

    private fun place(height: Int, flags: Int) = WindowManager.LayoutParams(
        WindowManager.LayoutParams.MATCH_PARENT, height, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        flags or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
        PixelFormat.TRANSLUCENT,
    ).apply { gravity = Gravity.TOP; layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS; fitInsetsTypes = 0 }

    private fun barHeight(): Int = windows.currentWindowMetrics.windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top.coerceAtLeast((24 * resources.displayMetrics.density).toInt())

    /** While an app fills the whole screen, only a thin edge is left for the pull, so that the app gets its touches. */
    private fun stripPlace() = place(if (bar.value.behind?.shown == false) (12 * resources.displayMetrics.density).toInt() else barHeight(), WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)

    /** The camera holes that lie in the bar. */
    private fun readHoles() {
        val height = barHeight()
        holes.value = windows.currentWindowMetrics.windowInsets.displayCutout?.boundingRects.orEmpty().filter { !it.isEmpty && it.top < height }.map { it.left..it.right }
    }

    /** The bar at the top. It shows itself as soon as it knows what lies behind it. */
    private fun addEdge() {
        readHoles()
        val strip = StatusBar(this, bar, holes, object : BarActions {
            override fun pull(buttons: Boolean) = show(buttons)
            override fun lock() { performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN) }
            override fun brightness(share: Float) { device.brightness(share) }
            override fun brightnessNow() = device.brightnessNow()
            override fun openLive() = openLive(bar.value.live, device, this@ShadeService)
        })
        strip.setViewTreeLifecycleOwner(this)
        strip.setViewTreeSavedStateRegistryOwner(this)
        runCatching { windows.addView(strip, stripPlace().apply { title = "Shade status bar" }); edge = strip }
            .onFailure { android(off = false); Log.w(TAG, "no place for the bar") }
    }

    /** One finger shows the notifications, two fingers show the buttons. */
    private fun show(buttons: Boolean) {
        if (shown != null) return
        open.value = true
        val view = object : AbstractComposeView(this) {
            @Composable override fun Content() = ShadeWindow(device, open.value, buttons, ::hide, ::remove, ::systemAction)
            private val leave = OnBackInvokedCallback { if (!back()) hide() }
            override fun onAttachedToWindow() {
                super.onAttachedToWindow()
                findOnBackInvokedDispatcher()?.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, leave)
            }
            override fun onDetachedFromWindow() {
                findOnBackInvokedDispatcher()?.unregisterOnBackInvokedCallback(leave)
                super.onDetachedFromWindow()
            }
            // For keyboards with a back key
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.keyCode != KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(event)
                if (event.action == KeyEvent.ACTION_UP && !back()) hide()
                return true
            }
        }
        view.isFocusableInTouchMode = true
        view.setViewTreeLifecycleOwner(this)
        view.setViewTreeSavedStateRegistryOwner(this)
        runCatching { windows.addView(view, place(WindowManager.LayoutParams.MATCH_PARENT, 0).apply { softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING; title = "Shade" }) }
            .onSuccess { shown = view; view.requestFocus(); device.refresh() }
            .onFailure { Log.w(TAG, "the shade could not open: ${it.javaClass.simpleName}") }
    }

    private fun back(): Boolean = goBack?.invoke() == true
    private fun hide() { open.value = false }
    private fun remove() { shown?.let { runCatching { windows.removeViewImmediate(it) } }; shown = null; goBack = null; open.value = false }

    private fun systemAction(action: Int) { hide(); edge?.postDelayed({ performGlobalAction(action) }, 380) }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        edge?.let { readHoles(); runCatching { windows.updateViewLayout(it, stripPlace()) } }
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        runCatching { unregisterReceiver(screen) }
        runCatching { keyguard.removeKeyguardLockedStateListener(locked) }
        LockGate.arrived = null; LockGate.gone = null
        remove(); removePage()
        edge?.let { runCatching { windows.removeView(it) } }; edge = null
        android(off = false)
        scope.cancel()
        if (::device.isInitialized) device.close()
        registry.currentState = Lifecycle.State.DESTROYED
        Log.i(TAG, "stopped, Android's shade and bar are back")
        return super.onUnbind(intent)
    }

    internal companion object {
        private const val TAG = "Shade"
        private const val NO_SHADE = 0x00010000
        /** Its notification icons, system icons, clock and call */
        private const val NO_BAR = 0x00020000 or 0x00100000 or 0x00800000 or 0x04000000
        /** Set by an open sheet, so that the back gesture closes the sheet first. */
        var goBack: (() -> Boolean)? = null
    }
}
