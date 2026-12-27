// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.shade

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BarPartsTest {
    private fun report(look: String, visible: Boolean) = """
        mLastStatusBarAppearanceRegions=
          AppearanceRegion{${look}bounds=[0,0][1080,2400]}
        mLastLetterboxDetails=
          InsetsSource id=c3a70000 type=statusBars frame=[0,0][1080,127] visible=$visible flags= sideHint=TOP
          InsetsSource id=1 type=navigationBars frame=[0,2337][1080,2400] visible=true flags= sideHint=BOTTOM
    """

    @Test fun androidsReportSaysWhatLiesBehind() {
        assertEquals(Behind(light = true, shown = true), readBehind(report("LIGHT_STATUS_BARS ", true)))
        assertEquals(Behind(light = false, shown = true), readBehind(report("", true)))
        assertEquals(Behind(light = false, shown = false), readBehind(report("", false)))
    }

    @Test fun withoutAnAnswerAndroidsBarStays() {
        assertNull(readBehind(""))
        assertNull(readBehind("Permission Denial: can't dump WindowManager"))
    }

    @Test fun twoPagesBesideEachOtherNeedToBothBeLight() {
        val both = report("LIGHT_STATUS_BARS ", true).replace("mLastLetterbox", "  AppearanceRegion{bounds=[540,0][1080,2400]}\nmLastLetterbox")
        assertEquals(false, readBehind(both)?.light)
    }

    private val call = Note("call", "org.phone", rank = 5, kind = Kind.Call, moment = 1000)
    private val trouble = Note("server", "com.goreecloud.notify", rank = 1, kind = Kind.Trouble)
    private val tea = Note("tea", "org.clock", rank = 2, kind = Kind.Timer, moment = 9000)
    private val eggs = Note("eggs", "org.clock", rank = 3, kind = Kind.Timer, moment = 7000)
    private val names = mapOf("call" to "Robin", "server" to "Home Server")
    private val song = Live.Music("Evening walk", "org.music")

    @Test fun onlyTheMostImportantThingGetsAPlace() {
        fun live(vararg notes: Note) = mostImportant(notes.toList(), names, song, Live.Charging(1L), 5000)
        assertEquals(Live.Call("call", "Robin", 1000), live(trouble, tea, call))
        assertEquals(Live.Trouble("server", "Home Server"), live(tea, trouble))
        assertEquals(Live.Timer("eggs", 7000), live(tea, eggs))
        assertEquals(song, live())
        assertEquals(Live.Charging(1L), mostImportant(emptyList(), names, null, Live.Charging(1L), 5000))
    }

    @Test fun aTimerThatIsOverGoesAway() = assertNull(mostImportant(listOf(tea), names, null, null, 9000))

    @Test fun appsAreShownOnceAndAtMostThree() {
        val notes = listOf(call, trouble, Note("a", "a", rank = 6), Note("a2", "a", rank = 7), Note("b", "b", rank = 8), Note("c", "c", rank = 9), Note("q", "q", silent = true), Note("m", "m", media = true))
        assertEquals(listOf("com.goreecloud.notify", "a", "b"), waiting(notes, Live.Call("call", "Robin", 1000)))
        assertEquals(emptyList<String>(), waiting(listOf(call), Live.Call("call", "Robin", 1000)))
    }

    @Test fun timesAreEasyToRead() {
        assertEquals("2:41", clockwork(161_000)); assertEquals("0:05", clockwork(5_999)); assertEquals("1:04:12", clockwork(3_852_000)); assertEquals("0:00", clockwork(-5))
    }

    @Test fun nothingHidesBehindTheCamera() {
        assertEquals(188 to 56, ends(1080, listOf(0..164), 56, 24))
        assertEquals(56 to 188, ends(1080, listOf(916..1080), 56, 24))
        assertEquals(56 to 56, ends(1080, listOf(480..600), 56, 24))
        assertEquals(480..600, middleHole(1080, listOf(480..600))); assertNull(middleHole(1080, listOf(0..164)))
    }
}
