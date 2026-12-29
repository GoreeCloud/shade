// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.shade

/** True only when Android's lock is showing and nothing lies on top of it: no call, no alarm, no camera and no power menu. Null when nobody knows. */
internal fun lockIsOnTop(policy: String, displays: String): Boolean? {
    val lock = policy.substringAfter("KeyguardServiceDelegate", "").lineSequence().map { it.trim() }.toList()
    val showing = lock.firstOrNull { it.startsWith("showing=") } ?: return null
    val covered = lock.firstOrNull { it.startsWith("occluded=") } ?: return null
    val front = displays.lineSequence().map { it.trim() }.firstOrNull { it.startsWith("mCurrentFocus=") } ?: return null
    // While the screen wakes up, nothing has the focus for a moment.
    if (front == "mCurrentFocus=null") return null
    return showing == "showing=true" && covered == "occluded=false" && front.endsWith(" NotificationShade}")
}

/** Accumulate only the signed vertical pull left over after scrolling, bounded for animation. */
internal fun lockLift(current: Float, by: Float, limit: Float): Float =
    (current + by).coerceIn(-3 * limit, 0f)

/** A release may ask Android for the PIN; it cannot unlock the phone itself. */
internal fun lockPullRequestsPin(current: Float, limit: Float): Boolean = current < -limit

internal enum class PullSource { Direct, Scroll }

/**
 * The parent drag and the middle scroll's edge are separate gesture paths.
 * When one takes the gesture and cancels the other, its distance survives.
 */
internal data class LockPull(val direct: Float = 0f, val scroll: Float = 0f) {
    fun distance(source: PullSource): Float = if (source == PullSource.Direct) direct else scroll
    val visible: Float get() = minOf(direct, scroll)
    fun moved(source: PullSource, by: Float, limit: Float): LockPull =
        if (source == PullSource.Direct) copy(direct = lockLift(direct, by, limit))
        else copy(scroll = lockLift(scroll, by, limit))
    fun ended(source: PullSource): LockPull =
        if (source == PullSource.Direct) copy(direct = 0f) else copy(scroll = 0f)
}

/** What a stranger may see on the lock page. */
internal enum class Secrecy { Nothing, OnlyApps, Names }

internal enum class Sign { Message, Missed, Timer, App, Quiet, More }

/** One line on the lock page. It says who or which app, never what. [key] opens it after the unlock. */
internal data class LockRow(val sign: Sign, val key: String?, val title: String, val count: Int = 1, val app: String = "", val end: Long? = null, val apps: List<String> = emptyList(), val appName: String = "")

/**
 * People and calls first, then a timer, then GoreeCloud and other apps. The same name or app gets one line.
 * What does not fit, and every silent one, waits together in the last line.
 */
internal fun lockRows(notes: List<Note>, titles: Map<String, String>, names: Map<String, String>, secrecy: Secrecy, most: Int, now: Long): List<LockRow> {
    if (secrecy == Secrecy.Nothing || most < 1) return emptyList()
    fun name(n: Note) = names[n.app] ?: n.app
    val open = notes.filter { !it.hidden && it.kind != Kind.Call }
    val s = sort(open)
    val timers = open.filter { it.kind == Kind.Timer && (it.moment ?: 0L) > now }.sortedBy { it.moment }
    val used = timers.map { it.key }.toSet()
    fun together(list: List<Note>, sign: (Note) -> Sign, title: (Note) -> String) = list.filter { it.key !in used }.groupBy { sign(it) to title(it) }
        .map { (what, all) -> LockRow(what.first, all.first().key, what.second, all.size, all.first().app, appName = name(all.first())) to all }
    val loud = if (secrecy == Secrecy.Names) together(s.people, { if (it.kind == Kind.Missed) Sign.Missed else Sign.Message }) { titles[it.key]?.ifBlank { null } ?: name(it) } +
        timers.map { LockRow(Sign.Timer, it.key, titles[it.key].orEmpty(), app = it.app, end = it.moment) to listOf(it) } + together(s.own + s.more, { Sign.App }, ::name)
    else together(s.people + s.own + s.more, { Sign.App }, ::name) + timers.map { LockRow(Sign.Timer, it.key, "", app = it.app, end = it.moment) to listOf(it) }
    val quiet = s.quiet.filter { it.key !in used }
    if (quiet.isEmpty() && loud.size <= most) return loud.map { it.first }
    val shown = loud.take(most - 1)
    val rest = loud.drop(most - 1).flatMap { it.second } + quiet
    return shown.map { it.first } + LockRow(if (rest.all { it.silent }) Sign.Quiet else Sign.More, null, "", rest.size, rest.first().app, apps = rest.map(::name).distinct().take(3))
}
