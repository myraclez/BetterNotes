package me.myraclez.betternotes.editor

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

private const val MAX_EDGE_PIXELS = 2048

// Bound work in the paper-pattern renderer as well as the size of its output bitmap.
private const val MAX_PAGE_POINTS = 14_400f

internal fun pagePngWidth(
    width: Float,
    height: Float,
): Int {
    require(width > 0 && width <= MAX_PAGE_POINTS && height > 0 && height <= MAX_PAGE_POINTS) { "Invalid page size" }
    val pixels = (MAX_EDGE_PIXELS.toDouble() * width / maxOf(width, height)).toInt()
    require(pixels > 0 && (pixels / width).isFinite() && pixels.toDouble() * height / width >= 1.0) {
        "Page proportions exceed the PNG renderer's limits"
    }
    return pixels
}

/** Publishes a PNG only after encoding succeeds. Call on the background lane. */
internal suspend fun writePagePng(
    destination: File,
    encode: (OutputStream) -> Boolean,
) {
    currentCoroutineContext().ensureActive()
    val target = destination.absoluteFile.toPath()
    val temp = Files.createTempFile(target.parent, "page-", ".png.tmp")
    try {
        Files.newOutputStream(temp).buffered().use { output ->
            if (!encode(output)) throw IOException("Could not encode the page PNG")
        }
        currentCoroutineContext().ensureActive()
        Files.move(temp, target, ATOMIC_MOVE, REPLACE_EXISTING)
    } finally {
        Files.deleteIfExists(temp)
    }
}
