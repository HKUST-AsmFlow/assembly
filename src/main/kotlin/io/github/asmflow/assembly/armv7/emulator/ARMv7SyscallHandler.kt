package io.github.asmflow.assembly.armv7.emulator

/**
 * The outside world as seen by emulated syscalls.
 */
interface ARMv7SyscallHandler {
    /**
     * Receives text written by the program to file descriptor [fd] (1 = stdout, 2 = stderr).
     */
    fun write(fd: Int, text: String)

    /**
     * Reads up to `buffer.size` bytes from [fd]. Blocks until data is available, EOF is reached,
     * or the run is cancelled.
     *
     * Returns the number of bytes copied, 0 on EOF, or a negative errno.
     */
    fun read(fd: Int, buffer: ByteArray): Int = -ARMv7Errno.ENOSYS

    /**
     * Pauses the program for [ms] milliseconds, or less if the run is stopped.
     */
    fun sleep(ms: Int) = Thread.sleep(ms.toLong())

    /**
     * Starts a MIDI note and returns immediately.
     */
    fun midiNote(pitch: Int, durationMs: Int, instrument: Int, volume: Int) {}

    /**
     * Plays a WAV file from the start at [volume] (0-100). Returns its handle, or -1 on failure.
     */
    fun playSound(path: String, loop: Boolean, volume: Int): Int = -1

    /**
     * Stops a sound. Returns 0, or -1 if [handle] is unknown.
     */
    fun stopSound(handle: Int): Int = -1

    /**
     * Unblocks a pending [read] or [sleep] when the run is stopped.
     */
    fun cancelBlockingCalls() {}

    object None : ARMv7SyscallHandler {
        override fun write(fd: Int, text: String) = Unit
    }
}
