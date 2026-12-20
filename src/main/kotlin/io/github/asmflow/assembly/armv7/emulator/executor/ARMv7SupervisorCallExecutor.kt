package io.github.asmflow.assembly.armv7.emulator.executor

import io.github.asmflow.assembly.armv7.emulator.ARMv7MemoryState
import io.github.asmflow.assembly.armv7.emulator.ARMv7RegisterState
import io.github.asmflow.assembly.armv7.emulator.ARMv7SyscallHandler
import io.github.asmflow.assembly.armv7.emulator.ARMv7Errno
import io.github.asmflow.assembly.armv7.emulator.EmulationException
import io.github.asmflow.assembly.armv7.emulator.screen.ARMv7ScreenHandler

/**
 * Executes `SVC`. `svc #0` follows the Linux ARM EABI convention: the syscall number is in R7,
 * arguments are in R0-R2, and the result is returned in R0. Any other immediate is an AsmFlow
 * service, run by [ARMv7ServiceExecutor].
 */
class ARMv7SupervisorCallExecutor(
    private val registers: ARMv7RegisterState,
    private val memory: ARMv7MemoryState,
    private val host: ARMv7SyscallHandler,
    private val screen: ARMv7ScreenHandler = ARMv7ScreenHandler.None,
    private val onExit: (exitCode: Int) -> Unit,
) {
    private val services = ARMv7ServiceExecutor(registers, memory, host, screen)

    fun execute(raw: Int) {
        // Bits [27:25] = 111 also covers coprocessor instructions; only bit 24 set is SVC.
        if (((raw ushr 24) and 0xF) != 0xF) {
            throw EmulationException("Coprocessor instructions are not supported.")
        }

        val immediate = raw and 0xFFFFFF
        if (immediate != 0) {
            services.execute(immediate)
            return
        }

        when (val number = registers.get(SYSCALL_NUMBER_REGISTER)) {
            SYS_EXIT -> onExit(registers.get(0) and 0xFF)
            SYS_READ -> read()
            SYS_WRITE -> write()
            else -> throw EmulationException("Unsupported syscall $number")
        }
    }

    private fun read() {
        val fd = registers.get(0)
        val buffer = registers.get(1)
        val length = registers.get(2)

        if (length < 0 || length > MAX_READ_LENGTH) {
            registers.set(0, -ARMv7Errno.EINVAL)
            return
        }
        if (length == 0) {
            registers.set(0, 0)
            return
        }

        val address = buffer.toUInt()
        if (!memory.isWritableRange(address, length)) {
            registers.set(0, -ARMv7Errno.EFAULT)
            return
        }

        val bytes = ByteArray(length)
        val count = host.read(fd, bytes)
        if (count < 0) {
            registers.set(0, count)
            return
        }
        if (count > length) {
            registers.set(0, -ARMv7Errno.EINVAL)
            return
        }

        for (i in 0 until count) {
            try {
                memory.setByte(address + i.toUInt(), bytes[i].toUByte())
            } catch (_: EmulationException) {
                registers.set(0, -ARMv7Errno.ENOMEM)
                return
            }
        }
        registers.set(0, count)
    }

    private fun write() {
        val fd = registers.get(0)
        val buffer = registers.get(1)
        val length = registers.get(2)

        if (length < 0 || length > MAX_WRITE_LENGTH) {
            throw EmulationException("Invalid write length $length (maximum is $MAX_WRITE_LENGTH bytes).")
        }

        if (fd != STDOUT && fd != STDERR) {
            registers.set(0, -EBADF)
            return
        }

        val bytes = ByteArray(length) { memory.getByte((buffer + it).toUInt()).toByte() }
        host.write(fd, String(bytes, Charsets.UTF_8))
        registers.set(0, length)
    }

    private companion object {
        const val SYSCALL_NUMBER_REGISTER = 7

        const val SYS_EXIT = 1
        const val SYS_READ = 3
        const val SYS_WRITE = 4

        const val STDOUT = 1
        const val STDERR = 2
        const val EBADF = 9

        const val MAX_WRITE_LENGTH = 1 shl 20
        const val MAX_READ_LENGTH = 1 shl 20
    }
}
