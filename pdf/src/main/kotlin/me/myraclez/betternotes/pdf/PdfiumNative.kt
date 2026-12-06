package me.myraclez.betternotes.pdf

import android.graphics.Bitmap
import java.io.OutputStream

/** The raw calls into the JNI layer (`src/main/cpp/pdfium_jni.cpp`). Handles are pointers; 0 means failure. */
internal interface PdfiumCalls {
    fun init()

    fun lastError(): Int

    fun open(
        path: String,
        password: String?,
    ): Long

    fun createDocument(): Long

    fun addBlankPage(
        document: Long,
        index: Int,
        width: Float,
        height: Float,
    ): Boolean

    fun importPages(
        document: Long,
        source: Long,
        indices: IntArray,
        index: Int,
    ): Boolean

    fun saveDocument(
        document: Long,
        stream: OutputStream,
    ): Boolean

    fun close(document: Long)

    fun pageCount(document: Long): Int

    fun isEncrypted(document: Long): Boolean

    fun pageText(page: Long): String?

    fun openTextPage(page: Long): Long

    fun closeTextPage(textPage: Long)

    fun textCodePoints(textPage: Long): IntArray

    fun textRectangles(
        page: Long,
        textPage: Long,
        ranges: IntArray,
        width: Float,
        height: Float,
    ): FloatArray

    fun pageSize(
        document: Long,
        index: Int,
        out: FloatArray,
    ): Boolean

    fun openPage(
        document: Long,
        index: Int,
    ): Long

    fun closePage(page: Long)

    fun render(
        page: Long,
        bitmap: Bitmap,
        left: Float,
        top: Float,
        scale: Float,
    ): Boolean

    fun links(
        document: Long,
        page: Long,
        width: Float,
        height: Float,
    ): RawLinks?

    fun outline(document: Long): RawOutline?
}

/** Links of one page: five values per link (left, top, right, bottom, target page or -1) and its address or null. */
internal class RawLinks(
    val values: FloatArray,
    val addresses: Array<String?>,
)

/** Outline: two values per entry (depth, target page or -1) and its title. */
internal class RawOutline(
    val values: IntArray,
    val titles: Array<String?>,
)

/** Loads the native libraries the first time it is used, never at app start (decision 0012). */
internal object PdfiumNative : PdfiumCalls {
    init {
        System.loadLibrary("pdfium")
        System.loadLibrary("bnpdf")
    }

    override fun init() = nativeInit()

    override fun lastError() = nativeLastError()

    override fun open(
        path: String,
        password: String?,
    ) = nativeOpen(path, password)

    override fun createDocument() = nativeCreateDocument()

    override fun addBlankPage(
        document: Long,
        index: Int,
        width: Float,
        height: Float,
    ) = nativeAddBlankPage(document, index, width, height)

    override fun importPages(
        document: Long,
        source: Long,
        indices: IntArray,
        index: Int,
    ) = nativeImportPages(document, source, indices, index)

    override fun saveDocument(
        document: Long,
        stream: OutputStream,
    ) = nativeSaveDocument(document, stream)

    override fun close(document: Long) = nativeClose(document)

    override fun pageCount(document: Long) = nativePageCount(document)

    override fun isEncrypted(document: Long) = nativeIsEncrypted(document)

    override fun pageText(page: Long) = nativePageText(page)

    override fun openTextPage(page: Long) = nativeOpenTextPage(page)

    override fun closeTextPage(textPage: Long) = nativeCloseTextPage(textPage)

    override fun textCodePoints(textPage: Long) = nativeTextCodePoints(textPage)

    override fun textRectangles(
        page: Long,
        textPage: Long,
        ranges: IntArray,
        width: Float,
        height: Float,
    ) = nativeTextRectangles(page, textPage, ranges, width, height)

    override fun pageSize(
        document: Long,
        index: Int,
        out: FloatArray,
    ) = nativePageSize(document, index, out)

    override fun openPage(
        document: Long,
        index: Int,
    ) = nativeOpenPage(document, index)

    override fun closePage(page: Long) = nativeClosePage(page)

    override fun render(
        page: Long,
        bitmap: Bitmap,
        left: Float,
        top: Float,
        scale: Float,
    ) = nativeRender(page, bitmap, left, top, scale)

    override fun links(
        document: Long,
        page: Long,
        width: Float,
        height: Float,
    ): RawLinks? = nativeLinks(document, page, width, height)?.let { RawLinks(it[0] as FloatArray, strings(it[1])) }

    override fun outline(document: Long): RawOutline? {
        val entries = nativeOutline(document) ?: return null
        return RawOutline(entries[0] as IntArray, strings(entries[1]))
    }

    // The JNI layer builds String[]; checked per element so a wrong type fails here, not later.
    private fun strings(array: Any?): Array<String?> = (array as Array<*>).map { it as String? }.toTypedArray()

    private external fun nativeInit()

    private external fun nativeLastError(): Int

    private external fun nativeOpen(
        path: String,
        password: String?,
    ): Long

    private external fun nativeCreateDocument(): Long

    private external fun nativeAddBlankPage(
        document: Long,
        index: Int,
        width: Float,
        height: Float,
    ): Boolean

    private external fun nativeImportPages(
        document: Long,
        source: Long,
        indices: IntArray,
        index: Int,
    ): Boolean

    private external fun nativeSaveDocument(
        document: Long,
        stream: OutputStream,
    ): Boolean

    private external fun nativeClose(document: Long)

    private external fun nativePageCount(document: Long): Int

    private external fun nativeIsEncrypted(document: Long): Boolean

    private external fun nativePageText(page: Long): String?

    private external fun nativeOpenTextPage(page: Long): Long

    private external fun nativeCloseTextPage(textPage: Long)

    private external fun nativeTextCodePoints(textPage: Long): IntArray

    private external fun nativeTextRectangles(
        page: Long,
        textPage: Long,
        ranges: IntArray,
        width: Float,
        height: Float,
    ): FloatArray

    private external fun nativePageSize(
        document: Long,
        index: Int,
        out: FloatArray,
    ): Boolean

    private external fun nativeOpenPage(
        document: Long,
        index: Int,
    ): Long

    private external fun nativeClosePage(page: Long)

    private external fun nativeRender(
        page: Long,
        bitmap: Bitmap,
        left: Float,
        top: Float,
        scale: Float,
    ): Boolean

    private external fun nativeLinks(
        document: Long,
        page: Long,
        width: Float,
        height: Float,
    ): Array<Any?>?

    private external fun nativeOutline(document: Long): Array<Any?>?
}
