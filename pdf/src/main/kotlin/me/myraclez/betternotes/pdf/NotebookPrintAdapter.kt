package me.myraclez.betternotes.pdf

import android.content.Context
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import java.io.OutputStream

/**
 * Uses notebook PDF export for the system print dialog. [writeDispatcher] runs work off the main thread.
 * [exportPdf] takes the printer attributes and zero-based, inclusive ranges within the export selection.
 * It writes those pages in order to the supplied stream, which the adapter owns.
 */
class NotebookPrintAdapter(
    context: Context,
    documentName: String,
    private val pageCount: Int,
    writeDispatcher: CoroutineDispatcher,
    private val exportPdf: suspend (PrintAttributes, List<IntRange>, OutputStream) -> Unit,
) : PrintDocumentAdapter() {
    private val documentInfo =
        PrintDocumentInfo
            .Builder(documentName)
            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
            .setPageCount(pageCount.also { require(it > 0) })
            .build()
    private val writeFailureMessage = context.getText(R.string.print_write_failed)
    private val writeScope = CoroutineScope(Job() + writeDispatcher)
    private var printAttributes: PrintAttributes? = null

    override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes,
        cancellationSignal: CancellationSignal,
        callback: LayoutResultCallback,
        extras: Bundle?,
    ) {
        val changed = updateLayout(newAttributes, cancellationSignal)
        if (changed == null) {
            callback.onLayoutCancelled()
        } else {
            callback.onLayoutFinished(documentInfo, changed)
        }
    }

    internal fun updateLayout(
        attributes: PrintAttributes,
        signal: CancellationSignal,
    ): Boolean? {
        if (signal.isCanceled) return null
        val changed = printAttributes != attributes
        printAttributes = attributes
        return changed
    }

    override fun onWrite(
        pages: Array<PageRange>,
        destination: ParcelFileDescriptor,
        cancellationSignal: CancellationSignal,
        callback: WriteResultCallback,
    ) = writePages(pages, destination, cancellationSignal) { result ->
        result.fold(
            onSuccess = { written ->
                callback.onWriteFinished(written.map { PageRange(it.first, it.last) }.toTypedArray())
            },
            onFailure = { failure ->
                if (failure is CancellationException) {
                    callback.onWriteCancelled()
                } else {
                    callback.onWriteFailed(writeFailureMessage)
                }
            },
        )
    }

    // Exceptions from the supplied PDF writer must complete the Android callback as a write failure.
    @Suppress("TooGenericExceptionCaught")
    @OptIn(DelicateCoroutinesApi::class)
    internal fun writePages(
        pages: Array<PageRange>,
        destination: ParcelFileDescriptor,
        signal: CancellationSignal,
        complete: (Result<List<IntRange>>) -> Unit,
    ) {
        val attributes = printAttributes
        // Even a write cancelled before dispatch has to close the spooler's file descriptor.
        writeScope.launch(start = CoroutineStart.ATOMIC) {
            val result =
                try {
                    val written =
                        ParcelFileDescriptor.AutoCloseOutputStream(destination).use { output ->
                            val write = coroutineContext.job
                            signal.setOnCancelListener { write.cancel() }
                            ensureActive()
                            val ranges =
                                pages.mapNotNull { range ->
                                    if (range.start < pageCount) range.start..minOf(range.end, pageCount - 1) else null
                                }
                            check(ranges.isNotEmpty())
                            exportPdf(checkNotNull(attributes), ranges, output)
                            ranges
                        }
                    Result.success(written)
                } catch (failure: Exception) {
                    Result.failure(failure)
                } finally {
                    signal.setOnCancelListener(null)
                }
            complete(if (signal.isCanceled || !isActive) Result.failure(CancellationException()) else result)
        }
    }

    override fun onFinish() {
        writeScope.cancel()
    }
}
