package dev.iwsfutcmd.clockwidget

import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

enum class ClockSchedule {
    SECOND, MINUTE, HOUR, DAY;

    fun next(now: Long, zone: ZoneId = ZoneId.systemDefault()): Long {
        val local = Instant.ofEpochMilli(now).atZone(zone)
        return when (this) {
            SECOND -> local.truncatedTo(ChronoUnit.SECONDS).plusSeconds(1)
            MINUTE -> local.truncatedTo(ChronoUnit.MINUTES).plusMinutes(1)
            HOUR -> local.truncatedTo(ChronoUnit.HOURS).plusHours(1)
            DAY -> local.toLocalDate().plusDays(1).atStartOfDay(zone)
        }.toInstant().toEpochMilli()
    }

    companion object {
        fun forClock(settings: ClockSettings): ClockSchedule {
            if (settings.clockType == "analog") return MINUTE
            // ICU quotes literal text. Two adjacent quotes cancel each other.
            var quoted = false
            var cadence = DAY
            for (field in settings.pattern) {
                if (field == '\'') quoted = !quoted
                if (quoted) continue
                when (field) {
                    's', 'S', 'A' -> return SECOND
                    'm', 'b', 'B' -> cadence = MINUTE
                    in "hHkKjJCaZzvVOXx" -> if (cadence == DAY) cadence = HOUR
                }
            }
            return cadence
        }
    }
}

/** Owned by the single service update loop. Rebuilt on settings and wall-clock changes. */
class WidgetSchedule(clocks: Map<Int, ClockSettings>) {
    private val schedules = clocks.mapValues { ClockSchedule.forClock(it.value) }
    private val deadlines = mutableMapOf<Int, Long>()

    fun due(now: Long): List<Int> = schedules.keys.filter { (deadlines[it] ?: Long.MIN_VALUE) <= now }

    fun updated(id: Int, now: Long, success: Boolean) {
        deadlines[id] = if (success) schedules.getValue(id).next(now) else now + 5_000L
    }

    fun nextDelay(now: Long): Long = (deadlines.values.min() - now).coerceAtLeast(1L)
}
