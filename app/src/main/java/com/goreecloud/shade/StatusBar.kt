// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.shade

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Rect
import android.provider.Settings
import android.text.format.DateFormat
import android.view.MotionEvent
import android.view.ViewConfiguration
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.AbstractComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import java.util.Date
import kotlin.math.abs
import kotlinx.coroutines.delay

/** What a finger on the bar can do. */
internal interface BarActions {
    fun pull(buttons: Boolean)
    fun lock()
    fun brightness(share: Float)
    fun brightnessNow(): Float
    fun openLive()
}

/** The own status bar. It feels the finger even while it shows nothing, because the shade opens from here. */
@SuppressLint("ViewConstructor")
internal class StatusBar(context: Context, private val state: State<BarState>, private val holes: State<List<IntRange>>, private val actions: BarActions) : AbstractComposeView(context) {
    private val sliding = mutableStateOf<Float?>(null)
    private val pill = Rect()
    private val limit = 24 * resources.displayMetrics.density
    private var startX = 0f; private var startY = 0f; private var startLight = 0f
    private var twoFingers = false; private var done = false
    private var lastTap = 0L; private var lastX = 0f

    @Composable override fun Content() = Bar(state.value, holes.value, sliding.value, { left, top, right, bottom -> pill.set(left, top, right, bottom) }, actions::openLive)

    /** One finger down opens the shade, along the bar changes the brightness, two taps lock the phone. */
    override fun dispatchTouchEvent(e: MotionEvent): Boolean {
        val dx = e.rawX - startX; val dy = e.rawY - startY
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { startX = e.rawX; startY = e.rawY; twoFingers = false; done = false }
            MotionEvent.ACTION_POINTER_DOWN -> twoFingers = true
            MotionEvent.ACTION_MOVE, MotionEvent.ACTION_CANCEL -> {
                val cancelled = e.actionMasked == MotionEvent.ACTION_CANCEL
                if (sliding.value == null && !done && opens(startY, e.rawY, cancelled, limit) && dy > abs(dx)) { done = true; actions.pull(twoFingers) }
                else if (sliding.value == null && !done && !cancelled && !twoFingers && abs(dx) > limit && abs(dx) > 2 * abs(dy)) { startX = e.rawX; startLight = actions.brightnessNow(); sliding.value = startLight }
                else if (sliding.value != null && !cancelled) { val share = (startLight + dx / (width * .8f)).coerceIn(0f, 1f); sliding.value = share; actions.brightness(share) }
                if (cancelled) sliding.value = null
            }
            MotionEvent.ACTION_UP -> {
                val moved = done || sliding.value != null || twoFingers || abs(dx) > limit / 2 || abs(dy) > limit / 2
                sliding.value = null
                if (!moved) tap(e)
            }
        }
        return true
    }

    private fun tap(e: MotionEvent) {
        if (!pill.isEmpty && e.x >= pill.left && e.x <= pill.right) { lastTap = 0; actions.openLive(); return }
        val again = e.eventTime - lastTap < ViewConfiguration.getDoubleTapTimeout() + 60 && abs(e.rawX - lastX) < 3 * limit
        lastTap = if (again) 0 else e.eventTime; lastX = e.rawX
        if (again) actions.lock()
    }
}

private val Ink = Color(0xFF1D1742)

@Composable
private fun Bar(state: BarState, holes: List<IntRange>, sliding: Float?, pillAt: (Int, Int, Int, Int) -> Unit, openLive: () -> Unit) {
    val behind = state.behind ?: return
    val context = LocalContext.current
    val calm = remember { calm(context) }
    val seen by animateFloatAsState(if (behind.shown) 1f else 0f, if (calm) snap() else tween(180), label = "bar")
    val ink by animateColorAsState(if (behind.light) Ink else Color.White, if (calm) snap() else tween(180), label = "ink")
    val shape = LocalConfiguration.current
    val real = LocalDensity.current
    val now by minute()
    val name = stringResource(R.string.status_bar)
    LaunchedEffect(behind.shown, state.live == null && sliding == null) { if (!behind.shown || (state.live == null && sliding == null)) pillAt(0, 0, 0, 0) }
    if (seen == 0f) return
    // The bar has no room to grow, so its letters keep their size, as in Android's own bar.
    CompositionLocalProvider(LocalDensity provides Density(real.density, 1f)) {
        ShadeLook(night = !behind.light, calm = calm) {
            val width = with(real) { shape.screenWidthDp.dp.roundToPx() }
            val (start, end) = ends(width, holes, with(real) { 20.dp.roundToPx() }, with(real) { 8.dp.roundToPx() })
            val hole = middleHole(width, holes)
            Row(Modifier.fillMaxSize().graphicsLayer { alpha = seen }.padding(start = with(real) { start.toDp() }, end = with(real) { end.toDp() }).semantics { paneTitle = name; isTraversalGroup = true }, verticalAlignment = Alignment.CenterVertically) {
                val left = if (hole == null) Modifier.weight(1f) else Modifier.width(with(real) { (hole.first - start).coerceAtLeast(0).toDp() } - 6.dp)
                Row(left, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    Text(DateFormat.getTimeFormat(context).format(Date(now)).let { short(it) }, color = ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    if (state.quiet) Icon(Symbols.Moon, stringResource(R.string.quiet_hours), Modifier.size(17.dp), ink)
                    Pill(state.live, sliding, Modifier.weight(1f, fill = false), pillAt, openLive)
                    // Beside a camera hole in the middle there is room for one of the two.
                    if (hole == null || (state.live == null && sliding == null)) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { state.apps.forEach { AppSign(it) } }
                }
                if (hole != null) Spacer(Modifier.weight(1f))
                Row(Modifier.padding(start = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    when (state.net) {
                        Net.Wifi -> Icon(Symbols.Wifi, stringResource(R.string.wifi), Modifier.size(17.dp), ink)
                        Net.Mobile -> Icon(Symbols.Data, stringResource(R.string.mobile_data), Modifier.size(17.dp), ink)
                        Net.Airplane -> Icon(Symbols.Plane, stringResource(R.string.airplane), Modifier.size(17.dp), ink)
                        Net.None -> Unit
                    }
                    Battery(state.battery, state.plugged, ink)
                }
            }
        }
    }
}

/** The approved bar shows 6:42, without AM or PM. */
private fun short(time: String) = time.filter { it.isDigit() || it == ':' || it == '.' }.ifEmpty { time }

@Composable
private fun minute(): State<Long> = produceState(System.currentTimeMillis()) {
    while (true) { value = System.currentTimeMillis(); delay(60_000 - value % 60_000 + 20) }
}

@Composable
private fun Pill(live: Live?, sliding: Float?, modifier: Modifier, at: (Int, Int, Int, Int) -> Unit, open: () -> Unit) {
    val context = LocalContext.current
    val ticking = live is Live.Timer || (live is Live.Call && live.since != null)
    val now by produceState(System.currentTimeMillis(), ticking) { while (ticking) { value = System.currentTimeMillis(); delay(1000 - value % 1000 + 5) } }
    if (sliding != null) {
        Shown(Symbols.Sun, stringResource(R.string.percent, (sliding * 100).toInt()), Color(0xFFACA3FF), Color(0xFF1C0A78), modifier, at, {})
        return
    }
    when (live) {
        null -> Unit
        is Live.Call -> Shown(Symbols.Call, listOfNotNull(live.name.ifEmpty { null }, live.since?.let { clockwork(now - it) }).joinToString(" "), Color(0xFF95E0BB), Color(0xFF06301C), modifier, at, open)
        is Live.Trouble -> Shown(Symbols.Server, live.title, Color(0xFFB3261E), Color.White, modifier, at, open)
        is Live.Timer -> Shown(Symbols.Timer, clockwork(live.end - now + 999), Color(0xFFFFE9B0), Color(0xFF3A2600), modifier, at, open)
        is Live.Music -> Shown(Symbols.Play, live.title, Color(0xFFFF9E7A), Color(0xFF2A1048), modifier, at, open)
        is Live.Charging -> Shown(
            Symbols.Bolt, live.full?.let { stringResource(R.string.full_at, short(DateFormat.getTimeFormat(context).format(Date(it)))) } ?: stringResource(R.string.charging),
            Color(0xFFACA3FF), Color(0xFF1C0A78), modifier, at, open,
        )
    }
}

@Composable
private fun Shown(icon: ImageVector, text: String, back: Color, ink: Color, modifier: Modifier, at: (Int, Int, Int, Int) -> Unit, open: () -> Unit) {
    Row(
        modifier.widthIn(max = 190.dp).height(26.dp).clip(RoundedCornerShape(13.dp)).background(back)
            .onGloballyPositioned { val b = it.boundsInWindow(); at(b.left.toInt(), b.top.toInt(), b.right.toInt(), b.bottom.toInt()) }
            .semantics(mergeDescendants = true) { role = Role.Button; onClick { open(); true } }.padding(start = 7.dp, end = 10.dp),
        Arrangement.spacedBy(5.dp), Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(15.dp), ink)
        Text(text, color = ink, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** An app's own icon in its own colors. */
@Composable
private fun AppSign(app: String) {
    val context = LocalContext.current
    val picture = remember(app) { runCatching { context.packageManager.getApplicationIcon(app).toBitmap(64, 64).asImageBitmap() }.getOrNull() } ?: return
    val name = remember(app) { runCatching { context.packageManager.run { getApplicationLabel(getApplicationInfo(app, 0)).toString() } }.getOrDefault(app) }
    Image(picture, name, Modifier.size(19.dp).clip(RoundedCornerShape(6.dp)))
}

/** The number stands inside the battery, and turns its color where the battery is full. */
@Composable
private fun Battery(level: Int, plugged: Boolean, ink: Color) {
    val name = stringResource(R.string.battery, level)
    val fill = if (plugged) Color(0xFF95E0BB) else if (level <= 20) Color(0xFFE07A00) else ink
    val inside = if (fill == ink && ink.red > .5f) Ink else if (fill == ink) Color.White else Ink
    val share = level / 100f
    Box(Modifier.size(34.dp, 18.dp).clip(RoundedCornerShape(9.dp)).clearAndSetSemantics { contentDescription = name }) {
        Canvas(Modifier.fillMaxSize()) {
            val w = 1.5.dp.toPx()
            drawRoundRect(ink, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), CornerRadius(size.height / 2), Stroke(w))
            clipRect(right = size.width * share) { drawRect(fill) }
        }
        Number(level, ink, 1f - share, fromStart = false)
        Number(level, inside, share, fromStart = true)
    }
}

@Composable
private fun Number(level: Int, color: Color, share: Float, fromStart: Boolean) {
    Text(
        "$level",
        Modifier.fillMaxSize().wrapContentHeight().drawWithContent {
            clipRect(left = if (fromStart) 0f else size.width * (1 - share), right = if (fromStart) size.width * share else size.width) { this@drawWithContent.drawContent() }
        },
        color = color, fontSize = 11.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1,
    )
}

/** The page that belongs to what the bar shows. */
internal fun openLive(live: Live?, device: Device, context: Context) {
    fun note(key: String) = NotificationReader.entries.value.firstOrNull { it.note.key == key }?.let { NotificationReader.send(it.source.notification.contentIntent, context) }
    when (live) {
        is Live.Call -> note(live.key)
        is Live.Trouble -> note(live.key)
        is Live.Timer -> note(live.key)
        is Live.Music -> device.openPlayer()
        is Live.Charging -> device.page(android.content.Intent.ACTION_POWER_USAGE_SUMMARY, Settings.ACTION_BATTERY_SAVER_SETTINGS)
        null -> Unit
    }
}
