package me.myraclez.betternotes.pdf

import java.io.File

interface PdfPageExporter {
    /**
     * Writes the pages in order to a local file, replacing the destination only after a complete save.
     * The destination's parent must already exist. Source files are read-only.
     * [passwordFor] is called on the PDF thread for each source opened and its result is never stored.
     */
    suspend fun exportPages(
        pages: List<PdfExportPage>,
        destination: File,
        passwordFor: (File) -> String? = { null },
    )
}

sealed interface PdfExportPage {
    /** A white page sized in PDF points (1/72 inch). */
    data class Blank(
        val size: PdfPageSize,
    ) : PdfExportPage {
        init {
            require(size.width.isFinite() && size.width > 0f && size.height.isFinite() && size.height > 0f) {
                "A blank PDF page needs positive, finite dimensions"
            }
        }
    }

    /** A page at its original size, with a zero-based index into [source]. */
    data class Copy(
        val source: File,
        val index: Int,
    ) : PdfExportPage {
        init {
            require(index >= 0) { "A PDF page index must be non-negative" }
        }
    }
}
