package io.github.asmflow.assembly.armv7.emulator.screen

/**
 * The screen as seen by AsmFlow services 110-116 and 120.
 *
 * Handles, sprite IDs and text slots are zero-based; `-1` means failure/invalid. Implementations
 * return without throwing for invalid guest values. These methods are called on the emulation
 * thread.
 */
interface ARMv7ScreenHandler {
    fun loadImage(path: String): Int = -1
    fun setBackground(imageHandle: Int): Int = -1
    fun createSprite(): Int = -1
    fun moveSprite(spriteId: Int, x: Int, y: Int): Int = -1
    fun setSprite(spriteId: Int, imageHandle: Int, flags: Int): Int = -1
    fun setText(slot: Int, x: Int, y: Int, text: String?): Int = -1
    fun present(): Int = 0

    /**
     * Whether the key is held, or was pressed since the last [present]. Key codes are
     * `java.awt.event.KeyEvent.VK_*` values.
     */
    fun isKeyDown(keyCode: Int): Boolean = false

    /**
     * Human-readable reason for the most recent failed [loadImage], or null when it succeeded.
     */
    val lastImageError: String? get() = null

    object None : ARMv7ScreenHandler
}
