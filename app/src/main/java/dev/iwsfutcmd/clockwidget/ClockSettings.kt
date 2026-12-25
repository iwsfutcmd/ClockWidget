package dev.iwsfutcmd.clockwidget

/** The same v1 field names are used in widget preferences and portable presets. */
data class ClockSettings(
    val pattern: String,
    val localeTag: String,
    val clockType: String = "digital",
    val showRing: Boolean = true,
    val handStrokeWidth: Float = 0f,
    val handStrokeColor: Int = 0xFF000000.toInt(),
    val numeralFontSize: Float = 0f,
    val handLength: Float = 0.74f,
    val numeralRotation: String = "upright",
    val backgroundColor: Int = 0xCC1E1E2E.toInt(),
    val textColor: Int = 0xFFCDD6F4.toInt(),
    val textStyle: Int = 0,
    val fontFamily: String = "sans-serif",
    val shadowRadius: Float = 0f,
    val shadowDx: Float = 0f,
    val shadowDy: Float = 0f,
    val shadowColor: Int = 0x80000000.toInt(),
    val strokeWidth: Float = 0f,
    val strokeColor: Int = 0xFF000000.toInt(),
    val textDirection: String = "ltr",
    val padding: Float = 0.05f,
    val letterSpacing: Float = 0f,
    val lineHeight: Float = 0f,
) {
    fun fields(): Map<String, Any> = mapOf(
        "pattern" to pattern,
        "locale_tag" to localeTag,
        "clock_type" to clockType,
        "show_ring" to showRing,
        "hand_stroke_width" to handStrokeWidth,
        "hand_stroke_color" to handStrokeColor,
        "numeral_font_size" to numeralFontSize,
        "hand_length" to handLength,
        "numeral_rotation" to numeralRotation,
        "background_color" to backgroundColor,
        "text_color" to textColor,
        "text_style" to textStyle,
        "font_family" to fontFamily,
        "shadow_radius" to shadowRadius,
        "shadow_dx" to shadowDx,
        "shadow_dy" to shadowDy,
        "shadow_color" to shadowColor,
        "stroke_width" to strokeWidth,
        "stroke_color" to strokeColor,
        "text_direction" to textDirection,
        "padding" to padding,
        "letter_spacing" to letterSpacing,
        "line_height" to lineHeight,
    )

    // A partial v1 preset inherits missing fields from the receiving clock.
    fun withFields(values: Map<String, *>): ClockSettings {
        fun number(key: String): Number? = values[key]?.let { it as Number }
        fun integer(key: String): Int? = number(key)?.let {
            require(it.toInt().toDouble() == it.toDouble())
            it.toInt()
        }
        return copy(
            pattern = values["pattern"] as String? ?: pattern,
            localeTag = values["locale_tag"] as String? ?: localeTag,
            clockType = values["clock_type"] as String? ?: clockType,
            showRing = values["show_ring"] as Boolean? ?: showRing,
            handStrokeWidth = number("hand_stroke_width")?.toFloat() ?: handStrokeWidth,
            handStrokeColor = integer("hand_stroke_color") ?: handStrokeColor,
            numeralFontSize = number("numeral_font_size")?.toFloat() ?: numeralFontSize,
            handLength = number("hand_length")?.toFloat() ?: handLength,
            numeralRotation = values["numeral_rotation"] as String? ?: numeralRotation,
            backgroundColor = integer("background_color") ?: backgroundColor,
            textColor = integer("text_color") ?: textColor,
            textStyle = integer("text_style") ?: textStyle,
            fontFamily = values["font_family"] as String? ?: fontFamily,
            shadowRadius = number("shadow_radius")?.toFloat() ?: shadowRadius,
            shadowDx = number("shadow_dx")?.toFloat() ?: shadowDx,
            shadowDy = number("shadow_dy")?.toFloat() ?: shadowDy,
            shadowColor = integer("shadow_color") ?: shadowColor,
            strokeWidth = number("stroke_width")?.toFloat() ?: strokeWidth,
            strokeColor = integer("stroke_color") ?: strokeColor,
            textDirection = values["text_direction"] as String? ?: textDirection,
            padding = number("padding")?.toFloat() ?: padding,
            letterSpacing = number("letter_spacing")?.toFloat() ?: letterSpacing,
            lineHeight = number("line_height")?.toFloat() ?: lineHeight,
        ).also { it.validate() }
    }

    private fun validate() {
        require(clockType == "analog" || clockType == "digital")
        require(numeralRotation in setOf("upright", "outward", "inward"))
        require(textDirection in setOf("ltr", "rtl", "vertical"))
        require(fontFamily.isNotBlank() && fontFamily.length <= 256 && textStyle in 0..3)
        require(pattern.isNotBlank() && pattern.length <= 512)
        require(localeTag.isNotBlank() && localeTag.length <= 255)
        require(shadowRadius in 0f..20f && shadowDx in -10f..10f && shadowDy in -10f..10f)
        require(strokeWidth in 0f..20f && handStrokeWidth in 0f..20f)
        require(numeralFontSize in 0f..200f && handLength in 0.05f..1f)
        require(padding in 0f..0.495f && letterSpacing in -0.1f..0.5f && lineHeight in 0f..3f)
    }
}
