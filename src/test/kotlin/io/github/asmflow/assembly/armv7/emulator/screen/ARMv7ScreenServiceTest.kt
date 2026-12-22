package io.github.asmflow.assembly.armv7.emulator.screen

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

class ARMv7ScreenServiceTest : BasePlatformTestCase() {
    private val service: ARMv7ScreenService
        get() = project.getService(ARMv7ScreenService::class.java)

    fun testServiceIsAProjectSingleton() {
        assertSame(service, project.getService(ARMv7ScreenService::class.java))
    }

    fun testLoadsAnImageAndPresentsTheBackground() {
        val root = File(checkNotNull(project.basePath))
        assertTrue("Project base path should be available", root.exists() || root.mkdirs())
        val image = BufferedImage(2, 2, BufferedImage.TYPE_INT_ARGB).apply {
            setRGB(0, 0, 0xFFFF0000.toInt())
            setRGB(1, 0, 0xFF0000FF.toInt())
            setRGB(0, 1, 0xFF00FF00.toInt())
            setRGB(1, 1, 0xFFFFFFFF.toInt())
        }
        val file = File(root, "screen-test.png")
        try {
            ImageIO.write(image, "png", file)

            val first = service.loadImage(file.name)
            val second = service.loadImage(file.name)

            assertEquals(0, first)
            assertEquals(first, second)
            assertEquals(0, service.setBackground(first))
            assertEquals(0, service.present())

            val frame = service.currentFrame
            assertEquals(320, frame.width)
            assertEquals(240, frame.height)
            assertEquals(0xFFFF0000.toInt(), frame.pixels[0])
            assertEquals(0xFF0000FF.toInt(), frame.pixels[319])
            assertEquals(0xFF00FF00.toInt(), frame.pixels[239 * 320])
        } finally {
            file.delete()
        }
    }

    fun testRejectsUnsupportedImageFormats() {
        val root = File(checkNotNull(project.basePath))
        assertTrue("Project base path should be available", root.exists() || root.mkdirs())
        val image = BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB)
        val file = File(root, "screen-test.gif")
        try {
            assertTrue(ImageIO.write(image, "gif", file))
            val handle = service.loadImage(file.name)

            assertEquals(-1, handle)
            assertTrue(service.lastImageError?.contains("unsupported") == true)
        } finally {
            file.delete()
        }
    }

    fun testRejectsImagePathsOutsideTheProject() {
        assertEquals(-1, service.loadImage("../outside.png"))
        assertEquals(-1, service.loadImage("/etc/passwd"))
        assertEquals(-1, service.loadImage("missing.png"))
    }

    fun testResetPublishesABlankFrame() {
        service.reset()
        val frame = service.currentFrame

        assertEquals(0xFF000000.toInt(), frame.pixels[0])
        assertEquals(0xFF000000.toInt(), frame.pixels.last())
    }
}
