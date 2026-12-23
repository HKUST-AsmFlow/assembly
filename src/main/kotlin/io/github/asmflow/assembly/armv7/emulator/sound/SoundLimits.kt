package io.github.asmflow.assembly.armv7.emulator.sound

data class SoundLimits(
    val maxClips: Int = 32,
    val maxSourceBytes: Long = 8L * 1024 * 1024,
)
