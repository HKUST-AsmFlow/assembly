package io.github.asmflow.assembly.armv7.emulator.screen

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardStateTest {
    @Test
    fun `unpolled presses are dropped at the present boundary`() {
        val state = KeyboardState()

        state.press(37)
        state.release(37)
        state.clearPresses() // present happens before this tap was polled

        assertFalse(state.isDown(37))
    }

    @Test
    fun `present clears all pending presses`() {
        val state = KeyboardState()
        state.press(37)
        state.press(39)

        assertTrue(state.isDown(37)) // 37 is polled, 39 is not
        state.release(37)
        state.release(39)
        state.clearPresses()

        assertFalse(state.isDown(37))
        assertFalse(state.isDown(39))
    }

    @Test
    fun `a held key stays down across presents`() {
        val state = KeyboardState()
        state.press(32)

        assertTrue(state.isDown(32))
        state.clearPresses()
        assertTrue(state.isDown(32))

        state.release(32)
        state.clearPresses()
        assertFalse(state.isDown(32))
    }

    @Test
    fun `releaseAll clears held and pending presses`() {
        val state = KeyboardState()
        state.press(37)
        state.press(39)
        state.release(37)

        state.releaseAll()

        assertFalse(state.isDown(37))
        assertFalse(state.isDown(39))
    }
}
