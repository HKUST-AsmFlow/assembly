package io.github.asmflow.assembly.armv7.emulator

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.ModalityState
import com.intellij.openapi.project.Project
import io.github.asmflow.assembly.armv7.assembler.AssembledProgram
import io.github.asmflow.assembly.armv7.emulator.screen.ARMv7ScreenHandler
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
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
    private var publishRequested = false

    @Volatile
    private var memoryWindow: MemoryWindow? = null

    @Volatile
    private var lastSnapshot: EmulatorSnapshot? = null

    @Volatile
    private var activeHost: ARMv7SyscallHandler? = null

    /**
     * Serialises the short "machine is quiescent" sections (run start and idle snapshot capture)
     * against the UI requesting a snapshot. The instruction loop itself never takes this lock.
     */
    private val lifecycleLock = Any()

    private val running = AtomicBoolean(false)
    private val version = AtomicLong()

    override fun run(program: AssembledProgram, host: ARMv7SyscallHandler, screen: ARMv7ScreenHandler): Int {
        check(running.compareAndSet(false, true)) { "An ARMv7 program is already running in this project" }

        stopRequested = false
        publishRequested = false
        activeHost = host

        // A timer only raises a flag. Snapshots are still captured on the emulation thread at an
        // instruction boundary, so the update rate no longer depends on how fast instructions run.
        val publishTimer = Executors.newSingleThreadScheduledExecutor { runnable ->
            Thread(runnable, "armv7-emulator-publish").apply { isDaemon = true }
        }
        val publishTask = publishTimer.scheduleAtFixedRate(
            { publishRequested = true },
            PUBLISH_INTERVAL_MS,
            PUBLISH_INTERVAL_MS,
            TimeUnit.MILLISECONDS,
        )

        try {
            synchronized(lifecycleLock) {
                emulator.reset(program, host, screen)
                status = EmulatorStatus.RUNNING
                // Establish lastSnapshot before the machine is observable as RUNNING, so snapshot()
                // never has to read live state.
                publish()
            }

            while (!stopRequested && emulator.inBounds()) {
                emulator.forward()

                // At most one snapshot per timer tick, taken at the next instruction boundary.
                if (publishRequested) {
                    publishRequested = false
                    publish()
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
            publishTask.cancel(false)
            publishTimer.shutdownNow()
            activeHost = null
            running.set(false)
        }
    }

    override fun stop() {
        stopRequested = true
        // A guest may be blocked inside read() or sleep; wake it so the run loop can observe stopRequested.
        activeHost?.cancelBlockingCalls()
    }

    override fun requestPublish() {
        publishRequested = true
    }

    override fun enterWaitingForInput() {
        if (status != EmulatorStatus.RUNNING) return

        status = EmulatorStatus.WAITING_FOR_INPUT
        publish()
    }

    override fun leaveWaitingForInput() {
        if (status != EmulatorStatus.WAITING_FOR_INPUT) return

        status = EmulatorStatus.RUNNING
        publish()
    }

    override fun setMemoryWindow(base: Int, words: Int) {
        memoryWindow = MemoryWindow(base, words.coerceAtLeast(0))

        if (status == EmulatorStatus.RUNNING) {
            // The next timer tick captures the new window. Keep the previous snapshot in the
            // meantime: it is still a safe, immutable view.
            return
        }

        synchronized(lifecycleLock) {
            if (status == EmulatorStatus.RUNNING) return

            // No run is mutating the machine, so it is safe to capture the new window now and
            // publish it. Without this, paging after a run finishes would show only zeroes.
            lastSnapshot = null
            publish()
        }
    }

    override fun snapshot(): EmulatorSnapshot {
        lastSnapshot?.let { return it }

        synchronized(lifecycleLock) {
            lastSnapshot?.let { return it }

            // While a program is running, only the emulation thread may capture a snapshot.
            // lastSnapshot is established before status becomes RUNNING, so this is an invariant
            // check rather than a normal code path.
            check(status != EmulatorStatus.RUNNING) {
                "Cannot capture live emulator state while the program is running"
            }

            return emulator.snapshot(status, version.get(), memoryWindow).also { lastSnapshot = it }
        }
    }

    /**
     * Captures a snapshot on the emulation thread and delivers it on the EDT. Never hands live
     * machine state to Swing.
     */
    private fun publish() {
        if (project.isDisposed) return

        val snapshot = emulator.snapshot(status, version.incrementAndGet(), memoryWindow)
        lastSnapshot = snapshot

        val application = ApplicationManager.getApplication()
        if (application.isDispatchThread) {
            notifyListeners(snapshot)
        } else {
            application.invokeLater({ notifyListeners(snapshot) }, ModalityState.any())
        }
    }

    private fun notifyListeners(snapshot: EmulatorSnapshot) {
        if (project.isDisposed) return

        project.messageBus
            .syncPublisher(EmulatorStateNotifier.EMULATOR_STATE_TOPIC)
            .onEmulatorStateChanged(snapshot)
    }

    private companion object {
        const val PUBLISH_INTERVAL_MS = 33L // ~30 Hz
    }
}
