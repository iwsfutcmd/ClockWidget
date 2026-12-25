package dev.iwsfutcmd.clockwidget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint as NativePaint
import android.os.Build
import android.text.TextPaint
import android.util.Log
import kotlinx.coroutines.CoroutineExceptionHandler
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily.Resolver
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.text.googlefonts.Font as GoogleFontResource
import androidx.compose.ui.text.googlefonts.GoogleFont
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

private const val TAG = "ComposeClockRenderer"

object ComposeClockRenderer {

    // Cached so that async Google Font loads persist between widget update ticks.
    // A fresh resolver every render would discard completed downloads.
    private var cachedFontResolver: Resolver? = null

    @Synchronized
    private fun getFontResolver(context: Context): Resolver =
        cachedFontResolver ?: run {
            val handler = CoroutineExceptionHandler { _, throwable ->
                Log.e(TAG, "Google Fonts load error: $throwable")
            }
            createFontFamilyResolver(context.applicationContext, handler)
                .also { cachedFontResolver = it }
        }

    private val provider by lazy {
        GoogleFont.Provider(
            providerAuthority = "com.google.android.gms.fonts",
            providerPackage = "com.google.android.gms",
            certificates = R.array.com_google_android_gms_fonts_certs
        )
    }

    private val systemFamilies = mapOf(
        "sans-serif" to FontFamily.SansSerif,
        "serif"      to FontFamily.Serif,
        "monospace"  to FontFamily.Monospace,
        "cursive"    to FontFamily.Cursive
    )

    private fun fontFamilyFor(name: String): FontFamily {
        systemFamilies[name]?.let { return it }
        return FontFamily(GoogleFontResource(GoogleFont(name), provider))
    }

    private fun findOptimalFontSize(
        textMeasurer: TextMeasurer,
        text: String,
        baseStyle: TextStyle,
        maxWidth: Float,
        maxHeight: Float
    ): Float {
        var lo = 1f
        var hi = 2000f
        while (hi - lo > 0.5f) {
            val mid = (lo + hi) / 2f
            val style = baseStyle.copy(fontSize = mid.sp)
            val result = textMeasurer.measure(
                text, style, softWrap = false, overflow = TextOverflow.Clip,
                constraints = Constraints()
            )
            if (result.size.width <= maxWidth && result.size.height <= maxHeight) {
                lo = mid
            } else {
                hi = mid
            }
        }
        return lo
    }

    private fun buildBaseStyle(
        fontFamily: String, textStyle: Int, textColor: Int, shadow: Shadow?,
        letterSpacing: Float = 0f, lineHeight: Float = 0f
    ): TextStyle {
        val isBold   = textStyle and android.graphics.Typeface.BOLD   != 0
        val isItalic = textStyle and android.graphics.Typeface.ITALIC != 0
        return TextStyle(
            color        = Color(textColor),
            fontFamily   = fontFamilyFor(fontFamily),
            fontWeight   = if (isBold) FontWeight.Bold else FontWeight.Normal,
            fontStyle    = if (isItalic) FontStyle.Italic else FontStyle.Normal,
            textAlign    = TextAlign.Center,
            shadow       = shadow,
            letterSpacing = if (letterSpacing != 0f) letterSpacing.em else TextUnit.Unspecified,
            lineHeight    = if (lineHeight > 0f) lineHeight.em else TextUnit.Unspecified
        )
    }

    fun isVerticalTextSupported(): Boolean = Build.VERSION.SDK_INT >= 36

    /**
     * Resolves a font name (system family or Google Font) to a native Typeface
     * for canvas drawing. Async Google Font loads may return a fallback on the
     * first call; the cached resolver serves the real font on later renders.
     */
    fun resolveTypeface(context: Context, fontFamily: String, textStyle: Int): android.graphics.Typeface {
        val isBold   = textStyle and android.graphics.Typeface.BOLD   != 0
        val isItalic = textStyle and android.graphics.Typeface.ITALIC != 0
        return try {
            getFontResolver(context).resolve(
                fontFamilyFor(fontFamily),
                if (isBold) FontWeight.Bold else FontWeight.Normal,
                if (isItalic) FontStyle.Italic else FontStyle.Normal
            ).value as android.graphics.Typeface
        } catch (e: Exception) {
            Log.e(TAG, "Typeface resolve failed for $fontFamily: $e")
            buildNativeTypeface(fontFamily, textStyle)
        }
    }

    private fun buildNativeTypeface(fontFamily: String, textStyle: Int): android.graphics.Typeface {
        val base = when (fontFamily) {
            "sans-serif" -> android.graphics.Typeface.SANS_SERIF
            "serif"      -> android.graphics.Typeface.SERIF
            "monospace"  -> android.graphics.Typeface.MONOSPACE
            else         -> android.graphics.Typeface.create(fontFamily, textStyle)
        }
        return if (base == android.graphics.Typeface.create(fontFamily, textStyle)) base
        else android.graphics.Typeface.create(base, textStyle)
    }

    private fun buildFillPaint(
        context: Context, fontFamily: String, textStyle: Int, textColor: Int, textSizePx: Float,
        shadowRadius: Float, shadowDx: Float, shadowDy: Float, shadowColor: Int, density: Float
    ): TextPaint = TextPaint(NativePaint.ANTI_ALIAS_FLAG).apply {
        this.textSize = textSizePx
        this.typeface = resolveTypeface(context, fontFamily, textStyle)
        this.color = textColor
        if (shadowRadius > 0f) {
            setShadowLayer(shadowRadius * density, shadowDx * density, shadowDy * density, shadowColor)
        }
    }

    @androidx.annotation.RequiresApi(36)
    private fun findOptimalFontSizeVertical(
        text: String, paint: TextPaint, maxWidth: Float, maxHeight: Float
    ): Float {
        var lo = 1f
        var hi = 2000f
        while (hi - lo > 0.5f) {
            val mid = (lo + hi) / 2f
            paint.textSize = mid
            // Use maxHeight as the column constraint — if the text wraps to
            // multiple columns, layout.width will exceed a single glyph width
            val singleCol = androidx.text.vertical.VerticalTextLayout(
                text = text, paint = paint, height = maxHeight
            )
            val noWrap = androidx.text.vertical.VerticalTextLayout(
                text = text, paint = paint, height = Float.MAX_VALUE
            )
            // Fits if: single column (no wrapping) and column width fits
            val didWrap = singleCol.width > noWrap.width * 1.01f
            if (!didWrap && noWrap.width <= maxWidth) lo = mid else hi = mid
        }
        return lo
    }

    private fun findContentBounds(bitmap: Bitmap): android.graphics.Rect {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w)
        var top = h; var bottom = 0; var left = w; var right = 0
        for (y in 0 until h) {
            bitmap.getPixels(pixels, 0, w, 0, y, w, 1)
            for (x in 0 until w) {
                if (pixels[x].ushr(24) != 0) {
                    if (y < top) top = y
                    if (y > bottom) bottom = y
                    if (x < left) left = x
                    if (x > right) right = x
                }
            }
        }
        return if (top > bottom) android.graphics.Rect(0, 0, w, h)
        else android.graphics.Rect(left, top, right + 1, bottom + 1)
    }

    private data class SizeKey(
        val width: Int, val height: Int, val text: String, val settings: ClockSettings,
        val typeface: android.graphics.Typeface, val density: Float, val fontScale: Float
    )

    private val sizes = android.util.LruCache<SizeKey, Float>(64)

    // Render once with a small guard band for overhangs. Fit the actual painted
    // pixels (including shadows) into the same padded rectangle in both UIs.
    fun renderToBitmap(
        context: Context, text: String, width: Int, height: Int, settings: ClockSettings
    ): Bitmap = with(settings) {
        val dm = context.resources.displayMetrics
        val key = SizeKey(width, height, text, settings,
            resolveTypeface(context, fontFamily, textStyle), dm.density, context.resources.configuration.fontScale)
        val guard = (maxOf(strokeWidth, shadowRadius * 2 + maxOf(
            kotlin.math.abs(shadowDx), kotlin.math.abs(shadowDy)
        )) * dm.density).toInt().coerceIn(8, 192)
        val temp = Bitmap.createBitmap(width + 2 * guard, height + 2 * guard, Bitmap.Config.ARGB_8888)
        try {
            val canvas = AndroidCanvas(temp)
            canvas.translate(guard.toFloat(), guard.toFloat())
            val fontSize = draw(context, canvas, text, width, height, settings, sizes.get(key))
            sizes.put(key, fontSize)
            val bounds = findContentBounds(temp)
            val scale = minOf(width.toFloat() / bounds.width(), height.toFloat() / bounds.height()) *
                (1f - 2f * padding)
            val dx = bounds.width() * scale / 2f
            val dy = bounds.height() * scale / 2f
            val target = android.graphics.RectF(
                width / 2f - dx, height / 2f - dy, width / 2f + dx, height / 2f + dy
            )
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            AndroidCanvas(bitmap).apply {
                drawColor(backgroundColor)
                drawBitmap(temp, bounds, target, NativePaint(NativePaint.FILTER_BITMAP_FLAG))
            }
            bitmap
        } finally {
            temp.recycle()
        }
    }

    private fun draw(
        context: Context, canvas: AndroidCanvas, text: String, width: Int, height: Int,
        settings: ClockSettings, fontSize: Float?
    ): Float = with(settings) {
        val dmDensity = context.resources.displayMetrics.density
        val strokePx = strokeWidth * dmDensity
        val availW = (width - strokePx).coerceAtLeast(1f)
        val availH = (height - strokePx).coerceAtLeast(1f)
        val isVertical = textDirection == "vertical" && isVerticalTextSupported()

        if (isVertical) {
            // Native TextPaint + VerticalTextLayout (API 36+)
            val fillPaint = buildFillPaint(
                context, fontFamily, textStyle, textColor, 1f,
                shadowRadius, shadowDx, shadowDy, shadowColor, dmDensity
            )
            if (letterSpacing != 0f) fillPaint.letterSpacing = letterSpacing
            val optimalSize = fontSize ?: findOptimalFontSizeVertical(text, fillPaint, availW, availH)
            fillPaint.textSize = optimalSize

            val fillLayout = androidx.text.vertical.VerticalTextLayout(
                text = text, paint = fillPaint, height = Float.MAX_VALUE
            )
            val drawX = fillLayout.width + strokePx / 2f
            val drawY = strokePx / 2f

            if (strokeWidth > 0f) {
                val strokePaint = TextPaint(fillPaint).apply {
                    clearShadowLayer()
                    color = strokeColor
                    style = NativePaint.Style.STROKE
                    this.strokeWidth = strokePx
                }
                val strokeLayout = androidx.text.vertical.VerticalTextLayout(
                    text = text, paint = strokePaint, height = Float.MAX_VALUE
                )
                strokeLayout.draw(canvas, drawX, drawY)
            }
            fillLayout.draw(canvas, drawX, drawY)

            optimalSize
        } else {
            // Compose TextMeasurer + CanvasDrawScope
            val density = Density(context)
            val layoutDir = if (textDirection == "rtl") LayoutDirection.Rtl else LayoutDirection.Ltr
            val textMeasurer = TextMeasurer(getFontResolver(context), density, layoutDir)

            val shadow = if (shadowRadius > 0f) Shadow(
                color      = Color(shadowColor),
                offset     = Offset(shadowDx * dmDensity, shadowDy * dmDensity),
                blurRadius = shadowRadius * dmDensity
            ) else null

            val baseStyle = buildBaseStyle(fontFamily, textStyle, textColor, shadow,
                letterSpacing = letterSpacing, lineHeight = lineHeight)
            val spSize = fontSize ?: findOptimalFontSize(textMeasurer, text, baseStyle, availW, availH)
            val sizedStyle = baseStyle.copy(fontSize = spSize.sp)

            CanvasDrawScope().draw(
                density, layoutDir, Canvas(canvas),
                Size(width.toFloat(), height.toFloat())
            ) {
                if (strokeWidth > 0f) {
                    val strokeLayout = textMeasurer.measure(
                        text, sizedStyle, softWrap = false,
                        overflow = TextOverflow.Clip, constraints = Constraints()
                    )
                    val strokeOffset = Offset(strokePx / 2f, strokePx / 2f)
                    drawText(
                        strokeLayout,
                        color     = Color(strokeColor),
                        drawStyle = Stroke(strokePx),
                        topLeft   = strokeOffset
                    )
                }
                val fillOffset = Offset(strokePx / 2f, strokePx / 2f)
                val fillLayout = textMeasurer.measure(
                    text, sizedStyle, softWrap = false,
                    overflow = TextOverflow.Clip, constraints = Constraints()
                )
                drawText(fillLayout, color = Color(textColor), drawStyle = Fill, topLeft = fillOffset)
            }

            spSize
        }
    }
}
