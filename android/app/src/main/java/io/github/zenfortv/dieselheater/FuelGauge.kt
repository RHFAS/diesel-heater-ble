package io.github.zenfortv.dieselheater

/* Fuel-left estimate (pure rules, JUnit-tested).
 *
 *  The heater reports no fuel level and no running hours, so the app counts: each power level is a pump frequency,
 *  each pump stroke a fixed dose, and the litres burned since the last refill are taken off the tank size.
 *
 *  The phone is not always near the heater. When it comes back after a gap:
 *   - burning before the gap AND burning now: the whole gap is counted as burning ("assume it kept running"),
 *     at the higher of the two levels. The reading errs low: an early refill beats a dry tank and a line to prime.
 *   - anything else (it stopped or started while the phone was away): the gap is not counted, because nobody
 *     knows when it happened. `unseen` is raised so the page can say the reading may be too high.
 *  Only an estimate, never a measurement. */
class FuelGauge(
    var sinceRefill: Double = 0.0,
    var lastSeenAt: Double = 0.0,
    var lastBurning: Boolean = false,
    var lastLevel: Int = 0,
    var unseen: Boolean = false,
) {
    /** One look at the heater. `seen` = a fresh reading from a connected heater. Returns the litres burned since the last look. */
    fun step(now: Double, seen: Boolean, burning: Boolean, level: Int, hzMin: Double, hzMax: Double): Double {
        if (!seen) return 0.0
        val lv = level.coerceIn(1, 10)
        val dt = if (lastSeenAt > 0) now - lastSeenAt else 0.0
        var litres = 0.0
        if (dt > GAP_S) {
            if (lastBurning && burning) litres = litresPerSecond(maxOf(lastLevel, lv), hzMin, hzMax) * dt
            else if (lastBurning || burning) unseen = true
        } else if (dt > 0 && burning) litres = litresPerSecond(lv, hzMin, hzMax) * dt
        // dt < 0: the phone's clock went back, nothing to count
        lastSeenAt = now; lastBurning = burning; lastLevel = lv
        sinceRefill += litres
        return litres
    }

    /** the tank was filled: `left` litres are in it now (null = full) */
    fun refill(tank: Double, left: Double? = null) {
        sinceRefill = if (left == null) 0.0 else (tank - left.coerceIn(0.0, tank))
        unseen = false
    }

    fun left(tank: Double) = (tank - sinceRefill).coerceIn(0.0, tank)

    companion object {
        /** longer than this without a reading is a gap (the app looks every 5 s) */
        const val GAP_S = 60.0
        /** the usual dosing pump of these heaters: ~0.022 ml per stroke */
        const val STROKE_ML = 0.022
        fun litresPerSecond(level: Int, hzMin: Double, hzMax: Double): Double {
            val hz = hzMin + (level.coerceIn(1, 10) - 1) * (hzMax - hzMin) / 9
            return hz * STROKE_ML / 1000
        }
    }
}
