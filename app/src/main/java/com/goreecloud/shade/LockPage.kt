// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.shade

import android.text.format.DateFormat
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the lock page can ask for. [unlock] always goes through Android's own lock. The key is the notification to open after it. */
internal interface LockActions {
    fun unlock(key: String?)
    fun camera()
}

/** The approved lock page. It lies in front of Android's lock screen and cannot open anything by itself. */
@Composable
internal fun LockPage(device: Device, bar: State<BarState>, holes: State<List<IntRange>>, barHeight: Int, actions: LockActions) {
    val context = LocalContext.current
    val night = isSystemInDarkTheme()
    val calm = remember { calm(context) }
    val scope = rememberCoroutineScope()
    var pull by remember { mutableStateOf(LockPull()) }
    var returning by remember { mutableFloatStateOf(0f) }
    var settling by remember { mutableStateOf<Job?>(null) }
    val currentActions by rememberUpdatedState(actions)
    val limit = with(LocalDensity.current) { 90.dp.toPx() }
    val name = stringResource(R.string.lock_page)
    val unlock = stringResource(R.string.swipe_up)
    val phone by device.state.collectAsStateWithLifecycle()
    // Drag deltas are accumulated synchronously on the UI thread. If every
    // delta launches an animation, the release can observe an old position.
    fun move(source: PullSource, by: Float) {
        settling?.cancel()
        returning = 0f
        pull = pull.moved(source, by, limit)
    }
    fun release(source: PullSource, ask: Boolean) {
        // Only end the gesture path that owns this callback. In particular,
        // cancellation of the parent must not erase the scroll's overshoot.
        val distance = pull.distance(source)
        val requestsPin = ask && lockPullRequestsPin(distance, limit)
        lockProof("gesture ${source.name}: release=$ask threshold=$requestsPin moved=${distance != 0f}")
        pull = pull.ended(source)
        if (distance == 0f) return
        settling?.cancel()
        returning = if (ask && !calm && pull.visible == 0f) distance else 0f
        if (requestsPin) {
            pull = LockPull()
            currentActions.unlock(null)
        }
        if (returning != 0f) settling = scope.launch {
            animate(returning, 0f, animationSpec = tween(260)) { value, _ -> returning = value }
        }
    }
    // The middle part scrolls only when it is too long. At its end a further pull up asks for Android's lock too.
    val list = rememberScrollState()
    val further = remember(limit, calm) {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y != 0f && (available.y < 0 || pull.scroll < 0)) move(PullSource.Scroll, available.y)
                return Offset.Zero
            }
            override suspend fun onPreFling(available: Velocity): Velocity {
                release(PullSource.Scroll, true)
                return Velocity.Zero
            }
        }
    }
    LaunchedEffect(Unit) { while (true) { if (device.awake) withContext(Dispatchers.Default) { device.refresh() }; delay(1000) } }
    ShadeLook(night, calm) {
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            Box(
                Modifier.fillMaxSize().semantics { paneTitle = name; onClick(unlock) { actions.unlock(null); true } }
                    .pointerInput(limit, calm) {
                        detectVerticalDragGestures(
                            onDragEnd = { release(PullSource.Direct, true) },
                            onDragCancel = { release(PullSource.Direct, false) },
                        ) { _, by -> move(PullSource.Direct, by) }
                    },
            ) {
                LockPicture(night, moon = phone.song == null)
                Column(Modifier.fillMaxSize().graphicsLayer { val lift = minOf(pull.visible, returning); translationY = lift * .5f; alpha = 1f + lift / (4 * limit) }.navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
                    val density = LocalDensity.current
                    val (start, end) = with(density) { ends(LocalConfiguration.current.screenWidthDp.dp.roundToPx(), holes.value, 20.dp.roundToPx(), 8.dp.roundToPx()).let { it.first.toDp() to it.second.toDp() } }
                    Row(Modifier.fillMaxWidth().height(with(density) { barHeight.toDp() }.coerceAtLeast(40.dp)).padding(start = start, end = end), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                        if (bar.value.quiet) Icon(Symbols.Moon, stringResource(R.string.quiet_hours), Modifier.size(16.dp))
                        Spacer(Modifier.weight(1f))
                        Network(bar.value.net, Color.White)
                        Battery(bar.value.battery, bar.value.plugged, Color.White)
                    }
                    Column(Modifier.weight(1f).fillMaxWidth().nestedScroll(further).verticalScroll(list, enabled = list.maxValue > 0), horizontalAlignment = Alignment.CenterHorizontally) {
                        BigClock(phone.alarm)
                        Spacer(Modifier.height(30.dp))
                        phone.song?.let { LockPlayer(it, device); Spacer(Modifier.height(10.dp)) }
                        Rows(device, if (phone.song == null) 4 else 2, night, actions)
                        Spacer(Modifier.height(12.dp))
                    }
                    Row(Modifier.fillMaxWidth().padding(22.dp, 0.dp, 22.dp, 18.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Corner(Symbols.Torch, stringResource(R.string.flashlight), night, phone.light) { device.light(!phone.light) }
                        Column(Modifier.weight(1f).clearAndSetSemantics { }, horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Symbols.Swipe, null, Modifier.size(24.dp))
                            Text(unlock, color = Color.White, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                        }
                        Corner(Symbols.Camera, stringResource(R.string.camera), night, false) { actions.camera() }
                    }
                }
            }
        }
    }
}

/** The sky over the water, as high as the screen. */
@Composable
internal fun LockPicture(night: Boolean, moon: Boolean = true) = Box(Modifier.fillMaxSize()) { Scene(853f, night, moon) }

private fun glass(night: Boolean) = if (night) Color(0xD60D192E) else Color(0xD6122954)

@Composable
private fun BigClock(alarm: Long?) {
    val context = LocalContext.current
    val now by minute()
    val locale = LocalConfiguration.current.locales[0]
    Icon(Symbols.Lock, stringResource(R.string.lock_page), Modifier.padding(top = 18.dp).size(24.dp))
    // It is as large as the screen allows already, so larger letters do not make it wider.
    val large = with(LocalDensity.current) { 104.dp.toSp() }
    Text(short(DateFormat.getTimeFormat(context).format(Date(now))), color = Color.White, fontSize = large, lineHeight = large, fontWeight = FontWeight.Bold, letterSpacing = (-.045f * large.value).sp, maxLines = 1, softWrap = false)
    Text(DateFormat.format(DateFormat.getBestDateTimePattern(locale, stringResource(R.string.clock_format)), Date(now)).toString(), color = Color.White, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    if (alarm != null && alarm - now in 0..86_400_000) Row(
        Modifier.padding(top = 14.dp).heightIn(min = 36.dp).clip(RoundedCornerShape(18.dp)).background(glass(isSystemInDarkTheme())).padding(start = 10.dp, end = 14.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
    ) {
        Icon(Symbols.Alarm, null, Modifier.size(18.dp))
        Text(stringResource(R.string.alarm_at, short(DateFormat.getTimeFormat(context).format(Date(alarm)))), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun Rows(device: Device, most: Int, night: Boolean, actions: LockActions) {
    val context = LocalContext.current
    val entries by NotificationReader.entries.collectAsStateWithLifecycle()
    val secrecy = remember(entries) { device.secrecy() }
    val timing = entries.any { it.note.kind == Kind.Timer }
    val now by produceState(System.currentTimeMillis(), timing) { while (timing) { value = System.currentTimeMillis(); delay(1000 - value % 1000 + 5) } }
    val rows = remember(entries, most, secrecy, if (timing) now else 0) {
        lockRows(entries.map { it.note }, entries.associate { it.note.key to it.title }, entries.associate { it.note.app to it.appName }, secrecy, most, System.currentTimeMillis())
    }
    if (rows.isEmpty()) return
    Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(glass(night))) {
        rows.forEachIndexed { i, row ->
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = .18f)))
            val (title, text) = words(row, now)
            Row(
                Modifier.fillMaxWidth().clickable { actions.unlock(row.key) }.semantics(mergeDescendants = true) { }.padding(18.dp, 12.dp),
                Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
            ) {
                val entry = row.key?.let { key -> entries.firstOrNull { it.note.key == key } }
                when {
                    row.sign == Sign.Timer -> Box(Modifier.size(40.dp).clip(CircleShape).background(Color(0xFFFFE9B0)), Alignment.Center) { Icon(Symbols.Timer, null, Modifier.size(22.dp), Color(0xFF3A2600)) }
                    entry != null && (row.sign == Sign.Message || row.sign == Sign.Missed) -> Face(entry, 40.dp)
                    else -> AppIcon(row.app, 40.dp)
                }
                Column(Modifier.weight(1f)) {
                    Text(title, color = Color.White, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(text, color = Color(0xFFD6E2F7), fontSize = 14.sp, lineHeight = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun words(row: LockRow, now: Long): Pair<String, String> = when (row.sign) {
    Sign.Message -> row.title to if (row.count == 1) stringResource(R.string.one_message) else stringResource(R.string.messages, row.count)
    // Some apps write "Missed call from Sam" as the title already.
    Sign.Missed -> row.title to if (row.title.contains(stringResource(R.string.missed_call), ignoreCase = true)) row.appName else if (row.count == 1) stringResource(R.string.missed_call) else stringResource(R.string.missed_calls, row.count)
    Sign.Timer -> clockwork((row.end ?: now) - now + 999).let { if (row.title.isBlank()) it else stringResource(R.string.timer_with, row.title, it) } to stringResource(R.string.timer)
    Sign.App -> row.title to if (row.count == 1) stringResource(R.string.one_new) else stringResource(R.string.many_new, row.count)
    Sign.Quiet -> (if (row.count == 1) stringResource(R.string.quiet_one) else stringResource(R.string.quiet_many, row.count)) to row.apps.joinToString()
    Sign.More -> stringResource(R.string.more_waiting, row.count) to row.apps.joinToString()
}

@Composable
private fun LockPlayer(song: Song, device: Device) {
    val dark = Color(0xFF102448)
    Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Color(0xFFBFE0FF)).padding(18.dp)) {
        Row(Modifier.semantics(mergeDescendants = true) { }, Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            AppIcon(song.app, 64.dp)
            Column(Modifier.weight(1f)) {
                Text(song.title, color = dark, fontSize = 19.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(song.artist.ifEmpty { stringResource(R.string.this_phone) }, color = dark, fontSize = 15.sp, lineHeight = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        song.share?.let { share ->
            Box(Modifier.padding(top = 16.dp).fillMaxWidth().height(6.dp).clip(CircleShape).background(dark.copy(alpha = .25f))) { Box(Modifier.fillMaxWidth(share).fillMaxHeight().background(dark)) }
        }
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.spacedBy(22.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
            Press(Symbols.Rewind, stringResource(R.string.previous), 48.dp, Color.Transparent, dark, device::previous)
            Press(if (song.playing) Symbols.Pause else Symbols.Play, stringResource(if (song.playing) R.string.pause else R.string.play), 58.dp, dark, Color.White, device::playOrPause)
            Press(Symbols.Forward, stringResource(R.string.next), 48.dp, Color.Transparent, dark, device::next)
        }
    }
}

@Composable
private fun Press(icon: ImageVector, name: String, size: Dp, back: Color, ink: Color, click: () -> Unit) =
    Box(Modifier.size(size).clip(CircleShape).background(back).clickable(role = Role.Button, onClick = click), Alignment.Center) { Icon(icon, name, Modifier.size(26.dp), ink) }

@Composable
private fun Corner(icon: ImageVector, name: String, night: Boolean, on: Boolean, click: () -> Unit) =
    Press(icon, name, 60.dp, if (on) Color.White else glass(night), if (on) Color(0xFF172642) else Color.White, click)
