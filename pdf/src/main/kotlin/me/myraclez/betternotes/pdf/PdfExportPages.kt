package me.myraclez.betternotes.pdf

import java.io.File

/** Pages to append to an export in the order supplied by the caller. */
sealed interface PdfExportPages {
    /** Zero-based source page indices. Keeping pages from one file together lets PDFium share their resources. */
    data class Original(val file: File, val pageIndices: List<Int>) : PdfExportPages

    /** An empty page with dimensions in PDF points. */
    data class Blank(val size: PdfPageSize) : PdfExportPages
}
