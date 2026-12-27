// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.shade

/** What lies behind the status bar. [light] pages need dark letters. [shown] is false while an app fills the whole screen. */
internal data class Behind(val light: Boolean, val shown: Boolean)

/** Finds Android's own decision in the window manager's report. The report has no words or pictures from the screen. */
internal fun readBehind(report: String): Behind? {
    val bar = report.lineSequence().firstOrNull { "InsetsSource id=" in it && "type=statusBars" in it && "visible=" in it } ?: return null
    val regions = report.substringAfter("mLastStatusBarAppearanceRegions=", "").lineSequence().drop(1).map { it.trim() }.takeWhile { it.startsWith("AppearanceRegion{") }.toList()
    return Behind(regions.isNotEmpty() && regions.all { "LIGHT_STATUS_BARS" in it }, "visible=true" in bar)
}

/** The one thing that is going on right now. Only the most important one gets a place in the bar. */
internal sealed interface Live {
    data class Call(val key: String, val name: String, val since: Long?) : Live
    data class Trouble(val key: String, val title: String) : Live
    data class Timer(val key: String, val end: Long) : Live
    data class Music(val title: String, val app: String) : Live
    /** [full] is the time when the battery will be full, null while Android does not know it. */
    data class Charging(val full: Long?, val done: Boolean = false) : Live
}

internal enum class Net { None, Wifi, Mobile, Airplane }

/** Everything the bar shows at one moment, except the time. */
internal data class BarState(
    val behind: Behind? = null, val battery: Int = 0, val plugged: Boolean = false, val net: Net = Net.None, val quiet: Boolean = false,
    val live: Live? = null, val apps: List<String> = emptyList(),
)

/** A call comes first, then trouble, a timer, music and at last the battery. */
internal fun mostImportant(notes: List<Note>, titles: Map<String, String>, music: Live.Music?, charging: Live.Charging?, now: Long): Live? {
    fun first(kind: Kind) = notes.filter { it.kind == kind }.minByOrNull { it.rank }
    first(Kind.Call)?.let { return Live.Call(it.key, titles[it.key].orEmpty(), it.moment) }
    first(Kind.Trouble)?.let { return Live.Trouble(it.key, titles[it.key].orEmpty()) }
    notes.filter { it.kind == Kind.Timer && (it.moment ?: 0L) > now }.minByOrNull { it.moment ?: 0L }?.let { return Live.Timer(it.key, it.moment ?: 0L) }
    return music ?: charging
}

/** The apps with something new, at most three. What already has its own place in the bar is not shown twice. */
internal fun waiting(notes: List<Note>, live: Live?): List<String> {
    val taken = when (live) { is Live.Call -> live.key; is Live.Trouble -> live.key; is Live.Timer -> live.key; else -> null }
    return notes.filter { !it.silent && !it.media && it.key != taken }.sortedBy { it.rank }.map { it.app }.distinct().take(3)
}

/** 4:12 or 1:04:12 */
internal fun clockwork(milliseconds: Long): String {
    val s = (milliseconds / 1000).coerceAtLeast(0)
    val rest = "%02d".format(java.util.Locale.ROOT, s % 60)
    return if (s >= 3600) "${s / 3600}:${"%02d".format(java.util.Locale.ROOT, s / 60 % 60)}:$rest" else "${s / 60}:$rest"
}

/** Free space at both ends of the bar, so that nothing hides behind a camera hole. Every value is in pixels. A hole is left to right. */
internal fun ends(width: Int, holes: List<IntRange>, least: Int, gap: Int): Pair<Int, Int> {
    var start = least; var end = least
    for (hole in holes) {
        val middle = (hole.first + hole.last) / 2
        if (middle < width / 3) start = maxOf(start, hole.last + gap) else if (middle > width * 2 / 3) end = maxOf(end, width - hole.first + gap)
    }
    return start to end
}

/** The free pixels between the start and a hole in the middle, null when there is no such hole. */
internal fun middleHole(width: Int, holes: List<IntRange>): IntRange? = holes.firstOrNull { (it.first + it.last) / 2 in width / 3..width * 2 / 3 }
