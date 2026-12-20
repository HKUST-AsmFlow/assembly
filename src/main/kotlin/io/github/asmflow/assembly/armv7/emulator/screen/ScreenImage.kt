package io.github.asmflow.assembly.armv7.emulator.screen

class ScreenImage(
    val width: Int,
    val height: Int,
    // row-major ARGB pixels
    val pixels: IntArray,
) {
    init {
        require(width > 0 && height > 0) { "Screen image dimensions must be positive" }
        require(pixels.size == width * height) { "Pixel buffer does not match image dimensions" }
    }
}
