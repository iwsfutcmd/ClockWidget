package dev.iwsfutcmd.clockwidget

import android.content.Context
import android.icu.text.DateTimePatternGenerator
import android.icu.text.SimpleDateFormat
import android.icu.util.ULocale
import java.util.Date

class ClockPrefs(context: Context, widgetId: Int) {
    private val prefs = context.getSharedPreferences("clock_widget_$widgetId", Context.MODE_PRIVATE)

    fun load(): ClockSettings {
        val values = prefs.all
        val defaults = ClockSettings(
            pattern = values["pattern"] as? String ?: defaultPattern(),
            localeTag = values["locale_tag"] as? String ?: defaultLocaleTag(),
            numeralRotation = if (values["rotate_numerals"] == true) "outward" else "upright"
        )
        return runCatching { defaults.withFields(values) }.getOrElse { defaultSettings() }
    }

    fun save(settings: ClockSettings) {
        val editor = prefs.edit().clear()
        for ((key, value) in settings.fields()) {
            when (value) {
                is Float -> editor.putFloat(key, value)
                is Int -> editor.putInt(key, value)
                is Boolean -> editor.putBoolean(key, value)
                is String -> editor.putString(key, value)
            }
        }
        editor.apply()
    }

    fun clear() = prefs.edit().clear().apply()

    companion object {
        fun defaultLocaleTag(): String = ULocale.getDefault().toLanguageTag()
        fun defaultPattern(): String = DateTimePatternGenerator.getInstance(ULocale.getDefault())
            .getBestPattern("jm")

        fun defaultSettings() = ClockSettings(defaultPattern(), defaultLocaleTag())

        fun restore(context: Context, oldIds: IntArray, newIds: IntArray) {
            // Read everything first. A new ID can also appear on the old side.
            val copies = oldIds.zip(newIds).map { (old, new) -> new to ClockPrefs(context, old).load() }
            for ((id, settings) in copies) ClockPrefs(context, id).save(settings)
            for (id in oldIds.toSet() - newIds.toSet()) ClockPrefs(context, id).clear()
        }
    }
}

fun ClockSettings.checkedFormat(): ClockSettings {
    require(localeTag.length in 1..255 && pattern.isNotBlank() && pattern.length <= 512)
    val locale = ULocale.Builder().setLanguageTag(localeTag).build()
    // ICU can defer pattern errors until format() is called.
    SimpleDateFormat(pattern, locale).format(Date())
    return this
}

// Some valid patterns (e.g. "HH:mm / h:mm a") have no single ICU skeleton.
fun ClockSettings.skeleton(): String = runCatching {
    DateTimePatternGenerator.getInstance(ULocale.forLanguageTag(localeTag)).getSkeleton(pattern)
}.getOrDefault("")

fun ClockSettings.formatted(now: Long): String = runCatching {
    SimpleDateFormat(pattern, ULocale.forLanguageTag(localeTag)).format(Date(now))
}.getOrDefault("—")

fun ULocale.withCalendar(id: String): ULocale {
    val type = requireNotNull(ULocale.toUnicodeLocaleType("ca", id))
    return ULocale.Builder().setLocale(this).setUnicodeLocaleKeyword("ca", type).build()
}
