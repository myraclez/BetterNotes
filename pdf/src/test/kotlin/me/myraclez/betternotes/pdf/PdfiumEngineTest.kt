package me.myraclez.betternotes.pdf

import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import me.myraclez.betternotes.core.model.Bounds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import java.io.OutputStream

/** Engine logic around the JNI calls, with a fake in place of PDFium. The real library is tested on a device. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class PdfiumEngineTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val fake = FakeCalls()
    private val bitmap = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)

    private fun TestScope.engine() = PdfiumEngine(StandardTestDispatcher(testScheduler)) { fake }

    @Test
    fun opensWithPageSizesAndInitializesOnce() =
        runTest {
            val engine = engine()
            val document = engine.open(File("a.pdf"))
            engine.open(File("b.pdf"), password = "secret")

            assertEquals(2, document.pageCount)
            assertEquals(PdfPageSize(595f, 842f), document.pageSize(0))
            assertEquals(PdfPageSize(400f, 300f), document.pageSize(1))
            assertEquals(1, fake.inits)
            assertEquals("secret", fake.lastPassword)
        }

    @Test
    fun openErrorsBecomeReasons() =
        runTest {
            val engine = engine()
            for ((code, reason) in listOf(
                2 to PdfException.Reason.FILE,
                3 to PdfException.Reason.DAMAGED,
                4 to PdfException.Reason.PASSWORD,
                5 to PdfException.Reason.UNSUPPORTED,
                1 to PdfException.Reason.OTHER,
            )) {
                fake.openError = code
                try {
                    engine.open(File("x.pdf"))
                    fail("Expected an error for code $code")
                } catch (e: PdfException) {
                    assertEquals(reason, e.reason)
                }
            }
        }

    @Test
    fun renderPassesTheRegionAndReusesTheOpenPage() =
        runTest {
            val document = engine().open(File("a.pdf"))

            document.render(1, bitmap, left = 10f, top = 20f, scale = 2f)
            document.render(1, bitmap, left = 30f, top = 40f, scale = 2f)

            assertEquals(listOf(1), fake.openedPages)
            assertEquals(listOf(30f, 40f, 2f), fake.lastRegion)
        }

    @Test
    fun aFailedRenderThrows() =
        runTest {
            val document = engine().open(File("a.pdf"))
            fake.renderFails = true

            try {
                document.render(0, bitmap, 0f, 0f, 1f)
                fail("Expected a render error")
            } catch (e: PdfException) {
                assertEquals(PdfException.Reason.OTHER, e.reason)
            }
        }

    @Test
    fun closeReleasesPagesAndDocumentOnce() =
        runTest {
            val document = engine().open(File("a.pdf"))
            document.render(0, bitmap, 0f, 0f, 1f)

            document.close()
            document.close()
            testScheduler.advanceUntilIdle()

            assertEquals(listOf(PAGE_HANDLE + 0), fake.closedPages)
            assertEquals(1, fake.closedDocuments)
            try {
                document.render(0, bitmap, 0f, 0f, 1f)
                fail("Expected the closed document to refuse")
            } catch (_: IllegalStateException) {
            }
        }

    @Test
    fun pagesOutsideTheDocumentAreRefused() =
        runTest {
            val document = engine().open(File("a.pdf"))

            assertThrows(IllegalArgumentException::class.java) { document.pageSize(2) }
            assertTrue(document.pageCount == 2)
            assertFalse(fake.openedPages.contains(2))
        }

    @Test
    fun linksAreReadInPointsAndUnusableOnesLeftOut() =
        runTest {
            val document = engine().open(File("a.pdf"))
            fake.links =
                RawLinks(
                    floatArrayOf(
                        10f,
                        20f,
                        110f,
                        40f,
                        1f, // jump to page 2
                        10f,
                        60f,
                        200f,
                        80f,
                        -1f, // web address
                        0f,
                        0f,
                        5f,
                        5f,
                        9f, // page outside the PDF, no address
                        0f,
                        0f,
                        5f,
                        5f,
                        -1f, // nothing at all
                    ),
                    arrayOf(null, " https://example.com/a ", null, ""),
                )

            val links = document.links(0)

            assertEquals(
                listOf(
                    PdfLink(10f, 20f, 110f, 40f, PdfLink.Target.Page(1)),
                    PdfLink(10f, 60f, 200f, 80f, PdfLink.Target.Web("https://example.com/a")),
                ),
                links,
            )
            assertEquals(listOf(595f, 842f), fake.lastLinkPageSize)
            assertTrue(links[0].contains(50f, 30f))
            assertFalse(links[0].contains(50f, 50f))
        }

    @Test
    fun aPageWithoutLinksHasNone() =
        runTest {
            assertEquals(emptyList<PdfLink>(), engine().open(File("a.pdf")).links(1))
        }

    @Test
    fun theOutlineIsFlattenedWithDepths() =
        runTest {
            val document = engine().open(File("a.pdf"))
            fake.outline =
                RawOutline(
                    intArrayOf(0, 0, 1, 1, 1, -1, 0, 7),
                    arrayOf("Analysis ", "Limits", null, "Broken"),
                )

            assertEquals(
                listOf(
                    PdfOutlineEntry("Analysis", 0, 0),
                    PdfOutlineEntry("Limits", 1, 1),
                    PdfOutlineEntry("", 1, null),
                    PdfOutlineEntry("Broken", 0, null),
                ),
                document.outline(),
            )
            fake.outline = null
            assertEquals(emptyList<PdfOutlineEntry>(), engine().open(File("b.pdf")).outline())
        }

    @Test
    fun textIsReadWithoutMeasuringPagesAndReleasesNativeHandles() =
        runTest {
            val document = requireNotNull(engine().openForText(File("notes.pdf")))
            fake.text = "Über die Straße"
            assertEquals("Über die Straße", document.pageText(1))
            fake.text = ""
            assertEquals("", document.pageText(0))
            fake.text = null
            try {
                document.pageText(0)
                fail("Expected an unreadable text error")
            } catch (e: PdfException) {
                assertEquals(PdfException.Reason.OTHER, e.reason)
            }
            document.close()
            document.close()
            testScheduler.advanceUntilIdle()

            assertEquals(0, fake.sizeReads)
            assertEquals(listOf(1, 0, 0), fake.openedPages)
            assertEquals(listOf(PAGE_HANDLE + 1, PAGE_HANDLE, PAGE_HANDLE), fake.closedPages)
            assertEquals(1, fake.closedDocuments)
        }

    @Test
    fun cannotOpenEncryptedTextEvenWhenThePasswordIsEmpty() =
        runTest {
            val engine = engine()
            fake.encrypted = true
            assertNull(engine.openForText(File("empty-password.pdf")))
            assertEquals(1, fake.closedDocuments)

            fake.openError = 4
            assertNull(engine.openForText(File("password.pdf")))
            assertNull(fake.lastPassword)
            assertTrue(fake.openedPages.isEmpty())
        }

    @Test
    fun highlightRangesUsePdfCharacterOffsetsAndReleaseTextPages() =
        runTest {
            val document = engine().open(File("notes.pdf"))
            fake.text = "📚 Übung und Straße"
            fake.rectangles = floatArrayOf(20f, 30f, 70f, 40f, 80f, 30f, 110f, 40f)

            assertEquals(listOf(Bounds(20f, 30f, 70f, 40f), Bounds(80f, 30f, 110f, 40f)), document.textHighlights(1, "ub strass"))
            assertEquals(listOf(2, 5, 12, 6), fake.lastRanges)
            assertEquals(listOf(400f, 300f), fake.lastRectanglePageSize)
            assertTrue(document.textHighlights(1, "not present").isEmpty())
            assertEquals(2, fake.closedTextPages)
        }

    @Test
    fun exportsInOrderAndBatchesAdjacentCopiesFromTheSameSource() =
        runTest {
            val source = folder.newFile("original.pdf")
            val other = folder.newFile("other.pdf")
            val output = folder.newFile("output.pdf")
            output.writeText("old export")
            val size = PdfPageSize(612f, 792f)

            engine().exportPages(
                listOf(
                    PdfExportPage.Copy(source, 1),
                    PdfExportPage.Copy(source, 0),
                    PdfExportPage.Blank(size),
                    PdfExportPage.Copy(other, 0),
                    PdfExportPage.Copy(source, 1),
                ),
                output,
            ) { file -> "secret".takeIf { file == other } }

            assertEquals(
                listOf(
                    "copy 0: [1, 0]",
                    "blank 2: 612.0 × 792.0",
                    "copy 3: [0]",
                    "copy 4: [1]",
                ),
                fake.exportedPages,
            )
            assertEquals(listOf(null, "secret", null), fake.openedPasswords)
            assertEquals(4, fake.closedDocuments)
            assertEquals("new export", output.readText())
            assertEquals(setOf(source.name, other.name, output.name), folder.root.list()?.toSet())
        }

    @Test
    fun anIncompleteExportKeepsTheDestinationAndRemovesTheTemporaryFile() =
        runTest {
            val output = folder.newFile("output.pdf")
            output.writeText("old export")
            fake.saveSucceeds = false
            val engine = engine()

            try {
                engine.exportPages(listOf(PdfExportPage.Blank(PdfPageSize(200f, 300f))), output)
                fail("Expected the save to fail")
            } catch (e: PdfException) {
                assertEquals(PdfException.Reason.OTHER, e.reason)
            }

            assertEquals(1, fake.closedDocuments)
            assertEquals("old export", output.readText())
            assertEquals(listOf(output.name), folder.root.list()?.toList())
        }

    @Test
    fun aCancelledExportDoesNotPublishTheSavedFile() =
        runTest {
            val output = File(folder.root, "output.pdf")
            val engine = engine()
            val exporting =
                launch {
                    engine.exportPages(listOf(PdfExportPage.Blank(PdfPageSize(200f, 300f))), output)
                }
            fake.afterSave = { exporting.cancel() }
            exporting.join()

            assertTrue(exporting.isCancelled)
            assertEquals(1, fake.closedDocuments)
            assertEquals(emptyList<String>(), folder.root.list()?.toList())
        }

    @Test
    fun refusesToReplaceAnOriginal() =
        runTest {
            val source = folder.newFile("original.pdf")
            source.writeText("source PDF")
            val engine = engine()

            try {
                engine.exportPages(listOf(PdfExportPage.Copy(source, 0)), File(folder.root, "./original.pdf"))
                fail("Expected the source path to be rejected")
            } catch (_: IllegalArgumentException) {
                assertEquals("source PDF", source.readText())
            }

            assertEquals(1, fake.closedDocuments)
            assertEquals(listOf(source.name), folder.root.list()?.toList())
        }

    private class FakeCalls : PdfiumCalls {
        var inits = 0
        var openError = 0
        var lastPassword: String? = null
        var renderFails = false
        val openedPages = ArrayList<Int>()
        val closedPages = ArrayList<Long>()
        var closedDocuments = 0
        var lastRegion = listOf<Float>()
        var links: RawLinks? = null
        var outline: RawOutline? = null
        var lastLinkPageSize = listOf<Float>()
        var sizeReads = 0
        var encrypted = false
        var text: String? = null
        var rectangles = floatArrayOf()
        var lastRanges = emptyList<Int>()
        var lastRectanglePageSize = emptyList<Float>()
        var closedTextPages = 0
        val exportedPages = mutableListOf<String>()
        val openedPasswords = mutableListOf<String?>()
        var saveSucceeds = true
        var afterSave: () -> Unit = {}
        private var error = 0

        override fun init() {
            inits++
        }

        override fun lastError() = error

        override fun open(
            path: String,
            password: String?,
        ): Long {
            lastPassword = password
            openedPasswords.add(password)
            error = openError
            return if (openError != 0) 0L else DOCUMENT_HANDLE
        }

        override fun createDocument() = EXPORT_HANDLE

        override fun addBlankPage(
            document: Long,
            index: Int,
            width: Float,
            height: Float,
        ): Boolean {
            check(document == EXPORT_HANDLE)
            exportedPages.add("blank $index: $width × $height")
            return true
        }

        override fun importPages(
            document: Long,
            source: Long,
            indices: IntArray,
            index: Int,
        ): Boolean {
            check(document == EXPORT_HANDLE && source == DOCUMENT_HANDLE)
            exportedPages.add("copy $index: ${indices.toList()}")
            return true
        }

        override fun saveDocument(
            document: Long,
            stream: OutputStream,
        ): Boolean {
            check(document == EXPORT_HANDLE)
            stream.write("new export".toByteArray())
            afterSave()
            return saveSucceeds
        }

        override fun close(document: Long) {
            closedDocuments++
        }

        override fun pageCount(document: Long) = 2

        override fun isEncrypted(document: Long) = encrypted

        override fun pageText(page: Long) = text

        override fun openTextPage(page: Long) = page

        override fun closeTextPage(textPage: Long) {
            closedTextPages++
        }

        override fun textCodePoints(textPage: Long) = text.orEmpty().codePoints().toArray()

        override fun textRectangles(
            page: Long,
            textPage: Long,
            ranges: IntArray,
            width: Float,
            height: Float,
        ): FloatArray {
            lastRanges = ranges.toList()
            lastRectanglePageSize = listOf(width, height)
            return rectangles
        }

        override fun pageSize(
            document: Long,
            index: Int,
            out: FloatArray,
        ): Boolean {
            sizeReads++
            val size = if (index == 0) floatArrayOf(595f, 842f) else floatArrayOf(400f, 300f)
            size.copyInto(out)
            return true
        }

        override fun openPage(
            document: Long,
            index: Int,
        ): Long {
            openedPages += index
            return PAGE_HANDLE + index
        }

        override fun closePage(page: Long) {
            closedPages += page
        }

        override fun render(
            page: Long,
            bitmap: Bitmap,
            left: Float,
            top: Float,
            scale: Float,
        ): Boolean {
            lastRegion = listOf(left, top, scale)
            error = if (renderFails) 1 else 0
            return !renderFails
        }

        override fun links(
            document: Long,
            page: Long,
            width: Float,
            height: Float,
        ): RawLinks? {
            lastLinkPageSize = listOf(width, height)
            return links.takeIf { page == PAGE_HANDLE + 0 }
        }

        override fun outline(document: Long) = outline
    }

    private companion object {
        const val DOCUMENT_HANDLE = 7L
        const val EXPORT_HANDLE = 8L
        const val PAGE_HANDLE = 1_000L
    }
}
