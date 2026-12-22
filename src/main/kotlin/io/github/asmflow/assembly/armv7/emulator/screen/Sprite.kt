package io.github.asmflow.assembly.armv7.emulator.screen

data class Sprite(
    val imageHandle: Int,
    val x: Int,
    val y: Int,
    val flags: Int,
) {
    val hidden: Boolean get() = (flags and FLAG_HIDDEN) != 0
    val flipHorizontally: Boolean get() = (flags and FLAG_FLIP_HORIZONTAL) != 0

    companion object {
        const val FLAG_FLIP_HORIZONTAL = 1
        const val FLAG_HIDDEN = 2
    }
}

data class TextSlot(
    val x: Int,
    val y: Int,
    val image: ScreenImage,
)
