package io.github.asmflow.assembly.armv7.emulator.screen

sealed interface ScreenImageLoadResult {
    data class Loaded(
        val image: ScreenImage,
        val cacheKey: String,
    ) : ScreenImageLoadResult

    data class Failed(val reason: String) : ScreenImageLoadResult
}

interface ScreenImageLoader {
    fun load(path: String): ScreenImageLoadResult
}
