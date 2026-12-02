package me.myraclez.betternotes.pdf

import android.graphics.Bitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import me.myraclez.betternotes.core.model.Bounds
import me.myraclez.betternotes.core.storage.SearchText
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.util.concurrent.Executors

/**
 * [PdfEngine] on the bundled PDFium (decision 0012). PDFium is not thread-safe, so every call, from every document,
 * goes through one thread: `pdfThread` must run one task at a time.
 */
class PdfiumEngine internal constructor(
    private val pdfThread: CoroutineDispatcher,
    private val calls: () -> PdfiumCalls,
) : PdfEngine {
    /** The app's engine: one daemon thread, created on first use. */
    constructor() : this(sharedThread, { PdfiumNative })

    private var native: PdfiumCalls? = null

    /** Runs closes on the PDF thread without making callers wait (an editor closes while leaving the screen). */
    private val background = CoroutineScope(pdfThread + SupervisorJob())

    /** Loads and initializes PDFium on the PDF thread the first time a PDF is opened. */
    private fun native(): PdfiumCalls = native ?: calls().also {
        it.init()
        native = it
    }

    override suspend fun open(file: File, password: String?): PdfDocument = withContext(pdfThread) {
        val native = native()
        val handle = openHandle(native, file, password)
        val count = native.pageCount(handle)
        val sizes = FloatArray(count * 2)
        val one = FloatArray(2)
        for (index in 0 until count) {
            // A page whose size cannot be read keeps 0 × 0; it is reported, not hidden.
            if (native.pageSize(handle, index, one)) one.copyInto(sizes, index * 2)
        }
        PdfiumDocument(native, handle, sizes)
    }

    /** Writes an unencrypted PDF. [passwordFor] supplies passwords for opening source files. */
    suspend fun exportPages(
        pages: List<PdfExportPages>,
        output: File,
        passwordFor: (File) -> String? = { null },
    ): Unit = withContext(pdfThread) {
        require(pages.isNotEmpty()) { "An export must contain at least one page" }
        val destination = output.canonicalFile
        for (original in pages.filterIsInstance<PdfExportPages.Original>()) {
            require(original.file.canonicalFile != destination) { "An export cannot overwrite its source PDF" }
        }

        val native = native()
        val document = native.createDocument()
        if (document == 0L) throw exportFailure("Cannot create a PDF")
        try {
            var index = 0
            for (selection in pages) {
                // Let queued tile rendering run between groups of export pages.
                yield()
                index += when (selection) {
                    is PdfExportPages.Original -> appendOriginal(native, document, index, selection, passwordFor)
                    is PdfExportPages.Blank -> {
                        val (width, height) = selection.size
                        require(width.isFinite() && width > 0 && height.isFinite() && height > 0) {
                            "A blank page needs positive, finite dimensions"
                        }
                        if (!native.addBlankPage(document, index, width, height)) {
                            throw exportFailure("Cannot add blank page ${index + 1}")
                        }
                        1
                    }
                }
            }
            yield()
            saveExport(native, document, destination)
        } finally {
            native.close(document)
        }
    }

    private suspend fun saveExport(native: PdfiumCalls, document: Long, destination: File) {
        // Stage beside the destination so a failed write leaves the previous export intact.
        val staged = File.createTempFile("pdf-export-", ".tmp", destination.parentFile)
        try {
            if (!native.saveCopy(document, staged.absolutePath)) throw exportFailure("Cannot save the exported PDF")
            currentCoroutineContext().ensureActive()
            Files.move(staged.toPath(), destination.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
        } finally {
            Files.deleteIfExists(staged.toPath())
        }
    }

    private fun appendOriginal(
        native: PdfiumCalls,
        document: Long,
        index: Int,
        selection: PdfExportPages.Original,
        passwordFor: (File) -> String?,
    ): Int {
        val indices = selection.pageIndices.toIntArray()
        require(indices.isNotEmpty()) { "Select at least one original page" }
        val source = openHandle(native, selection.file, passwordFor(selection.file))
        try {
            val count = native.pageCount(source)
            require(indices.all { it in 0 until count }) { "Original page index is outside a PDF of $count pages" }
            if (!native.importPages(document, source, indices, index)) {
                throw exportFailure("Cannot copy pages from ${selection.file.name}")
            }
            return indices.size
        } finally {
            native.close(source)
        }
    }

    private fun exportFailure(message: String) = PdfException(PdfException.Reason.OTHER, message)

    /** Opens only the document for text extraction. Encrypted PDFs return null, even with an empty password. */
    suspend fun openForText(file: File): PdfTextDocument? {
        var document: PdfTextDocument? = null
        try {
            return withContext(pdfThread) {
                val native = native()
                val handle = try {
                    openHandle(native, file, password = null)
                } catch (e: PdfException) {
                    if (e.reason == PdfException.Reason.PASSWORD) return@withContext null
                    throw e
                }
                if (native.isEncrypted(handle)) {
                    native.close(handle)
                    return@withContext null
                }
                TextDocument(native, handle, native.pageCount(handle)).also { document = it }
            }
        } catch (e: CancellationException) {
            // Cancellation can discard the result when returning from the PDF thread.
            document?.close()
            throw e
        }
    }

    private fun openHandle(native: PdfiumCalls, file: File, password: String?): Long {
        val handle = native.open(file.absolutePath, password)
        if (handle != 0L) return handle
        val code = native.lastError()
        throw PdfException(PdfException.reasonFor(code), "Cannot open ${file.name} (PDFium error $code)")
    }

    private inner class TextDocument(
        private val native: PdfiumCalls,
        private var handle: Long,
        override val pageCount: Int,
    ) : PdfTextDocument {
        override suspend fun pageText(pageIndex: Int): String = withContext(pdfThread) {
            require(pageIndex in 0 until pageCount) { "No page $pageIndex in a PDF of $pageCount pages" }
            check(handle != 0L) { "PDF is closed" }
            val page = native.openPage(handle, pageIndex)
            if (page == 0L) throw unreadableText(pageIndex)
            try {
                native.pageText(page) ?: throw unreadableText(pageIndex)
            } finally {
                native.closePage(page)
            }
        }

        private fun unreadableText(pageIndex: Int) =
            PdfException(PdfException.Reason.OTHER, "Cannot read text on page ${pageIndex + 1}")

        override fun close() {
            background.launch {
                if (handle == 0L) return@launch
                native.close(handle)
                handle = 0L
            }
        }
    }

    private inner class PdfiumDocument(
        private val native: PdfiumCalls,
        private var handle: Long,
        private val sizes: FloatArray,
    ) : PdfDocument {
        // Opening a page parses it; tiles of the same page come in bursts, so a few stay open.
        private val pages = OpenPageCache(OPEN_PAGES, open = { native.openPage(handle, it) }, close = native::closePage)

        override val pageCount: Int = sizes.size / 2

        override fun pageSize(index: Int): PdfPageSize {
            require(index in 0 until pageCount) { "No page $index in a PDF of $pageCount pages" }
            return PdfPageSize(sizes[index * 2], sizes[index * 2 + 1])
        }

        override suspend fun render(pageIndex: Int, bitmap: Bitmap, left: Float, top: Float, scale: Float) {
            require(pageIndex in 0 until pageCount) { "No page $pageIndex in a PDF of $pageCount pages" }
            withContext(pdfThread) {
                check(handle != 0L) { "PDF is closed" }
                val page = pages.get(pageIndex)
                if (page == 0L || !native.render(page, bitmap, left, top, scale)) {
                    val code = native.lastError()
                    throw PdfException(PdfException.reasonFor(code), "Cannot draw page ${pageIndex + 1} (PDFium error $code)")
                }
            }
        }

        override suspend fun links(pageIndex: Int): List<PdfLink> {
            val size = pageSize(pageIndex)
            return withContext(pdfThread) {
                check(handle != 0L) { "PDF is closed" }
                val page = pages.get(pageIndex)
                if (page == 0L) {
                    val code = native.lastError()
                    throw PdfException(PdfException.reasonFor(code), "Cannot read page ${pageIndex + 1} (PDFium error $code)")
                }
                val raw = native.links(handle, page, size.width, size.height) ?: return@withContext emptyList()
                List(raw.addresses.size) { i -> linkOf(raw, i) }.filterNotNull()
            }
        }

        private fun linkOf(raw: RawLinks, i: Int): PdfLink? {
            val values = raw.values
            val targetPage = values[i * LINK_VALUES + 4].toInt()
            val address = raw.addresses[i]
            val target = when {
                targetPage in 0 until pageCount -> PdfLink.Target.Page(targetPage)
                !address.isNullOrBlank() -> PdfLink.Target.Web(address.trim())
                else -> return null
            }
            val at = i * LINK_VALUES
            return PdfLink(values[at], values[at + 1], values[at + 2], values[at + 3], target)
        }

        override suspend fun textHighlights(pageIndex: Int, query: String): List<Bounds> {
            val size = pageSize(pageIndex)
            if (size.width <= 0f || size.height <= 0f || SearchText.matchExpression(query) == null) return emptyList()
            return withContext(pdfThread) {
                check(handle != 0L) { "PDF is closed" }
                val page = pages.get(pageIndex)
                if (page == 0L) return@withContext emptyList()
                val textPage = native.openTextPage(page)
                if (textPage == 0L) return@withContext emptyList()
                try {
                    val codePoints = native.textCodePoints(textPage)
                    val text = String(codePoints, 0, codePoints.size)
                    val matches = SearchText.matchingWords(text, query, MAX_HIGHLIGHTS)
                    if (matches.isEmpty()) return@withContext emptyList()
                    val ranges = pdfCharacterRanges(text, matches)
                    val values = native.textRectangles(page, textPage, ranges, size.width, size.height)
                    List(values.size / 4) { index ->
                        val at = index * 4
                        Bounds(values[at], values[at + 1], values[at + 2], values[at + 3])
                    }
                } finally {
                    native.closeTextPage(textPage)
                }
            }
        }

        override suspend fun outline(): List<PdfOutlineEntry> = withContext(pdfThread) {
            check(handle != 0L) { "PDF is closed" }
            val raw = native.outline(handle) ?: return@withContext emptyList()
            List(raw.titles.size) { i ->
                val target = raw.values[i * 2 + 1]
                PdfOutlineEntry(
                    title = raw.titles[i].orEmpty().trim(),
                    depth = raw.values[i * 2],
                    pageIndex = target.takeIf { it in 0 until pageCount },
                )
            }
        }

        override fun close() {
            background.launch {
                if (handle == 0L) return@launch
                pages.clear()
                native.close(handle)
                handle = 0L
            }
        }
    }

    companion object {
        private const val OPEN_PAGES = 4
        private const val LINK_VALUES = 5
        private const val MAX_HIGHLIGHTS = 512

        /** PDFium indexes characters, while Kotlin match ranges are UTF-16 offsets. */
        private fun pdfCharacterRanges(text: String, matches: List<IntRange>): IntArray {
            val result = IntArray(matches.size * 2)
            var offset = 0
            var character = 0
            for ((index, range) in matches.withIndex()) {
                character += text.codePointCount(offset, range.first)
                val count = text.codePointCount(range.first, range.last + 1)
                result[index * 2] = character
                result[index * 2 + 1] = count
                character += count
                offset = range.last + 1
            }
            return result
        }

        private val sharedThread: CoroutineDispatcher by lazy {
            Executors.newSingleThreadExecutor { task -> Thread(task, "pdf").apply { isDaemon = true } }
                .asCoroutineDispatcher()
        }
    }
}
