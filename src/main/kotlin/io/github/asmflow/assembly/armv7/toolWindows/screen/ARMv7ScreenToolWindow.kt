package io.github.asmflow.assembly.armv7.toolWindows.screen

import io.github.asmflow.assembly.armv7.emulator.screen.ScreenFrame
import io.github.asmflow.assembly.armv7.emulator.screen.ScreenSpec
import java.awt.Color
import java.awt.Dimension
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import javax.swing.JComponent
import javax.swing.JPanel
import java.awt.BorderLayout
import com.intellij.util.ui.JBUI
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
    private var frame: ScreenFrame? = null
    private var image: BufferedImage? = null

    init {
        preferredSize = Dimension(spec.width, spec.height)
        minimumSize = Dimension(spec.width / 2, spec.height / 2)
        isOpaque = true
        background = Color.BLACK
    }

    fun setFrame(newFrame: ScreenFrame) {
        frame = newFrame
        val newImage = BufferedImage(newFrame.width, newFrame.height, BufferedImage.TYPE_INT_ARGB)
        newImage.setRGB(0, 0, newFrame.width, newFrame.height, newFrame.pixels, 0, newFrame.width)
        image = newImage
        repaint()
    }

    override fun paintComponent(graphics: Graphics) {
        super.paintComponent(graphics)
        val currentFrame = frame ?: return
        val currentImage = image ?: return
        if (width <= 0 || height <= 0) return

        val scale = minOf(width.toDouble() / currentFrame.width, height.toDouble() / currentFrame.height)
        val drawWidth = maxOf(1, (currentFrame.width * scale).roundToInt())
        val drawHeight = maxOf(1, (currentFrame.height * scale).roundToInt())
        val x = (width - drawWidth) / 2
        val y = (height - drawHeight) / 2

        val g2 = graphics.create() as Graphics2D
        try {
            g2.setRenderingHint(
                RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR
            )
            g2.drawImage(currentImage, x, y, drawWidth, drawHeight, null)
        } finally {
            g2.dispose()
        }
    }
}
