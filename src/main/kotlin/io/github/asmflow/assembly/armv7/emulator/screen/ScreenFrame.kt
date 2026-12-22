package io.github.asmflow.assembly.armv7.emulator.screen

class ScreenFrame internal constructor(
    val generation: Long,
    val width: Int,
    val height: Int,
    // row-major ARGB pixels, owned by this immutable frame
    internal val rawPixels: IntArray,
) {
    init {
        require(rawPixels.size == width * height)
    }

    /**
     * Returns a defensive copy of the ARGB pixels for read-only consumers.
     */
    val pixels: IntArray
        get() = rawPixels.copyOf()

    companion object {
        private const val OPAQUE_BLACK = 0xFF000000.toInt()

        fun empty(spec: ScreenSpec, generation: Long): ScreenFrame =
            ScreenFrame(
                generation,
                spec.width,
                spec.height,
                IntArray(spec.width * spec.height) { OPAQUE_BLACK },
            )
    }
}
