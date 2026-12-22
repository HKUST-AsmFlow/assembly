package io.github.asmflow.assembly.armv7.emulator.screen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenStateTest {
    private val spec = ScreenSpec(4, 4)
    private val limits = ScreenLimits(maxImages = 2, maxSprites = 2, maxTextSlots = 2)

    private fun solid(width: Int, height: Int, argb: Int): ScreenImage =
        ScreenImage(width, height, IntArray(width * height) { argb })

    private class FakeImageLoader(private val images: Map<String, ScreenImage>) : ScreenImageLoader {
        var loads = 0

        override fun load(path: String): ScreenImageLoadResult {
            loads++
            val image = images[path] ?: return ScreenImageLoadResult.Failed("missing")
            return ScreenImageLoadResult.Loaded(image, "cache:$path")
        }
    }

    private class FakeTextRenderer(private val image: ScreenImage) : ScreenTextRenderer {
        override fun render(text: String): ScreenImage = image
    }

    @Test
    fun `background is stretched and composed`() {
        val red = solid(1, 1, RED)
        val state = ScreenState(spec, limits, FakeTextRenderer(red))
        assertEquals(0, state.setBackground(-1))
        assertEquals(0, state.loadImage("bg.png", FakeImageLoader(mapOf("bg.png" to red))))
        assertEquals(0, state.setBackground(0))

        val frame = state.present()

        assertEquals(4, frame.width)
        assertEquals(4, frame.height)
        assertEquals(RED, frame.pixels[0])
        assertEquals(RED, frame.pixels[15])
    }

    @Test
    fun `image paths are cached and the image limit is enforced`() {
        val image = solid(1, 1, RED)
        val loader = FakeImageLoader(mapOf("a.png" to image, "b.png" to image, "c.png" to image))
        val state = ScreenState(spec, limits, FakeTextRenderer(image))

        assertEquals(0, state.loadImage("a.png", loader))
        assertEquals(0, state.loadImage("a.png", loader))
        assertEquals(1, loader.loads)
        assertEquals(-1, state.loadImage("missing.png", loader))
        assertEquals("missing", state.lastImageError)
        assertEquals(1, state.loadImage("b.png", loader))
        assertEquals(-1, state.loadImage("c.png", loader))
        assertEquals("image limit reached (2)", state.lastImageError)
    }

    @Test
    fun `does not decode another image once the image limit is reached`() {
        val red = solid(1, 1, RED)
        val blue = solid(1, 1, BLUE)
        val loader = FakeImageLoader(mapOf("red" to red, "blue" to blue))
        val state = ScreenState(spec, ScreenLimits(maxImages = 1, maxSprites = 2, maxTextSlots = 2), FakeTextRenderer(red))

        assertEquals(0, state.loadImage("red", loader))
        assertEquals(-1, state.loadImage("blue", loader))

        assertEquals(1, loader.loads)
        assertEquals("image limit reached (1)", state.lastImageError)
    }

    @Test
    fun `limits the total decoded pixels across all images`() {
        val limited = ScreenLimits(maxImages = 4, maxSprites = 2, maxTextSlots = 2, maxTotalDecodedPixels = 1)
        val red = solid(1, 1, RED)
        val blue = solid(1, 1, BLUE)
        val loader = FakeImageLoader(mapOf("red" to red, "blue" to blue))
        val state = ScreenState(spec, limited, FakeTextRenderer(red))

        assertEquals(0, state.loadImage("red", loader))
        assertEquals(-1, state.loadImage("blue", loader))
        assertEquals(0, state.loadImage("red", loader))

        state.reset()
        assertEquals(0, state.loadImage("blue", loader))
    }

    @Test
    fun `sprites are clipped, ordered and can be hidden or flipped`() {
        val red = solid(1, 1, RED)
        val left = ScreenImage(2, 1, intArrayOf(RED, BLUE))
        val loader = FakeImageLoader(mapOf("red" to red, "left" to left))
        val state = ScreenState(spec, limits, FakeTextRenderer(red))
        state.loadImage("red", loader)
        state.loadImage("left", loader)

        assertEquals(0, state.createSprite())
        assertEquals(1, state.createSprite())
        assertEquals(0, state.setSprite(0, 1, Sprite.FLAG_FLIP_HORIZONTAL))
        assertEquals(0, state.moveSprite(0, 0, 0))
        assertEquals(0, state.setSprite(1, 0, 0))
        assertEquals(0, state.moveSprite(1, 3, 3))

        var frame = state.present()
        assertEquals(BLUE, frame.pixels[0])
        assertEquals(RED, frame.pixels[1])
        assertEquals(RED, frame.pixels[15]) // clipped at the bottom-right corner

        assertEquals(0, state.setSprite(0, 1, Sprite.FLAG_HIDDEN))
        frame = state.present()
        assertEquals(BLACK, frame.pixels[0])
        assertEquals(RED, frame.pixels[15])
    }

    @Test
    fun `text is rendered into its slot and cleared by a null string`() {
        val glyph = solid(1, 1, GREEN)
        val state = ScreenState(spec, limits, FakeTextRenderer(glyph))

        assertEquals(0, state.setText(0, 2, 2, "hi"))
        assertEquals(GREEN, state.present().pixels[2 * 4 + 2])

        assertEquals(0, state.setText(0, 2, 2, null))
        assertEquals(BLACK, state.present().pixels[2 * 4 + 2])
        assertEquals(-1, state.setText(2, 0, 0, "bad slot"))
    }

    @Test
    fun `reset clears images, sprites, text and background`() {
        val red = solid(1, 1, RED)
        val state = ScreenState(spec, limits, FakeTextRenderer(red))
        state.loadImage("red", FakeImageLoader(mapOf("red" to red)))
        state.setBackground(0)
        state.createSprite()
        state.setText(0, 0, 0, "hi")

        val frame = state.reset()

        assertTrue(frame.pixels.all { it == BLACK })
        assertEquals(-1, state.moveSprite(0, 0, 0))
        assertEquals(-1, state.setBackground(0))
    }

    @Test
    fun `frames are immutable after publish`() {
        val red = solid(1, 1, RED)
        val state = ScreenState(spec, limits, FakeTextRenderer(red))
        state.loadImage("red", FakeImageLoader(mapOf("red" to red)))
        state.setBackground(0)

        val first = state.present()
        state.setBackground(-1)
        val second = state.present()

        assertEquals(RED, first.pixels[0])
        assertEquals(BLACK, second.pixels[0])
        assertEquals(1, first.generation)
        assertEquals(2, second.generation)
    }

    @Test
    fun `composer scales a background that is not screen-sized`() {
        val frame = ScreenComposer(spec).compose(
            background = solid(1, 1, RED),
            sprites = emptyList(),
            texts = arrayOfNulls(0),
            images = emptyList(),
            generation = 1,
        )

        assertEquals(RED, frame.rawPixels[0])
        assertEquals(RED, frame.rawPixels[15])
    }

    @Test
    fun `public pixels are a defensive copy`() {
        val state = ScreenState(spec, limits, FakeTextRenderer(solid(1, 1, RED)))
        state.loadImage("red", FakeImageLoader(mapOf("red" to solid(1, 1, RED))))
        state.setBackground(0)
        val frame = state.present()

        val copy = frame.pixels
        copy[0] = GREEN

        assertEquals(RED, frame.rawPixels[0])
        assertNotEquals(GREEN, frame.rawPixels[0])
    }

    private companion object {
        const val BLACK = 0xFF000000.toInt()
        const val RED = 0xFFFF0000.toInt()
        const val GREEN = 0xFF00FF00.toInt()
        const val BLUE = 0xFF0000FF.toInt()
    }
}
