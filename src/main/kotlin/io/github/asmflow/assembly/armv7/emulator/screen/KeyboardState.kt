package io.github.asmflow.assembly.armv7.emulator.screen

/**
 * Keys as seen by `key_down`. The EDT reports key events; the emulation thread reads them.
 *
 * [held] keeps a key down across frames. [pressedSincePresent] keeps a tap visible until it has
 * been observed by [isDown]; [observedPresses] records which taps were observed in the current
 * frame so [clearPresses] can drop only those and not lose a tap that arrived after the last poll.
 */
class KeyboardState {
    private val held = HashSet<Int>()
    private val pressedSincePresent = HashSet<Int>()
    private val observedPresses = HashSet<Int>()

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
        pressedSincePresent.clear()
        observedPresses.clear()
    }

    @Synchronized
    fun isDown(keyCode: Int): Boolean {
        if (keyCode in pressedSincePresent) observedPresses.add(keyCode)
        return keyCode in held || keyCode in pressedSincePresent
    }

    @Synchronized
    fun clearPresses() {
        pressedSincePresent.removeAll(observedPresses)
        observedPresses.clear()
    }

    @Synchronized
    fun reset() {
        held.clear()
        pressedSincePresent.clear()
        observedPresses.clear()
    }
}
