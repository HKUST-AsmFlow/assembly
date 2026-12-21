package io.github.asmflow.assembly.armv7.emulator.screen

class ScreenImage internal constructor(
    val width: Int,
    val height: Int,
    // row-major ARGB pixels, owned by this immutable image
    internal val rawPixels: IntArray,
) {
    init {
        require(width > 0 && height > 0) { "Screen image dimensions must be positive" }
        require(rawPixels.size == width * height) { "Pixel buffer does not match image dimensions" }
    }

    /**
     * Returns a defensive copy of the ARGB pixels for read-only consumers.
     */
    val pixels: IntArray
        get() = rawPixels.copyOf()
}
