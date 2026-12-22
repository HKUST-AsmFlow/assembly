package io.github.asmflow.assembly.armv7.emulator.screen

data class ScreenLimits(
    val maxImages: Int = 32,
    val maxImageSide: Int = 4096,
    val maxDecodedPixels: Long = 8_000_000,
    val maxTotalDecodedPixels: Long = 16_000_000,
    val maxSourceBytes: Long = 8L * 1024 * 1024,
    val maxSprites: Int = 256,
    val maxTextSlots: Int = 64,
    val maxTextLength: Int = 1024,
    val maxPathLength: Int = 4096,
)
