package io.github.asmflow.assembly.armv7.emulator

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.ModalityState
import com.intellij.openapi.project.Project
import io.github.asmflow.assembly.armv7.assembler.AssembledProgram
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

class ARMv7EmulatorServiceImpl(private val project: Project) : ARMv7EmulatorService {
    override val emulator = ARMv7Emulator()

    @Volatile
    override var status: EmulatorStatus = EmulatorStatus.IDLE
        private set

    @Volatile
    private var stopRequested = false

    @Volatile
    private var memoryWindow: MemoryWindow? = null

    @Volatile
    private var lastSnapshot: EmulatorSnapshot? = null

    private val running = AtomicBoolean(false)
    private val version = AtomicLong()

    override fun run(program: AssembledProgram, host: ARMv7SyscallHandler): Int {
        check(running.compareAndSet(false, true)) { "An ARMv7 program is already running in this project" }

        stopRequested = false
        lastSnapshot = null
        emulator.reset(program, host)
        status = EmulatorStatus.RUNNING
        publish()

        try {
            var stepsSincePublishCheck = 0
            var lastPublish = System.nanoTime()

            while (!stopRequested && emulator.inBounds()) {
                emulator.forward()

                // Checking the clock every instruction is measurable; the interval is only used
                // to cap UI refreshes, so sampling it every few thousand instructions is enough.
                if (++stepsSincePublishCheck >= PUBLISH_CHECK_INTERVAL) {
                    stepsSincePublishCheck = 0
                    val now = System.nanoTime()
                    if (now - lastPublish >= PUBLISH_INTERVAL_NANOS) {
                        publish()
                        lastPublish = now
                    }
                }
            }

            status = EmulatorStatus.TERMINATED
            publish()
            return emulator.exitCode ?: 0
        } catch (t: Throwable) {
            status = EmulatorStatus.ERROR
            publish()
            throw t
        } finally {
            running.set(false)
        }
    }

    override fun stop() {
        stopRequested = true
    }

    override fun setMemoryWindow(base: Int, words: Int) {
        memoryWindow = MemoryWindow(base, words.coerceAtLeast(0))
        // The cached snapshot was captured for the previous window; make the next caller
        // capture a fresh one.
        lastSnapshot = null
    }

    override fun snapshot(): EmulatorSnapshot {
        lastSnapshot?.let { return it }
        val snapshot = emulator.snapshot(status, version.get(), memoryWindow)
        lastSnapshot = snapshot
        return snapshot
    }

    /**
     * Captures a snapshot on the emulation thread and delivers it on the EDT. Never hands live
     * machine state to Swing.
     */
    private fun publish() {
        if (project.isDisposed) return

        val snapshot = emulator.snapshot(status, version.incrementAndGet(), memoryWindow)
        lastSnapshot = snapshot
        ApplicationManager.getApplication().invokeLater({
            if (!project.isDisposed) {
                project.messageBus
                    .syncPublisher(EmulatorStateNotifier.EMULATOR_STATE_TOPIC)
                    .onEmulatorStateChanged(snapshot)
            }
        }, ModalityState.any())
    }

    private companion object {
        const val PUBLISH_INTERVAL_NANOS = 33_000_000L // ~30 Hz
        const val PUBLISH_CHECK_INTERVAL = 4096
    }
}
