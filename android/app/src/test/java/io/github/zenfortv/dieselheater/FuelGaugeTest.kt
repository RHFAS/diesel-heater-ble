package io.github.zenfortv.dieselheater

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FuelGaugeTest {
    private val lo = 1.6; private val hi = 5.5   // the app's default pump frequencies
    private fun FuelGauge.look(t: Double, burning: Boolean, level: Int = 10, seen: Boolean = true) = step(t, seen, burning, level, lo, hi)

    @Test fun ratePerHour() {
        // level 10: 5.5 strokes/s x 0.022 ml = 0.4356 L/h · level 1: 1.6 x 0.022 = 0.12672 L/h
        assertEquals(0.4356, FuelGauge.litresPerSecond(10, lo, hi) * 3600, 1e-9)
        assertEquals(0.12672, FuelGauge.litresPerSecond(1, lo, hi) * 3600, 1e-9)
    }

    @Test fun countsWhileBurningAndWatched() {
        val g = FuelGauge()
        var t = 1000.0
        g.look(t, true)
        repeat(720) { t += 5; g.look(t, true) }   // one hour, a look every 5 s
        assertEquals(0.4356, g.sinceRefill, 1e-6)
        assertEquals(10 - 0.4356, g.left(10.0), 1e-6)
        assertFalse(g.unseen)
    }

    @Test fun nothingWhileOff() {
        val g = FuelGauge()
        var t = 1000.0
        repeat(100) { t += 5; g.look(t, false) }
        assertEquals(0.0, g.sinceRefill, 1e-12)
    }

    @Test fun gapStillBurningCountsWholeGap() {
        val g = FuelGauge()
        g.look(1000.0, true, 10); g.look(1005.0, true, 10)
        val before = g.sinceRefill
        g.look(1005.0 + 6 * 3600, true, 10)   // phone away for six hours, heater still burning
        assertEquals(6 * 0.4356, g.sinceRefill - before, 1e-6)
        assertFalse(g.unseen)
    }

    @Test fun gapUsesTheHigherLevel() {
        val g = FuelGauge()
        g.look(1000.0, true, 10); g.look(1005.0, true, 10)
        val before = g.sinceRefill
        g.look(1005.0 + 3600, true, 2)   // someone turned it down while the phone was away: when is unknown
        assertEquals(0.4356, g.sinceRefill - before, 1e-6)
    }

    @Test fun gapStoppedMeanwhileIsNotCountedButFlagged() {
        val g = FuelGauge()
        g.look(1000.0, true); g.look(1005.0, true)
        val before = g.sinceRefill
        g.look(1005.0 + 6 * 3600, false)
        assertEquals(before, g.sinceRefill, 1e-12)
        assertTrue(g.unseen)
    }

    @Test fun gapStartedMeanwhileIsFlagged() {
        val g = FuelGauge()
        g.look(1000.0, false); g.look(1005.0, false)
        g.look(1005.0 + 3600, true)
        assertEquals(0.0, g.sinceRefill, 1e-12)
        assertTrue(g.unseen)
    }

    @Test fun gapOffBothEndsIsQuiet() {
        val g = FuelGauge()
        g.look(1000.0, false); g.look(1000.0 + 86400, false)
        assertEquals(0.0, g.sinceRefill, 1e-12)
        assertFalse(g.unseen)
    }

    @Test fun notSeenIsNotALook() {
        val g = FuelGauge()
        g.look(1000.0, true); g.look(1005.0, true)
        // stale reading from a lost connection: ignored, the gap keeps growing
        g.look(1010.0, true, seen = false); g.look(2000.0, true, seen = false)
        assertEquals(1005.0, g.lastSeenAt, 1e-9)
    }

    @Test fun leftNeverBelowZeroOrAboveTank() {
        val g = FuelGauge()
        g.look(1000.0, true); g.look(1005.0, true)
        g.look(1005.0 + 100 * 3600, true)   // 43 L "burned" from a 10 L tank
        assertEquals(0.0, g.left(10.0), 1e-12)
        g.refill(10.0)
        assertEquals(10.0, g.left(10.0), 1e-12)
    }

    @Test fun refillFullOrPartial() {
        val g = FuelGauge(sinceRefill = 7.0, unseen = true)
        g.refill(10.0, 5.0)
        assertEquals(5.0, g.left(10.0), 1e-12)
        assertFalse(g.unseen)
        g.refill(10.0, 99.0)   // more than the tank holds
        assertEquals(10.0, g.left(10.0), 1e-12)
        g.refill(10.0)
        assertEquals(0.0, g.sinceRefill, 1e-12)
    }

    @Test fun clockGoingBackCountsNothing() {
        val g = FuelGauge()
        g.look(5000.0, true); g.look(1000.0, true)
        assertEquals(0.0, g.sinceRefill, 1e-12)
        g.look(1005.0, true)
        assertEquals(FuelGauge.litresPerSecond(10, lo, hi) * 5, g.sinceRefill, 1e-12)
    }
}
