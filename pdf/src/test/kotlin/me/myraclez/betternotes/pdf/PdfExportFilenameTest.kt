package me.myraclez.betternotes.pdf

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class PdfExportFilenameTest {
    private val date = LocalDate.of(2026, 11, 27)

    @Test
    fun suggestsTitleAndDateWithUnicodeIntact() {
        assertEquals("Deutsch_2026-11-27.pdf", PdfExportFilename.suggest("Deutsch", date))
        assertEquals("Grüße aus Köln_2026-11-27.pdf", PdfExportFilename.suggest("Grüße aus Köln", date))
    }

    @Test
    fun usesTheSuggestedNameWhenTheEditHasNoStem() {
        for (name in listOf("", "   ", "..", ".pdf", ".PDF.pdf")) {
            assertEquals("Deutsch_2026-11-27.pdf", PdfExportFilename.resolve(name, "Deutsch", date))
        }
        assertEquals("Notebook_2026-11-27.pdf", PdfExportFilename.suggest(" . ", date))
    }

    @Test
    fun givesEditedNamesOnePdfExtension() {
        for (name in listOf("  Review  ", "Review.PDF", "Review.pdf.PDF", "Review.pdf .PDF...")) {
            assertEquals("Review.pdf", PdfExportFilename.resolve(name, "Deutsch", date))
        }
        assertEquals("Review.v2.pdf", PdfExportFilename.resolve("Review.v2", "Deutsch", date))
    }

    @Test
    fun convertsPathSeparatorsAndControlCharactersToUnderscores() {
        assertEquals(
            "_x_y_z_.pdf",
            PdfExportFilename.resolve("../x\\y\u0000z?.PDF", "Deutsch", date),
        )
    }

    @Test
    fun protectsWindowsDeviceNames() {
        assertEquals("_con.v2_2026-11-27.pdf", PdfExportFilename.suggest("con.v2", date))
        assertEquals("CON_2026-11-27.pdf", PdfExportFilename.suggest("CON", date))
        assertEquals("_con.v2.pdf", PdfExportFilename.resolve("con.v2.pdf", "Deutsch", date))
        assertEquals("_LPT1.pdf", PdfExportFilename.resolve("LPT1", "Deutsch", date))
        assertEquals("COM10.pdf", PdfExportFilename.resolve("COM10", "Deutsch", date))
    }

    @Test
    fun shortensLongNamesWithoutSplittingEmojiOrLosingDate() {
        val title = "🙂".repeat(100)
        assertEquals("${"🙂".repeat(60)}_2026-11-27.pdf", PdfExportFilename.suggest(title, date))
        assertEquals("${"🙂".repeat(62)}.pdf", PdfExportFilename.resolve(title, "Deutsch", date))
    }
}
