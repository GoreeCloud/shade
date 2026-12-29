// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.shade

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController

/** Only in test builds: a light page, a dark page or a page that fills the whole screen. */
class SamplePage : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val kind = intent.getStringExtra("kind")
        val light = kind == "light"
        setContentView(View(this).apply { setBackgroundColor(if (light) Color.rgb(251, 249, 255) else Color.rgb(16, 13, 46)) })
        val bars = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
        window.insetsController?.setSystemBarsAppearance(if (light) bars else 0, bars)
        // Like a call that comes in while the phone is locked
        if (kind == "over-lock") setShowWhenLocked(true)
        if (kind == "full") window.insetsController?.hide(WindowInsets.Type.systemBars())
    }
}
