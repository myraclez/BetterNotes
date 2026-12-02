package me.myraclez.betternotes.pdf

import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.ExperimentalCoroutinesApi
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

/** Engine logic around the JNI calls, with a fake in place of PDFium. The real library is tested on a device. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class PdfiumEngineTest {
    @get:Rule val folder = TemporaryFolder()

    private val fake = FakeCalls()
    private val bitmap = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)

    private fun TestScope.engine() = PdfiumEngine(StandardTestDispatcher(testScheduler)) { fake }

    @Test
    fun opensWithPageSizesAndInitializesOnce() = runTest {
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
    fun openErrorsBecomeReasons() = runTest {
        val engine = engine()
        for ((code, reason) in listOf(2 to PdfException.Reason.FILE, 3 to PdfException.Reason.DAMAGED, 4 to PdfException.Reason.PASSWORD, 5 to PdfException.Reason.UNSUPPORTED, 1 to PdfException.Reason.OTHER)) {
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
    fun renderPassesTheRegionAndReusesTheOpenPage() = runTest {
        val document = engine().open(File("a.pdf"))

        document.render(1, bitmap, left = 10f, top = 20f, scale = 2f)
        document.render(1, bitmap, left = 30f, top = 40f, scale = 2f)

        assertEquals(listOf(1), fake.openedPages)
        assertEquals(listOf(30f, 40f, 2f), fake.lastRegion)
    }

    @Test
    fun aFailedRenderThrows() = runTest {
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
    fun closeReleasesPagesAndDocumentOnce() = runTest {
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
    fun pagesOutsideTheDocumentAreRefused() = runTest {
        val document = engine().open(File("a.pdf"))

        assertThrows(IllegalArgumentException::class.java) { document.pageSize(2) }
        assertTrue(document.pageCount == 2)
        assertFalse(fake.openedPages.contains(2))
    }

    @Test
    fun linksAreReadInPointsAndUnusableOnesLeftOut() = runTest {
        val document = engine().open(File("a.pdf"))
        fake.links = RawLinks(
            floatArrayOf(
                10f, 20f, 110f, 40f, 1f, // jump to page 2
                10f, 60f, 200f, 80f, -1f, // web address
                0f, 0f, 5f, 5f, 9f, // page outside the PDF, no address
                0f, 0f, 5f, 5f, -1f, // nothing at all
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
    fun aPageWithoutLinksHasNone() = runTest {
        assertEquals(emptyList<PdfLink>(), engine().open(File("a.pdf")).links(1))
    }

    @Test
    fun theOutlineIsFlattenedWithDepths() = runTest {
        val document = engine().open(File("a.pdf"))
        fake.outline = RawOutline(intArrayOf(0, 0, 1, 1, 1, -1, 0, 7), arrayOf("Analysis ", "Limits", null, "Broken"))

        assertEquals(
            listOf(
                PdfOutlineEntry("Analysis", 0, 0),
                PdfOutlineEntry("Limits", 1, 1),
                PdfOutlineEntry("", 1, null),
                PdfOutlineEntry("Broken", 0, null),
            ),
            document.outline(),
        )
        assertEquals(emptyList<PdfOutlineEntry>(), engine().also { fake.outline = null }.open(File("b.pdf")).outline())
    }

    @Test
    fun textIsReadWithoutMeasuringPagesAndReleasesNativeHandles() = runTest {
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
    fun cannotOpenEncryptedTextEvenWhenThePasswordIsEmpty() = runTest {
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
    fun highlightRangesUsePdfCharacterOffsetsAndReleaseTextPages() = runTest {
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
    fun exportsOriginalGroupsAndBlankPagesInOrder() = runTest {
        val source = folder.newFile("source.pdf").apply { writeText("original") }
        val output = folder.newFile("output.pdf").apply { writeText("previous export") }
        val pages = listOf(
            PdfExportPages.Original(source, listOf(1, 0, 1)),
            PdfExportPages.Blank(PdfPageSize(300f, 600f)),
            PdfExportPages.Original(source, listOf(0)),
        )

        engine().exportPages(pages, output) { "session password" }

        assertEquals(listOf(0 to listOf(1, 0, 1), 4 to listOf(0)), fake.importedPages)
        assertEquals(listOf(3 to PdfPageSize(300f, 600f)), fake.blankPages)
        assertEquals("session password", fake.lastPassword)
        assertEquals(3, fake.closedDocuments)
        assertEquals("new PDF", output.readText())
        assertEquals("original", source.readText())
        assertEquals(setOf(source, output), folder.root.listFiles()?.toSet())
    }

    @Test
    fun aFailedSaveKeepsThePreviousFileAndDiscardsIncompleteOutput() = runTest {
        val output = folder.newFile("output.pdf").apply { writeText("previous export") }
        fake.saveSucceeds = false

        val failure = runCatching {
            engine().exportPages(listOf(PdfExportPages.Blank(PdfPageSize(300f, 600f))), output)
        }.exceptionOrNull()

        assertEquals(PdfException.Reason.OTHER, (failure as? PdfException)?.reason)
        assertEquals("previous export", output.readText())
        assertEquals(setOf(output), folder.root.listFiles()?.toSet())
        assertEquals(1, fake.closedDocuments)
    }

    @Test
    fun refusesToWriteOverAnOriginalOrCopyAnInvalidPage() = runTest {
        val source = folder.newFile("source.pdf").apply { writeText("original") }
        val output = File(folder.root, "output.pdf")
        val engine = engine()

        val sameFile = runCatching {
            engine.exportPages(listOf(PdfExportPages.Original(source, listOf(0))), File(folder.root, "./source.pdf"))
        }.exceptionOrNull()
        val invalidPage = runCatching {
            engine.exportPages(listOf(PdfExportPages.Original(source, listOf(2))), output)
        }.exceptionOrNull()

        assertTrue(sameFile is IllegalArgumentException)
        assertTrue(invalidPage is IllegalArgumentException)
        assertTrue(fake.importedPages.isEmpty())
        assertEquals(2, fake.closedDocuments)
        assertEquals("original", source.readText())
        assertFalse(output.exists())
    }

    private class FakeCalls : PdfiumCalls {
        var inits = 0
        var openError = 0
        var lastPassword: String? = null
        var renderFails = false
        val openedPages = ArrayList<Int>()
        val closedPages = ArrayList<Long>()
        var closedDocuments = 0
        val blankPages = ArrayList<Pair<Int, PdfPageSize>>()
        val importedPages = ArrayList<Pair<Int, List<Int>>>()
        var saveSucceeds = true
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
        private var error = 0

        override fun init() {
            inits++
        }

        override fun lastError() = error

        override fun open(path: String, password: String?): Long {
            lastPassword = password
            error = openError
            return if (openError != 0) 0L else DOCUMENT_HANDLE
        }

        override fun close(document: Long) {
            closedDocuments++
        }

        override fun createDocument() = 8L

        override fun addBlankPage(document: Long, index: Int, width: Float, height: Float): Boolean {
            blankPages += index to PdfPageSize(width, height)
            return true
        }

        override fun importPages(document: Long, source: Long, indices: IntArray, index: Int): Boolean {
            importedPages += index to indices.toList()
            return true
        }

        override fun saveCopy(document: Long, path: String): Boolean {
            File(path).writeText(if (saveSucceeds) "new PDF" else "incomplete PDF")
            return saveSucceeds
        }

        override fun pageCount(document: Long) = 2

        override fun isEncrypted(document: Long) = encrypted

        override fun pageText(page: Long) = text

        override fun openTextPage(page: Long) = page

        override fun closeTextPage(textPage: Long) {
            closedTextPages++
        }

        override fun textCodePoints(textPage: Long) = text.orEmpty().codePoints().toArray()

        override fun textRectangles(page: Long, textPage: Long, ranges: IntArray, width: Float, height: Float): FloatArray {
            lastRanges = ranges.toList()
            lastRectanglePageSize = listOf(width, height)
            return rectangles
        }

        override fun pageSize(document: Long, index: Int, out: FloatArray): Boolean {
            sizeReads++
            val size = if (index == 0) floatArrayOf(595f, 842f) else floatArrayOf(400f, 300f)
            size.copyInto(out)
            return true
        }

        override fun openPage(document: Long, index: Int): Long {
            openedPages += index
            return PAGE_HANDLE + index
        }

        override fun closePage(page: Long) {
            closedPages += page
        }

        override fun render(page: Long, bitmap: Bitmap, left: Float, top: Float, scale: Float): Boolean {
            lastRegion = listOf(left, top, scale)
            error = if (renderFails) 1 else 0
            return !renderFails
        }

        override fun links(document: Long, page: Long, width: Float, height: Float): RawLinks? {
            lastLinkPageSize = listOf(width, height)
            return links.takeIf { page == PAGE_HANDLE + 0 }
        }

        override fun outline(document: Long) = outline
    }

    private companion object {
        const val DOCUMENT_HANDLE = 7L
        const val PAGE_HANDLE = 1_000L
    }
}
