package dev.iwsfutcmd.clockwidget

import android.icu.util.Calendar
import android.icu.util.ULocale
import org.junit.Assert.*
import org.junit.Test

class AndroidClockTest {
    @Test fun allPickerCalendarsRoundTrip() {
        val locale = ULocale.US
        assertEquals("gregory", locale.withCalendar("gregorian").getUnicodeLocaleType("ca"))
        for (id in Calendar.getKeywordValuesForLocale("calendar", locale, false)) {
            val canonical = ULocale.toUnicodeLocaleType("ca", id) ?: continue
            assertEquals(canonical, locale.withCalendar(canonical).getUnicodeLocaleType("ca"))
        }
    }

    @Test fun repeatedFieldsCanBeEditedWithoutASkeleton() {
        val settings = ClockSettings("HH:mm / h:mm a", "en-US").checkedFormat()
        assertTrue(settings.formatted(0).contains('/'))
        settings.skeleton()
        assertEquals(ClockSchedule.MINUTE, ClockSchedule.forClock(settings))
    }

    @Test fun realFileParserChecksEnvelopeAndFormat() {
        val base = ClockSettings("HH:mm", "en-US")
        val valid = """{"type":"dev.iwsfutcmd.clockwidget.presets","version":1,"presets":{"Home":{"pattern":"HH:mm / h:mm a"}}}"""
        assertEquals(1, PresetBatch.read(valid.byteInputStream(), base).entries.size)
        for (file in listOf(valid + "x", valid.replace("HH:mm / h:mm a", "P"),
            valid.replace("pattern", "padding"), valid.replace("Home", ""),
            valid.replace("pattern", "locale_tag"), valid.replace("clockwidget", "other"))) {
            assertThrows(Exception::class.java) { PresetBatch.read(file.byteInputStream(), base) }
        }
    }
}
