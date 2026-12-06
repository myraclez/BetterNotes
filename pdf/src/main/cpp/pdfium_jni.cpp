// JNI calls for me.myraclez.betternotes.pdf.PdfiumNative (decision 0012).
// PDFium is not thread-safe: every function here is called from the one PDF thread in Kotlin, never in parallel.
// Handles cross the boundary as jlong; 0 means "none". Native failures return 0 or false.
// The export writer also propagates exceptions from its Java output stream.

#include <android/bitmap.h>
#include <jni.h>

#include <algorithm>
#include <cmath>
#include <cstdint>
#include <string>
#include <vector>

#include "fpdf_doc.h"
#include "fpdf_edit.h"
#include "fpdf_ppo.h"
#include "fpdf_save.h"
#include "fpdf_text.h"
#include "fpdfview.h"

namespace {

FPDF_DOCUMENT toDocument(jlong handle) { return reinterpret_cast<FPDF_DOCUMENT>(static_cast<intptr_t>(handle)); }
FPDF_PAGE toPage(jlong handle) { return reinterpret_cast<FPDF_PAGE>(static_cast<intptr_t>(handle)); }
jlong toHandle(void* pointer) { return static_cast<jlong>(reinterpret_cast<intptr_t>(pointer)); }

constexpr jsize EXPORT_BUFFER_SIZE = 32 * 1024;

struct StreamWriter : FPDF_FILEWRITE {
    JNIEnv* env;
    jobject stream;
    jbyteArray buffer;
    jmethodID write;
};

int writeBlock(FPDF_FILEWRITE* self, const void* data, unsigned long size) {
    const auto& writer = *static_cast<StreamWriter*>(self);
    if (writer.env->ExceptionCheck()) return 0;
    const auto* bytes = static_cast<const jbyte*>(data);
    while (size > 0) {
        const auto count = static_cast<jsize>(std::min(size, static_cast<unsigned long>(EXPORT_BUFFER_SIZE)));
        writer.env->SetByteArrayRegion(writer.buffer, 0, count, bytes);
        if (writer.env->ExceptionCheck()) return 0;
        writer.env->CallVoidMethod(writer.stream, writer.write, writer.buffer, 0, count);
        if (writer.env->ExceptionCheck()) return 0;
        bytes += count;
        size -= count;
    }
    return 1;
}

// Error codes beyond FPDF_ERR_*, for failures in this file.
constexpr jint ERROR_BITMAP = 100;

jint lastError = FPDF_ERR_SUCCESS;



// Links and outline (M2-T8).
constexpr float COORDINATE_SCALE = 64.0f;
constexpr int MAX_TEXT_CHARACTERS = 1000000;
constexpr size_t MAX_LINKS = 500;
constexpr size_t MAX_OUTLINE = 2000;
constexpr int MAX_OUTLINE_DEPTH = 16;

std::string uriOf(FPDF_DOCUMENT document, FPDF_ACTION action) {
    const unsigned long length = FPDFAction_GetURIPath(document, action, nullptr, 0);
    if (length <= 1) return {};
    std::string uri(length, '\0');
    FPDFAction_GetURIPath(document, action, uri.data(), length);
    uri.resize(length - 1);  // Drop the terminating NUL.
    return uri;
}

int destinationPage(FPDF_DOCUMENT document, FPDF_BOOKMARK bookmark) {
    FPDF_DEST dest = FPDFBookmark_GetDest(document, bookmark);
    if (dest == nullptr) {
        FPDF_ACTION action = FPDFBookmark_GetAction(bookmark);
        if (action != nullptr && FPDFAction_GetType(action) == PDFACTION_GOTO) dest = FPDFAction_GetDest(document, action);
    }
    return dest != nullptr ? FPDFDest_GetDestPageIndex(document, dest) : -1;
}

std::u16string titleOf(FPDF_BOOKMARK bookmark) {
    // The title comes as UTF-16LE bytes with a 2-byte terminator; Android is little-endian, so char16_t fits.
    const unsigned long bytes = FPDFBookmark_GetTitle(bookmark, nullptr, 0);
    if (bytes <= 2) return {};
    std::u16string title(bytes / 2, u'\0');
    FPDFBookmark_GetTitle(bookmark, title.data(), bytes);
    title.resize(bytes / 2 - 1);
    return title;
}

void walkOutline(FPDF_DOCUMENT document, FPDF_BOOKMARK bookmark, int depth, std::vector<jint>& values,
                 std::vector<std::u16string>& titles) {
    for (; bookmark != nullptr && titles.size() < MAX_OUTLINE; bookmark = FPDFBookmark_GetNextSibling(document, bookmark)) {
        values.push_back(depth);
        values.push_back(destinationPage(document, bookmark));
        titles.push_back(titleOf(bookmark));
        if (depth + 1 < MAX_OUTLINE_DEPTH) {
            walkOutline(document, FPDFBookmark_GetFirstChild(document, bookmark), depth + 1, values, titles);
        }
    }
}

jobjectArray stringArray(JNIEnv* env, size_t size) {
    jclass stringClass = env->FindClass("java/lang/String");
    jobjectArray array = env->NewObjectArray(static_cast<jsize>(size), stringClass, nullptr);
    env->DeleteLocalRef(stringClass);
    return array;
}

jobjectArray pair(JNIEnv* env, jobject first, jobject second) {
    jclass objectClass = env->FindClass("java/lang/Object");
    jobjectArray result = env->NewObjectArray(2, objectClass, nullptr);
    env->DeleteLocalRef(objectClass);
    env->SetObjectArrayElement(result, 0, first);
    env->SetObjectArrayElement(result, 1, second);
    return result;
}

}  // namespace

extern "C" {

JNIEXPORT void JNICALL Java_me_myraclez_betternotes_pdf_PdfiumNative_nativeInit(JNIEnv*, jobject) {
    FPDF_LIBRARY_CONFIG config{};
    config.version = 2;
    FPDF_InitLibraryWithConfig(&config);
}

JNIEXPORT jint JNICALL Java_me_myraclez_betternotes_pdf_PdfiumNative_nativeLastError(JNIEnv*, jobject) {
    return lastError;
}

JNIEXPORT jlong JNICALL Java_me_myraclez_betternotes_pdf_PdfiumNative_nativeOpen(
        JNIEnv* env, jobject, jstring path, jstring password) {
    const char* pathChars = env->GetStringUTFChars(path, nullptr);
    const char* passwordChars = password != nullptr ? env->GetStringUTFChars(password, nullptr) : nullptr;
    FPDF_DOCUMENT document = FPDF_LoadDocument(pathChars, passwordChars);
    lastError = document != nullptr ? FPDF_ERR_SUCCESS : static_cast<jint>(FPDF_GetLastError());
    if (passwordChars != nullptr) env->ReleaseStringUTFChars(password, passwordChars);
    env->ReleaseStringUTFChars(path, pathChars);
    return toHandle(document);
}

JNIEXPORT void JNICALL Java_me_myraclez_betternotes_pdf_PdfiumNative_nativeClose(JNIEnv*, jobject, jlong document) {
    if (document != 0) FPDF_CloseDocument(toDocument(document));
}

JNIEXPORT jlong JNICALL Java_me_myraclez_betternotes_pdf_PdfiumNative_nativeCreateDocument(JNIEnv*, jobject) {
    return toHandle(FPDF_CreateNewDocument());
}

JNIEXPORT jboolean JNICALL Java_me_myraclez_betternotes_pdf_PdfiumNative_nativeAddBlankPage(
        JNIEnv*, jobject, jlong document, jint index, jfloat width, jfloat height) {
    FPDF_PAGE page = FPDFPage_New(toDocument(document), index, width, height);
    if (page == nullptr) return JNI_FALSE;
    FPDF_ClosePage(page);
    return JNI_TRUE;
}

JNIEXPORT jboolean JNICALL Java_me_myraclez_betternotes_pdf_PdfiumNative_nativeImportPages(
        JNIEnv* env, jobject, jlong document, jlong source, jintArray indices, jint index) {
    const jsize count = env->GetArrayLength(indices);
    std::vector<jint> pages(count);
    env->GetIntArrayRegion(indices, 0, count, pages.data());
    if (env->ExceptionCheck()) return JNI_FALSE;
    return FPDF_ImportPagesByIndex(toDocument(document), toDocument(source), pages.data(), count, index);
}

JNIEXPORT jboolean JNICALL Java_me_myraclez_betternotes_pdf_PdfiumNative_nativeSaveDocument(
        JNIEnv* env, jobject, jlong document, jobject stream) {
    jclass streamClass = env->GetObjectClass(stream);
    jmethodID write = env->GetMethodID(streamClass, "write", "([BII)V");
    if (write == nullptr) return JNI_FALSE;
    jbyteArray buffer = env->NewByteArray(EXPORT_BUFFER_SIZE);
    if (buffer == nullptr) return JNI_FALSE;
    StreamWriter writer{{1, writeBlock}, env, stream, buffer, write};
    return FPDF_SaveAsCopy(toDocument(document), &writer, FPDF_NO_INCREMENTAL);
}

JNIEXPORT jint JNICALL Java_me_myraclez_betternotes_pdf_PdfiumNative_nativePageCount(JNIEnv*, jobject, jlong document) {
    return FPDF_GetPageCount(toDocument(document));
}

JNIEXPORT jboolean JNICALL Java_me_myraclez_betternotes_pdf_PdfiumNative_nativeIsEncrypted(
        JNIEnv*, jobject, jlong document) {
    return FPDF_GetSecurityHandlerRevision(toDocument(document)) >= 0;
}

JNIEXPORT jstring JNICALL Java_me_myraclez_betternotes_pdf_PdfiumNative_nativePageText(
        JNIEnv* env, jobject, jlong page) {
    FPDF_TEXTPAGE textPage = FPDFText_LoadPage(toPage(page));
    if (textPage == nullptr) return nullptr;
    // Bound the JNI buffer and the amount indexed for an unusually dense page.
    const int count = std::min(FPDFText_CountChars(textPage), MAX_TEXT_CHARACTERS);
    if (count < 0) {
        FPDFText_ClosePage(textPage);
        return nullptr;
    }
    std::vector<jchar> text(count + 1);
    const int written = count == 0 ? 1 : FPDFText_GetText(textPage, 0, count, text.data());
    FPDFText_ClosePage(textPage);
    return written > 0 ? env->NewString(text.data(), written - 1) : nullptr;
}

JNIEXPORT jlong JNICALL Java_me_myraclez_betternotes_pdf_PdfiumNative_nativeOpenTextPage(
        JNIEnv*, jobject, jlong page) {
    return toHandle(FPDFText_LoadPage(toPage(page)));
}

JNIEXPORT void JNICALL Java_me_myraclez_betternotes_pdf_PdfiumNative_nativeCloseTextPage(
        JNIEnv*, jobject, jlong textPage) {
    FPDFText_ClosePage(reinterpret_cast<FPDF_TEXTPAGE>(static_cast<intptr_t>(textPage)));
}

JNIEXPORT jintArray JNICALL Java_me_myraclez_betternotes_pdf_PdfiumNative_nativeTextCodePoints(
        JNIEnv* env, jobject, jlong handle) {
    auto textPage = reinterpret_cast<FPDF_TEXTPAGE>(static_cast<intptr_t>(handle));
    const int count = std::clamp(FPDFText_CountChars(textPage), 0, MAX_TEXT_CHARACTERS);
    std::vector<jint> points(count);
    for (int index = 0; index < count; ++index) {
        const unsigned int point = FPDFText_GetUnicode(textPage, index);
        // Keep a slot for unmapped glyphs; the rectangle API counts them too.
        points[index] = point > 0 && point <= 0x10FFFF && !(point >= 0xD800 && point <= 0xDFFF)
                        ? static_cast<jint>(point) : ' ';
    }
    jintArray array = env->NewIntArray(count);
    if (array != nullptr && count > 0) env->SetIntArrayRegion(array, 0, count, points.data());
    return array;
}

JNIEXPORT jfloatArray JNICALL Java_me_myraclez_betternotes_pdf_PdfiumNative_nativeTextRectangles(
        JNIEnv* env, jobject, jlong page, jlong handle, jintArray ranges, jfloat width, jfloat height) {
    // Map the PDF coordinates the same way as links, including crop and intrinsic rotation.
    constexpr float MAX_SIZE = 1000000.0f;
    constexpr size_t MAX_RECTANGLES = 512;
    if (!std::isfinite(width) || !std::isfinite(height) || width <= 0 || height <= 0 ||
            width > MAX_SIZE || height > MAX_SIZE) return env->NewFloatArray(0);
    const int sizeX = std::max(1, static_cast<int>(width * COORDINATE_SCALE));
    const int sizeY = std::max(1, static_cast<int>(height * COORDINATE_SCALE));
    auto textPage = reinterpret_cast<FPDF_TEXTPAGE>(static_cast<intptr_t>(handle));
    std::vector<jint> spans(env->GetArrayLength(ranges));
    env->GetIntArrayRegion(ranges, 0, static_cast<jsize>(spans.size()), spans.data());
    std::vector<jfloat> values;
    for (size_t span = 0; span + 1 < spans.size() && values.size() / 4 < MAX_RECTANGLES; span += 2) {
        const int count = FPDFText_CountRects(textPage, spans[span], spans[span + 1]);
        for (int index = 0; index < count && values.size() / 4 < MAX_RECTANGLES; ++index) {
            double left, top, right, bottom;
            if (!FPDFText_GetRect(textPage, index, &left, &top, &right, &bottom)) continue;
            if (!std::isfinite(left) || !std::isfinite(top) || !std::isfinite(right) || !std::isfinite(bottom)) continue;
            int x1, y1, x2, y2;
            if (!FPDF_PageToDevice(toPage(page), 0, 0, sizeX, sizeY, 0, left, top, &x1, &y1) ||
                !FPDF_PageToDevice(toPage(page), 0, 0, sizeX, sizeY, 0, right, bottom, &x2, &y2)) continue;
            const float xMin = std::clamp(std::min(x1, x2) / COORDINATE_SCALE, 0.0f, width);
            const float yMin = std::clamp(std::min(y1, y2) / COORDINATE_SCALE, 0.0f, height);
            const float xMax = std::clamp(std::max(x1, x2) / COORDINATE_SCALE, 0.0f, width);
            const float yMax = std::clamp(std::max(y1, y2) / COORDINATE_SCALE, 0.0f, height);
            if (xMax > xMin && yMax > yMin) values.insert(values.end(), {xMin, yMin, xMax, yMax});
        }
    }
    const jsize count = static_cast<jsize>(values.size());
    jfloatArray array = env->NewFloatArray(count);
    if (array != nullptr && count > 0) env->SetFloatArrayRegion(array, 0, count, values.data());
    return array;
}

// Size as shown (crop box with /Rotate applied), in points, written to out[0] and out[1].
JNIEXPORT jboolean JNICALL Java_me_myraclez_betternotes_pdf_PdfiumNative_nativePageSize(
        JNIEnv* env, jobject, jlong document, jint index, jfloatArray out) {
    FS_SIZEF size{};
    if (!FPDF_GetPageSizeByIndexF(toDocument(document), index, &size)) return JNI_FALSE;
    const jfloat values[2] = {size.width, size.height};
    env->SetFloatArrayRegion(out, 0, 2, values);
    return JNI_TRUE;
}

JNIEXPORT jlong JNICALL Java_me_myraclez_betternotes_pdf_PdfiumNative_nativeOpenPage(
        JNIEnv*, jobject, jlong document, jint index) {
    FPDF_PAGE page = FPDF_LoadPage(toDocument(document), index);
    lastError = page != nullptr ? FPDF_ERR_SUCCESS : static_cast<jint>(FPDF_GetLastError());
    return toHandle(page);
}

JNIEXPORT void JNICALL Java_me_myraclez_betternotes_pdf_PdfiumNative_nativeClosePage(JNIEnv*, jobject, jlong page) {
    if (page != 0) FPDF_ClosePage(toPage(page));
}

// Draws the page onto an ARGB_8888 bitmap filled white: page point (x, y) lands on pixel
// ((x - left) * scale, (y - top) * scale). Annotations of the PDF are drawn too.
JNIEXPORT jboolean JNICALL Java_me_myraclez_betternotes_pdf_PdfiumNative_nativeRender(
        JNIEnv* env, jobject, jlong page, jobject bitmap, jfloat left, jfloat top, jfloat scale) {
    AndroidBitmapInfo info{};
    if (AndroidBitmap_getInfo(env, bitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS ||
        info.format != ANDROID_BITMAP_FORMAT_RGBA_8888) {
        lastError = ERROR_BITMAP;
        return JNI_FALSE;
    }
    void* pixels = nullptr;
    if (AndroidBitmap_lockPixels(env, bitmap, &pixels) != ANDROID_BITMAP_RESULT_SUCCESS) {
        lastError = ERROR_BITMAP;
        return JNI_FALSE;
    }
    const int width = static_cast<int>(info.width);
    const int height = static_cast<int>(info.height);
    FPDF_BITMAP target = FPDFBitmap_CreateEx(width, height, FPDFBitmap_BGRA, pixels, static_cast<int>(info.stride));
    bool drawn = false;
    if (target != nullptr) {
        FPDFBitmap_FillRect(target, 0, 0, width, height, 0xFFFFFFFF);
        const FS_MATRIX matrix{scale, 0, 0, scale, -left * scale, -top * scale};
        const FS_RECTF clip{0, 0, static_cast<float>(width), static_cast<float>(height)};
        // Android keeps ARGB_8888 as R, G, B, A bytes; REVERSE_BYTE_ORDER makes PDFium write that order.
        FPDF_RenderPageBitmapWithMatrix(target, toPage(page), &matrix, &clip, FPDF_ANNOT | FPDF_REVERSE_BYTE_ORDER);
        FPDFBitmap_Destroy(target);
        drawn = true;
    }
    AndroidBitmap_unlockPixels(env, bitmap);
    lastError = drawn ? FPDF_ERR_SUCCESS : ERROR_BITMAP;
    return drawn ? JNI_TRUE : JNI_FALSE;
}



// Links on a page (M2-T8), in points as shown: the page's displayed size is width × height, top-left origin,
// rotation applied, like nativeRender. Returns {float[5 * n] (left, top, right, bottom, target page or -1),
// String[n] (web address, or null for page links)}, or null if the page has none. Other kinds (launch a program,
// another file, JavaScript) are left out on purpose.
JNIEXPORT jobjectArray JNICALL Java_me_myraclez_betternotes_pdf_PdfiumNative_nativeLinks(
        JNIEnv* env, jobject, jlong document, jlong page, jfloat width, jfloat height) {
    FPDF_DOCUMENT doc = toDocument(document);
    FPDF_PAGE pdfPage = toPage(page);
    // FPDF_PageToDevice works in whole pixels: map onto a 64× larger area and divide, for 1/64 point precision.
    const int sizeX = static_cast<int>(width * COORDINATE_SCALE);
    const int sizeY = static_cast<int>(height * COORDINATE_SCALE);
    std::vector<jfloat> values;
    std::vector<std::string> uris;
    int position = 0;
    FPDF_LINK link = nullptr;
    while (uris.size() < MAX_LINKS && FPDFLink_Enumerate(pdfPage, &position, &link)) {
        FS_RECTF rect{};
        if (!FPDFLink_GetAnnotRect(link, &rect)) continue;
        int target = -1;
        std::string uri;
        FPDF_DEST dest = FPDFLink_GetDest(doc, link);
        if (dest == nullptr) {
            FPDF_ACTION action = FPDFLink_GetAction(link);
            const unsigned long type = action != nullptr ? FPDFAction_GetType(action) : PDFACTION_UNSUPPORTED;
            if (type == PDFACTION_GOTO) dest = FPDFAction_GetDest(doc, action);
            if (type == PDFACTION_URI) uri = uriOf(doc, action);
        }
        if (dest != nullptr) target = FPDFDest_GetDestPageIndex(doc, dest);
        if (target < 0 && uri.empty()) continue;
        int x1 = 0, y1 = 0, x2 = 0, y2 = 0;
        if (!FPDF_PageToDevice(pdfPage, 0, 0, sizeX, sizeY, 0, rect.left, rect.top, &x1, &y1) ||
            !FPDF_PageToDevice(pdfPage, 0, 0, sizeX, sizeY, 0, rect.right, rect.bottom, &x2, &y2)) {
            continue;
        }
        values.push_back(static_cast<jfloat>(std::min(x1, x2)) / COORDINATE_SCALE);
        values.push_back(static_cast<jfloat>(std::min(y1, y2)) / COORDINATE_SCALE);
        values.push_back(static_cast<jfloat>(std::max(x1, x2)) / COORDINATE_SCALE);
        values.push_back(static_cast<jfloat>(std::max(y1, y2)) / COORDINATE_SCALE);
        values.push_back(static_cast<jfloat>(target));
        uris.push_back(uri);
    }
    if (uris.empty()) return nullptr;
    jfloatArray rects = env->NewFloatArray(static_cast<jsize>(values.size()));
    env->SetFloatArrayRegion(rects, 0, static_cast<jsize>(values.size()), values.data());
    jobjectArray addresses = stringArray(env, uris.size());
    for (size_t i = 0; i < uris.size(); i++) {
        if (uris[i].empty()) continue;
        jstring address = env->NewStringUTF(uris[i].c_str());
        env->SetObjectArrayElement(addresses, static_cast<jsize>(i), address);
        env->DeleteLocalRef(address);
    }
    return pair(env, rects, addresses);
}

// The PDF's outline (bookmarks), depth first. Returns {int[2 * n] (depth from 0, target page or -1),
// String[n] (titles)}, or null if there is none. Capped, because a damaged outline can loop.
JNIEXPORT jobjectArray JNICALL Java_me_myraclez_betternotes_pdf_PdfiumNative_nativeOutline(
        JNIEnv* env, jobject, jlong document) {
    FPDF_DOCUMENT doc = toDocument(document);
    std::vector<jint> values;
    std::vector<std::u16string> titles;
    walkOutline(doc, FPDFBookmark_GetFirstChild(doc, nullptr), 0, values, titles);
    if (titles.empty()) return nullptr;
    jintArray entries = env->NewIntArray(static_cast<jsize>(values.size()));
    env->SetIntArrayRegion(entries, 0, static_cast<jsize>(values.size()), values.data());
    jobjectArray names = stringArray(env, titles.size());
    for (size_t i = 0; i < titles.size(); i++) {
        jstring title = env->NewString(reinterpret_cast<const jchar*>(titles[i].data()), static_cast<jsize>(titles[i].size()));
        env->SetObjectArrayElement(names, static_cast<jsize>(i), title);
        env->DeleteLocalRef(title);
    }
    return pair(env, entries, names);
}

}  // extern "C"
