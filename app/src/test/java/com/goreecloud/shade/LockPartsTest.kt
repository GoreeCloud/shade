// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.shade

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LockPartsTest {
    private fun policy(showing: Boolean, covered: Boolean) = "  mKeyguardOccluded=false\n    KeyguardServiceDelegate\n      showing=$showing\n      inputRestricted=false\n      occluded=$covered\n"
    private fun front(window: String) = "  mCurrentFocus=$window\n  mFocusedApp=x"
    private val lock = front("Window{e2134c2 u0 NotificationShade}")

    @Test fun thePageLiesOnlyInFrontOfAndroidsLock() {
        assertEquals(true, lockIsOnTop(policy(true, false), lock))
        assertEquals(false, lockIsOnTop(policy(false, false), lock))
    }

    @Test fun aCallAnAlarmOrThePowerMenuComesFirst() {
        assertEquals(false, lockIsOnTop(policy(true, true), lock))
        assertEquals(false, lockIsOnTop(policy(true, false), front("Window{1 u0 com.phone/com.phone.InCall}")))
        assertEquals(false, lockIsOnTop(policy(true, false), front("Window{1 u0 ActionsDialog}")))
    }

    @Test fun withoutAnAnswerNobodyKnows() {
        assertNull(lockIsOnTop("", lock)); assertNull(lockIsOnTop(policy(true, false), "")); assertNull(lockIsOnTop(policy(true, false), front("null")))
    }

    @Test fun rapidSmallDeltasAccumulateBeforeRelease() {
        var pull = 0f
        repeat(12) { pull = lockLift(pull, -10f, 90f) }
        assertEquals(-120f, pull, 0f)
        assertEquals(true, lockPullRequestsPin(pull, 90f))
    }

    @Test fun shortOrReversedPullDoesNotAskForPin() {
        assertEquals(false, lockPullRequestsPin(lockLift(0f, -90f, 90f), 90f))
        assertEquals(false, lockPullRequestsPin(lockLift(-120f, 45f, 90f), 90f))
        assertEquals(0f, lockLift(-20f, 40f, 90f), 0f)
        assertEquals(-270f, lockLift(0f, -1000f, 90f), 0f)
    }

    @Test fun parentCancellationDoesNotEraseTheScrollPull() {
        var pull = LockPull().moved(PullSource.Direct, -10f, 90f)
        repeat(12) { pull = pull.moved(PullSource.Scroll, -10f, 90f) }
        pull = pull.ended(PullSource.Direct)
        assertEquals(0f, pull.direct, 0f)
        assertEquals(-120f, pull.visible, 0f)
        assertEquals(true, lockPullRequestsPin(pull.distance(PullSource.Scroll), 90f))
        assertEquals(0f, pull.ended(PullSource.Scroll).visible, 0f)
    }

    @Test fun endingTheScrollDoesNotEraseADirectGesture() {
        val pull = LockPull().moved(PullSource.Direct, -120f, 90f)
            .moved(PullSource.Scroll, -20f, 90f).ended(PullSource.Scroll)
        assertEquals(-120f, pull.direct, 0f)
        assertEquals(0f, pull.scroll, 0f)
        assertEquals(true, lockPullRequestsPin(pull.distance(PullSource.Direct), 90f))
        assertEquals(0f, pull.ended(PullSource.Direct).visible, 0f)
    }

    private val names = mapOf("chat" to "Chat", "phone" to "Phone", "shop" to "Shop", "com.goreecloud.notify" to "Notify", "sync" to "Sync", "clock" to "Clock")
    private val titles = mapOf("r1" to "Robin", "r2" to "Robin", "s" to "Sam", "shop" to "Your secret order", "n" to "Server is down", "q" to "Copied", "t" to "Tea")
    private val robin1 = Note("r1", "chat", conversation = true, rank = 1)
    private val robin2 = Note("r2", "chat", conversation = true, rank = 2)
    private val sam = Note("s", "phone", conversation = true, rank = 3, kind = Kind.Missed)
    private val shop = Note("shop", "shop", rank = 4)
    private val notify = Note("n", "com.goreecloud.notify", rank = 5)
    private val quiet = Note("q", "sync", silent = true, rank = 6)
    private val tea = Note("t", "clock", rank = 7, kind = Kind.Timer, moment = 9000)
    private fun rows(vararg notes: Note, secrecy: Secrecy = Secrecy.Names, most: Int = 9) = lockRows(notes.toList(), titles, names, secrecy, most, 5000)

    @Test fun onePersonGetsOneLine() {
        val rows = rows(robin1, robin2, sam)
        assertEquals(listOf("Robin", "Sam"), rows.map { it.title }); assertEquals(listOf(2, 1), rows.map { it.count }); assertEquals(listOf(Sign.Message, Sign.Missed), rows.map { it.sign })
    }

    @Test fun nothingSaysWhatIsInside() {
        assertEquals(listOf("Notify", "Shop"), rows(shop, notify).map { it.title })
        assertEquals(setOf("Chat", "Phone", "Shop"), rows(robin1, sam, shop, secrecy = Secrecy.OnlyApps).map { it.title }.toSet())
        assertEquals("", rows(tea, secrecy = Secrecy.OnlyApps).single().title)
        assertEquals(emptyList<LockRow>(), rows(robin1, shop, secrecy = Secrecy.Nothing))
        assertEquals(emptyList<LockRow>(), rows(robin1.copy(hidden = true)))
    }

    @Test fun silentOnesWaitTogether() {
        val last = rows(robin1, quiet).last()
        assertEquals(Sign.Quiet, last.sign); assertEquals(listOf("Sync"), last.apps); assertNull(last.key)
    }

    @Test fun whatDoesNotFitIsCounted() {
        val rows = rows(robin1, robin2, sam, notify, shop, quiet, most = 3)
        assertEquals(3, rows.size); assertEquals(Sign.More, rows.last().sign); assertEquals(3, rows.last().count)
    }

    @Test fun aTimerIsShownOnceAndGoesWhenItIsOver() {
        assertEquals(listOf(Sign.Timer), rows(tea).map { it.sign })
        assertEquals(Sign.App, lockRows(listOf(tea), titles, names, Secrecy.Names, 9, 9000).single().sign)
    }
}
