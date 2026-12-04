package me.myraclez.betternotes.settings

import android.content.res.AssetManager
import androidx.annotation.StringRes
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

private const val LICENSE_LINES_PER_BLOCK = 20

internal enum class LicenseComponent(
    @StringRes val title: Int,
    vararg val files: String,
) {
    PDFIUM(R.string.license_pdfium, "pdfium/pdfium.txt"),
    PDFIUM_BINARIES(R.string.license_pdfium_binaries, "pdfium-binaries-LICENSE.txt"),
    ANDROIDX(R.string.license_androidx, "apache-2.0.txt"),
    KOTLIN(R.string.license_kotlin, "apache-2.0.txt"),
    ABSEIL(R.string.license_abseil, "pdfium/abseil.txt"),
    AGG(R.string.license_agg, "pdfium/agg23.txt"),
    CATAPULT(R.string.license_catapult, "pdfium/catapult.txt"),
    CPU_FEATURES(R.string.license_cpu_features, "pdfium/cpu_features.txt"),
    DRAGONBOX(R.string.license_dragonbox, "pdfium/dragonbox-Apache2-LLVM.txt", "pdfium/dragonbox-Boost.txt"),
    FAST_FLOAT(R.string.license_fast_float, "pdfium/fast_float.txt"),
    FREETYPE(R.string.license_freetype, "pdfium/freetype.txt"),
    HARFBUZZ(R.string.license_harfbuzz, "pdfium/harfbuzz.txt"),
    HIGHWAY(R.string.license_highway, "pdfium/highway.txt"),
    ICU(R.string.license_icu, "pdfium/icu.txt"),
    LIBJPEG_TURBO(R.string.license_libjpeg_turbo, "pdfium/libjpeg_turbo.md", "pdfium/libjpeg_turbo.ijg"),
    LIBPNG(R.string.license_libpng, "pdfium/libpng.txt"),
    LIBUNWIND(R.string.license_libunwind, "pdfium/libunwind.txt"),
    LITTLE_CMS(R.string.license_little_cms, "pdfium/lcms.txt"),
    LLVM_LIBC(R.string.license_llvm_libc, "pdfium/llvm-libc.txt"),
    OPENJPEG(R.string.license_openjpeg, "pdfium/libopenjpeg.txt"),
    SIMDUTF(R.string.license_simdutf, "pdfium/simdutf.txt"),
    ZLIB(R.string.license_zlib, "pdfium/zlib.txt"),
}

internal suspend fun LicenseComponent.readText(
    assets: AssetManager,
    dispatcher: CoroutineDispatcher,
): List<String> =
    withContext(dispatcher) {
        val lines =
            buildList {
                files.forEachIndexed { index, file ->
                    if (index > 0) add("")
                    // The original FreeType notice encodes its copyright symbol in Latin-1.
                    val charset =
                        if (this@readText == LicenseComponent.FREETYPE) Charsets.ISO_8859_1 else Charsets.UTF_8
                    assets.open("licenses/$file").bufferedReader(charset).useLines { addAll(it) }
                }
            }
        // Bound each lazy list item's text layout even for the longest notices.
        lines.chunked(LICENSE_LINES_PER_BLOCK) { it.joinToString("\n") }
    }
