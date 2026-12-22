package io.github.asmflow.assembly.armv7.emulator.screen

/**
 * Composes the staged screen scene into a fresh, immutable screen-sized ARGB frame.
 */
class ScreenComposer(private val spec: ScreenSpec = ScreenSpec()) {
    fun scaleToScreen(source: ScreenImage): ScreenImage {
        val width = spec.width
        val height = spec.height
        val destination = IntArray(width * height) { BLACK }

        for (y in 0 until height) {
            val sourceY = (y.toLong() * source.height / height).toInt()
            val sourceRow = sourceY * source.width
            val destinationRow = y * width
            for (x in 0 until width) {
                val sourceX = (x.toLong() * source.width / width).toInt()
                val sourcePixel = source.rawPixels[sourceRow + sourceX]
                destination[destinationRow + x] = blendOverOpaque(destination[destinationRow + x], sourcePixel)
            }
        }

        return ScreenImage(width, height, destination)
    }

    fun compose(
        background: ScreenImage?,
        sprites: List<Sprite>,
        texts: Array<TextSlot?>,
        images: List<ScreenImage>,
        generation: Long,
    ): ScreenFrame {
        val pixels = when {
            background == null -> IntArray(spec.width * spec.height) { BLACK }
            background.width == spec.width && background.height == spec.height -> background.rawPixels.copyOf()
            else -> scaleToScreen(background).rawPixels
        }

        for (sprite in sprites) {
            if (sprite.hidden) continue
            val image = images.getOrNull(sprite.imageHandle) ?: continue
            blit(pixels, image, sprite.x, sprite.y, sprite.flipHorizontally)
        }

        for (slot in texts) {
            if (slot == null) continue
            blit(pixels, slot.image, slot.x, slot.y, flipHorizontally = false)
        }

        return ScreenFrame(generation, spec.width, spec.height, pixels)
    }

    private fun blit(
        destination: IntArray,
        source: ScreenImage,
        x: Int,
        y: Int,
        flipHorizontally: Boolean,
    ) {
        val width = spec.width
        val height = spec.height

        val startX = maxOf(0, -x)
        val endX = minOf(source.width, width - x)
        val startY = maxOf(0, -y)
        val endY = minOf(source.height, height - y)
        if (startX >= endX || startY >= endY) return

        for (sourceY in startY until endY) {
            val sourceRow = sourceY * source.width
            val destinationRow = (y + sourceY) * width + x
            for (sourceX in startX until endX) {
                val sourcePixel = source.rawPixels[
                    sourceRow + if (flipHorizontally) source.width - 1 - sourceX else sourceX
                ]
                if (sourcePixel ushr 24 == 0) continue

                val destinationIndex = destinationRow + sourceX
                destination[destinationIndex] = blendOverOpaque(destination[destinationIndex], sourcePixel)
            }
        }
    }

    /**
     * Source-over blending onto an opaque destination pixel.
     */
    private fun blendOverOpaque(destination: Int, source: Int): Int {
        val alpha = source ushr 24
        if (alpha == 0) return destination
        if (alpha == 255) return source

        val inverse = 255 - alpha
        val red = (((source ushr 16) and 0xFF) * alpha + ((destination ushr 16) and 0xFF) * inverse) / 255
        val green = (((source ushr 8) and 0xFF) * alpha + ((destination ushr 8) and 0xFF) * inverse) / 255
        val blue = ((source and 0xFF) * alpha + (destination and 0xFF) * inverse) / 255
        return (0xFF shl 24) or (red shl 16) or (green shl 8) or blue
    }

    private companion object {
        const val BLACK = 0xFF000000.toInt()
    }
}
