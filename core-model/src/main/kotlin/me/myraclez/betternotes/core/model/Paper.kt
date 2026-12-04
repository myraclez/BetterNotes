package me.myraclez.betternotes.core.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoNumber

/** Page background pattern. Proto numbers are stored in notebooks and must never change. */
@Serializable
enum class PaperTemplate {
    @ProtoNumber(0)
    BLANK,

    @ProtoNumber(1)
    RULED,

    @ProtoNumber(2)
    GRID,

    @ProtoNumber(3)
    DOTTED,
}

/** Page sizes in page units (PostScript points, 1/72 inch), portrait. */
enum class PaperSize(val width: Float, val height: Float, val label: String) {
    A4(595f, 842f, "A4"),
    LETTER(612f, 792f, "Letter"),
    A5(420f, 595f, "A5"),
}

/** Spacing and margins of the printed patterns, in page units. */
object PaperGeometry {
    const val RULE_WIDTH = 0.8f
    const val LINE_SPACING = 22f
    const val TOP_MARGIN = 66f
    const val GRID_SPACING = 18f
    const val DOT_SPACING = 18f
    const val DOT_RADIUS = 0.9f
}

/** Paper colors offered for new notebooks, as ARGB. */
object PaperColors {
    const val CREAM: Int = 0xFFF8F7EE.toInt()
    const val WHITE: Int = 0xFFFFFFFF.toInt()
    const val DARK: Int = 0xFF1E1E1E.toInt()
    const val RULE: Int = 0xFFDEDCCD.toInt()
    const val RULE_ON_DARK: Int = 0xFF3A3A3A.toInt()

    val all: List<Int> = listOf(CREAM, WHITE, DARK)

    /** Pattern color that reads well on the given paper color. */
    fun ruleColorFor(paper: Int): Int = if (isDark(paper)) RULE_ON_DARK else RULE

    fun isDark(color: Int): Boolean {
        val r = (color shr 16) and 0xFF
        val g = (color shr 8) and 0xFF
        val b = color and 0xFF
        return (r * 299 + g * 587 + b * 114) / 1000 < 128
    }
}
