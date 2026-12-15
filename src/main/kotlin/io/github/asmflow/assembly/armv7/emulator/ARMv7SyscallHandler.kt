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
     * Unblocks a pending [read] or [sleep] when the run is stopped.
     */
    fun cancelBlockingCalls() {}

    object None : ARMv7SyscallHandler {
        override fun write(fd: Int, text: String) = Unit
    }
}
