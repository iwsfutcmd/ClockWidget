package dev.iwsfutcmd.clockwidget

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

class ClockTest {
    private val base = ClockSettings("HH:mm", "en-US")

    @Test fun repeatedFieldsAndQuotedLiterals() {
        fun cadence(pattern: String) = ClockSchedule.forClock(base.copy(pattern = pattern))
        assertEquals(ClockSchedule.MINUTE, cadence("HH:mm / h:mm a"))
        assertEquals(ClockSchedule.DAY, cadence("yyyy yyyy 'seconds'"))
        assertEquals(ClockSchedule.HOUR, cadence("HH 'o''clock'"))
        assertEquals(ClockSchedule.SECOND, cadence("mm:ss"))
    }

    @Test fun analogNeverUsesDigitalPattern() {
        for (pattern in listOf("HH:mm:ss", "HH:mm", "yyyy-MM-dd", "MMMM")) {
            val analog = base.copy(pattern = pattern, clockType = "analog")
            assertEquals(ClockSchedule.MINUTE, ClockSchedule.forClock(analog))
        }
    }

    @Test fun independentDeadlinesAndFailureRetry() {
        val clocks = WidgetSchedule(mapOf(
            1 to base.copy(pattern = "ss"), 2 to base, 3 to base.copy(pattern = "MMM d")
        ))
        val noon = Instant.parse("2026-02-01T12:00:00Z").toEpochMilli()
        assertEquals(listOf(1, 2, 3), clocks.due(noon))
        clocks.due(noon).forEach { clocks.updated(it, noon, true) }
        assertEquals(1000L, clocks.nextDelay(noon))
        assertEquals(listOf(1), clocks.due(noon + 1000))
        clocks.updated(1, noon + 1000, false)
        assertEquals(5000L, clocks.nextDelay(noon + 1000))
        assertEquals(listOf(1, 2), clocks.due(noon + 60_000))
    }

    @Test fun dateChangesAtLocalMidnightEvenNearDst() {
        fun next(utc: String, zone: ZoneId) =
            Instant.ofEpochMilli(ClockSchedule.DAY.next(Instant.parse(utc).toEpochMilli(), zone))
        assertEquals(Instant.parse("2026-02-02T00:00:00Z"),
            next("2026-02-01T23:59:59Z", ZoneOffset.UTC))
        assertEquals(Instant.parse("2026-03-09T07:00:00Z"),
            next("2026-03-08T08:00:00Z", ZoneId.of("America/Los_Angeles")))
    }

    @Test fun allSettingsRoundTripAndPartialPresetsInheritOtherFields() {
        val settings = base.copy(clockType = "analog", numeralRotation = "outward",
            shadowColor = Int.MIN_VALUE, handLength = 0.95f, textStyle = 3)
        assertEquals(settings, base.withFields(settings.fields()))
        assertEquals(settings.copy(showRing = false), settings.withFields(mapOf("show_ring" to false)))
    }

    private fun envelope(home: JSONObject) = JSONObject().put("type", PresetStore.EXPORT_TYPE)
        .put("version", 1).put("presets", JSONObject().put("Home", home))

    @Test fun invalidLibraryIsRejectedAsAWhole() {
        val valid = JSONObject().put("pattern", "HH:mm")
        val invalid = listOf(
            envelope(valid).put("type", "other"), envelope(valid).put("version", 99),
            envelope(JSONObject()), envelope(JSONObject().put("unsupported", 1)),
            envelope(JSONObject().put("show_ring", "false")), envelope(JSONObject().put("padding", -1)),
            envelope(JSONObject().put("text_style", 1.1)), envelope(JSONObject().put("clock_type", "other")),
            envelope(valid).apply { getJSONObject("presets").put("Bad", 3) },
            envelope(valid).apply { getJSONObject("presets").put(" ", valid) }
        )
        for (file in invalid) {
            assertThrows(Exception::class.java) { PresetBatch.validate(file, base) {} }
        }
        assertThrows(IllegalArgumentException::class.java) {
            base.withFields(mapOf("hand_length" to Float.NaN))
        }
        val staged = PresetBatch.validate(envelope(valid), base) { assertEquals(base, it) }
        assertEquals(setOf("Home"), staged.entries.keys)
    }

    @Test fun oversizedAndInvalidUtf8DocumentsAreRejected() {
        for (bytes in listOf(ByteArray(PresetBatch.MAX_BYTES + 1), byteArrayOf(-1))) {
            assertThrows(Exception::class.java) { PresetBatch.readBounded(bytes.inputStream()) }
        }
    }

    @Test fun bitmapSizeIsBounded() {
        assertEquals(1080 to 480, renderSize(1080, 480, 1_000_000))
        assertEquals(1000 to 500, renderSize(6000, 3000, 500_000))
        assertEquals(1 to 1, renderSize(0, -1, 1))
    }
}
