package io.github.asmflow.assembly.armv7.emulator

import com.intellij.execution.process.ProcessOutputTypes
import io.github.asmflow.assembly.armv7.execution.process.AssemblyEmulatorProcessHandler

/**
 * Console-backed syscall host for a single run.
 */
class IDEAProcessSyscallHandler(
    private val handler: AssemblyEmulatorProcessHandler,
    private val input: ConsoleInputBuffer,
    private val service: ARMv7EmulatorService,
) : ARMv7SyscallHandler {
    override fun write(fd: Int, text: String) {
        val type = if (fd == STDERR) ProcessOutputTypes.STDERR else ProcessOutputTypes.STDOUT
        handler.notifyTextAvailable(text, type)
    }

    override fun read(fd: Int, buffer: ByteArray): Int {
        if (fd != STDIN) return -ARMv7Errno.EBADF

        if (input.hasData() || input.isClosed()) {
            return input.read(buffer)
        }

        service.enterWaitingForInput()
        return try {
            input.read(buffer)
        } finally {
            service.leaveWaitingForInput()
        }
    }

    override fun cancelBlockingRead() {
        input.cancel()
    }

    private companion object {
        const val STDIN = 0
        const val STDERR = 2
    }
}
