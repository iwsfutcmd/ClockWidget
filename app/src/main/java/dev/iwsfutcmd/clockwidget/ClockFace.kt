package dev.iwsfutcmd.clockwidget

import android.content.Context
import android.graphics.Bitmap
import android.icu.text.DateTimePatternGenerator
import android.icu.util.ULocale
import java.time.Instant
import java.time.ZoneId
import kotlin.math.sqrt

/** Limit per-size allocations while keeping the host's aspect ratio. */
fun renderSize(width: Int, height: Int, pixelLimit: Int): Pair<Int, Int> {
    val w = width.coerceAtLeast(1)
    val h = height.coerceAtLeast(1)
    val scale = minOf(1.0, sqrt(pixelLimit.toDouble() / w / h), 4096.0 / maxOf(w, h))
    return (w * scale).toInt().coerceAtLeast(1) to (h * scale).toInt().coerceAtLeast(1)
}

data class ClockFace(val image: Bitmap, val description: String)

fun ClockSettings.render(context: Context, now: Long, width: Int, height: Int): ClockFace {
    val dm = context.resources.displayMetrics
    // Allow room for both portrait and landscape bitmaps in RemoteViews.
    val limit = (dm.widthPixels.toLong() * dm.heightPixels * 3 / 4).coerceIn(1, 2_000_000).toInt()
    val (w, h) = renderSize(width, height, limit)
    if (clockType == "analog") {
        val time = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalTime().withSecond(0)
        val spokenPattern = DateTimePatternGenerator.getInstance(ULocale.forLanguageTag(localeTag))
            .getBestPattern("jm")
        return ClockFace(
            AnalogClockRenderer.renderToBitmap(
                context, time, w, h, backgroundColor, textColor, localeTag, fontFamily, textStyle,
                shadowRadius, shadowDx, shadowDy, shadowColor, strokeWidth, strokeColor,
                handStrokeWidth, handStrokeColor, numeralFontSize, showRing, textDirection,
                handLength, numeralRotation
            ),
            copy(pattern = spokenPattern).formatted(now)
        )
    }
    val text = formatted(now)
    return ClockFace(ComposeClockRenderer.renderToBitmap(context, text, w, h, this), text)
}
