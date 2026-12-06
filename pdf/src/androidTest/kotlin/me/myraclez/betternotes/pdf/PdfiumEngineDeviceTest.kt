package me.myraclez.betternotes.pdf

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** The real PDFium through the JNI layer (decision 0012). Runs on a device or emulator. */
@RunWith(AndroidJUnit4::class)
class PdfiumEngineDeviceTest {
    private val engine = PdfiumEngine()
    private val dir = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir

    private fun file(
        name: String,
        bytes: ByteArray,
    ) = File(dir, name).apply { writeBytes(bytes) }

    @Test
    fun readsPagesAndSizesWithRotation() =
        runBlocking {
            val document = engine.open(file("two.pdf", FixturePdfs.twoPages()))

            assertEquals(2, document.pageCount)
            assertEquals(PdfPageSize(595f, 842f), document.pageSize(0))
            assertEquals(PdfPageSize(400f, 300f), document.pageSize(1))
            document.close()
        }

    @Test
    fun readsEmbeddedTextFromARotatedPageAndSkipsEmptyPages() =
        runBlocking {
            requireNotNull(engine.openForText(file("text.pdf", FixturePdfs.withText()))).use { document ->
                assertEquals(2, document.pageCount)
                assertEquals("", document.pageText(0))
                assertEquals("Übung auf der Straße", document.pageText(1).trim())
            }
        }

    @Test
    fun exportsBlankAndImportedPagesWithRotationAndSelectableText() =
        runBlocking {
            val originalBytes = FixturePdfs.withText()
            val original = file("export-original.pdf", originalBytes)
            val second = file("export-second.pdf", FixturePdfs.twoPages())
            val output = File(dir, "export-mixed.pdf")
            engine.exportPages(
                listOf(
                    PdfExportPage.Copy(original, 1),
                    PdfExportPage.Copy(original, 0),
                    PdfExportPage.Copy(original, 1),
                    PdfExportPage.Blank(PdfPageSize(612f, 792f)),
                    PdfExportPage.Copy(second, 0),
                ),
                output,
            )

            val document = engine.open(output)
            try {
                assertEquals(5, document.pageCount)
                assertEquals(PdfPageSize(400f, 300f), document.pageSize(0))
                assertEquals(PdfPageSize(612f, 792f), document.pageSize(3))
                assertEquals(PdfPageSize(595f, 842f), document.pageSize(4))
                val bitmap = Bitmap.createBitmap(595, 842, Bitmap.Config.ARGB_8888)
                try {
                    document.render(4, bitmap, left = 0f, top = 0f, scale = 1f)
                    assertEquals(Color.RED, bitmap.getPixel(150, 692))
                } finally {
                    bitmap.recycle()
                }
            } finally {
                document.close()
            }
            requireNotNull(engine.openForText(output)).use { text ->
                assertEquals("Übung auf der Straße", text.pageText(0).trim())
                assertEquals("", text.pageText(1))
                assertEquals("Übung auf der Straße", text.pageText(2).trim())
                assertEquals("", text.pageText(3))
            }
            assertArrayEquals(originalBytes, original.readBytes())
        }

    @Test
    fun textSearchExcludesEncryptedFilesEvenWhenNoPasswordIsNeeded() =
        runBlocking {
            assertNull(engine.openForText(file("protected.pdf", FixturePdfs.protected("geheim"))))
            assertNull(engine.openForText(file("empty-password.pdf", FixturePdfs.protected(""))))
        }

    @Test
    fun findsAccentFoldedMatchesInTheRotatedPageCoordinates() =
        runBlocking {
            val document = engine.open(file("highlight-text.pdf", FixturePdfs.withText()))
            try {
                assertTrue(document.textHighlights(0, "ubung").isEmpty())
                val bounds = document.textHighlights(1, "ubung").single()
                assertTrue(bounds.left in 195f..215f && bounds.top in 19f..24f)
                assertTrue(bounds.height > 20f && bounds.width in 5f..17f)
            } finally {
                document.close()
            }
        }

    @Test
    fun readsLinksInShownCoordinatesAndTheOutline() =
        runBlocking {
            val document = engine.open(file("links.pdf", FixturePdfs.withLinksAndOutline()))

            assertEquals(
                listOf(
                    PdfLink(100f, 92f, 300f, 142f, PdfLink.Target.Page(1)),
                    PdfLink(100f, 192f, 300f, 242f, PdfLink.Target.Web("https://example.com/")),
                ),
                document.links(0),
            )
            assertEquals(emptyList<PdfLink>(), document.links(1))
            assertEquals(
                listOf(PdfOutlineEntry("Start", 0, 0), PdfOutlineEntry("Child", 1, 1), PdfOutlineEntry("Turned page", 0, 1)),
                document.outline(),
            )
            assertEquals(emptyList<PdfOutlineEntry>(), engine.open(file("two.pdf", FixturePdfs.twoPages())).outline())
            document.close()
        }

    @Test
    fun rendersTheWholePageInPageCoordinates() =
        runBlocking {
            val document = engine.open(file("two.pdf", FixturePdfs.twoPages()))
            val bitmap = Bitmap.createBitmap(595, 842, Bitmap.Config.ARGB_8888)

            document.render(0, bitmap, left = 0f, top = 0f, scale = 1f)

            assertEquals(Color.RED, bitmap.getPixel(150, 692))
            assertEquals(Color.WHITE, bitmap.getPixel(10, 10))
            assertEquals(Color.WHITE, bitmap.getPixel(150, 600)) // above the square: y grows downward
            document.close()
        }

    @Test
    fun rendersARegionAtAScaleLikeATile() =
        runBlocking {
            val document = engine.open(file("two.pdf", FixturePdfs.twoPages()))
            val tile = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)

            // The square's top left corner at 4× zoom: 25 page units square, all red.
            document.render(0, tile, left = FixturePdfs.RED_LEFT, top = FixturePdfs.RED_TOP, scale = 4f)
            assertEquals(Color.RED, tile.getPixel(1, 1))
            assertEquals(Color.RED, tile.getPixel(62, 62))

            // The square's left edge in the middle of the tile (pixel 32 = page x 100): white before it, red after.
            document.render(0, tile, left = FixturePdfs.RED_LEFT - 8f, top = FixturePdfs.RED_TOP, scale = 4f)
            assertEquals(Color.WHITE, tile.getPixel(1, 32))
            assertEquals(Color.WHITE, tile.getPixel(30, 32))
            assertEquals(Color.RED, tile.getPixel(34, 32))
            assertEquals(Color.RED, tile.getPixel(63, 32))
            document.close()
        }

    @Test
    fun passwordIsNeededAndChecked() =
        runBlocking {
            val protected = file("protected.pdf", FixturePdfs.protected("geheim"))

            assertReason(PdfException.Reason.PASSWORD) { engine.open(protected) }
            assertReason(PdfException.Reason.PASSWORD) { engine.open(protected, password = "falsch") }
            val document = engine.open(protected, password = "geheim")
            val bitmap = Bitmap.createBitmap(595, 842, Bitmap.Config.ARGB_8888)
            document.render(0, bitmap, 0f, 0f, 1f)
            assertEquals(Color.RED, bitmap.getPixel(150, 692))
            document.close()
        }

    @Test
    fun damagedAndMissingFilesHaveTheirOwnReasons() =
        runBlocking {
            assertReason(PdfException.Reason.DAMAGED) { engine.open(file("damaged.pdf", FixturePdfs.damaged())) }
            assertReason(PdfException.Reason.FILE) { engine.open(File(dir, "missing.pdf")) }
        }

    private suspend fun assertReason(
        reason: PdfException.Reason,
        block: suspend () -> Unit,
    ) {
        try {
            block()
            fail("Expected $reason")
        } catch (e: PdfException) {
            assertEquals(reason, e.reason)
        }
    }
}
