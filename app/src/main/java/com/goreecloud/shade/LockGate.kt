// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.shade

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme

/**
 * Asks Android to unlock and shows only the picture of the lock page meanwhile.
 * Android shows its own PIN page and decides. This page never sees the PIN.
 */
class LockGate : ComponentActivity() {
    private var asked = false
    private var resumed = false
    private val focusDeadline = Runnable {
        if (resumed && !asked) {
            lockProof("gate focus timeout")
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { LockPicture(isSystemInDarkTheme()) }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); asked = false }

    override fun onResume() {
        super.onResume()
        lockProof("gate resumed")
        resumed = true
        open = true
        arrived?.invoke()
        if (!asked) {
            // When returning from Android's power menu, onResume may precede the
            // lock activity's window taking focus. Ask only after the handoff.
            window.decorView.removeCallbacks(focusDeadline)
            window.decorView.postDelayed(focusDeadline, 3000)
            requestIfReady()
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        lockProof("gate focus=$hasFocus")
        if (hasFocus) requestIfReady()
    }

    override fun onPause() {
        resumed = false
        window.decorView.removeCallbacks(focusDeadline)
        lockProof("gate paused")
        super.onPause()
    }

    private fun requestIfReady() {
        if (!resumed || asked || isFinishing || !hasWindowFocus()) return
        asked = true
        window.decorView.removeCallbacks(focusDeadline)
        lockProof("gate asks Android")
        getSystemService(KeyguardManager::class.java).requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() {
                lockProof("gate succeeded")
                val key = intent.getStringExtra(KEY)
                NotificationReader.entries.value.firstOrNull { it.note.key == key }?.let { NotificationReader.send(it.source.notification.contentIntent, this@LockGate) }
                finish()
            }
            override fun onDismissCancelled() { lockProof("gate cancelled"); finish() }
            override fun onDismissError() { lockProof("gate error"); finish() }
        })
    }

    /** The screen went off or something else came to the front. The next try starts again from the lock page. */
    override fun onStop() { super.onStop(); lockProof("gate stopped"); if (!isChangingConfigurations) finish() }

    override fun finish() { window.decorView.removeCallbacks(focusDeadline); super.finish(); overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0); left() }
    override fun onDestroy() { window.decorView.removeCallbacks(focusDeadline); super.onDestroy(); left() }
    private fun left() { if (open) { open = false; gone?.invoke() } }

    internal companion object {
        private const val KEY = "key"
        /** While this is true, Android's PIN page may be on the screen and nothing may lie in front of it. */
        var open = false
            private set
        var arrived: (() -> Unit)? = null
        var gone: (() -> Unit)? = null

        fun start(context: Context, key: String?): Boolean = runCatching {
            context.startActivity(Intent(context, LockGate::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION).putExtra(KEY, key))
        }.isSuccess
    }
}
