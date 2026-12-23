package io.github.asmflow.assembly.armv7.emulator

import com.intellij.execution.process.ProcessOutputTypes
import io.github.asmflow.assembly.armv7.execution.process.AssemblyEmulatorProcessHandler
import io.github.asmflow.assembly.armv7.emulator.sound.SoundPlayer
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Console-backed syscall host for a single run.
 */
class IDEAProcessSyscallHandler(
    private val handler: AssemblyEmulatorProcessHandler,
    private val input: ConsoleInputBuffer,
    private val service: ARMv7EmulatorService,
    private val sound: SoundPlayer,
) : ARMv7SyscallHandler {
    /** Released when the run is stopped, so a pending [sleep] returns early. */
    private val stopped = CountDownLatch(1)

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

    override fun sleep(ms: Int) {
        stopped.await(ms.toLong(), TimeUnit.MILLISECONDS)
    }

    override fun midiNote(pitch: Int, durationMs: Int, instrument: Int, volume: Int) =
        sound.midiNote(pitch, durationMs, instrument, volume)

    override fun playSound(path: String, loop: Boolean, volume: Int): Int =
        try {
            sound.play(path, loop, volume)
        } catch (e: Exception) {
            write(STDERR, "sound_play: ${e.message ?: e.javaClass.simpleName}\n")
            -1
        }

    override fun stopSound(handle: Int): Int = if (sound.stop(handle)) 0 else -1

    override fun cancelBlockingCalls() {
        stopped.countDown()
        input.cancel()
    }

    private companion object {
        const val STDIN = 0
        const val STDERR = 2
    }
}
