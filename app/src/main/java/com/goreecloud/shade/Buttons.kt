// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.shade

import android.accessibilityservice.AccessibilityService
import android.provider.Settings
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.util.Date
import kotlinx.coroutines.delay

/** All buttons. A tap changes something here, press and hold opens Android's page about it. */
@Composable
internal fun Buttons(device: Device, hide: () -> Unit, back: () -> Unit, system: (Int) -> Unit) {
    val c = LocalDusk.current
    val context = LocalContext.current
    val phone by device.state.collectAsStateWithLifecycle()
    // Large letters get fewer buttons beside each other, so that no word is cut in two.
    val letters = LocalDensity.current.fontScale
    val columns = if (letters > 1.6f) 2 else if (letters > 1.2f) 3 else 4
    fun page(vararg name: String) { device.page(*name); hide() }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Header(150.dp, phone, hide)
            Column(Modifier.fillMaxWidth().offset(y = (-24).dp).clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(c.page).padding(20.dp, 20.dp, 20.dp, 110.dp), Arrangement.spacedBy(16.dp)) {
                SideBySide(letters > 1.2f, {
                    Row(it, Arrangement.spacedBy(10.dp)) {
                        Upright(Symbols.Sun, stringResource(R.string.brightness), phone.brightness, device::brightness)
                        Upright(Symbols.Volume, stringResource(R.string.volume), phone.volume, device::volume)
                    }
                }, {
                    Column(it, Arrangement.spacedBy(10.dp)) {
                        Wide(Symbols.Wifi, R.string.wifi, phone.wifi, { page(Settings.ACTION_WIFI_SETTINGS) }) { device.change(hide, Settings.ACTION_WIFI_SETTINGS) { wifi(!phone.wifi) } }
                        Wide(Symbols.Bluetooth, R.string.bluetooth, phone.bluetooth, { page(Settings.ACTION_BLUETOOTH_SETTINGS) }) { device.change(hide, Settings.ACTION_BLUETOOTH_SETTINGS) { bluetooth(!phone.bluetooth) } }
                    }
                })
                SideBySide(letters > 1.2f, {
                    Box(it) { Wide(Symbols.Bell, R.string.quiet_hours, phone.quiet, { page(ZEN) }) { NotificationReader.quiet(!phone.quiet) } }
                }, {
                    Box(it) { Wide(Symbols.Data, R.string.mobile_data, phone.data, { page(Settings.ACTION_DATA_USAGE_SETTINGS) }) { device.change(hide, Settings.ACTION_DATA_USAGE_SETTINGS) { data(!phone.data) } } }
                })
                val alarm = phone.alarm?.let { DateFormat.getTimeFormat(context).format(Date(it)) }
                val small = listOf<@Composable (Modifier) -> Unit>(
                    { Small(it, Symbols.Torch, stringResource(R.string.light), phone.light) { device.light(!phone.light) } },
                    { Small(it, Symbols.Rotate, stringResource(R.string.rotate), phone.rotate) { device.rotate(!phone.rotate) } },
                    { Small(it, Symbols.Moon, stringResource(R.string.dark), phone.dark, { page(Settings.ACTION_DISPLAY_SETTINGS) }) { device.change(hide, Settings.ACTION_DISPLAY_SETTINGS) { dark(!phone.dark) } } },
                    { Small(it, Symbols.Capture, stringResource(R.string.capture), null) { system(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT) } },
                    { Small(it, Symbols.Alarm, alarm ?: stringResource(R.string.alarm), null, lit = alarm != null) { page(Device.ALARMS) } },
                    { Small(it, Symbols.Hotspot, stringResource(R.string.hotspot), null) { page(Device.HOTSPOT, Settings.ACTION_WIRELESS_SETTINGS) } },
                    { Small(it, Symbols.Plane, stringResource(R.string.airplane), null, lit = phone.airplane) { page(Settings.ACTION_AIRPLANE_MODE_SETTINGS) } },
                    { Small(it, Symbols.Saver, stringResource(R.string.saver), null, lit = phone.saver) { page(Settings.ACTION_BATTERY_SAVER_SETTINGS) } },
                    { Small(it, Symbols.Key, stringResource(R.string.vpn), null, lit = phone.vpn) { page(Settings.ACTION_VPN_SETTINGS) } },
                    { Small(it, Symbols.Lock, stringResource(R.string.lock), null) { system(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN) } },
                )
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    small.chunked(columns).forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { row.forEach { it(Modifier.weight(1f)) }; repeat(columns - row.size) { Spacer(Modifier.weight(1f)) } } }
                }
            }
        }
        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(c.page).navigationBarsPadding().padding(20.dp, 10.dp, 20.dp, 14.dp), Arrangement.spacedBy(10.dp)) {
            Pill(stringResource(R.string.notifications), Symbols.Up, modifier = Modifier.weight(1f), click = back)
            Round(Symbols.Settings, stringResource(R.string.settings), c.tone, c.ink) { page(Settings.ACTION_SETTINGS) }
            Round(Symbols.Power, stringResource(R.string.power), c.on, c.onInk) { system(AccessibilityService.GLOBAL_ACTION_POWER_DIALOG) }
        }
    }
}

/** Two parts beside each other, or below each other when the letters are large. */
@Composable
private fun SideBySide(below: Boolean, first: @Composable (Modifier) -> Unit, second: @Composable (Modifier) -> Unit) {
    if (below) Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { first(Modifier.fillMaxWidth()); second(Modifier.fillMaxWidth()) }
    else Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { first(Modifier.weight(1f)); second(Modifier.weight(1f)) }
}

@Composable
private fun RowScope.Upright(icon: ImageVector, name: String, value: Float, change: (Float) -> Unit) {
    val c = LocalDusk.current
    var held by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(held) { if (held != null) { delay(900); held = null } }
    val shown = held ?: value
    fun set(v: Float) { held = v.coerceIn(0f, 1f); change(v.coerceIn(0f, 1f)) }
    Box(
        Modifier.weight(1f).height(146.dp).clip(RoundedCornerShape(30.dp)).background(c.tone)
            .semantics { contentDescription = name; progressBarRangeInfo = ProgressBarRangeInfo(shown, 0f..1f); setProgress { set(it); true } }
            .pointerInput(Unit) { followFinger { set(1 - it.y / size.height) } },
    ) {
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(shown).background(c.on))
        Icon(icon, null, Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp).size(26.dp), if (shown > .28f) c.onInk else c.ink)
    }
}

@Composable
private fun Wide(icon: ImageVector, name: Int, on: Boolean, hold: () -> Unit, click: () -> Unit) {
    val c = LocalDusk.current
    val word = stringResource(name)
    val state = stringResource(if (on) R.string.on else R.string.off)
    val ink = if (on) c.onInk else c.ink
    Tap(Modifier.fillMaxWidth().heightIn(min = 68.dp).clip(RoundedCornerShape(24.dp)).background(if (on) c.on else c.tone), stringResource(R.string.state, word, state), on, hold, click) {
        Row(Modifier.fillMaxWidth().padding(12.dp, 8.dp, 14.dp, 8.dp).clearAndSetSemantics { }, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(26.dp), ink)
            Column { Text(word, color = ink, fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold); Text(state, color = ink, fontSize = 13.sp, lineHeight = 17.sp) }
        }
    }
}

/** A round button that is on gets squarer corners, so that color is not the only sign. */
@Composable
private fun Small(modifier: Modifier, icon: ImageVector, name: String, on: Boolean?, hold: () -> Unit = {}, lit: Boolean = on == true, click: () -> Unit) {
    val c = LocalDusk.current
    val label = if (on == null) name else stringResource(R.string.state, name, stringResource(if (on) R.string.on else R.string.off))
    Column(modifier, Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
        Tap(Modifier.size(60.dp, 56.dp).clip(RoundedCornerShape(if (lit) 18.dp else 28.dp)).background(if (lit) c.on else c.tone), label, on, hold, click) { Icon(icon, null, Modifier.size(26.dp), if (lit) c.onInk else c.ink) }
        Text(name, Modifier.clearAndSetSemantics { }, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
    }
}
