package io.github.asmflow.assembly.armv7.toolWindows.screen

import com.intellij.ui.JBColor
import com.intellij.util.ui.JBUI
import io.github.asmflow.assembly.armv7.emulator.screen.ScreenFrame
import io.github.asmflow.assembly.armv7.emulator.screen.ScreenSpec
import java.awt.BorderLayout
import java.awt.Dimension
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import javax.swing.JComponent
import javax.swing.JPanel
import kotlin.math.roundToInt

class ARMv7ScreenToolWindow {
    private val canvas = ScreenCanvas()
    private val panel = JPanel(BorderLayout()).apply {
        add(canvas, BorderLayout.CENTER)
        border = JBUI.Borders.empty(5, 10)
    }

    fun getContent(): JPanel = panel

    fun updateFrame(frame: ScreenFrame) {
        canvas.setFrame(frame)
    }
}

private class ScreenCanvas : JComponent() {
    private val spec = ScreenSpec()
    private var image: BufferedImage? = null

    init {
        preferredSize = Dimension(spec.width, spec.height)
        minimumSize = Dimension(spec.width / 2, spec.height / 2)
        isOpaque = true
        background = JBColor.BLACK
    }

    /**
     * Uses plain [BufferedImage], not `ImageUtil.createImage`: that one is HiDPI-scaled, so on a
     * 2x display it is twice the frame size and the frame fills only its top-left quarter.
     * [paintComponent] does the scaling instead.
     */
    @Suppress("UndesirableClassUsage")
    fun setFrame(frame: ScreenFrame) {
        val newImage = BufferedImage(frame.width, frame.height, BufferedImage.TYPE_INT_ARGB)
        newImage.setRGB(0, 0, frame.width, frame.height, frame.rawPixels, 0, frame.width)
        image = newImage
        repaint()
    }

    override fun paintComponent(graphics: Graphics) {
        super.paintComponent(graphics)
        val currentImage = image ?: return
        if (width <= 0 || height <= 0) return

        val scale = minOf(width.toDouble() / currentImage.width, height.toDouble() / currentImage.height)
        val drawWidth = maxOf(1, (currentImage.width * scale).roundToInt())
        val drawHeight = maxOf(1, (currentImage.height * scale).roundToInt())
        val x = (width - drawWidth) / 2
        val y = (height - drawHeight) / 2

        val g2 = graphics.create() as Graphics2D
        try {
            g2.setRenderingHint(
                RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR,
            )
            g2.drawImage(currentImage, x, y, drawWidth, drawHeight, null)
        } finally {
            g2.dispose()
        }
    }
}
