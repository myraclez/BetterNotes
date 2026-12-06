package me.myraclez.betternotes.pdf

import me.myraclez.betternotes.core.model.BrushKind
import me.myraclez.betternotes.core.model.PageMeta
import me.myraclez.betternotes.core.model.StrokeRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PdfExportInkTest {
    private val page = PageMeta(id = "paper", width = 306f, height = 306f)
    private val layout = planPdfExportPages(listOf(page), paperSize = PdfExportPaperSize.LETTER).single()

    @Test
    fun scalesAndCentersThePathAndFlipsTheVerticalAxis() {
        val ink = checkNotNull(layout.placeInk(stroke()))
        assertEquals(listOf(PdfInkPoint(20.0, 692.0), PdfInkPoint(80.0, 572.0)), ink.points)
        assertEquals(6.0, ink.width, 0.0)
        assertEquals(PdfInkColor(1.0, 128.0 / 255, 0.0, 128.0 / 255), ink.color)
    }

    @Test
    fun repeatsASinglePointAndPreservesHighlighterOpacity() {
        val tap = stroke(brush = BrushKind.HIGHLIGHTER, xs = floatArrayOf(10f), ys = floatArrayOf(5f))
        val ink = checkNotNull(layout.placeInk(tap))
        assertEquals(listOf(PdfInkPoint(20.0, 692.0), PdfInkPoint(20.0, 692.0)), ink.points)
        assertEquals(0.4, ink.color.opacity, 0.0)
    }

    @Test
    fun skipsEmptyOrInvalidStrokes() {
        assertNull(layout.placeInk(stroke(xs = floatArrayOf(), ys = floatArrayOf())))
        assertNull(layout.placeInk(stroke(xs = floatArrayOf(Float.NaN, 0f))))
        assertNull(layout.placeInk(stroke(size = 0f)))
    }

    private fun stroke(
        brush: BrushKind = BrushKind.BALLPOINT_PEN,
        xs: FloatArray = floatArrayOf(10f, 40f),
        ys: FloatArray = floatArrayOf(5f, 65f),
        size: Float = 3f,
    ) = StrokeRecord(1, brush, 0x80ff8000.toInt(), size, xs, ys, IntArray(xs.size))
}
