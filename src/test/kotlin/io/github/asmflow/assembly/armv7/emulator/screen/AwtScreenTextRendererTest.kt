package io.github.asmflow.assembly.armv7.emulator.screen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class AwtScreenTextRendererTest {
    @Test
    fun `cache is bounded by entries and evicts the oldest text`() {
        val renderer = AwtScreenTextRenderer(maxCacheEntries = 2)

        val first = renderer.render("one")
        renderer.render("two")
        assertEquals(2, renderer.cachedEntryCount)
        assertSame(first, renderer.render("one"))
        renderer.render("three")

        assertEquals(2, renderer.cachedEntryCount)
    }
}
