package dev.iwsfutcmd.clockwidget

import android.app.WallpaperManager
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.glance.appwidget.GlanceAppWidgetManager
import kotlinx.coroutines.launch
import android.graphics.Bitmap
import android.graphics.Color
import androidx.core.graphics.toColorInt
import android.graphics.Typeface
import android.icu.text.DateTimePatternGenerator
import android.icu.text.LocaleDisplayNames
import android.icu.text.NumberingSystem
import android.icu.text.SimpleDateFormat
import android.icu.util.Calendar
import android.icu.util.ULocale
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.util.Date

class ClockWidgetConfigActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val widgetId = intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        )
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))

        setContent {
            ClockWidgetTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    ConfigScreen(widgetId)
                }
            }
        }
    }
}

// ── Theme ────────────────────────────────────────────────────────────────────

@Composable
private fun ClockWidgetTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    val colorScheme = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        if (dark) darkColorScheme() else lightColorScheme()
    }
    MaterialTheme(colorScheme = colorScheme, content = content)
}

// ── Main config screen ───────────────────────────────────────────────────────

@Composable
private fun ConfigScreen(widgetId: Int) {
    val context = LocalContext.current
    val prefs = remember { ClockPrefs(context, widgetId) }

    // ── State ────────────────────────────────────────────────────────────────
    var currentLocale by remember { mutableStateOf(prefs.localeTag) }
    var currentPattern by remember { mutableStateOf(prefs.pattern) }
    var localeText by remember { mutableStateOf(prefs.localeTag) }
    var skeletonText by remember {
        mutableStateOf(
            DateTimePatternGenerator.getInstance(ULocale.forLanguageTag(prefs.localeTag))
                .getSkeleton(prefs.pattern)
        )
    }
    var patternText by remember { mutableStateOf(escape(prefs.pattern)) }
    var bgColor by remember { mutableIntStateOf(prefs.backgroundColor) }
    var textColor by remember { mutableIntStateOf(prefs.textColor) }
    var textStyle by remember { mutableIntStateOf(prefs.textStyle) }
    var fontFamily by remember { mutableStateOf(prefs.fontFamily) }
    var shadowRadius by remember { mutableFloatStateOf(prefs.shadowRadius) }
    var shadowDx by remember { mutableFloatStateOf(prefs.shadowDx) }
    var shadowDy by remember { mutableFloatStateOf(prefs.shadowDy) }
    var shadowColor by remember { mutableIntStateOf(prefs.shadowColor) }
    var strokeWidth by remember { mutableFloatStateOf(prefs.strokeWidth) }
    var strokeColor by remember { mutableIntStateOf(prefs.strokeColor) }
    var textDirection by remember { mutableStateOf(prefs.textDirection) }
    var padding by remember { mutableFloatStateOf(prefs.padding) }
    var letterSpacing by remember { mutableFloatStateOf(prefs.letterSpacing) }
    var lineHeight by remember { mutableFloatStateOf(prefs.lineHeight) }
    var clockType by remember { mutableStateOf(prefs.clockType) }
    var showRing by remember { mutableStateOf(prefs.showRing) }
    var handStrokeWidth by remember { mutableFloatStateOf(prefs.handStrokeWidth) }
    var handStrokeColor by remember { mutableIntStateOf(prefs.handStrokeColor) }
    var numeralFontSize by remember { mutableFloatStateOf(prefs.numeralFontSize) }
    var handLength by remember { mutableFloatStateOf(prefs.handLength) }
    var numeralRotation by remember { mutableStateOf(prefs.numeralRotation) }

    // ── Presets ────────────────────────────────────────────────────────────────
    val store = remember { PresetStore(context) }

    // Capture every setting the user can edit into a JSON blob (derived values
    // like the computed font size are excluded — the widget recomputes those).
    fun snapshotJson(): JSONObject = JSONObject().apply {
        put("clock_type", clockType)
        put("show_ring", showRing)
        put("hand_stroke_width", handStrokeWidth.toDouble())
        put("hand_stroke_color", handStrokeColor)
        put("numeral_font_size", numeralFontSize.toDouble())
        put("hand_length", handLength.toDouble())
        put("numeral_rotation", numeralRotation)
        put("pattern", currentPattern)
        put("locale_tag", currentLocale)
        put("background_color", bgColor)
        put("text_color", textColor)
        put("text_style", textStyle)
        put("font_family", fontFamily)
        put("shadow_radius", shadowRadius.toDouble())
        put("shadow_dx", shadowDx.toDouble())
        put("shadow_dy", shadowDy.toDouble())
        put("shadow_color", shadowColor)
        put("stroke_width", strokeWidth.toDouble())
        put("stroke_color", strokeColor)
        put("text_direction", textDirection)
        put("padding", padding.toDouble())
        put("letter_spacing", letterSpacing.toDouble())
        put("line_height", lineHeight.toDouble())
    }

    // Load a preset blob back into the live editor state. Missing keys keep the
    // current value, so older/partial exports apply cleanly.
    fun applySnapshot(j: JSONObject) {
        clockType = j.optString("clock_type", clockType)
        showRing = j.optBoolean("show_ring", showRing)
        handStrokeWidth = j.optDouble("hand_stroke_width", handStrokeWidth.toDouble()).toFloat()
        handStrokeColor = j.optInt("hand_stroke_color", handStrokeColor)
        numeralFontSize = j.optDouble("numeral_font_size", numeralFontSize.toDouble()).toFloat()
        handLength = j.optDouble("hand_length", handLength.toDouble()).toFloat()
        numeralRotation = j.optString("numeral_rotation", numeralRotation)
        currentPattern = j.optString("pattern", currentPattern)
        currentLocale = j.optString("locale_tag", currentLocale)
        bgColor = j.optInt("background_color", bgColor)
        textColor = j.optInt("text_color", textColor)
        textStyle = j.optInt("text_style", textStyle)
        fontFamily = j.optString("font_family", fontFamily)
        shadowRadius = j.optDouble("shadow_radius", shadowRadius.toDouble()).toFloat()
        shadowDx = j.optDouble("shadow_dx", shadowDx.toDouble()).toFloat()
        shadowDy = j.optDouble("shadow_dy", shadowDy.toDouble()).toFloat()
        shadowColor = j.optInt("shadow_color", shadowColor)
        strokeWidth = j.optDouble("stroke_width", strokeWidth.toDouble()).toFloat()
        strokeColor = j.optInt("stroke_color", strokeColor)
        textDirection = j.optString("text_direction", textDirection)
        padding = j.optDouble("padding", padding.toDouble()).toFloat()
        letterSpacing = j.optDouble("letter_spacing", letterSpacing.toDouble()).toFloat()
        lineHeight = j.optDouble("line_height", lineHeight.toDouble()).toFloat()
        // Keep the locale/skeleton/pattern text fields in sync with the load
        localeText = currentLocale
        patternText = escape(currentPattern)
        skeletonText = DateTimePatternGenerator
            .getInstance(ULocale.forLanguageTag(currentLocale))
            .getSkeleton(currentPattern)
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            val ok = writePresets(context, uri, store)
            Toast.makeText(
                context,
                if (ok) R.string.config_preset_exported else R.string.config_preset_export_failed,
                Toast.LENGTH_SHORT
            ).show()
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val count = readPresets(context, uri, store)
            val msg = if (count < 0) context.getString(R.string.config_preset_import_failed)
                      else context.getString(R.string.config_preset_imported, count)
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    // ── Dialog visibility ────────────────────────────────────────────────────
    var activeDialog by remember { mutableStateOf<ActiveDialog>(ActiveDialog.None) }

    // ── Preview bitmap ───────────────────────────────────────────────────────
    var tick by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var previewWidth by remember { mutableIntStateOf(0) }
    var previewHeight by remember { mutableIntStateOf(0) }
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }

    // Live tick
    LaunchedEffect(Unit) {
        while (true) {
            tick = System.currentTimeMillis()
            delay(1_000L)
        }
    }

    // Render bitmap whenever anything changes
    LaunchedEffect(
        tick, previewWidth, previewHeight,
        currentPattern, currentLocale, bgColor, textColor,
        textStyle, fontFamily, shadowRadius, shadowDx, shadowDy, shadowColor,
        strokeWidth, strokeColor, textDirection, padding, letterSpacing, lineHeight,
        clockType, showRing, handStrokeWidth, handStrokeColor, numeralFontSize,
        handLength, numeralRotation
    ) {
        if (previewWidth <= 0 || previewHeight <= 0) return@LaunchedEffect
        bitmap = if (clockType == "analog") {
            AnalogClockRenderer.renderToBitmap(
                context, java.time.LocalTime.now(), previewWidth, previewHeight,
                bgColor, textColor, currentLocale, fontFamily, textStyle,
                shadowRadius, shadowDx, shadowDy, shadowColor,
                strokeWidth, strokeColor,
                handStrokeWidth, handStrokeColor,
                numeralFontSize = numeralFontSize,
                showRing = showRing,
                textDirection = textDirection,
                handLength = handLength,
                numeralRotation = numeralRotation
            )
        } else {
            val text = try {
                SimpleDateFormat(currentPattern, ULocale.forLanguageTag(currentLocale)).format(Date())
            } catch (_: Exception) { "\u2014" }
            ComposeClockRenderer.renderToBitmap(
                context, text, previewWidth, previewHeight,
                bgColor, textColor, fontFamily, textStyle,
                shadowRadius, shadowDx, shadowDy, shadowColor,
                strokeWidth, strokeColor,
                textDirection = textDirection,
                paddingFraction = padding,
                letterSpacing = letterSpacing,
                lineHeight = lineHeight
            )
        }
    }

    // ── Auto-save on pause ───────────────────────────────────────────────────
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        prefs.pattern = currentPattern
        prefs.localeTag = currentLocale
        prefs.backgroundColor = bgColor
        prefs.textColor = textColor
        prefs.textStyle = textStyle
        prefs.fontFamily = fontFamily
        prefs.shadowRadius = shadowRadius
        prefs.shadowDx = shadowDx
        prefs.shadowDy = shadowDy
        prefs.shadowColor = shadowColor
        prefs.strokeWidth = strokeWidth
        prefs.strokeColor = strokeColor
        prefs.textDirection = textDirection
        prefs.padding = padding
        prefs.letterSpacing = letterSpacing
        prefs.lineHeight = lineHeight
        prefs.clockType = clockType
        prefs.showRing = showRing
        prefs.handStrokeWidth = handStrokeWidth
        prefs.handStrokeColor = handStrokeColor
        prefs.numeralFontSize = numeralFontSize
        prefs.handLength = handLength
        prefs.numeralRotation = numeralRotation

        // Compute optimal font size using actual widget dimensions
        val mgr = AppWidgetManager.getInstance(context)
        val opts = mgr.getAppWidgetOptions(widgetId)
        val dm = context.resources.displayMetrics
        val isLandscape = context.resources.configuration.orientation ==
                android.content.res.Configuration.ORIENTATION_LANDSCAPE
        val wDp = opts.getInt(
            if (isLandscape) AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH
            else AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 200
        )
        val hDp = opts.getInt(
            if (isLandscape) AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT
            else AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 100
        )
        val wPx = (wDp * dm.density).toInt().coerceAtLeast(1)
        val hPx = (hDp * dm.density).toInt().coerceAtLeast(1)
        val sampleText = try {
            SimpleDateFormat(currentPattern, ULocale.forLanguageTag(currentLocale)).format(Date())
        } catch (_: Exception) { "\u2014" }
        prefs.fontSize = ComposeClockRenderer.computeAdjustedFontSize(
            context, sampleText, wPx, hPx, fontFamily, textStyle,
            strokeWidth, textDirection, padding,
            letterSpacing, lineHeight
        )
        prefs.fontSizeWidth = wPx
        prefs.fontSizeHeight = hPx

        kotlinx.coroutines.MainScope().launch {
            val glanceId = GlanceAppWidgetManager(context).getGlanceIdBy(widgetId)
            GlanceClockWidget().update(context, glanceId)
        }
        GlanceClockWidgetReceiver.startService(context)
    }

    // ── Wallpaper color ──────────────────────────────────────────────────────
    val wallpaperColor = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            val wm = WallpaperManager.getInstance(context)
            wm.getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
                ?.primaryColor?.toArgb()
        } else null
    }

    // ── Widget size hint for preview ─────────────────────────────────────────
    val options = remember { AppWidgetManager.getInstance(context).getAppWidgetOptions(widgetId) }
    val maxWidthDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0)
    val maxHeightDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)

    // ── Layout ───────────────────────────────────────────────────────────────
    Column(modifier = Modifier.fillMaxSize()) {
        // Preview
        val previewBg = wallpaperColor?.let { androidx.compose.ui.graphics.Color(it) }
            ?: MaterialTheme.colorScheme.surfaceVariant
        val previewModifier = if (maxWidthDp > 0 && maxHeightDp > 0) {
            Modifier
                .width(maxWidthDp.dp)
                .height(maxHeightDp.dp)
        } else {
            Modifier
                .fillMaxWidth()
                .height(140.dp)
        }
        Box(
            modifier = Modifier
                .padding(16.dp)
                .then(previewModifier)
                .background(previewBg)
                .onSizeChanged { size ->
                    previewWidth = size.width
                    previewHeight = size.height
                },
            contentAlignment = Alignment.Center
        ) {
            bitmap?.let { bmp ->
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Scrollable controls
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
        ) {
            Text(
                stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleLarge
            )
            Spacer(Modifier.height(12.dp))

            // ── Presets ──────────────────────────────────────────────────────
            Text(
                stringResource(R.string.config_presets_label),
                style = MaterialTheme.typography.labelLarge
            )
            @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
            androidx.compose.foundation.layout.FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TextButton(onClick = { activeDialog = ActiveDialog.SavePreset }) {
                    Text(stringResource(R.string.config_preset_save))
                }
                TextButton(onClick = { activeDialog = ActiveDialog.LoadPreset }) {
                    Text(stringResource(R.string.config_preset_load))
                }
                TextButton(onClick = {
                    importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                }) {
                    Text(stringResource(R.string.config_preset_import))
                }
                TextButton(onClick = {
                    if (store.names().isEmpty()) {
                        Toast.makeText(
                            context, R.string.config_preset_none_to_export, Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        exportLauncher.launch("clock-widget-presets.json")
                    }
                }) {
                    Text(stringResource(R.string.config_preset_export))
                }
            }
            Spacer(Modifier.height(16.dp))

            // ── Clock type ───────────────────────────────────────────────────
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = clockType == "digital",
                    onClick = { clockType = "digital" },
                    label = { Text(stringResource(R.string.config_clock_type_digital)) }
                )
                FilterChip(
                    selected = clockType == "analog",
                    onClick = { clockType = "analog" },
                    label = { Text(stringResource(R.string.config_clock_type_analog)) }
                )
                if (clockType == "analog") {
                    FilterChip(
                        selected = showRing,
                        onClick = { showRing = !showRing },
                        label = { Text(stringResource(R.string.config_show_ring)) }
                    )
                    FilterChip(
                        selected = numeralRotation != "upright",
                        onClick = {
                            numeralRotation = when (numeralRotation) {
                                "upright" -> "outward"
                                "outward" -> "inward"
                                else -> "upright"
                            }
                        },
                        label = {
                            Text(when (numeralRotation) {
                                "outward" -> stringResource(R.string.config_rotate_outward)
                                "inward" -> stringResource(R.string.config_rotate_inward)
                                else -> stringResource(R.string.config_rotate_numerals)
                            })
                        }
                    )
                }
            }
            Spacer(Modifier.height(16.dp))

            // ── Locale ───────────────────────────────────────────────────────
            Text(
                stringResource(R.string.config_locale_label),
                style = MaterialTheme.typography.labelLarge
            )
            Spacer(Modifier.height(4.dp))
            OutlinedTextField(
                value = localeText,
                onValueChange = { localeText = it },
                placeholder = { Text(stringResource(R.string.config_locale_hint)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { state ->
                        if (!state.isFocused) {
                            val input = localeText.trim()
                            val tag = input.ifBlank { ClockPrefs.defaultLocaleTag() }
                            try {
                                val locale = ULocale.forLanguageTag(tag)
                                if (locale.language.isEmpty() && tag.isNotEmpty())
                                    throw IllegalArgumentException("Unrecognised locale tag: $tag")
                                currentLocale = tag
                                localeText = tag
                            } catch (e: Exception) {
                                activeDialog = ActiveDialog.Error(e.message ?: "Invalid locale")
                                localeText = currentLocale
                            }
                        }
                    }
            )
            Spacer(Modifier.height(8.dp))

            // ── Locale toolbar ──────────────────────────────────────────────
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(onClick = { activeDialog = ActiveDialog.Language }) {
                    Icon(painterResource(R.drawable.translate_24dp_e3e3e3_fill0_wght400_grad0_opsz24), contentDescription = "Language")
                }
                IconButton(onClick = { activeDialog = ActiveDialog.Region }) {
                    Icon(painterResource(R.drawable.language_24dp_e3e3e3_fill0_wght400_grad0_opsz24), contentDescription = "Region")
                }
                IconButton(onClick = { activeDialog = ActiveDialog.NumberSystem }) {
                    Icon(painterResource(R.drawable.numbers_24dp_e3e3e3_fill0_wght400_grad0_opsz24), contentDescription = "Number system")
                }
                IconButton(onClick = { activeDialog = ActiveDialog.CalendarSystem }) {
                    Icon(painterResource(R.drawable.calendar_clock_24dp_e3e3e3_fill0_wght400_grad0_opsz24), contentDescription = "Calendar")
                }
            }
            Spacer(Modifier.height(16.dp))

            // Skeleton and pattern only apply to the digital clock
            if (clockType == "digital") {
                // ── Skeleton ─────────────────────────────────────────────────
                Text(
                    stringResource(R.string.config_skeleton_label),
                    style = MaterialTheme.typography.labelLarge
                )
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = skeletonText,
                        onValueChange = { skeletonText = it },
                        placeholder = { Text(stringResource(R.string.config_skeleton_hint)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    TextButton(onClick = {
                        val skeleton = skeletonText.trim()
                        try {
                            val locale = ULocale.forLanguageTag(currentLocale)
                            val pattern = DateTimePatternGenerator.getInstance(locale)
                                .getBestPattern(skeleton)
                            currentPattern = pattern
                            patternText = escape(pattern)
                        } catch (e: Exception) {
                            activeDialog = ActiveDialog.Error(e.message ?: "Invalid skeleton")
                            skeletonText = DateTimePatternGenerator
                                .getInstance(ULocale.forLanguageTag(currentLocale))
                                .getSkeleton(currentPattern)
                        }
                    }) { Text(stringResource(R.string.set)) }
                }
                Spacer(Modifier.height(16.dp))

                // ── Pattern ──────────────────────────────────────────────────
                Text(
                    stringResource(R.string.config_pattern_label),
                    style = MaterialTheme.typography.labelLarge
                )
                Spacer(Modifier.height(4.dp))
                OutlinedTextField(
                    value = patternText,
                    onValueChange = { patternText = it },
                    placeholder = { Text(stringResource(R.string.config_pattern_hint)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { state ->
                            if (!state.isFocused) {
                                val pattern = unescape(patternText)
                                try {
                                    SimpleDateFormat(
                                        pattern,
                                        ULocale.forLanguageTag(currentLocale)
                                    )
                                    currentPattern = pattern
                                    skeletonText = DateTimePatternGenerator
                                        .getInstance(ULocale.forLanguageTag(currentLocale))
                                        .getSkeleton(currentPattern)
                                } catch (e: Exception) {
                                    activeDialog = ActiveDialog.Error(e.message ?: "Invalid pattern")
                                    patternText = escape(currentPattern)
                                }
                            }
                        }
                )
                Spacer(Modifier.height(16.dp))
            }

            // ── Style toolbar ────────────────────────────────────────────────
            StyleToolbar(
                textStyle = textStyle,
                onBoldToggle = { bold ->
                    textStyle = (if (bold) textStyle or Typeface.BOLD else textStyle and Typeface.BOLD.inv())
                },
                onItalicToggle = { italic ->
                    textStyle = (if (italic) textStyle or Typeface.ITALIC else textStyle and Typeface.ITALIC.inv())
                },
                onTextColor = { activeDialog = ActiveDialog.Color(ColorTarget.TEXT) },
                onBgColor = { activeDialog = ActiveDialog.Color(ColorTarget.BACKGROUND) },
                onFont = { activeDialog = ActiveDialog.Font },
                onShadow = { activeDialog = ActiveDialog.Shadow },
                onStroke = { activeDialog = ActiveDialog.Stroke },
                onPadding = {
                    activeDialog = if (clockType == "analog") ActiveDialog.NumeralSize
                                   else ActiveDialog.Padding
                },
                onLetterSpacing = { activeDialog = ActiveDialog.LetterSpacing },
                onLineHeight = { activeDialog = ActiveDialog.LineHeight },
                isAnalog = clockType == "analog",
                onHandStroke = { activeDialog = ActiveDialog.HandStroke },
                onHandLength = { activeDialog = ActiveDialog.HandLength },
                textDirection = textDirection,
                onTextDirection = {
                    val supportsVertical = ComposeClockRenderer.isVerticalTextSupported()
                    textDirection = when (textDirection) {
                        "ltr" -> "rtl"
                        "rtl" -> if (supportsVertical) "vertical" else "ltr"
                        "vertical" -> "ltr"
                        else -> "ltr"
                    }
                }
            )
        }
    }

    // ── Dialogs ──────────────────────────────────────────────────────────────

    val dismiss = { activeDialog = ActiveDialog.None }

    when (val dialog = activeDialog) {
        ActiveDialog.None -> {}

        is ActiveDialog.Color -> {
            val target = dialog.target
            ColorPickerDialog(
                title = when (target) {
                    ColorTarget.TEXT -> stringResource(R.string.config_text_color_label)
                    ColorTarget.BACKGROUND -> stringResource(R.string.config_bg_color_label)
                    ColorTarget.SHADOW -> "Shadow color"
                    ColorTarget.STROKE -> "Stroke color"
                },
                initialColor = when (target) {
                    ColorTarget.TEXT -> textColor
                    ColorTarget.BACKGROUND -> bgColor
                    ColorTarget.SHADOW -> shadowColor
                    ColorTarget.STROKE -> strokeColor
                },
                onColorChange = { color ->
                    when (target) {
                        ColorTarget.TEXT -> textColor = color
                        ColorTarget.BACKGROUND -> bgColor = color
                        ColorTarget.SHADOW -> shadowColor = color
                        ColorTarget.STROKE -> strokeColor = color
                    }
                },
                onDismiss = dismiss,
                onConfirm = dismiss
            )
        }

        ActiveDialog.Shadow -> ShadowDialog(
            initialRadius = shadowRadius,
            initialDx = shadowDx,
            initialDy = shadowDy,
            initialColor = shadowColor,
            onPreview = { r, dx, dy, c ->
                shadowRadius = r; shadowDx = dx; shadowDy = dy; shadowColor = c
            },
            onDismiss = dismiss,
            onConfirm = dismiss
        )

        ActiveDialog.Stroke -> StrokeDialog(
            initialWidth = strokeWidth,
            initialColor = strokeColor,
            onPreview = { w, c -> strokeWidth = w; strokeColor = c },
            onDismiss = dismiss,
            onConfirm = dismiss
        )

        ActiveDialog.HandStroke -> StrokeDialog(
            title = "Hand & ring outline",
            initialWidth = handStrokeWidth,
            initialColor = handStrokeColor,
            onPreview = { w, c -> handStrokeWidth = w; handStrokeColor = c },
            onDismiss = dismiss,
            onConfirm = dismiss
        )

        ActiveDialog.Padding -> PaddingDialog(
            initialPadding = padding,
            onPreview = { padding = it },
            onDismiss = dismiss,
            onConfirm = dismiss
        )

        ActiveDialog.NumeralSize -> NumeralSizeDialog(
            initialValue = numeralFontSize,
            onPreview = { numeralFontSize = it },
            onDismiss = dismiss,
            onConfirm = dismiss
        )

        ActiveDialog.HandLength -> HandLengthDialog(
            initialValue = handLength,
            onPreview = { handLength = it },
            onDismiss = dismiss,
            onConfirm = dismiss
        )

        ActiveDialog.LetterSpacing -> LetterSpacingDialog(
            initialValue = letterSpacing,
            onPreview = { letterSpacing = it },
            onDismiss = dismiss,
            onConfirm = dismiss
        )

        ActiveDialog.LineHeight -> LineHeightDialog(
            initialValue = lineHeight,
            onPreview = { lineHeight = it },
            onDismiss = dismiss,
            onConfirm = dismiss
        )

        ActiveDialog.Font -> FontDialog(
            initial = fontFamily,
            onDismiss = dismiss,
            onConfirm = { family ->
                fontFamily = family
                dismiss()
            }
        )

        ActiveDialog.Language -> LanguageDialog(
            currentLocale = currentLocale,
            onLocaleChange = { newTag ->
                currentLocale = newTag
                localeText = newTag
            },
            onDismiss = dismiss
        )

        ActiveDialog.Region -> RegionDialog(
            currentLocale = currentLocale,
            onLocaleChange = { newTag ->
                currentLocale = newTag
                localeText = newTag
            },
            onDismiss = dismiss
        )

        ActiveDialog.NumberSystem -> NumberSystemDialog(
            currentLocale = currentLocale,
            onLocaleChange = { newTag ->
                currentLocale = newTag
                localeText = newTag
            },
            onDismiss = dismiss
        )

        ActiveDialog.CalendarSystem -> CalendarDialog(
            currentLocale = currentLocale,
            onLocaleChange = { newTag ->
                currentLocale = newTag
                localeText = newTag
            },
            onDismiss = dismiss
        )

        is ActiveDialog.Error -> ErrorDialog(
            message = dialog.message,
            onDismiss = dismiss
        )

        ActiveDialog.SavePreset -> SavePresetDialog(
            existingNames = store.names(),
            onSave = { name ->
                store.save(name, snapshotJson())
                dismiss()
                Toast.makeText(
                    context,
                    context.getString(R.string.config_preset_saved, name),
                    Toast.LENGTH_SHORT
                ).show()
            },
            onDismiss = dismiss
        )

        ActiveDialog.LoadPreset -> LoadPresetDialog(
            store = store,
            onApply = { name ->
                store.load(name)?.let { applySnapshot(it) }
                dismiss()
            },
            onDismiss = dismiss
        )
    }
}

// ── Dialog state ─────────────────────────────────────────────────────────────

private enum class ColorTarget { TEXT, BACKGROUND, SHADOW, STROKE }

private sealed interface ActiveDialog {
    data object None : ActiveDialog
    data class Color(val target: ColorTarget) : ActiveDialog
    data object Shadow : ActiveDialog
    data object Stroke : ActiveDialog
    data object HandStroke : ActiveDialog
    data object Padding : ActiveDialog
    data object NumeralSize : ActiveDialog
    data object HandLength : ActiveDialog
    data object LetterSpacing : ActiveDialog
    data object LineHeight : ActiveDialog
    data object Font : ActiveDialog
    data object Language : ActiveDialog
    data object Region : ActiveDialog
    data object NumberSystem : ActiveDialog
    data object CalendarSystem : ActiveDialog
    data object SavePreset : ActiveDialog
    data object LoadPreset : ActiveDialog
    data class Error(val message: String) : ActiveDialog
}

// ── Language dialog ──────────────────────────────────────────────────────────

@Composable
private fun LanguageDialog(
    currentLocale: String,
    onLocaleChange: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val uLocale = remember(currentLocale) { ULocale.forLanguageTag(currentLocale) }
    val currentLang = remember(currentLocale) { uLocale.language }

    val ldn = remember { LocaleDisplayNames.getInstance(ULocale.getDefault()) }
    val languages = remember {
        ULocale.getAvailableLocales()
            .map { it.language }
            .filter { it.isNotEmpty() }
            .distinct()
            .map { code -> code to ldn.languageDisplayName(code) }
            .sortedBy { it.second.lowercase() }
    }

    var query by remember { mutableStateOf("") }
    val filtered = remember(query) {
        if (query.isEmpty()) languages
        else languages.filter { (code, displayName) ->
            displayName.contains(query, ignoreCase = true) ||
                    code.contains(query, ignoreCase = true)
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.padding(vertical = 16.dp)) {
                Text(
                    stringResource(R.string.config_language_label),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Search") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                )
                LazyColumn(modifier = Modifier.height(360.dp)) {
                    item {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val newLocale = ULocale.Builder()
                                        .setLocale(uLocale)
                                        .setLanguage(ULocale.getDefault().language)
                                        .build()
                                    onLocaleChange(newLocale.toLanguageTag())
                                    onDismiss()
                                }
                                .padding(horizontal = 8.dp)
                        ) {
                            RadioButton(
                                selected = currentLang == ULocale.getDefault().language,
                                onClick = null
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Default")
                        }
                    }
                    items(filtered, key = { it.first }) { (code, displayName) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val newLocale = ULocale.Builder()
                                        .setLocale(uLocale)
                                        .setLanguage(code)
                                        .build()
                                    onLocaleChange(newLocale.toLanguageTag())
                                    onDismiss()
                                }
                                .padding(horizontal = 8.dp)
                        ) {
                            RadioButton(
                                selected = code == currentLang,
                                onClick = null
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(displayName)
                        }
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                }
            }
        }
    }
}

// ── Region dialog ───────────────────────────────────────────────────────────

@Composable
private fun RegionDialog(
    currentLocale: String,
    onLocaleChange: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val uLocale = remember(currentLocale) { ULocale.forLanguageTag(currentLocale) }
    val currentRegion = remember(currentLocale) { uLocale.country }

    val ldn = remember { LocaleDisplayNames.getInstance(ULocale.getDefault()) }
    val regions = remember {
        ULocale.getISOCountries()
            .map { code -> code to ldn.regionDisplayName(code) }
            .sortedBy { it.second.lowercase() }
    }

    var query by remember { mutableStateOf("") }
    val filtered = remember(query) {
        if (query.isEmpty()) regions
        else regions.filter { (code, displayName) ->
            displayName.contains(query, ignoreCase = true) ||
                    code.contains(query, ignoreCase = true)
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.padding(vertical = 16.dp)) {
                Text(
                    stringResource(R.string.config_region_label),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Search") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                )
                LazyColumn(modifier = Modifier.height(360.dp)) {
                    item {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val newLocale = ULocale.Builder()
                                        .setLocale(uLocale)
                                        .setRegion("")
                                        .build()
                                    onLocaleChange(newLocale.toLanguageTag())
                                    onDismiss()
                                }
                                .padding(horizontal = 8.dp)
                        ) {
                            RadioButton(
                                selected = currentRegion.isEmpty(),
                                onClick = null
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("None")
                        }
                    }
                    items(filtered, key = { it.first }) { (code, displayName) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val newLocale = ULocale.Builder()
                                        .setLocale(uLocale)
                                        .setRegion(code)
                                        .build()
                                    onLocaleChange(newLocale.toLanguageTag())
                                    onDismiss()
                                }
                                .padding(horizontal = 8.dp)
                        ) {
                            RadioButton(
                                selected = code == currentRegion,
                                onClick = null
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(displayName)
                        }
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                }
            }
        }
    }
}

// ── Number system dialog ────────────────────────────────────────────────────

@Composable
private fun NumberSystemDialog(
    currentLocale: String,
    onLocaleChange: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val uLocale = remember(currentLocale) { ULocale.forLanguageTag(currentLocale) }

    val aliases = listOf("native", "traditio", "finance")
    val displayAliases = mapOf("traditio" to "traditional")

    val displayNames = remember {
        val ldn = LocaleDisplayNames.getInstance(ULocale.getDefault())
        (NumberingSystem.getAvailableNames().toList() + aliases)
            .associateWith { ldn.keyValueDisplayName("numbers", displayAliases[it] ?: it) }
    }

    val pinnedIds = listOf("native", "traditio")
    val nuIds = remember {
        pinnedIds + displayNames.entries
            .filter { it.key !in pinnedIds }
            .sortedBy { it.value.lowercase() }
            .map { it.key }
    }

    val currentNu = remember(currentLocale) {
        uLocale.getUnicodeLocaleType("nu")
    }

    var query by remember { mutableStateOf("") }
    val filtered = remember(query) {
        if (query.isEmpty()) nuIds
        else nuIds.filter { id ->
            val name = displayNames[id] ?: id
            name.contains(query, ignoreCase = true) ||
                    id.contains(query, ignoreCase = true)
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.padding(vertical = 16.dp)) {
                Text(
                    stringResource(R.string.config_number_system_label),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Search") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                )
                LazyColumn(modifier = Modifier.height(360.dp)) {
                    item {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val newLocale = ULocale.Builder()
                                        .setLocale(uLocale)
                                        .setUnicodeLocaleKeyword("nu", null)
                                        .build()
                                    onLocaleChange(newLocale.toLanguageTag())
                                    onDismiss()
                                }
                                .padding(horizontal = 8.dp)
                        ) {
                            RadioButton(
                                selected = currentNu == null,
                                onClick = null
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Default")
                        }
                    }
                    items(filtered, key = { it }) { id ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val newLocale = ULocale.Builder()
                                        .setLocale(uLocale)
                                        .setUnicodeLocaleKeyword("nu", id)
                                        .build()
                                    onLocaleChange(newLocale.toLanguageTag())
                                    onDismiss()
                                }
                                .padding(horizontal = 8.dp)
                        ) {
                            RadioButton(
                                selected = id == currentNu,
                                onClick = null
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(displayNames[id] ?: id)
                        }
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                }
            }
        }
    }
}

// ── Calendar dialog ─────────────────────────────────────────────────────────

@Composable
private fun CalendarDialog(
    currentLocale: String,
    onLocaleChange: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val uLocale = remember(currentLocale) { ULocale.forLanguageTag(currentLocale) }

    val currentCa = remember(currentLocale) {
        uLocale.getUnicodeLocaleType("ca")
    }

    val ldn = remember { LocaleDisplayNames.getInstance(ULocale.getDefault()) }
    val calendarTypes = remember {
        Calendar.getKeywordValuesForLocale("calendar", ULocale.getDefault(), false)
            .toList()
            .map { id -> id to ldn.keyValueDisplayName("calendar", id) }
            .sortedBy { it.second.lowercase() }
    }

    var query by remember { mutableStateOf("") }
    val filtered = remember(query) {
        if (query.isEmpty()) calendarTypes
        else calendarTypes.filter { (id, displayName) ->
            displayName.contains(query, ignoreCase = true) ||
                    id.contains(query, ignoreCase = true)
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.padding(vertical = 16.dp)) {
                Text(
                    stringResource(R.string.config_calendar_label),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Search") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                )
                LazyColumn(modifier = Modifier.height(360.dp)) {
                    item {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val newLocale = ULocale.Builder()
                                        .setLocale(uLocale)
                                        .setUnicodeLocaleKeyword("ca", null)
                                        .build()
                                    onLocaleChange(newLocale.toLanguageTag())
                                    onDismiss()
                                }
                                .padding(horizontal = 8.dp)
                        ) {
                            RadioButton(
                                selected = currentCa == null,
                                onClick = null
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Default")
                        }
                    }
                    items(filtered, key = { it.first }) { (id, displayName) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val newLocale = ULocale.Builder()
                                        .setLocale(uLocale)
                                        .setUnicodeLocaleKeyword("ca", id)
                                        .build()
                                    onLocaleChange(newLocale.toLanguageTag())
                                    onDismiss()
                                }
                                .padding(horizontal = 8.dp)
                        ) {
                            RadioButton(
                                selected = id == currentCa,
                                onClick = null
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(displayName)
                        }
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                }
            }
        }
    }
}

// ── Style toolbar ────────────────────────────────────────────────────────────

@Composable
private fun StyleToolbar(
    textStyle: Int,
    onBoldToggle: (Boolean) -> Unit,
    onItalicToggle: (Boolean) -> Unit,
    onTextColor: () -> Unit,
    onBgColor: () -> Unit,
    onFont: () -> Unit,
    onShadow: () -> Unit,
    onStroke: () -> Unit,
    onPadding: () -> Unit,
    onLetterSpacing: () -> Unit,
    onLineHeight: () -> Unit,
    textDirection: String,
    onTextDirection: () -> Unit,
    isAnalog: Boolean = false,
    onHandStroke: () -> Unit = {},
    onHandLength: () -> Unit = {}
) {
    @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
    androidx.compose.foundation.layout.FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        IconToggleButton(
            checked = textStyle and Typeface.BOLD != 0,
            onCheckedChange = onBoldToggle
        ) {
            Icon(painterResource(R.drawable.format_bold_24dp_e3e3e3_fill0_wght400_grad0_opsz24), contentDescription = "Bold")
        }
        IconToggleButton(
            checked = textStyle and Typeface.ITALIC != 0,
            onCheckedChange = onItalicToggle
        ) {
            Icon(painterResource(R.drawable.format_italic_24dp_e3e3e3_fill0_wght400_grad0_opsz24), contentDescription = "Italic")
        }
        IconButton(onClick = onTextDirection) {
            val icon = when (textDirection) {
                "rtl" -> R.drawable.format_textdirection_r_to_l_24dp_e3e3e3_fill0_wght400_grad0_opsz24
                "vertical" -> R.drawable.format_textdirection_vertical_24dp_e3e3e3_fill0_wght400_grad0_opsz24
                else -> R.drawable.format_textdirection_l_to_r_24dp_e3e3e3_fill0_wght400_grad0_opsz24
            }
            Icon(painterResource(icon), contentDescription = "Text direction")
        }
        IconButton(onClick = onPadding) {
            Icon(painterResource(R.drawable.format_size_24dp_e3e3e3_fill0_wght400_grad0_opsz24), contentDescription = "Text size")
        }
        IconButton(onClick = onLetterSpacing) {
            Icon(painterResource(R.drawable.format_letter_spacing_24dp_e3e3e3_fill0_wght400_grad0_opsz24), contentDescription = "Letter spacing")
        }
        IconButton(onClick = onLineHeight) {
            Icon(painterResource(R.drawable.format_line_spacing_24dp_e3e3e3_fill0_wght400_grad0_opsz24), contentDescription = "Line height")
        }
        IconButton(onClick = onTextColor) {
            Icon(painterResource(R.drawable.format_color_text_24dp_e3e3e3_fill0_wght400_grad0_opsz24), contentDescription = "Text color")
        }
        IconButton(onClick = onBgColor) {
            Icon(painterResource(R.drawable.format_color_fill_24dp_e3e3e3_fill0_wght400_grad0_opsz24), contentDescription = "Background color")
        }
        IconButton(onClick = onFont) {
            Icon(painterResource(R.drawable.brand_family_24dp_e3e3e3_fill0_wght400_grad0_opsz24), contentDescription = "Font family")
        }
        IconButton(onClick = onShadow) {
            Icon(painterResource(R.drawable.shadow_24dp_e3e3e3_fill0_wght400_grad0_opsz24), contentDescription = "Text shadow")
        }
        IconButton(onClick = onStroke) {
            Icon(painterResource(R.drawable.border_color_24dp_e3e3e3_fill0_wght400_grad0_opsz24), contentDescription = "Text outline")
        }
        if (isAnalog) {
            IconButton(onClick = onHandStroke) {
                Icon(painterResource(R.drawable.border_color_24dp_e3e3e3_fill0_wght400_grad0_opsz24), contentDescription = "Hand & ring outline")
            }
            IconButton(onClick = onHandLength) {
                Icon(painterResource(R.drawable.schedule_24dp_e3e3e3_fill0_wght400_grad0_opsz24), contentDescription = "Hand length")
            }
        }
    }
}

// ── Color picker dialog ──────────────────────────────────────────────────────

@Composable
private fun ColorPickerDialog(
    title: String,
    initialColor: Int,
    onColorChange: (Int) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    Dialog(onDismissRequest = { onColorChange(initialColor); onDismiss() }) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 6.dp
        ) {
            ColorPickerContent(
                title = title,
                initialColor = initialColor,
                onColorChange = onColorChange,
                onBack = { onColorChange(initialColor); onDismiss() },
                onConfirm = onConfirm
            )
        }
    }
}

@Composable
private fun ColorPickerContent(
    title: String,
    initialColor: Int,
    onColorChange: (Int) -> Unit,
    onBack: () -> Unit,
    onConfirm: () -> Unit
) {
    var r by remember { mutableIntStateOf(Color.red(initialColor)) }
    var g by remember { mutableIntStateOf(Color.green(initialColor)) }
    var b by remember { mutableIntStateOf(Color.blue(initialColor)) }
    var a by remember { mutableIntStateOf(Color.alpha(initialColor)) }
    var hexText by remember { mutableStateOf(colorToHex(initialColor)) }
    var hexFocused by remember { mutableStateOf(false) }

    val currentColor = Color.argb(a, r, g, b)

    // Live preview callback
    LaunchedEffect(r, g, b, a) {
        onColorChange(Color.argb(a, r, g, b))
        if (!hexFocused) hexText = colorToHex(Color.argb(a, r, g, b))
    }

    fun applyColor(color: Int) {
        r = Color.red(color)
        g = Color.green(color)
        b = Color.blue(color)
        a = Color.alpha(color)
        hexText = colorToHex(color)
    }

    Column(modifier = Modifier.padding(24.dp)) {
        Text(title, style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(16.dp))

        ThemeSwatches(onPick = ::applyColor)
        Spacer(Modifier.height(8.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .background(androidx.compose.ui.graphics.Color(currentColor))
        )
        Spacer(Modifier.height(8.dp))

        OutlinedTextField(
            value = hexText,
            onValueChange = { hexText = it },
            label = { Text(stringResource(R.string.color_hex_hint)) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { state ->
                    hexFocused = state.isFocused
                    if (!state.isFocused) {
                        try {
                            applyColor(hexText.trim().toColorInt())
                        } catch (_: Exception) {
                            hexText = colorToHex(currentColor)
                        }
                    }
                }
        )
        Spacer(Modifier.height(8.dp))

        ColorSliderRow("R", r) { r = it }
        ColorSliderRow("G", g) { g = it }
        ColorSliderRow("B", b) { b = it }
        ColorSliderRow("A", a) { a = it }

        Spacer(Modifier.height(16.dp))
        Row(
            horizontalArrangement = Arrangement.End,
            modifier = Modifier.fillMaxWidth()
        ) {
            TextButton(onClick = onBack) { Text("Cancel") }
            TextButton(onClick = onConfirm) { Text("OK") }
        }
    }
}

@Composable
private fun ColorSliderRow(label: String, value: Int, onValueChange: (Int) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(label, modifier = Modifier.width(20.dp))
        Slider(
            value = value.toFloat(),
            onValueChange = { onValueChange(it.toInt()) },
            valueRange = 0f..255f,
            modifier = Modifier.weight(1f)
        )
        Text(
            "$value",
            modifier = Modifier.width(36.dp),
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
private fun ThemeSwatches(onPick: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val colors = listOf(
        cs.primary, cs.onPrimary,
        cs.primaryContainer, cs.onPrimaryContainer,
        cs.secondary, cs.onSecondary,
        cs.tertiary, cs.onTertiary,
        cs.surface, cs.onSurface,
        cs.surfaceVariant, cs.onSurfaceVariant,
        cs.error, cs.outline
    )
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        for (color in colors) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(color)
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f), CircleShape)
                    .clickable { onPick(color.toArgb()) }
            )
        }
    }
}

// ── Shadow dialog ────────────────────────────────────────────────────────────

@Composable
private fun ShadowDialog(
    initialRadius: Float,
    initialDx: Float,
    initialDy: Float,
    initialColor: Int,
    onPreview: (Float, Float, Float, Int) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    // Slider progress: radius 0..200 -> 0..20.0, dx/dy 0..200 -> -10..10
    var radiusProgress by remember { mutableFloatStateOf((initialRadius * 10).coerceIn(0f, 200f)) }
    var dxProgress by remember { mutableFloatStateOf(((initialDx + 10f) * 10).coerceIn(0f, 200f)) }
    var dyProgress by remember { mutableFloatStateOf(((initialDy + 10f) * 10).coerceIn(0f, 200f)) }
    var color by remember { mutableIntStateOf(initialColor) }
    var pickingColor by remember { mutableStateOf(false) }

    val radius = radiusProgress / 10f
    val dx = (dxProgress - 100) / 10f
    val dy = (dyProgress - 100) / 10f

    LaunchedEffect(radiusProgress, dxProgress, dyProgress, color) {
        onPreview(radius, dx, dy, color)
    }

    Dialog(onDismissRequest = {
        if (pickingColor) pickingColor = false
        else { onPreview(initialRadius, initialDx, initialDy, initialColor); onDismiss() }
    }) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 6.dp
        ) {
            if (!pickingColor) {
                Column(modifier = Modifier.padding(24.dp)) {
                    Text("Text shadow", style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.height(16.dp))

                    SliderRow("Blur", "%.1f dp".format(radius), radiusProgress, 0f, 200f) {
                        radiusProgress = it
                    }
                    SliderRow("X offset", "%.1f dp".format(dx), dxProgress, 0f, 200f) {
                        dxProgress = it
                    }
                    SliderRow("Y offset", "%.1f dp".format(dy), dyProgress, 0f, 200f) {
                        dyProgress = it
                    }

                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Color", modifier = Modifier.width(64.dp))
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .background(androidx.compose.ui.graphics.Color(color))
                        )
                        Spacer(Modifier.width(8.dp))
                        TextButton(onClick = { pickingColor = true }) { Text("Pick\u2026") }
                    }

                    Spacer(Modifier.height(16.dp))
                    Row(
                        horizontalArrangement = Arrangement.End,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        TextButton(onClick = {
                            radiusProgress = 0f; dxProgress = 100f; dyProgress = 100f
                            color = android.graphics.Color.argb(0x80, 0, 0, 0)
                        }) { Text("Default") }
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = {
                            onPreview(initialRadius, initialDx, initialDy, initialColor)
                            onDismiss()
                        }) { Text("Cancel") }
                        TextButton(onClick = onConfirm) { Text("OK") }
                    }
                }
            } else {
                ColorPickerContent(
                    title = "Shadow color",
                    initialColor = color,
                    onColorChange = { c ->
                        color = c
                        onPreview(radius, dx, dy, c)
                    },
                    onBack = { pickingColor = false },
                    onConfirm = { pickingColor = false }
                )
            }
        }
    }
}

// ── Stroke dialog ────────────────────────────────────────────────────────────

@Composable
private fun StrokeDialog(
    initialWidth: Float,
    initialColor: Int,
    onPreview: (Float, Int) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    title: String = "Text outline"
) {
    var widthProgress by remember { mutableFloatStateOf((initialWidth * 10).coerceIn(0f, 200f)) }
    var color by remember { mutableIntStateOf(initialColor) }
    var pickingColor by remember { mutableStateOf(false) }

    val width = widthProgress / 10f

    LaunchedEffect(widthProgress, color) { onPreview(width, color) }

    Dialog(onDismissRequest = {
        if (pickingColor) pickingColor = false
        else { onPreview(initialWidth, initialColor); onDismiss() }
    }) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 6.dp
        ) {
            if (!pickingColor) {
                Column(modifier = Modifier.padding(24.dp)) {
                    Text(title, style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.height(16.dp))

                    SliderRow("Width", "%.1f dp".format(width), widthProgress, 0f, 200f) {
                        widthProgress = it
                    }

                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Color", modifier = Modifier.width(64.dp))
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .background(androidx.compose.ui.graphics.Color(color))
                        )
                        Spacer(Modifier.width(8.dp))
                        TextButton(onClick = { pickingColor = true }) { Text("Pick\u2026") }
                    }

                    Spacer(Modifier.height(16.dp))
                    Row(
                        horizontalArrangement = Arrangement.End,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        TextButton(onClick = {
                            widthProgress = 0f
                            color = android.graphics.Color.BLACK
                        }) { Text("Default") }
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = { onPreview(initialWidth, initialColor); onDismiss() }) {
                            Text("Cancel")
                        }
                        TextButton(onClick = onConfirm) { Text("OK") }
                    }
                }
            } else {
                ColorPickerContent(
                    title = "Stroke color",
                    initialColor = color,
                    onColorChange = { c ->
                        color = c
                        onPreview(width, c)
                    },
                    onBack = { pickingColor = false },
                    onConfirm = { pickingColor = false }
                )
            }
        }
    }
}

// ── Padding dialog ───────────────────────────────────────────────────────────

@Composable
private fun PaddingDialog(
    initialPadding: Float,
    onPreview: (Float) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    // Slider: 0..100 where 100 = percentage displayed, stored as fraction
    // 100% = no padding (fraction 0), 50% = half size (fraction 0.25 per side)
    var percentage by remember { mutableFloatStateOf(((1f - initialPadding * 2) * 100).coerceIn(1f, 100f)) }

    LaunchedEffect(percentage) {
        val fraction = (1f - percentage / 100f) / 2f
        onPreview(fraction)
    }

    Dialog(onDismissRequest = {
        onPreview(initialPadding)
        onDismiss()
    }) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                Text("Text size", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(16.dp))

                SliderRow(
                    "Size",
                    "${percentage.toInt()}%",
                    percentage,
                    1f,
                    100f
                ) { percentage = it }

                Spacer(Modifier.height(16.dp))
                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TextButton(onClick = { percentage = 90f }) { Text("Default") }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = {
                        onPreview(initialPadding)
                        onDismiss()
                    }) { Text("Cancel") }
                    TextButton(onClick = onConfirm) { Text("OK") }
                }
            }
        }
    }
}

// ── Numeral size dialog (analog) ─────────────────────────────────────────────

@Composable
private fun NumeralSizeDialog(
    initialValue: Float,
    onPreview: (Float) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    var size by remember { mutableFloatStateOf(initialValue.coerceIn(0f, 200f)) }

    // Below 1 sp counts as Auto
    LaunchedEffect(size) { onPreview(if (size < 1f) 0f else size) }

    Dialog(onDismissRequest = {
        onPreview(initialValue)
        onDismiss()
    }) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                Text("Numeral size", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(16.dp))

                SliderRow(
                    "Size",
                    if (size < 1f) "Auto" else "${size.toInt()} sp",
                    size,
                    0f,
                    200f
                ) { size = it }

                Spacer(Modifier.height(16.dp))
                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TextButton(onClick = { size = 0f }) { Text("Auto") }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = {
                        onPreview(initialValue)
                        onDismiss()
                    }) { Text("Cancel") }
                    TextButton(onClick = onConfirm) { Text("OK") }
                }
            }
        }
    }
}

// ── Hand length dialog (analog) ──────────────────────────────────────────────

@Composable
private fun HandLengthDialog(
    initialValue: Float,
    onPreview: (Float) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    var percentage by remember {
        mutableFloatStateOf((initialValue * 100).coerceIn(5f, 100f))
    }

    LaunchedEffect(percentage) { onPreview(percentage / 100f) }

    Dialog(onDismissRequest = {
        onPreview(initialValue)
        onDismiss()
    }) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                Text("Hand length", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(16.dp))

                SliderRow(
                    "Length",
                    "${percentage.toInt()}%",
                    percentage,
                    5f,
                    100f
                ) { percentage = it }

                Spacer(Modifier.height(16.dp))
                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TextButton(onClick = {
                        percentage = AnalogClockRenderer.DEFAULT_HAND_LENGTH * 100
                    }) { Text("Default") }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = {
                        onPreview(initialValue)
                        onDismiss()
                    }) { Text("Cancel") }
                    TextButton(onClick = onConfirm) { Text("OK") }
                }
            }
        }
    }
}

// ── Letter spacing dialog ────────────────────────────────────────────────────

@Composable
private fun LetterSpacingDialog(
    initialValue: Float,
    onPreview: (Float) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    // Range: -0.1 to 0.5 em (slider 0..600 maps to -0.1..0.5)
    var progress by remember { mutableFloatStateOf((initialValue + 0.1f) * 1000f) }

    LaunchedEffect(progress) {
        onPreview(progress / 1000f - 0.1f)
    }

    Dialog(onDismissRequest = { onPreview(initialValue); onDismiss() }) {
        Surface(shape = MaterialTheme.shapes.extraLarge, tonalElevation = 6.dp) {
            Column(modifier = Modifier.padding(24.dp)) {
                Text("Letter spacing", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(16.dp))
                SliderRow(
                    "Spacing",
                    "%.3f em".format(progress / 1000f - 0.1f),
                    progress, 0f, 600f
                ) { progress = it }
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                    TextButton(onClick = { progress = 0.1f * 1000f }) { Text("Default") }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { onPreview(initialValue); onDismiss() }) { Text("Cancel") }
                    TextButton(onClick = onConfirm) { Text("OK") }
                }
            }
        }
    }
}

// ── Line height dialog ──────────────────────────────────────────────────────

@Composable
private fun LineHeightDialog(
    initialValue: Float,
    onPreview: (Float) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    // 0 = default (unspecified), otherwise em multiplier
    // Slider 0..300 maps to 0..3.0 em
    var progress by remember { mutableFloatStateOf(initialValue * 100f) }

    LaunchedEffect(progress) {
        onPreview(progress / 100f)
    }

    Dialog(onDismissRequest = { onPreview(initialValue); onDismiss() }) {
        Surface(shape = MaterialTheme.shapes.extraLarge, tonalElevation = 6.dp) {
            Column(modifier = Modifier.padding(24.dp)) {
                Text("Line height", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(16.dp))
                val displayValue = progress / 100f
                SliderRow(
                    "Height",
                    if (displayValue == 0f) "Default" else "%.2f em".format(displayValue),
                    progress, 0f, 300f
                ) { progress = it }
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                    TextButton(onClick = { progress = 0f }) { Text("Default") }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { onPreview(initialValue); onDismiss() }) { Text("Cancel") }
                    TextButton(onClick = onConfirm) { Text("OK") }
                }
            }
        }
    }
}

// ── Shared slider row ────────────────────────────────────────────────────────

@Composable
private fun SliderRow(
    label: String,
    valueText: String,
    value: Float,
    min: Float,
    max: Float,
    onValueChange: (Float) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(label, modifier = Modifier.width(64.dp), style = MaterialTheme.typography.bodyMedium)
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = min..max,
            modifier = Modifier.weight(1f)
        )
        Text(
            valueText,
            modifier = Modifier.width(56.dp),
            style = MaterialTheme.typography.bodySmall
        )
    }
}

// ── Font dialog ──────────────────────────────────────────────────────────────

private data class FontEntry(val family: String, val category: String, val subsets: List<String>)

@Composable
private fun FontDialog(
    initial: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val builtInFamilies = listOf("sans-serif", "serif", "monospace", "cursive")
    val builtInLabels = listOf("Sans-serif", "Serif", "Monospace", "Cursive")
    var selectedFont by remember { mutableStateOf(initial) }
    val isBuiltIn = selectedFont in builtInFamilies
    // Start on Google picker if the current font is already a Google font
    var showGooglePicker by remember { mutableStateOf(!isBuiltIn) }

    // Single Dialog — swap content inside to avoid dismiss-on-recomposition.
    // Immediately show Google picker if the current font is already a Google font.
    Dialog(onDismissRequest = {
        if (showGooglePicker) showGooglePicker = false else onDismiss()
    }) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 6.dp
        ) {
            if (!showGooglePicker) {
                // Built-in font list
                Column(modifier = Modifier.padding(vertical = 16.dp)) {
                    Text(
                        "Font family",
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
                    )
                    builtInFamilies.forEachIndexed { index, family ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onConfirm(family) }
                                .padding(horizontal = 8.dp)
                        ) {
                            RadioButton(
                                selected = selectedFont == family,
                                onClick = { onConfirm(family) }
                            )
                            Text(builtInLabels[index])
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showGooglePicker = true }
                            .padding(horizontal = 8.dp)
                    ) {
                        RadioButton(
                            selected = !isBuiltIn,
                            onClick = { showGooglePicker = true }
                        )
                        Text("Google Font\u2026")
                    }
                    Row(
                        horizontalArrangement = Arrangement.End,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        TextButton(onClick = onDismiss) { Text("Cancel") }
                    }
                }
            } else {
                // Google Font picker
                GoogleFontPickerContent(
                    initial = if (isBuiltIn) initial else selectedFont,
                    onBack = { showGooglePicker = false },
                    onConfirm = onConfirm
                )
            }
        }
    }
}

@Composable
private fun GoogleFontPickerContent(
    initial: String,
    onBack: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val context = LocalContext.current
    val allFonts = remember {
        try {
            val json = context.assets.open("google_fonts.json").bufferedReader().readText()
            val items = JSONObject(json).getJSONArray("items")
            (0 until items.length()).map { i ->
                val obj = items.getJSONObject(i)
                val subsetsArr = obj.getJSONArray("subsets")
                FontEntry(
                    obj.getString("family"),
                    obj.getString("category"),
                    (0 until subsetsArr.length()).map { j -> subsetsArr.getString(j) }
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    val categories = remember { allFonts.map { it.category }.distinct().sorted() }
    val subsets = remember { allFonts.flatMap { it.subsets }.distinct().sorted() }

    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<String?>(null) }
    var selectedSubset by remember { mutableStateOf<String?>(null) }
    var selectedFont by remember { mutableStateOf(initial) }
    var subsetText by remember { mutableStateOf("") }

    val filteredSubsets = remember(subsetText) {
        if (subsetText.isEmpty()) subsets
        else subsets.filter { it.contains(subsetText, ignoreCase = true) }
    }
    val filtered = remember(query, selectedCategory, selectedSubset) {
        allFonts.filter { font ->
            (selectedCategory == null || font.category == selectedCategory) &&
                    (selectedSubset == null || selectedSubset in font.subsets) &&
                    (query.isEmpty() || font.family.lowercase().contains(query.lowercase()))
        }.map { it.family }
    }

    Column(modifier = Modifier.padding(vertical = 16.dp)) {
        Text(
            "Google Font",
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
        )
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("Search") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            item {
                FilterChip(
                    selected = selectedCategory == null,
                    onClick = { selectedCategory = null },
                    label = { Text("All") }
                )
            }
            items(categories) { cat ->
                FilterChip(
                    selected = selectedCategory == cat,
                    onClick = {
                        selectedCategory = if (selectedCategory == cat) null else cat
                    },
                    label = { Text(cat.replaceFirstChar { it.uppercase() }) }
                )
            }
        }
        OutlinedTextField(
            value = subsetText,
            onValueChange = { subsetText = it; selectedSubset = null },
            label = { Text("Subset") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
        )
        LazyColumn(modifier = Modifier.height(120.dp)) {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { selectedSubset = null; subsetText = "" }
                        .padding(horizontal = 8.dp)
                ) {
                    RadioButton(
                        selected = selectedSubset == null,
                        onClick = { selectedSubset = null; subsetText = "" }
                    )
                    Text("All")
                }
            }
            items(filteredSubsets) { subset ->
                val label = subset.split("-")
                    .joinToString(" ") { it.replaceFirstChar(Char::uppercase) }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { selectedSubset = subset; subsetText = label }
                        .padding(horizontal = 8.dp)
                ) {
                    RadioButton(
                        selected = selectedSubset == subset,
                        onClick = { selectedSubset = subset; subsetText = label }
                    )
                    Text(label)
                }
            }
        }
        HorizontalDivider(modifier = Modifier.padding(top = 4.dp))
        LazyColumn(modifier = Modifier.height(260.dp)) {
            items(filtered, key = { it }) { family ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { selectedFont = family }
                        .padding(horizontal = 8.dp)
                ) {
                    RadioButton(
                        selected = family == selectedFont,
                        onClick = { selectedFont = family }
                    )
                    Text(family)
                }
            }
        }
        Row(
            horizontalArrangement = Arrangement.End,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            TextButton(onClick = onBack) { Text("Cancel") }
            TextButton(onClick = { onConfirm(selectedFont) }) { Text("OK") }
        }
    }
}

// ── Preset dialogs ───────────────────────────────────────────────────────────

@Composable
private fun SavePresetDialog(
    existingNames: List<String>,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    val trimmed = name.trim()
    val overwrite = trimmed in existingNames

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = MaterialTheme.shapes.extraLarge, tonalElevation = 6.dp) {
            Column(modifier = Modifier.padding(24.dp)) {
                Text(
                    stringResource(R.string.config_preset_save_title),
                    style = MaterialTheme.typography.headlineSmall
                )
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.config_preset_name_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (overwrite) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.config_preset_overwrite_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Spacer(Modifier.height(16.dp))
                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
                    TextButton(
                        onClick = { if (trimmed.isNotEmpty()) onSave(trimmed) },
                        enabled = trimmed.isNotEmpty()
                    ) { Text(stringResource(R.string.save)) }
                }
            }
        }
    }
}

@Composable
private fun LoadPresetDialog(
    store: PresetStore,
    onApply: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var names by remember { mutableStateOf(store.names()) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = MaterialTheme.shapes.extraLarge, tonalElevation = 6.dp) {
            Column(modifier = Modifier.padding(vertical = 16.dp)) {
                Text(
                    stringResource(R.string.config_preset_load_title),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
                )
                if (names.isEmpty()) {
                    Text(
                        stringResource(R.string.config_preset_empty),
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
                    )
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                        items(names, key = { it }) { name ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onApply(name) }
                                    .padding(start = 24.dp, end = 8.dp, top = 4.dp, bottom = 4.dp)
                            ) {
                                Text(name, modifier = Modifier.weight(1f))
                                TextButton(onClick = {
                                    store.delete(name)
                                    names = store.names()
                                }) { Text(stringResource(R.string.delete)) }
                            }
                        }
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
                }
            }
        }
    }
}

// ── Error dialog ─────────────────────────────────────────────────────────────

@Composable
private fun ErrorDialog(message: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Invalid input") },
        text = { Text(message) },
        confirmButton = { TextButton(onClick = onDismiss) { Text("OK") } }
    )
}

// ── Helpers ──────────────────────────────────────────────────────────────────

private fun escape(s: String) = s.replace("\n", "\\n").replace("\t", "\\t").replace("\r", "\\r")
private fun unescape(s: String) = s.replace("\\n", "\n").replace("\\t", "\t").replace("\\r", "\r")

private fun colorToHex(color: Int) = String.format(
    "#%02X%02X%02X%02X",
    Color.alpha(color), Color.red(color), Color.green(color), Color.blue(color)
)

/** Writes the whole preset library to [uri] as pretty JSON. Returns success. */
private fun writePresets(context: Context, uri: Uri, store: PresetStore): Boolean =
    try {
        context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(store.exportAll().toString(2).toByteArray())
        } != null
    } catch (_: Exception) {
        false
    }

/** Merges presets from [uri] into the store. Returns the count, or -1 on failure. */
private fun readPresets(context: Context, uri: Uri, store: PresetStore): Int =
    try {
        val text = context.contentResolver.openInputStream(uri)?.use {
            it.readBytes().decodeToString()
        } ?: return -1
        store.importAll(JSONObject(text))
    } catch (_: Exception) {
        -1
    }
