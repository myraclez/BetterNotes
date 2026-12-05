package me.myraclez.betternotes.pdf

import me.myraclez.betternotes.core.model.PageMeta
import me.myraclez.betternotes.core.model.PaperColors
import me.myraclez.betternotes.core.model.PaperTemplate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfPaperBackgroundTest {
    @Test
    fun blankPaperOnlyFillsThePage() {
        val page = PageMeta(id = "blank", template = PaperTemplate.BLANK, paperColor = PaperColors.CREAM)
        val drawing = draw(page)

        assertEquals(listOf(Fill(595f, 842f, PaperColors.CREAM)), drawing.fills)
        assertTrue(drawing.lines.isEmpty())
        assertTrue(drawing.dots.isEmpty())
    }

    @Test
    fun ruledPaperStartsAtTheTopMarginAndStopsBeforeTheBottomEdge() {
        val page = PageMeta(id = "ruled", width = 50f, height = 110f, paperColor = PaperColors.DARK)
        val drawing = draw(page)

        assertEquals(listOf(Fill(50f, 110f, PaperColors.DARK)), drawing.fills)
        assertEquals(
            listOf(
                Line(0f, 66f, 50f, 66f, 0.8f, PaperColors.RULE_ON_DARK),
                Line(0f, 88f, 50f, 88f, 0.8f, PaperColors.RULE_ON_DARK),
            ),
            drawing.lines,
        )
        assertTrue(drawing.dots.isEmpty())
        assertTrue(draw(page.copy(height = 50f)).lines.isEmpty())
    }

    @Test
    fun gridLinesEndAtThePageBounds() {
        val page = PageMeta(id = "grid", template = PaperTemplate.GRID, width = 35.9f, height = 36f)
        val drawing = draw(page)

        assertEquals(
            listOf(
                Line(0f, 18f, 35.9f, 18f, 0.8f, PaperColors.RULE),
                Line(0f, 36f, 35.9f, 36f, 0.8f, PaperColors.RULE),
                Line(18f, 0f, 18f, 36f, 0.8f, PaperColors.RULE),
            ),
            drawing.lines,
        )
        assertTrue(drawing.dots.isEmpty())
    }

    @Test
    fun dottedPaperDrawsDotCentersOnTheSameGrid() {
        val page = PageMeta(id = "dotted", template = PaperTemplate.DOTTED, width = 37f, height = 36f)
        val drawing = draw(page)

        assertTrue(drawing.lines.isEmpty())
        assertEquals(
            listOf(
                Dot(18f, 18f, 0.9f, PaperColors.RULE),
                Dot(36f, 18f, 0.9f, PaperColors.RULE),
                Dot(18f, 36f, 0.9f, PaperColors.RULE),
                Dot(36f, 36f, 0.9f, PaperColors.RULE),
            ),
            drawing.dots,
        )
    }

    @Test
    fun disablingBackgroundsEmitsWhiteWithoutMarksForNativeAndImportedPages() {
        val native = PageMeta(id = "dotted", template = PaperTemplate.DOTTED, paperColor = PaperColors.DARK)
        val imported = PageMeta.fromPdf("source.pdf", 0, 595f, 842f)

        for (page in listOf(native, imported)) {
            val drawing = draw(page, includeBackground = false)
            assertEquals(listOf(Fill(595f, 842f, PaperColors.WHITE)), drawing.fills)
            assertTrue(drawing.lines.isEmpty())
            assertTrue(drawing.dots.isEmpty())
        }
    }

    @Test
    fun preservingImportedPdfLeavesTheBackgroundToTheWriter() {
        val drawing = draw(PageMeta.fromPdf("source.pdf", 0, 100f, 200f))
        assertTrue(drawing.fills.isEmpty())
        assertTrue(drawing.lines.isEmpty())
        assertTrue(drawing.dots.isEmpty())
    }

    @Test
    fun rejectsInvalidPageSizesBeforeDrawing() {
        for (width in listOf(0f, -1f, Float.NaN, Float.POSITIVE_INFINITY)) {
            assertThrows(IllegalArgumentException::class.java) { draw(PageMeta(id = "invalid", width = width)) }
        }
        assertThrows(IllegalArgumentException::class.java) { draw(PageMeta(id = "invalid", height = 0f)) }
    }

    private fun draw(
        page: PageMeta,
        includeBackground: Boolean = true,
    ) = RecordingDrawing().also {
        drawPdfPaperBackground(page, includeBackground, it)
    }

    private data class Fill(
        val width: Float,
        val height: Float,
        val color: Int,
    )

    private data class Line(
        val x1: Float,
        val y1: Float,
        val x2: Float,
        val y2: Float,
        val width: Float,
        val color: Int,
    )

    private data class Dot(
        val x: Float,
        val y: Float,
        val radius: Float,
        val color: Int,
    )

    private class RecordingDrawing : PdfPaperDrawing {
        val fills = mutableListOf<Fill>()
        val lines = mutableListOf<Line>()
        val dots = mutableListOf<Dot>()

        override fun fillPage(
            width: Float,
            height: Float,
            color: Int,
        ) {
            fills += Fill(width, height, color)
        }

        override fun line(
            x1: Float,
            y1: Float,
            x2: Float,
            y2: Float,
            width: Float,
            color: Int,
        ) {
            lines += Line(x1, y1, x2, y2, width, color)
        }

        override fun dot(
            x: Float,
            y: Float,
            radius: Float,
            color: Int,
        ) {
            dots += Dot(x, y, radius, color)
        }
    }
}
