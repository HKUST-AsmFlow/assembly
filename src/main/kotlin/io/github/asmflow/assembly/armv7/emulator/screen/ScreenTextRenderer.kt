package io.github.asmflow.assembly.armv7.emulator.screen

import com.intellij.ui.JBColor
import com.intellij.util.ui.ImageUtil
import java.awt.Font
import java.awt.image.BufferedImage

interface ScreenTextRenderer {
    fun render(text: String): ScreenImage

    fun clear() {}
}

class AwtScreenTextRenderer(
    private val font: Font = Font(Font.SANS_SERIF, Font.PLAIN, 16),
    private val maxCacheEntries: Int = DEFAULT_MAX_CACHE_ENTRIES,
    private val maxCachePixels: Long = DEFAULT_MAX_CACHE_PIXELS,
) : ScreenTextRenderer {
    private val cache = LinkedHashMap<String, ScreenImage>(16, 0.75f, true)
    private var cachedPixels = 0L

    internal val cachedEntryCount: Int
        get() = cache.size

    override fun render(text: String): ScreenImage {
        cache[text]?.let { return it }

        val image = renderNew(text)
        cacheImage(text, image)
        return image
    }

    private fun cacheImage(text: String, image: ScreenImage) {
        val pixels = image.width.toLong() * image.height
        if (maxCacheEntries <= 0 || pixels > maxCachePixels) return

        cache[text] = image
        cachedPixels += pixels

        val iterator = cache.entries.iterator()
        while (iterator.hasNext() && (cache.size > maxCacheEntries || cachedPixels > maxCachePixels)) {
            val eldest = iterator.next()
            cachedPixels -= eldest.value.width.toLong() * eldest.value.height
            iterator.remove()
        }
    }

    override fun clear() {
        cache.clear()
        cachedPixels = 0L
    }

    private fun renderNew(text: String): ScreenImage {
        val probe = ImageUtil.createImage(1, 1, BufferedImage.TYPE_INT_ARGB)
        val probeGraphics = probe.createGraphics()
        val metrics = probeGraphics.getFontMetrics(font)
        probeGraphics.dispose()

        val width = maxOf(1, metrics.stringWidth(text))
        val height = maxOf(1, metrics.height)
        val image = ImageUtil.createImage(width, height, BufferedImage.TYPE_INT_ARGB)
        val graphics = image.createGraphics()
        try {
            graphics.color = JBColor.WHITE
            graphics.font = font
            graphics.drawString(text, 0, metrics.ascent)
        } finally {
            graphics.dispose()
        }

        val pixels = IntArray(width * height)
        image.getRGB(0, 0, width, height, pixels, 0, width)
        return ScreenImage(width, height, pixels)
    }

    private companion object {
        const val DEFAULT_MAX_CACHE_ENTRIES = 64
        const val DEFAULT_MAX_CACHE_PIXELS = 4_000_000L
    }
}