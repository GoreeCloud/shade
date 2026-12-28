// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.shade

import android.annotation.SuppressLint
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.util.Log

/** Asks Android's window manager what lies behind the status bar and on top of the lock screen. Nothing of the report is kept. */
internal object WindowReport {
    @SuppressLint("PrivateApi")
    private val windows: IBinder? = runCatching {
        Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java).invoke(null, "window") as? IBinder
    }.getOrNull()

    /** Null when Android does not answer. Then its own status bar has to stay. Call it away from the main thread. */
    fun read(): Behind? = ask("displays")?.let(::readBehind)

    /** Null when Android does not answer. Then its own lock screen has to stay. */
    fun lockIsOnTop(): Boolean? = ask("policy")?.let { policy -> ask("displays")?.let { lockIsOnTop(policy, it) } }

    private fun ask(part: String): String? = runCatching {
        val (from, to) = ParcelFileDescriptor.createPipe()
        ParcelFileDescriptor.AutoCloseInputStream(from).use { report ->
            to.use { (windows ?: return null).dumpAsync(it.fileDescriptor, arrayOf(part)) }
            report.readNBytes(LONGEST).toString(Charsets.UTF_8)
        }
    }.onFailure { Log.w("Shade", "no word about the windows: ${it.javaClass.simpleName}") }.getOrNull()

    private const val LONGEST = 1 shl 20
}
