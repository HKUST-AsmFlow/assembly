package io.github.asmflow.assembly.armv7.emulator

/**
 * Linux ARM EABI error numbers returned by syscalls as negative values.
 */
object ARMv7Errno {
    const val EINTR = 4
    const val EBADF = 9
    const val ENOMEM = 12
    const val EFAULT = 14
    const val EINVAL = 22
    const val ENOSYS = 38
}
