package io.github.asmflow.assembly.armv7.emulator.screen

/**
 * Keys as seen by `key_down`. The EDT reports key events; the emulation thread reads them.
 *
 * Two sets are needed: [held] keeps a key down across frames, and [pressedSincePresent] catches a
 * tap that was released before the program checked.
 */
class KeyboardState {
    private val held = HashSet<Int>()
    private val pressedSincePresent = HashSet<Int>()

    @Synchronized
    fun press(keyCode: Int) {
        held.add(keyCode)
        pressedSincePresent.add(keyCode)
    }

    @Synchronized
    fun release(keyCode: Int) {
        held.remove(keyCode)
    }

    @Synchronized
    fun releaseAll() {
        held.clear()
    }

    @Synchronized
    fun isDown(keyCode: Int): Boolean = keyCode in held || keyCode in pressedSincePresent

    @Synchronized
    fun clearPresses() {
        pressedSincePresent.clear()
    }

    @Synchronized
    fun reset() {
        held.clear()
        pressedSincePresent.clear()
    }
}
