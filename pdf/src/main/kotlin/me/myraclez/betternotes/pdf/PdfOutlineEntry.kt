package me.myraclez.betternotes.pdf

/** One outline entry. `pageIndex` is null when it points nowhere in this PDF. */
data class PdfOutlineEntry(val title: String, val depth: Int, val pageIndex: Int?)
