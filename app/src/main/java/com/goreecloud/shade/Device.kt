// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.shade

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.UiModeManager
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.PowerManager
import android.os.SystemClock
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.telephony.TelephonyManager
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow

/** Everything the buttons can show at one moment. */
internal data class Phone(
    val wifi: Boolean = false, val bluetooth: Boolean = false, val data: Boolean = false, val quiet: Boolean = false, val light: Boolean = false,
    val rotate: Boolean = false, val alarm: Long? = null, val airplane: Boolean = false, val dark: Boolean = false, val saver: Boolean = false,
    val vpn: Boolean = false, val brightness: Float = 0f, val volume: Float = 0f, val battery: Int = 0, val song: Song? = null,
)
/** [share] is how much of it has played, from 0 to 1. Null when the player does not say. */
internal data class Song(val title: String, val artist: String, val app: String, val playing: Boolean, val share: Float? = null)

/** Reads and changes the phone. Every call may be refused by Android: then it returns false and the shade opens Android's page. */
@SuppressLint("MissingPermission")
internal class Device(private val context: Context) {
    val state = MutableStateFlow(Phone())
    private val wifi = context.getSystemService(WifiManager::class.java)
    private val bluetooth get() = context.getSystemService(BluetoothManager::class.java)?.adapter
    private val phone = context.getSystemService(TelephonyManager::class.java)
    private val audio = context.getSystemService(AudioManager::class.java)
    private val camera = context.getSystemService(CameraManager::class.java)
    private var light = false
    private val torch = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) { light = enabled }
    }

    init { runCatching { camera.registerTorchCallback(context.mainExecutor, torch) } }
    fun close() { runCatching { camera.unregisterTorchCallback(torch) } }

    private fun global(name: String) = Settings.Global.getInt(context.contentResolver, name, 0)
    private fun system(name: String, other: Int = 0) = Settings.System.getInt(context.contentResolver, name, other)
    private fun <T> safe(other: T, read: () -> T): T = runCatching(read).getOrDefault(other)

    /** All networks of the phone. Android hides the active one from an app that is not on the screen, but not these. */
    @Suppress("DEPRECATION")
    private fun networks(): List<NetworkCapabilities> = safe(emptyList()) {
        val all = context.getSystemService(ConnectivityManager::class.java)
        all.allNetworks.mapNotNull { all.getNetworkCapabilities(it) }
    }

    /** The things that the status bar shows. */
    fun forBar(): BarState {
        val networks = networks()
        // The same message that Android's own bar listens to
        val power = safe(null) { context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) }
        val plugged = (power?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
        val level = ((power?.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) ?: 0) * 100 / (power?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100).coerceAtLeast(1)).coerceIn(0, 100)
        val notes = NotificationReader.entries.value
        val music = song()?.takeIf { it.playing }?.let { Live.Music(it.title, it.app) }
        // To the full minute, so that the bar is not drawn again for every second of difference.
        val left = safe(-1L) { context.getSystemService(BatteryManager::class.java).computeChargeTimeRemaining() }
        val time = System.currentTimeMillis()
        val charging = if (plugged && level < 100) Live.Charging(if (left > 0) (time + left) / 60_000 * 60_000 else null) else null
        val live = mostImportant(notes.map { it.note }, notes.associate { it.note.key to it.title.ifEmpty { it.appName } }, music, charging, time)
        return BarState(
            battery = level, plugged = plugged, quiet = NotificationReader.isQuiet(), live = live, apps = waiting(notes.map { it.note }, live),
            net = when {
                networks.any { it.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) } -> Net.Wifi
                networks.any { it.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) && it.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) } -> Net.Mobile
                global(Settings.Global.AIRPLANE_MODE_ON) == 1 -> Net.Airplane
                else -> Net.None
            },
        )
    }

    private fun song(): Song? = player()?.let { p ->
        val m = p.metadata
        val title = m?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty().take(200)
        if (title.isBlank()) null else Song(title, m?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty().take(200), p.packageName, p.playbackState?.state == PlaybackState.STATE_PLAYING, played(p.playbackState, m?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L))
    }

    private fun played(state: PlaybackState?, long: Long): Float? {
        if (state == null || long <= 0 || state.position < 0) return null
        val since = if (state.state == PlaybackState.STATE_PLAYING && state.lastPositionUpdateTime > 0) ((SystemClock.elapsedRealtime() - state.lastPositionUpdateTime) * state.playbackSpeed).toLong() else 0L
        return ((state.position + since).toFloat() / long).coerceIn(0f, 1f)
    }

    /** What the person chose in Android for notifications on the lock screen. */
    fun secrecy(): Secrecy {
        fun secure(name: String) = Settings.Secure.getInt(context.contentResolver, name, 1)
        return if (secure("lock_screen_show_notifications") == 0) Secrecy.Nothing else if (secure("lock_screen_allow_private_notifications") == 0) Secrecy.OnlyApps else Secrecy.Names
    }

    /** The camera that Android allows without unlocking. It cannot show older pictures. */
    fun camera(): Boolean = safe(false) { context.startActivity(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA_SECURE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true }

    /** Opens the player itself. */
    fun openPlayer(): Boolean {
        val player = player() ?: return false
        return NotificationReader.send(player.sessionActivity, context) ||
            safe(false) { context.packageManager.getLaunchIntentForPackage(player.packageName)?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true } == true }
    }

    val awake get() = context.getSystemService(PowerManager::class.java).isInteractive
    fun brightnessNow() = brightnessToHand(system(Settings.System.SCREEN_BRIGHTNESS, 128))

    private fun player(): MediaController? = safe(null) {
        val all = context.getSystemService(MediaSessionManager::class.java).getActiveSessions(NotificationReader.name(context)).filter { it.metadata != null }
        all.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: all.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PAUSED }
    }

    fun refresh() {
        state.value = Phone(
            wifi = safe(false) { wifi.isWifiEnabled },
            bluetooth = safe(false) { bluetooth?.isEnabled == true },
            data = safe(false) { phone.isDataEnabled },
            quiet = NotificationReader.isQuiet(),
            light = light,
            rotate = system(Settings.System.ACCELEROMETER_ROTATION) == 1,
            alarm = safe(null) { context.getSystemService(AlarmManager::class.java).nextAlarmClock?.triggerTime },
            airplane = global(Settings.Global.AIRPLANE_MODE_ON) == 1,
            dark = safe(false) { context.getSystemService(UiModeManager::class.java).nightMode == UiModeManager.MODE_NIGHT_YES },
            saver = safe(false) { context.getSystemService(PowerManager::class.java).isPowerSaveMode },
            vpn = networks().any { it.hasTransport(NetworkCapabilities.TRANSPORT_VPN) },
            brightness = brightnessToHand(system(Settings.System.SCREEN_BRIGHTNESS, 128)),
            volume = safe(0f) { audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC) },
            battery = safe(0) { context.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) },
            song = song(),
        )
    }

    @Suppress("DEPRECATION")
    fun wifi(on: Boolean) = safe(false) { wifi.setWifiEnabled(on) }
    @Suppress("DEPRECATION")
    fun bluetooth(on: Boolean) = safe(false) { bluetooth?.let { if (on) it.enable() else it.disable() } == true }
    fun data(on: Boolean) = safe(false) { phone.setDataEnabledForReason(TelephonyManager.DATA_ENABLED_REASON_USER, on); true }
    fun rotate(on: Boolean) = safe(false) { Settings.System.putInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, if (on) 1 else 0) }
    fun dark(on: Boolean) = safe(false) { context.getSystemService(UiModeManager::class.java).nightMode = if (on) UiModeManager.MODE_NIGHT_YES else UiModeManager.MODE_NIGHT_NO; true }
    fun light(on: Boolean) = safe(false) {
        val id = camera.cameraIdList.firstOrNull { camera.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
        if (id == null) false else { camera.setTorchMode(id, on); light = on; true }
    }
    fun brightness(share: Float) = safe(false) { Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, handToBrightness(share)) }
    fun volume(share: Float) = safe(false) { audio.setStreamVolume(AudioManager.STREAM_MUSIC, (share * audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)).roundToInt(), 0); true }
    fun previous() { player()?.transportControls?.skipToPrevious() }
    fun next() { player()?.transportControls?.skipToNext() }
    fun playOrPause() { player()?.let { if (it.playbackState?.state == PlaybackState.STATE_PLAYING) it.transportControls.pause() else it.transportControls.play() } }

    /** Opens one of Android's own pages. The first one that exists wins. */
    fun page(vararg actions: String): Boolean = actions.any { action ->
        safe(false) { context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true }
    } || safe(false) { context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true }

    companion object {
        const val HOTSPOT = "android.settings.TETHER_SETTINGS"
        const val ALARMS = AlarmClock.ACTION_SHOW_ALARMS
    }
}

/** Eyes notice a change in a dark screen much more than in a bright one, so the slider is finer at the bottom. */
internal fun handToBrightness(share: Float): Int = (1 + share.coerceIn(0f, 1f).let { it * it } * 254).roundToInt()
internal fun brightnessToHand(value: Int): Float = kotlin.math.sqrt((value.coerceIn(1, 255) - 1) / 254f)
