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

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { LockPicture(isSystemInDarkTheme()) }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); asked = false }

    override fun onResume() {
        super.onResume()
        lockProof("gate resumed")
        open = true
        arrived?.invoke()
        if (asked) return
        asked = true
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
    override fun onStop() { super.onStop(); if (!isChangingConfigurations) finish() }

    override fun finish() { super.finish(); overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0); left() }
    override fun onDestroy() { super.onDestroy(); left() }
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
