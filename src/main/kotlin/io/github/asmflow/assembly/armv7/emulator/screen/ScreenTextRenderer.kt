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
) : ScreenTextRenderer {
    private val cache = HashMap<String, ScreenImage>()

    override fun render(text: String): ScreenImage = cache.getOrPut(text) { renderNew(text) }

    override fun clear() {
        cache.clear()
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
}
