package dev.iwsfutcmd.clockwidget

import android.app.WallpaperManager
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.produceState
import android.graphics.Color
import androidx.core.graphics.toColorInt
import android.graphics.Typeface
import android.icu.text.DateTimePatternGenerator
import android.icu.text.LocaleDisplayNames
import android.icu.text.NumberingSystem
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.delay
import org.json.JSONObject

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

    var settings by remember {
        val saved = prefs.load()
        mutableStateOf(runCatching { saved.checkedFormat() }.getOrElse {
            saved.copy(pattern = ClockPrefs.defaultPattern(), localeTag = ClockPrefs.defaultLocaleTag())
        })
    }
    // Dialog previews never reach persistence until the user confirms them.
    var draft by remember { mutableStateOf<ClockSettings?>(null) }
    var localeText by remember { mutableStateOf(settings.localeTag) }
    var patternText by remember { mutableStateOf(escape(settings.pattern)) }
    var skeletonText by remember { mutableStateOf(settings.skeleton()) }
    var activeDialog by remember { mutableStateOf<ActiveDialog>(ActiveDialog.None) }
    val store = remember { PresetStore(context) }
    val scope = rememberCoroutineScope()
    var conflict by remember { mutableStateOf<PresetBatch?>(null) }

    fun applySettings(candidate: ClockSettings) {
        try {
            settings = candidate.checkedFormat()
        } catch (e: Exception) {
            activeDialog = ActiveDialog.Error(e.message ?: "Invalid locale or pattern")
        }
        localeText = settings.localeTag
        patternText = escape(settings.pattern)
        skeletonText = settings.skeleton()
    }

    // Back and toolbar taps can leave a text field focused.
    fun commitTextFields() {
        val tag = localeText.trim().ifBlank { ClockPrefs.defaultLocaleTag() }
        val pattern = unescape(patternText)
        if (tag != settings.localeTag || pattern != settings.pattern) {
            applySettings(settings.copy(localeTag = tag, pattern = pattern))
        }
    }

    fun merge(batch: PresetBatch, overwrite: Boolean) {
        if (!store.importAll(batch, overwrite)) {
            conflict = batch
            return
        }
        val count = batch.entries.size
        val msg = context.resources.getQuantityString(R.plurals.presets_imported, count, count)
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        conflict = null
    }

    conflict?.let { batch ->
        val collisions = batch.entries.keys.intersect(store.names().toSet())
        AlertDialog(
            onDismissRequest = { conflict = null },
            title = { Text("Replace saved presets?") },
            text = {
                Text("Importing will replace ${collisions.size} matching presets, including " +
                    collisions.take(3).joinToString { it.take(40) } + ".")
            },
            confirmButton = { TextButton(onClick = { merge(batch, true) }) { Text("Replace") } },
            dismissButton = { TextButton(onClick = { conflict = null }) { Text(stringResource(R.string.cancel)) } }
        )
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) { writePresets(context, uri, store) }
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
        if (uri != null) scope.launch {
            val base = settings
            val batch = withContext(Dispatchers.IO) {
                try {
                    context.contentResolver.openInputStream(uri)?.use { PresetBatch.read(it, base) }
                } catch (_: Exception) { null }
            }
            if (batch == null) {
                Toast.makeText(context, R.string.config_preset_import_failed, Toast.LENGTH_LONG).show()
            } else merge(batch, false)
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        commitTextFields()
        prefs.save(settings)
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
    Column(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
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
        ClockPreview(
            draft ?: settings,
            Modifier.padding(16.dp)
                .heightIn(max = LocalConfiguration.current.screenHeightDp.dp * 0.4f)
                .then(previewModifier).background(previewBg)
        )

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
                TextButton(onClick = {
                    commitTextFields()
                    if (activeDialog == ActiveDialog.None) activeDialog = ActiveDialog.SavePreset
                }) {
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
                    selected = settings.clockType == "digital",
                    onClick = { settings = settings.copy(clockType = "digital") },
                    label = { Text(stringResource(R.string.config_clock_type_digital)) }
                )
                FilterChip(
                    selected = settings.clockType == "analog",
                    onClick = { settings = settings.copy(clockType = "analog") },
                    label = { Text(stringResource(R.string.config_clock_type_analog)) }
                )
                if (settings.clockType == "analog") {
                    FilterChip(
                        selected = settings.showRing,
                        onClick = { settings = settings.copy(showRing = !settings.showRing) },
                        label = { Text(stringResource(R.string.config_show_ring)) }
                    )
                    FilterChip(
                        selected = settings.numeralRotation != "upright",
                        onClick = {
                            settings = settings.copy(numeralRotation = when (settings.numeralRotation) {
                                "upright" -> "outward"
                                "outward" -> "inward"
                                else -> "upright"
                            })
                        },
                        label = {
                            Text(when (settings.numeralRotation) {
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
                            if (tag != settings.localeTag) applySettings(settings.copy(localeTag = tag))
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
            if (settings.clockType == "digital") {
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
                            require(skeleton.length in 1..512)
                            val locale = ULocale.forLanguageTag(settings.localeTag)
                            val pattern = DateTimePatternGenerator.getInstance(locale)
                                .getBestPattern(skeleton)
                            applySettings(settings.copy(pattern = pattern))
                        } catch (e: Exception) {
                            activeDialog = ActiveDialog.Error(e.message ?: "Invalid skeleton")
                            skeletonText = settings.skeleton()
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
                                if (pattern != settings.pattern) applySettings(settings.copy(pattern = pattern))
                            }
                        }
                )
                Spacer(Modifier.height(16.dp))
            }

            // ── Style toolbar ────────────────────────────────────────────────
            StyleToolbar(
                textStyle = settings.textStyle,
                onBoldToggle = {
                    settings = settings.copy(textStyle = settings.textStyle xor Typeface.BOLD)
                },
                onItalicToggle = {
                    settings = settings.copy(textStyle = settings.textStyle xor Typeface.ITALIC)
                },
                onTextColor = { activeDialog = ActiveDialog.Color(ColorTarget.TEXT) },
                onBgColor = { activeDialog = ActiveDialog.Color(ColorTarget.BACKGROUND) },
                onFont = { activeDialog = ActiveDialog.Font },
                onShadow = { activeDialog = ActiveDialog.Shadow },
                onStroke = { activeDialog = ActiveDialog.Stroke },
                onPadding = {
                    activeDialog = if (settings.clockType == "analog") ActiveDialog.NumeralSize
                                   else ActiveDialog.Padding
                },
                onLetterSpacing = { activeDialog = ActiveDialog.LetterSpacing },
                onLineHeight = { activeDialog = ActiveDialog.LineHeight },
                isAnalog = settings.clockType == "analog",
                onHandStroke = { activeDialog = ActiveDialog.HandStroke },
                onHandLength = { activeDialog = ActiveDialog.HandLength },
                textDirection = settings.textDirection,
                onTextDirection = {
                    val supportsVertical = settings.clockType == "digital" && ComposeClockRenderer.isVerticalTextSupported()
                    settings = settings.copy(textDirection = when (settings.textDirection) {
                        "ltr" -> "rtl"
                        "rtl" -> if (supportsVertical) "vertical" else "ltr"
                        "vertical" -> "ltr"
                        else -> "ltr"
                    })
                }
            )
        }
    }

    // ── Dialogs ──────────────────────────────────────────────────────────────

    val dismiss = {
        draft = null
        activeDialog = ActiveDialog.None
    }
    val confirm = {
        draft?.let { settings = it }
        dismiss()
    }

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
                    ColorTarget.TEXT -> settings.textColor
                    ColorTarget.BACKGROUND -> settings.backgroundColor
                    ColorTarget.SHADOW -> settings.shadowColor
                    ColorTarget.STROKE -> settings.strokeColor
                },
                onColorChange = { color ->
                    when (target) {
                        ColorTarget.TEXT -> draft = settings.copy(textColor = color)
                        ColorTarget.BACKGROUND -> draft = settings.copy(backgroundColor = color)
                        ColorTarget.SHADOW -> draft = settings.copy(shadowColor = color)
                        ColorTarget.STROKE -> draft = settings.copy(strokeColor = color)
                    }
                },
                onDismiss = dismiss,
                onConfirm = confirm
            )
        }

        ActiveDialog.Shadow -> ShadowDialog(
            initialRadius = settings.shadowRadius,
            initialDx = settings.shadowDx,
            initialDy = settings.shadowDy,
            initialColor = settings.shadowColor,
            onPreview = { r, dx, dy, c ->
                draft = settings.copy(shadowRadius = r, shadowDx = dx, shadowDy = dy, shadowColor = c)
            },
            onDismiss = dismiss,
            onConfirm = confirm
        )

        ActiveDialog.Stroke -> StrokeDialog(
            initialWidth = settings.strokeWidth,
            initialColor = settings.strokeColor,
            onPreview = { w, c -> draft = settings.copy(strokeWidth = w, strokeColor = c) },
            onDismiss = dismiss,
            onConfirm = confirm
        )

        ActiveDialog.HandStroke -> StrokeDialog(
            title = "Hand & ring outline",
            initialWidth = settings.handStrokeWidth,
            initialColor = settings.handStrokeColor,
            onPreview = { w, c -> draft = settings.copy(handStrokeWidth = w, handStrokeColor = c) },
            onDismiss = dismiss,
            onConfirm = confirm
        )

        ActiveDialog.Padding -> PaddingDialog(
            initialPadding = settings.padding,
            onPreview = { draft = settings.copy(padding = it) },
            onDismiss = dismiss,
            onConfirm = confirm
        )

        ActiveDialog.NumeralSize -> NumeralSizeDialog(
            initialValue = settings.numeralFontSize,
            onPreview = { draft = settings.copy(numeralFontSize = it) },
            onDismiss = dismiss,
            onConfirm = confirm
        )

        ActiveDialog.HandLength -> HandLengthDialog(
            initialValue = settings.handLength,
            onPreview = { draft = settings.copy(handLength = it) },
            onDismiss = dismiss,
            onConfirm = confirm
        )

        ActiveDialog.LetterSpacing -> LetterSpacingDialog(
            initialValue = settings.letterSpacing,
            onPreview = { draft = settings.copy(letterSpacing = it) },
            onDismiss = dismiss,
            onConfirm = confirm
        )

        ActiveDialog.LineHeight -> LineHeightDialog(
            initialValue = settings.lineHeight,
            onPreview = { draft = settings.copy(lineHeight = it) },
            onDismiss = dismiss,
            onConfirm = confirm
        )

        ActiveDialog.Font -> FontDialog(
            initial = settings.fontFamily,
            onDismiss = dismiss,
            onConfirm = { family ->
                settings = settings.copy(fontFamily = family)
                dismiss()
            }
        )

        ActiveDialog.Language -> LanguageDialog(
            currentLocale = settings.localeTag,
            onLocaleChange = { newTag ->
                applySettings(settings.copy(localeTag = newTag))
            },
            onDismiss = dismiss
        )

        ActiveDialog.Region -> RegionDialog(
            currentLocale = settings.localeTag,
            onLocaleChange = { newTag ->
                applySettings(settings.copy(localeTag = newTag))
            },
            onDismiss = dismiss
        )

        ActiveDialog.NumberSystem -> NumberSystemDialog(
            currentLocale = settings.localeTag,
            onLocaleChange = { newTag ->
                applySettings(settings.copy(localeTag = newTag))
            },
            onDismiss = dismiss
        )

        ActiveDialog.CalendarSystem -> CalendarDialog(
            currentLocale = settings.localeTag,
            onLocaleChange = { newTag ->
                applySettings(settings.copy(localeTag = newTag))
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
                store.save(name, settings)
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
                dismiss()
                try {
                    applySettings(store.load(name, settings))
                } catch (_: Exception) {
                    activeDialog = ActiveDialog.Error(context.getString(R.string.config_preset_import_failed))
                }
            },
            onDismiss = dismiss
        )
    }
}

@Composable
private fun ClockPreview(settings: ClockSettings, modifier: Modifier) {
    val context = LocalContext.current
    var size by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    // Observe the resolver so a downloaded font also invalidates a date-only preview.
    val typeface = ComposeClockRenderer.resolveTypeface(context, settings.fontFamily, settings.textStyle)
    val face by produceState<ClockFace?>(null, settings, size, typeface) {
        if (size.width <= 0 || size.height <= 0) return@produceState
        val cadence = ClockSchedule.forClock(settings)
        while (true) {
            val now = System.currentTimeMillis()
            value = withContext(Dispatchers.Default) {
                settings.render(context, now, size.width, size.height)
            }
            delay((cadence.next(now) - System.currentTimeMillis()).coerceAtLeast(1L))
        }
    }
    Box(modifier = modifier.onSizeChanged { size = it }, contentAlignment = Alignment.Center) {
        face?.let {
            Image(
                bitmap = it.image.asImageBitmap(),
                contentDescription = it.description,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize()
            )
        }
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
            .mapNotNull { id ->
                val type = ULocale.toUnicodeLocaleType("ca", id) ?: return@mapNotNull null
                type to ldn.keyValueDisplayName("calendar", id)
            }
            .distinctBy { it.first }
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
                                    val newLocale = try {
                                        uLocale.withCalendar(id)
                                    } catch (_: RuntimeException) {
                                        return@clickable
                                    }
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
        if (!isAnalog) IconButton(onClick = onLetterSpacing) {
            Icon(painterResource(R.drawable.format_letter_spacing_24dp_e3e3e3_fill0_wght400_grad0_opsz24), contentDescription = "Letter spacing")
        }
        if (!isAnalog && textDirection != "vertical") IconButton(onClick = onLineHeight) {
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
    var previousColor by remember { mutableIntStateOf(initialColor) }
    fun cancelColor() {
        color = previousColor
        pickingColor = false
    }

    val radius = radiusProgress / 10f
    val dx = (dxProgress - 100) / 10f
    val dy = (dyProgress - 100) / 10f

    LaunchedEffect(radiusProgress, dxProgress, dyProgress, color) {
        onPreview(radius, dx, dy, color)
    }

    Dialog(onDismissRequest = {
        if (pickingColor) cancelColor()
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
                        TextButton(onClick = { previousColor = color; pickingColor = true }) { Text("Pick\u2026") }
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
                    onBack = ::cancelColor,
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
    var previousColor by remember { mutableIntStateOf(initialColor) }
    fun cancelColor() {
        color = previousColor
        pickingColor = false
    }

    val width = widthProgress / 10f

    LaunchedEffect(widthProgress, color) { onPreview(width, color) }

    Dialog(onDismissRequest = {
        if (pickingColor) cancelColor()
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
                        TextButton(onClick = { previousColor = color; pickingColor = true }) { Text("Pick\u2026") }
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
                    onBack = ::cancelColor,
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

private var cachedFonts: List<FontEntry>? = null

@Synchronized
private fun fontCatalog(context: Context): List<FontEntry> {
    cachedFonts?.let { return it }
    val json = context.assets.open("google_fonts.json").bufferedReader().use { it.readText() }
    val items = JSONObject(json).getJSONArray("items")
    return List(items.length()) { i ->
        val obj = items.getJSONObject(i)
        val subsets = obj.getJSONArray("subsets")
        FontEntry(obj.getString("family"), obj.getString("category"), List(subsets.length()) { subsets.getString(it) })
    }.also { cachedFonts = it }
}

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
    val allFonts by produceState(initialValue = emptyList<FontEntry>()) {
        value = withContext(Dispatchers.IO) { fontCatalog(context.applicationContext) }
    }

    val categories = remember(allFonts) { allFonts.map { it.category }.distinct().sorted() }
    val subsets = remember(allFonts) { allFonts.flatMap { it.subsets }.distinct().sorted() }

    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<String?>(null) }
    var selectedSubset by remember { mutableStateOf<String?>(null) }
    var selectedFont by remember { mutableStateOf(initial) }
    var subsetText by remember { mutableStateOf("") }

    val filteredSubsets = remember(subsets, subsetText) {
        if (subsetText.isEmpty()) subsets
        else subsets.filter { it.contains(subsetText, ignoreCase = true) }
    }
    val filtered = remember(allFonts, query, selectedCategory, selectedSubset) {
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
        val bytes = store.exportAll().toString().toByteArray()
        require(bytes.size <= PresetBatch.MAX_BYTES)
        context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(bytes)
        } != null
    } catch (_: Exception) {
        false
    }
