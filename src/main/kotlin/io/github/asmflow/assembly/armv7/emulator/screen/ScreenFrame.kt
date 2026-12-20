package io.github.asmflow.assembly.armv7.emulator.screen

class ScreenFrame(
    val generation: Long,
    val width: Int,
    val height: Int,
    // row-major ARGB pixels
    val pixels: IntArray,
) {
    init {
        require(pixels.size == width * height)
    }

    companion object {
        fun empty(spec: ScreenSpec, generation: Long): ScreenFrame =
            ScreenFrame(
                generation,
                spec.width,
                spec.height,
                IntArray(spec.width * spec.height) { 0xFF000000.toInt() }
            )
    }
}
