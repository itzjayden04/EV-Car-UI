package com.example.evcarui.charging

import com.example.evcarui.data.ChargerEntity
import java.util.PriorityQueue
import kotlin.math.ceil

/**
 * Estimates how long a newly arriving driver waits for a charger.
 *
 * Model: every working charger becomes free at a known time (now if free, else
 * its expected finish time). Drivers already queuing take the earliest free
 * charger in turn and keep it for a typical session length. The new driver gets
 * the next charger to become free after that.
 */
object QueueEstimator {

    private const val MINUTE = 60_000L

    /** Typical session lengths: DC fast top-ups are short, AC charging is long. */
    const val DC_SESSION_MINUTES = 35L
    const val AC_SESSION_MINUTES = 120L

    /**
     * Returns the estimated wait in whole minutes (0 = charge immediately),
     * or null if no working charger exists.
     *
     * [chargers] should already have effective statuses (see [effectiveStatus]).
     */
    fun estimateWaitMinutes(chargers: List<ChargerEntity>, queueLength: Int, now: Long): Int? {
        val working = chargers.filter { it.status != ChargerStatus.OUT_OF_SERVICE }
        if (working.isEmpty()) return null

        // (time this charger becomes free, its typical session length)
        val freeAt = PriorityQueue<Pair<Long, Long>>(compareBy { it.first })
        for (charger in working) {
            val time = if (charger.status == ChargerStatus.AVAILABLE) now
            else maxOf(now, charger.occupiedUntilMillis ?: now)
            freeAt.add(time to sessionMillis(charger))
        }

        // Drivers ahead of us each take the earliest charger for one session
        repeat(queueLength.coerceAtLeast(0)) {
            val (time, session) = freeAt.poll()!!
            freeAt.add(time + session to session)
        }

        val waitMillis = freeAt.peek()!!.first - now
        return ceil(waitMillis.toDouble() / MINUTE).toInt().coerceAtLeast(0)
    }

    /**
     * A session that should have finished counts as AVAILABLE, so stale demo
     * data never shows a finish time in the past.
     */
    fun effectiveStatus(charger: ChargerEntity, now: Long): ChargerEntity =
        if (charger.status == ChargerStatus.OCCUPIED &&
            (charger.occupiedUntilMillis ?: 0L) <= now
        ) {
            charger.copy(status = ChargerStatus.AVAILABLE, occupiedUntilMillis = null)
        } else {
            charger
        }

    private fun sessionMillis(charger: ChargerEntity): Long =
        (if (charger.connector.isDc) DC_SESSION_MINUTES else AC_SESSION_MINUTES) * MINUTE
}
