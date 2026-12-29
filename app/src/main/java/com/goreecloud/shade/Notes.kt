// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.shade

/** What a notification is about, when it deserves a place in the status bar. */
internal enum class Kind { Plain, Call, Missed, Trouble, Timer }

/** One notification, without anything that Android needs to draw it. This part can be tested without a phone. */
internal data class Note(
    val key: String,
    val app: String,
    val group: String? = null,
    val summary: Boolean = false,
    val conversation: Boolean = false,
    val silent: Boolean = false,
    val media: Boolean = false,
    val time: Long = 0,
    val rank: Int = 0,
    val kind: Kind = Kind.Plain,
    /** When a call began or when a timer ends. */
    val moment: Long? = null,
    /** The person or the app wants it kept away from the lock page. */
    val hidden: Boolean = false,
)

internal data class Sorted(val people: List<Note>, val own: List<Note>, val more: List<Note>, val quiet: List<Note>) {
    val isEmpty get() = people.isEmpty() && own.isEmpty() && more.isEmpty() && quiet.isEmpty()
}

/** People first, then GoreeCloud, then other apps. Silent ones wait together at the end. */
internal fun sort(notes: List<Note>): Sorted {
    // A group's cover repeats what its members say. It stays only when it is alone.
    val members = notes.filter { !it.summary && it.group != null }.map { it.app to it.group }.toSet()
    val shown = notes.filter { !it.media && !(it.summary && (it.app to it.group) in members) }.sortedBy { it.rank }
    val (quiet, loud) = shown.partition { it.silent }
    val (people, rest) = loud.partition { it.conversation }
    val (own, more) = rest.partition { it.app == "com.goreecloud" || it.app.startsWith("com.goreecloud.") }
    return Sorted(people, own, more, quiet)
}

internal enum class Wait { Quarter, Hour, Tonight, Tomorrow }

/** Minutes to wait. [hour] and [minute] are the time now. Null when that time is already over today. */
internal fun minutesToWait(wait: Wait, hour: Int, minute: Int): Int? {
    val now = hour * 60 + minute
    return when (wait) {
        Wait.Quarter -> 15
        Wait.Hour -> 60
        Wait.Tonight -> (21 * 60 - now).takeIf { it >= 15 }
        Wait.Tomorrow -> 24 * 60 - now + 8 * 60
    }
}

/** How far a finger must go down before the shade opens. Android takes the touch away soon after that. */
internal fun opens(start: Float, now: Float, taken: Boolean, limit: Float): Boolean = now - start > if (taken) limit / 2 else limit
