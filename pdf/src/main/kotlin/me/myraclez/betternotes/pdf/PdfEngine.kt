package me.myraclez.betternotes.pdf

import android.graphics.Bitmap
import me.myraclez.betternotes.core.model.Bounds
import java.io.File
import java.io.IOException

/**
 * Opens PDFs (decision 0012). The only way other modules touch PDF files: they never see PDFium or JNI.
 * Every call runs on the engine's own PDF thread, so callers may use any dispatcher except blocking the main thread
 * on a result.
 */
interface PdfEngine {
    /**
     * Opens a PDF. `password` is used only for this call and never stored.
     * @throws PdfException with [PdfException.Reason.PASSWORD] when a password is needed or wrong.
     */
    suspend fun open(file: File, password: String? = null): PdfDocument
}

/** A document opened for persistent search indexing, with no page-size or render state. */
interface PdfTextDocument : AutoCloseable {
    val pageCount: Int

    /** Embedded text in PDFium's reading order. A blank page returns an empty string. */
    suspend fun pageText(pageIndex: Int): String
}

/** An open PDF. Close it when done; rendering after [close] throws [IllegalStateException]. */
interface PdfDocument {
    val pageCount: Int

    /** Size of a page as shown (crop box, rotation applied), in points (1/72 inch, the same as page units). */
    fun pageSize(index: Int): PdfPageSize

    /**
     * Draws part of a page onto `bitmap` (ARGB_8888), filled white first: page point (x, y) lands on pixel
     * ((x - left) * scale, (y - top) * scale). So a tile is `left`/`top` of its corner and the zoom as `scale`.
     */
    suspend fun render(pageIndex: Int, bitmap: Bitmap, left: Float, top: Float, scale: Float)

    /**
     * Links on a page (M2-T8) in points as shown, like [pageSize]: jumps to another page of this PDF and web
     * addresses. Other kinds (start a program, open another file) are left out. Empty for a page without links.
     */
    suspend fun links(pageIndex: Int): List<PdfLink> = emptyList()

    /** Bounds of matched words in page points, with the same origin and rotation as rendering. */
    suspend fun textHighlights(pageIndex: Int, query: String): List<Bounds> = emptyList()

    /** The PDF's outline (bookmarks), flattened depth first; empty if it has none. */
    suspend fun outline(): List<PdfOutlineEntry> = emptyList()

    /** Releases the PDF on the PDF thread after work already queued. Returns at once; safe to call twice. */
    fun close()
}

data class PdfPageSize(val width: Float, val height: Float)

/** A tappable area of a PDF page, in points as shown (top-left origin, rotation applied). */
data class PdfLink(val left: Float, val top: Float, val right: Float, val bottom: Float, val target: Target) {
    fun contains(x: Float, y: Float): Boolean = x in left..right && y in top..bottom

    sealed interface Target {
        /** A page of the same PDF, counted from 0. */
        data class Page(val index: Int) : Target

        /** An address as written in the PDF; callers decide which schemes they open. */
        data class Web(val address: String) : Target
    }
}

/** One outline entry. `pageIndex` is null when it points nowhere in this PDF. */
data class PdfOutlineEntry(val title: String, val depth: Int, val pageIndex: Int?)

class PdfException(val reason: Reason, message: String) : IOException(message) {
    enum class Reason {
        /** The file is missing or cannot be read. */
        FILE,

        /** Not a PDF, or damaged beyond repair. */
        DAMAGED,

        /** A password is needed, or the one given is wrong. */
        PASSWORD,

        /** Protected by a security handler PDFium does not support. */
        UNSUPPORTED,

        /** Anything else, including a failed render. */
        OTHER,
    }

    companion object {
        /** PDFium's FPDF_ERR_* codes, plus 100 for a bitmap the JNI layer could not use. */
        fun reasonFor(code: Int): Reason = when (code) {
            ERR_FILE -> Reason.FILE
            ERR_FORMAT -> Reason.DAMAGED
            ERR_PASSWORD -> Reason.PASSWORD
            ERR_SECURITY -> Reason.UNSUPPORTED
            else -> Reason.OTHER
        }

        private const val ERR_FILE = 2
        private const val ERR_FORMAT = 3
        private const val ERR_PASSWORD = 4
        private const val ERR_SECURITY = 5
    }
}
