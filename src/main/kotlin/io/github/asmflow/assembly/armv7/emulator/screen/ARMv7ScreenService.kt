package io.github.asmflow.assembly.armv7.emulator.screen

import com.intellij.util.messages.Topic

/**
 * Project-level owner of the emulated screen scene and latest presented frame.
 *
 * Mutating methods and [reset] are called on the emulation thread. [currentFrame] is safe to read
 * from the EDT.
 */
interface ARMv7ScreenService : ARMv7ScreenHandler {
    val currentFrame: ScreenFrame

    /**
     * Clears the scene, image cache, sprites and keys, then publishes a blank frame.
     */
    fun reset()

    /** Key events from the screen tool window. Called on the EDT. */
    fun keyPressed(keyCode: Int)
    fun keyReleased(keyCode: Int)
    fun releaseAllKeys()
}

interface ARMv7ScreenNotifier {
    fun onFramePresented(frame: ScreenFrame) {}

    companion object {
        @Topic.ProjectLevel
        val ARMv7_SCREEN_TOPIC = Topic.create("ARMv7ScreenNotifier", ARMv7ScreenNotifier::class.java)
    }
}
