// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.shade

import android.content.Context
import android.provider.Settings
import android.text.format.DateFormat
import android.view.WindowInsets
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.util.Calendar
import java.util.Date
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private sealed interface Sheet {
    data class Answer(val key: String) : Sheet
    data class Later(val key: String) : Sheet
}

/** The whole screen while the shade is open. It comes down like a blind and goes up again. */
@Composable
internal fun ShadeWindow(device: Device, open: Boolean, startWithButtons: Boolean, hide: () -> Unit, gone: () -> Unit, system: (Int) -> Unit) {
    val context = LocalContext.current
    val night = isSystemInDarkTheme()
    val calm = remember { calm(context) }
    val place = remember { Animatable(0f) }
    var buttons by remember { mutableStateOf(startWithButtons) }
    var sheet by remember { mutableStateOf<Sheet?>(null) }
    LaunchedEffect(open) {
        if (open) { if (calm) place.snapTo(1f) else place.animateTo(1f, spring(dampingRatio = .86f, stiffness = Spring.StiffnessMediumLow)) }
        else { if (!calm) place.animateTo(0f, tween(240)); gone() }
    }
    LaunchedEffect(Unit) { while (true) { withContext(Dispatchers.Default) { device.refresh() }; delay(1000) } }
    DisposableEffect(Unit) {
        ShadeService.goBack = { when { sheet != null -> { sheet = null; true }; buttons && !startWithButtons -> { buttons = false; true }; else -> false } }
        onDispose { ShadeService.goBack = null }
    }
    ShadeLook(night, calm) {
        val c = LocalDusk.current
        val name = stringResource(R.string.shade)
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .5f * place.value.coerceIn(0f, 1f)))) {
            Box(Modifier.fillMaxSize().graphicsLayer { translationY = (place.value.coerceAtMost(1f) - 1f) * size.height }.background(c.page).semantics { paneTitle = name }) {
                CompositionLocalProvider(LocalContentColor provides c.ink) {
                    if (buttons) Buttons(device, hide, { buttons = false }, system)
                    else Notifications(device, hide, { buttons = true }, { sheet = it })
                    sheet?.let { s -> SheetHost(s, hide) { sheet = null } }
                }
            }
        }
    }
}

// ---- Notifications ----

@Composable
private fun Notifications(device: Device, hide: () -> Unit, more: () -> Unit, ask: (Sheet) -> Unit) {
    val c = LocalDusk.current
    val entries by NotificationReader.entries.collectAsStateWithLifecycle()
    val connected by NotificationReader.connected.collectAsStateWithLifecycle()
    val phone by device.state.collectAsStateWithLifecycle()
    val byKey = entries.associateBy { it.note.key }
    val sorted = remember(entries) { sort(entries.map { it.note }) }
    var quietOpen by remember { mutableStateOf(false) }
    val list = rememberLazyListState()
    val pull = rememberPullUp(hide) { !list.canScrollForward }
    Box(Modifier.fillMaxSize().nestedScroll(pull)) {
        if (connected && sorted.isEmpty && phone.song == null) Empty(phone, hide)
        else Column(Modifier.fillMaxSize()) {
            Header(212.dp, phone, hide)
            LazyColumn(
                Modifier.fillMaxWidth().weight(1f).offset(y = (-26).dp).clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(c.page),
                list, contentPadding = PaddingValues(top = 6.dp, bottom = 180.dp),
            ) {
                fun part(id: String, title: Int, notes: List<Note>) {
                    if (notes.isEmpty()) return
                    item("label $id") { Label(stringResource(title)) }
                    items(notes, { it.key }) { n -> byKey[n.key]?.let { NoteRow(it, hide, ask, last = n == notes.last(), modifier = Modifier.animateItem()) } }
                }
                if (!connected) item("access") { NoAccess(device, hide) }
                part("people", R.string.people, sorted.people)
                phone.song?.let { song -> item("song") { Player(song, device) } }
                part("own", R.string.goreecloud, sorted.own)
                part("more", R.string.more, sorted.more)
                if (sorted.quiet.isNotEmpty()) {
                    item("quiet") { QuietRow(sorted.quiet.mapNotNull { byKey[it.key] }, quietOpen) { quietOpen = !quietOpen } }
                    if (quietOpen) items(sorted.quiet, { it.key }) { n -> byKey[n.key]?.let { NoteRow(it, hide, ask, last = n == sorted.quiet.last(), modifier = Modifier.animateItem()) } }
                }
                if (entries.any { it.clearable && !it.note.media }) item("clear") {
                    Row(Modifier.fillMaxWidth().padding(20.dp, 10.dp), Arrangement.End) {
                        Pill(stringResource(R.string.clear_all)) { entries.filter { it.clearable && !it.note.media }.forEach(NotificationReader::remove) }
                    }
                }
            }
        }
        Dock(device, phone, hide, more, Modifier.align(Alignment.BottomCenter))
    }
}

/** At the end of the list, a further pull up closes the shade. */
@Composable
private fun rememberPullUp(hide: () -> Unit, atEnd: () -> Boolean): NestedScrollConnection {
    val limit = with(LocalDensity.current) { 90.dp.toPx() }
    return remember {
        object : NestedScrollConnection {
            var sum = 0f
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y < 0 && atEnd()) { sum -= available.y; if (sum > limit) { sum = 0f; hide() } } else if (consumed.y != 0f) sum = 0f
                return Offset.Zero
            }
            override suspend fun onPreFling(available: Velocity): Velocity { sum = 0f; return Velocity.Zero }
        }
    }
}

/** A flick up on the picture closes the shade. */
@Composable
private fun Modifier.closesUpwards(hide: () -> Unit): Modifier {
    val limit = with(LocalDensity.current) { 40.dp.toPx() }
    return pointerInput(Unit) { var sum = 0f; detectDragGestures(onDragStart = { sum = 0f }) { _, by -> sum += by.y; if (sum < -limit) { sum = 0f; hide() } } }
}

@Composable
private fun clock(): Date {
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) { while (true) { now = Date(); delay(60_000L - System.currentTimeMillis() % 60_000L) } }
    return now
}

@Composable
internal fun Header(tall: Dp, phone: Phone, hide: () -> Unit) {
    val c = LocalDusk.current
    // Large letters need a taller picture, so that the date stays above the page.
    val more = ((LocalDensity.current.fontScale - 1f).coerceAtLeast(0f) * 84).dp
    Box(Modifier.fillMaxWidth().height(tall + more).closesUpwards(hide)) { Scene(tall.value, c.night); ClockAndState(phone, if (tall < 200.dp) 30.dp else 40.dp) }
}

@Composable
private fun ClockAndState(phone: Phone, top: Dp = 40.dp) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val now = clock()
    CompositionLocalProvider(LocalContentColor provides Color.White) {
        Row(Modifier.fillMaxWidth().padding(20.dp, top, 20.dp, 0.dp), Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) {
                val time = DateFormat.format(if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm", now).toString()
                Text(time, color = Color.White, fontSize = 54.sp, lineHeight = 54.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-1.5).sp, maxLines = 1)
                Text(DateFormat.format(DateFormat.getBestDateTimePattern(locale, stringResource(R.string.clock_format)), now).toString(), Modifier.padding(top = 4.dp), color = Color.White, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium)
            }
            val words = listOfNotNull(stringResource(R.string.wifi).takeIf { phone.wifi }, stringResource(R.string.bluetooth).takeIf { phone.bluetooth }, stringResource(R.string.battery, phone.battery)).joinToString()
            Row(Modifier.padding(top = 4.dp).clearAndSetSemantics { contentDescription = words }, Arrangement.spacedBy(7.dp), Alignment.CenterVertically) {
                if (phone.wifi) Icon(Symbols.Wifi, null, Modifier.size(17.dp))
                if (phone.bluetooth) Icon(Symbols.Bluetooth, null, Modifier.size(16.dp))
                Text("${phone.battery}%", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
            }
        }
    }
}

@Composable
private fun Label(text: String) =
    Text(text, Modifier.fillMaxWidth().padding(20.dp, 14.dp, 20.dp, 2.dp).semantics { heading() }, color = LocalDusk.current.on, fontSize = 14.sp, fontWeight = FontWeight.Bold)

@Composable
private fun rememberPicture(key: Any?, load: () -> android.graphics.drawable.Drawable?): ImageBitmap? {
    val picture by produceState<ImageBitmap?>(null, key) {
        value = withContext(Dispatchers.Default) { runCatching { load()?.toBitmap(132, 132)?.asImageBitmap() }.getOrNull() }
    }
    return picture
}

@Composable
private fun AppIcon(app: String, size: Dp) {
    val context = LocalContext.current
    val picture = rememberPicture(app) { context.packageManager.getApplicationIcon(app) }
    Box(Modifier.size(size)) { picture?.let { Image(it, null, Modifier.fillMaxSize().clip(RoundedCornerShape(size * .3f))) } }
}

/** A person's picture, or the first letter of the name on a color that stays the same for that name. */
@Composable
private fun Face(entry: Entry, size: Dp) {
    val context = LocalContext.current
    val large = entry.picture
    val picture = if (large == null) null else rememberPicture(entry.source.key to entry.source.postTime) { large.loadDrawable(context) }
    if (picture != null) Image(picture, null, Modifier.size(size).clip(CircleShape))
    else Box(Modifier.size(size).clip(CircleShape).background(FACES[(entry.title.hashCode() and 0x7fffffff) % FACES.size]).clearAndSetSemantics { }, Alignment.Center) {
        Text(entry.title.trim().firstOrNull()?.uppercase() ?: "?", color = Color.White, fontSize = (size.value * .4f).sp, fontWeight = FontWeight.Bold)
    }
}
private val FACES = listOf(Color(0xFFA43F1D), Color(0xFF00697A), Color(0xFF7A3E9D), Color(0xFF2B6A3F), Color(0xFF8A2F5B), Color(0xFF345CA8))

@Composable
private fun ago(time: Long): String {
    val context = LocalContext.current
    val now = clock().time
    val minutes = ((now - time) / 60_000).toInt()
    return when {
        minutes < 1 -> stringResource(R.string.now)
        minutes < 60 -> stringResource(R.string.minutes, minutes)
        minutes < 24 * 60 -> DateFormat.format(if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm", time).toString()
        else -> DateFormat.getMediumDateFormat(context).format(Date(time))
    }
}

/** One notification. Swipe to the right removes it, swipe to the left brings it back later. */
@Composable
private fun NoteRow(entry: Entry, hide: () -> Unit, ask: (Sheet) -> Unit, last: Boolean, modifier: Modifier = Modifier) {
    val c = LocalDusk.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val move = remember(entry.note.key) { Animatable(0f) }
    var width by remember { mutableIntStateOf(1) }
    var tall by remember { mutableStateOf(false) }
    val removeWord = stringResource(R.string.remove)
    val laterWord = stringResource(R.string.later)
    fun later() = ask(Sheet.Later(entry.note.key))
    Box(modifier.fillMaxWidth().background(if (move.value < 0) Color(0xFFFFB59B) else if (move.value > 0) c.tone else c.page)) {
        if (move.value < 0) Row(Modifier.matchParentSize().padding(horizontal = 22.dp), Arrangement.End, Alignment.CenterVertically) {
            Icon(Symbols.Snooze, null, Modifier.size(24.dp), Color(0xFF4A1A08)); Spacer(Modifier.width(8.dp)); Text(laterWord, color = Color(0xFF4A1A08), fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        if (move.value > 0) Row(Modifier.matchParentSize().padding(horizontal = 22.dp), Arrangement.Start, Alignment.CenterVertically) {
            Icon(Symbols.Close, null, Modifier.size(24.dp), c.ink); Spacer(Modifier.width(8.dp)); Text(removeWord, color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        val people = entry.note.conversation
        Row(
            Modifier.offset { IntOffset(move.value.roundToInt(), 0) }.fillMaxWidth().background(c.page).onSizeChanged { width = it.width }
                .draggable(rememberDraggableState { by -> scope.launch { move.snapTo((move.value + by).coerceIn(-width.toFloat(), if (entry.clearable) width.toFloat() else width * .12f)) } }, Orientation.Horizontal,
                    onDragStopped = { speed ->
                        when {
                            entry.clearable && (move.value > width * .35f || speed > 1800 && move.value > 0) -> { move.animateTo(width.toFloat(), tween(160)); NotificationReader.remove(entry) }
                            move.value < -width * .25f || speed < -1800 && move.value < 0 -> { later(); move.animateTo(0f) }
                            else -> move.animateTo(0f)
                        }
                    })
                .clickable { if (NotificationReader.send(entry.source.notification.contentIntent, context)) { if (entry.source.notification.flags and android.app.Notification.FLAG_AUTO_CANCEL != 0) NotificationReader.remove(entry); hide() } else tall = !tall }
                .semantics {
                    customActions = listOfNotNull(
                        CustomAccessibilityAction(removeWord) { NotificationReader.remove(entry); true }.takeIf { entry.clearable },
                        CustomAccessibilityAction(laterWord) { later(); true },
                    )
                }
                .padding(20.dp, 12.dp),
            Arrangement.spacedBy(14.dp),
        ) {
            if (people) Face(entry, 44.dp) else AppIcon(entry.source.packageName, 44.dp)
            Column(Modifier.weight(1f)) {
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
                    Text(entry.title.ifEmpty { entry.appName }, Modifier.weight(1f), fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(ago(entry.time), color = c.soft, fontSize = 13.sp, lineHeight = 21.sp)
                }
                if (entry.text.isNotEmpty()) Text(entry.text, color = c.soft, fontSize = 15.sp, lineHeight = 20.sp, maxLines = if (tall) 12 else 3, overflow = TextOverflow.Ellipsis)
                if (entry.title.isNotEmpty()) Text(entry.appName, color = c.soft, fontSize = 13.sp, lineHeight = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                entry.progress?.let { p ->
                    Box(Modifier.fillMaxWidth().padding(top = 10.dp).height(8.dp).clip(CircleShape).background(c.tone).semantics { progressBarRangeInfo = ProgressBarRangeInfo(p, 0f..1f) }) { Box(Modifier.fillMaxWidth(p).fillMaxHeight().clip(CircleShape).background(c.on)) }
                }
                if (entry.answer != null || people || entry.buttons.isNotEmpty()) FlowRow(Modifier.padding(top = 10.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
                    if (entry.answer != null) Pill(stringResource(R.string.reply), Symbols.Reply, main = true) { ask(Sheet.Answer(entry.note.key)) }
                    entry.buttons.forEach { a -> Pill(a.title.toString().take(40)) { if (NotificationReader.send(a.actionIntent, context) && a.actionIntent?.isActivity == true) hide() } }
                    if (people) Pill(laterWord, Symbols.Snooze) { later() }
                }
            }
        }
        if (!last) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(1.dp).background(c.line))
    }
}

@Composable
internal fun Pill(text: String, icon: ImageVector? = null, main: Boolean = false, modifier: Modifier = Modifier, click: () -> Unit) {
    val c = LocalDusk.current
    val ink = if (main) c.onInk else c.ink
    Row(modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp)).background(if (main) c.on else c.tone).clickable(role = Role.Button, onClick = click).padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
        if (icon != null) Icon(icon, null, Modifier.size(19.dp), ink)
        Text(text, color = ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2)
    }
}

@Composable
private fun QuietRow(quiet: List<Entry>, open: Boolean, click: () -> Unit) {
    val c = LocalDusk.current
    val text = if (quiet.size == 1) stringResource(R.string.quiet_one) else stringResource(R.string.quiet_many, quiet.size)
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).clickable(role = Role.Button, onClick = click).padding(20.dp, 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Row(horizontalArrangement = Arrangement.spacedBy((-8).dp)) {
            quiet.map { it.source.packageName }.distinct().take(4).forEach { Box(Modifier.background(c.page, RoundedCornerShape(11.dp)).padding(2.dp)) { AppIcon(it, 30.dp) } }
        }
        Text(text, Modifier.weight(1f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Icon(if (open) Symbols.Up else Symbols.Down, null, Modifier.size(22.dp))
    }
}

@Composable
private fun Player(song: Song, device: Device) {
    val dark = Color(0xFF2A1048)
    Row(Modifier.fillMaxWidth().heightIn(min = 76.dp).background(Color(0xFFFF9E7A)).padding(20.dp, 12.dp, 12.dp, 12.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
        AppIcon(song.app, 48.dp)
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            Text(song.title, color = dark, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(song.artist.ifEmpty { stringResource(R.string.this_phone) }, color = dark, fontSize = 14.sp, lineHeight = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Round(Symbols.Rewind, stringResource(R.string.previous), Color.Transparent, dark, device::previous)
        Round(if (song.playing) Symbols.Pause else Symbols.Play, stringResource(if (song.playing) R.string.pause else R.string.play), dark, Color.White, device::playOrPause)
        Round(Symbols.Forward, stringResource(R.string.next), Color.Transparent, dark, device::next)
    }
}

@Composable
internal fun Round(icon: ImageVector, name: String, back: Color, ink: Color, click: () -> Unit) =
    Box(Modifier.size(48.dp).clip(CircleShape).background(back).clickable(onClickLabel = name, role = Role.Button, onClick = click).semantics { contentDescription = name }, Alignment.Center) { Icon(icon, null, Modifier.size(22.dp), ink) }

@Composable
private fun NoAccess(device: Device, hide: () -> Unit) = Row(Modifier.fillMaxWidth().padding(20.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
    Text(stringResource(R.string.no_access), Modifier.weight(1f), fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold)
    Pill(stringResource(R.string.allow), main = true) { device.page(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS); hide() }
}

@Composable
private fun Empty(phone: Phone, hide: () -> Unit) = Box(Modifier.fillMaxSize().closesUpwards(hide)) {
    Scene(853f, LocalDusk.current.night)
    ClockAndState(phone)
    Column(Modifier.align(Alignment.Center).padding(20.dp).padding(bottom = 60.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(R.string.all_quiet), color = Color.White, fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold)
        Text(stringResource(R.string.nothing_new), Modifier.padding(top = 6.dp), color = Color.White, fontSize = 16.sp, lineHeight = 22.sp)
    }
}

/** Calls back with the place of the finger, from the first touch on. */
internal suspend fun PointerInputScope.followFinger(at: (Offset) -> Unit) = awaitEachGesture {
    val first = awaitFirstDown(); first.consume(); at(first.position)
    drag(first.id) { it.consume(); at(it.position) }
}

/** Five buttons and the brightness, always in reach of the thumb. A pull up shows all buttons. */
@Composable
private fun Dock(device: Device, phone: Phone, hide: () -> Unit, more: () -> Unit, modifier: Modifier) {
    val c = LocalDusk.current
    val limit = with(LocalDensity.current) { 24.dp.toPx() }
    val all = stringResource(R.string.buttons)
    Column(
        modifier.navigationBarsPadding().padding(12.dp, 0.dp, 12.dp, 10.dp).widthIn(max = 480.dp).shadow(14.dp, RoundedCornerShape(34.dp)).background(c.dock, RoundedCornerShape(34.dp))
            .pointerInput(Unit) { var sum = 0f; detectVerticalDragGestures(onDragStart = { sum = 0f }) { _, by -> sum += by; if (sum < -limit) { sum = 0f; more() } } }
            .padding(12.dp, 0.dp, 12.dp, 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().height(28.dp).clickable(onClickLabel = all, role = Role.Button, onClick = more).semantics { contentDescription = all }, Alignment.Center) { Box(Modifier.size(40.dp, 4.dp).background(c.dockInk.copy(alpha = .7f), CircleShape)) }
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Icon(Symbols.Sun, null, Modifier.size(20.dp), c.dockInk)
            Bar(phone.brightness, stringResource(R.string.brightness), c.dockTone, c.dockOn, Modifier.weight(1f).height(48.dp), 28.dp) { device.brightness(it) }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.spacedBy(8.dp)) {
            @Composable fun RowScope.one(icon: ImageVector, name: Int, on: Boolean, hold: () -> Unit = {}, click: () -> Unit) {
                val label = stringResource(R.string.state, stringResource(name), stringResource(if (on) R.string.on else R.string.off))
                Tap(Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(if (on) 18.dp else 28.dp)).background(if (on) c.dockOn else c.dockTone), label, on, hold, click) { Icon(icon, null, Modifier.size(26.dp), if (on) c.dockOnInk else c.dockInk) }
            }
            one(Symbols.Wifi, R.string.wifi, phone.wifi, { device.page(Settings.ACTION_WIFI_SETTINGS); hide() }) { device.change(hide, Settings.ACTION_WIFI_SETTINGS) { wifi(!phone.wifi) } }
            one(Symbols.Bluetooth, R.string.bluetooth, phone.bluetooth, { device.page(Settings.ACTION_BLUETOOTH_SETTINGS); hide() }) { device.change(hide, Settings.ACTION_BLUETOOTH_SETTINGS) { bluetooth(!phone.bluetooth) } }
            one(Symbols.Bell, R.string.quiet_hours, phone.quiet, { device.page(ZEN); hide() }) { NotificationReader.quiet(!phone.quiet) }
            one(Symbols.Torch, R.string.light, phone.light) { device.light(!phone.light) }
            one(Symbols.Rotate, R.string.rotate, phone.rotate) { device.rotate(!phone.rotate) }
        }
    }
}
internal const val ZEN = "android.settings.ZEN_MODE_SETTINGS"

/** Tries it here first. When Android says no, its own page opens. */
internal fun Device.change(hide: () -> Unit, page: String, act: Device.() -> Boolean) { if (!act()) { page(page); hide() } }

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun Tap(modifier: Modifier, label: String, on: Boolean?, hold: () -> Unit = {}, click: () -> Unit, content: @Composable BoxScope.() -> Unit) =
    Box(modifier.combinedClickable(role = if (on == null) Role.Button else Role.Switch, onLongClick = hold, onClick = click).semantics(mergeDescendants = true) { contentDescription = label; if (on != null) toggleableState = if (on) ToggleableState.On else ToggleableState.Off }, Alignment.Center, content = content)

/** A thick bar that follows the finger. While it is held, news from the phone does not move it. */
@Composable
internal fun Bar(value: Float, name: String, back: Color, fill: Color, modifier: Modifier, thick: Dp, change: (Float) -> Unit) {
    var held by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(held) { if (held != null) { delay(900); held = null } }
    val shown = held ?: value
    fun set(v: Float) { held = v.coerceIn(0f, 1f); change(v.coerceIn(0f, 1f)) }
    Box(modifier.semantics { contentDescription = name; progressBarRangeInfo = ProgressBarRangeInfo(shown, 0f..1f); setProgress { set(it); true } }
        .pointerInput(Unit) { followFinger { set(it.x / size.width) } }, Alignment.Center) {
        Box(Modifier.fillMaxWidth().height(thick).clip(CircleShape).background(back)) { Box(Modifier.fillMaxWidth(shown.coerceAtLeast(.02f)).fillMaxHeight().clip(CircleShape).background(fill)) }
    }
}

// ---- Sheets ----

/** Android does not tell a window of this kind how high the keyboard is, so Shade asks. Zero when it is closed or not known. */
private fun keyboardHeight(context: Context): Int = runCatching {
    val keyboard = context.getSystemService(InputMethodManager::class.java)
    val height = keyboard.javaClass.getMethod("getInputMethodWindowVisibleHeight").invoke(keyboard) as Int
    // Android's own bar below the keyboard is not counted.
    if (height <= 0) 0 else height + context.getSystemService(WindowManager::class.java).currentWindowMetrics.windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.navigationBars()).bottom
}.getOrDefault(0)

@Composable
private fun BoxScope.SheetHost(sheet: Sheet, hide: () -> Unit, close: () -> Unit) {
    val entries by NotificationReader.entries.collectAsStateWithLifecycle()
    val key = when (sheet) { is Sheet.Answer -> sheet.key; is Sheet.Later -> sheet.key }
    val entry = entries.firstOrNull { it.note.key == key }
    // The app took its notification back while the sheet was open.
    if (entry == null) { LaunchedEffect(Unit) { close() }; return }
    val c = LocalDusk.current
    val word = stringResource(R.string.close)
    val context = LocalContext.current
    val keyboard by produceState(0) { while (sheet is Sheet.Answer) { value = keyboardHeight(context); delay(80) } }
    Box(Modifier.matchParentSize().background(Color(0x6B140C40)).clickable(interactionSource = null, indication = null, onClickLabel = word, onClick = close))
    Column(
        Modifier.align(Alignment.BottomCenter).widthIn(max = 560.dp).fillMaxWidth().clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)).background(c.page).pointerInput(Unit) { detectDragGestures { _, _ -> } }
            .then(if (keyboard > 0) Modifier.padding(bottom = with(LocalDensity.current) { keyboard.toDp() }) else Modifier.navigationBarsPadding()).verticalScroll(rememberScrollState()).padding(20.dp, 14.dp, 20.dp, 18.dp),
    ) {
        Box(Modifier.align(Alignment.CenterHorizontally).padding(bottom = 16.dp).size(40.dp, 4.dp).background(c.soft, CircleShape))
        when (sheet) { is Sheet.Answer -> Answer(entry, close); is Sheet.Later -> Later(entry, close) }
    }
}

@Composable
private fun Answer(entry: Entry, close: () -> Unit) {
    val c = LocalDusk.current
    val context = LocalContext.current
    var words by remember { mutableStateOf("") }
    fun send(text: String) { if (text.isNotBlank() && NotificationReader.answer(entry, text.trim(), context)) close() }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Face(entry, 48.dp)
        Column(Modifier.weight(1f)) {
            Text(entry.title.ifEmpty { entry.appName }, fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${entry.appName}, ${ago(entry.time)}", color = c.soft, fontSize = 14.sp)
        }
        Round(Symbols.Close, stringResource(R.string.close), c.tone, c.ink, close)
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 16.dp), Arrangement.spacedBy(8.dp)) {
        entry.lines.ifEmpty { listOf(entry.text to false) }.forEach { (text, mine) ->
            Text(text, Modifier.align(if (mine) Alignment.End else Alignment.Start).widthIn(max = 260.dp).background(if (mine) c.on else c.tone, RoundedCornerShape(20.dp)).padding(14.dp, 10.dp), color = if (mine) c.onInk else c.ink, fontSize = 15.sp, lineHeight = 20.sp)
        }
    }
    if (entry.suggestions.isNotEmpty()) FlowRow(Modifier.padding(bottom = 14.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { entry.suggestions.forEach { s -> Pill(s) { send(s) } } }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        val hint = stringResource(R.string.your_reply)
        BasicTextField(
            words, { words = it }, Modifier.weight(1f).semantics { contentDescription = hint }, textStyle = TextStyle(fontFamily = Figtree, color = c.ink, fontSize = 16.sp, lineHeight = 21.sp), cursorBrush = SolidColor(c.on), maxLines = 4,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { send(words) }),
            decorationBox = { field ->
                Box(Modifier.heightIn(min = 52.dp).border(2.dp, c.on, RoundedCornerShape(26.dp)).background(c.field, RoundedCornerShape(26.dp)).padding(18.dp, 14.dp), Alignment.CenterStart) {
                    if (words.isEmpty()) Text(hint, color = c.soft, fontSize = 16.sp)
                    field()
                }
            },
        )
        Round(Symbols.Send, stringResource(R.string.send), c.on, c.onInk) { send(words) }
    }
}

@Composable
private fun Later(entry: Entry, close: () -> Unit) {
    val c = LocalDusk.current
    val context = LocalContext.current
    Text(stringResource(R.string.bring_back), Modifier.semantics { heading() }, fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold)
    Text(listOf(entry.title, entry.text).filter { it.isNotEmpty() }.joinToString(": "), Modifier.padding(top = 4.dp, bottom = 16.dp), color = c.soft, fontSize = 15.sp, lineHeight = 20.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    val now = Calendar.getInstance()
    val times = Wait.entries.mapNotNull { w -> minutesToWait(w, now[Calendar.HOUR_OF_DAY], now[Calendar.MINUTE])?.let { w to it } }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        times.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { (wait, minutes) ->
                    val main = wait == Wait.Hour
                    val word = stringResource(when (wait) { Wait.Quarter -> R.string.in_15; Wait.Hour -> R.string.in_60; Wait.Tonight -> R.string.tonight; Wait.Tomorrow -> R.string.tomorrow })
                    Column(Modifier.weight(1f).heightIn(min = 64.dp).clip(RoundedCornerShape(22.dp)).background(if (main) c.on else c.tone).clickable(role = Role.Button) { NotificationReader.later(entry, minutes); close() }.padding(8.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                        Text(word, color = if (main) c.onInk else c.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                        Text(DateFormat.getTimeFormat(context).format(Date(now.timeInMillis + minutes * 60_000L)), color = if (main) c.onInk else c.ink, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}
