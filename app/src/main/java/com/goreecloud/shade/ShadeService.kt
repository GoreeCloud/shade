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

/**
 * Holds the shade above other apps. It never looks at what is on the screen.
 * If it stops for any reason, Android takes its own shade back by itself.
 */
class ShadeService : AccessibilityService(), LifecycleOwner, SavedStateRegistryOwner {
    private val registry = LifecycleRegistry(this)
    private val saved = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = saved.savedStateRegistry

    private lateinit var windows: WindowManager
    private lateinit var device: Device
    private var edge: View? = null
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
        registry.currentState = Lifecycle.State.RESUMED
        registerReceiver(screen, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_USER_PRESENT); addAction(Intent.ACTION_CLOSE_SYSTEM_DIALOGS)
        }, RECEIVER_NOT_EXPORTED)
        follow()
        Log.i(TAG, "started")
    }

    private val screen = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != Intent.ACTION_SCREEN_ON && intent.action != Intent.ACTION_USER_PRESENT) remove()
            if (intent.action != Intent.ACTION_CLOSE_SYSTEM_DIALOGS) follow()
        }
    }

    /** On the lock screen Android's own shade stays. Everywhere else ours takes its place. */
    private fun follow() {
        val locked = getSystemService(KeyguardManager::class.java).isKeyguardLocked
        val ours = !locked && androidShade(off = true)
        if (locked) androidShade(off = false)
        if (ours && edge == null) addEdge()
        if (!ours) { edge?.let { runCatching { windows.removeView(it) } }; edge = null }
    }

    /** The one hidden call of Shade. Without it Android's shade would open together with ours. */
    @SuppressLint("WrongConstant", "PrivateApi", "BlockedPrivateApi")
    private fun androidShade(off: Boolean): Boolean = runCatching {
        val bar = getSystemService("statusbar") ?: return false
        bar.javaClass.getMethod("disable", Int::class.javaPrimitiveType).invoke(bar, if (off) DISABLE_EXPAND else 0)
        true
    }.getOrElse { Log.w(TAG, "Android's shade could not be changed: ${(it.cause ?: it).javaClass.simpleName}"); false }

    private fun place(height: Int, flags: Int) = WindowManager.LayoutParams(
        WindowManager.LayoutParams.MATCH_PARENT, height, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        flags or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
        PixelFormat.TRANSLUCENT,
    ).apply { gravity = Gravity.TOP; layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS; fitInsetsTypes = 0 }

    private fun barHeight(): Int = windows.currentWindowMetrics.windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top.coerceAtLeast((24 * resources.displayMetrics.density).toInt())

    /** An invisible strip over the status bar that feels the pull. */
    @SuppressLint("ClickableViewAccessibility")
    private fun addEdge() {
        val limit = 24 * resources.displayMetrics.density
        var start = 0f
        var middle = false
        val strip = View(this).apply {
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            setOnTouchListener { _, e ->
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> { start = e.rawY; middle = false }
                    MotionEvent.ACTION_POINTER_DOWN -> middle = true
                    MotionEvent.ACTION_MOVE, MotionEvent.ACTION_CANCEL ->
                        if (opens(start, e.rawY, e.actionMasked == MotionEvent.ACTION_CANCEL, limit)) show(buttons = middle)
                }
                true
            }
        }
        runCatching { windows.addView(strip, place(barHeight(), WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)); edge = strip }
            .onFailure { androidShade(off = false); Log.w(TAG, "no place for the strip") }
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
        edge?.let { runCatching { windows.updateViewLayout(it, place(barHeight(), WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)) } }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        runCatching { unregisterReceiver(screen) }
        remove()
        edge?.let { runCatching { windows.removeView(it) } }; edge = null
        androidShade(off = false)
        if (::device.isInitialized) device.close()
        registry.currentState = Lifecycle.State.DESTROYED
        Log.i(TAG, "stopped, Android's shade is back")
        return super.onUnbind(intent)
    }

    internal companion object {
        private const val TAG = "Shade"
        private const val DISABLE_EXPAND = 0x00010000
        /** Set by an open sheet, so that the back gesture closes the sheet first. */
        var goBack: (() -> Boolean)? = null
    }
}
