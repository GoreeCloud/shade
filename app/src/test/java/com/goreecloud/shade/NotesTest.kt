// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.shade

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotesTest {
    private fun keys(list: List<Note>) = list.map { it.key }

    @Test fun everyNotificationHasExactlyOnePlace() {
        val all = listOf(
            Note("robin", "org.chat", conversation = true, rank = 3),
            Note("server", "com.goreecloud.notify", rank = 1),
            Note("shop", "org.shop", rank = 2),
            Note("sync", "org.sync", silent = true, rank = 4),
            Note("silent chat", "org.chat", conversation = true, silent = true, rank = 5),
        )
        val s = sort(all)
        assertEquals(listOf("robin"), keys(s.people))
        assertEquals(listOf("server"), keys(s.own))
        assertEquals(listOf("shop"), keys(s.more))
        assertEquals(listOf("sync", "silent chat"), keys(s.quiet))
        assertFalse(s.isEmpty)
    }

    @Test fun anotherAppCannotPretendToBeGoreeCloud() {
        assertEquals(listOf("x"), keys(sort(listOf(Note("x", "com.goreecloudfake.app"))).more))
    }

    @Test fun aGroupCoverIsHiddenOnlyWhenItsMembersAreThere() {
        val cover = Note("cover", "org.mail", group = "g", summary = true)
        assertEquals(listOf("one"), keys(sort(listOf(cover, Note("one", "org.mail", group = "g"))).more))
        assertEquals(listOf("cover"), keys(sort(listOf(cover)).more))
        // The same group name in another app is another group.
        assertEquals(2, sort(listOf(cover, Note("one", "org.other", group = "g"))).more.size)
    }

    @Test fun musicHasItsOwnRow() = assertTrue(sort(listOf(Note("song", "org.music", media = true))).isEmpty)

    @Test fun androidsOrderIsKept() =
        assertEquals(listOf("a", "b", "c"), keys(sort(listOf(Note("c", "x", rank = 9), Note("a", "y", rank = 1), Note("b", "z", rank = 5))).more))

    @Test fun waitingTimes() {
        assertEquals(15, minutesToWait(Wait.Quarter, 23, 59))
        assertEquals(60, minutesToWait(Wait.Hour, 0, 0))
        assertEquals(138, minutesToWait(Wait.Tonight, 18, 42))
        assertNull(minutesToWait(Wait.Tonight, 20, 50))
        assertNull(minutesToWait(Wait.Tonight, 23, 0))
        assertEquals(9 * 60, minutesToWait(Wait.Tomorrow, 23, 0))
        assertEquals(32 * 60, minutesToWait(Wait.Tomorrow, 0, 0))
    }

    @Test fun aSmallTouchDoesNotOpenTheShade() {
        assertFalse(opens(10f, 30f, taken = false, limit = 48f))
        assertTrue(opens(10f, 60f, taken = false, limit = 48f))
        assertTrue(opens(10f, 40f, taken = true, limit = 48f))
        assertFalse(opens(60f, 10f, taken = true, limit = 48f))
    }

    @Test fun brightnessKeepsItsPlaceAndNeverGoesBlack() {
        assertEquals(1, handToBrightness(0f))
        assertEquals(1, handToBrightness(-3f))
        assertEquals(255, handToBrightness(1f))
        for (value in 1..255) assertEquals(value, handToBrightness(brightnessToHand(value)))
    }
}
