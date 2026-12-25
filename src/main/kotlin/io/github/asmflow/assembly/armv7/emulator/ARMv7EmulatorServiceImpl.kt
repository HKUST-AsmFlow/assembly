package io.github.asmflow.assembly.armv7.emulator

import com.intellij.openapi.project.Project
import com.intellij.openapi.wm.ToolWindowManager
import io.github.asmflow.assembly.armv7.assembler.AssembledProgram
import io.github.asmflow.assembly.armv7.emulator.screen.ARMv7ScreenHandler
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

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

    @Volatile
    private var activeDebugHandle: DebugHandle? = null

    /**
     * Serialises the short "machine is quiescent" sections (run start and idle snapshot capture)
     * against the UI requesting a snapshot. The instruction loop itself never takes this lock.
     */
    private val lifecycleLock = Any()

    private val running = AtomicBoolean(false)
    private val version = AtomicLong()

    override fun run(program: AssembledProgram, host: ARMv7SyscallHandler, screen: ARMv7ScreenHandler): Int =
        runSession(program, host, screen, debugHandle = null) {
            while (!stopRequested && emulator.inBounds()) {
                emulator.forward()

                // At most one snapshot per timer tick, taken at the next instruction boundary.
                if (publishRequested) {
                    publishRequested = false
                    publish()
                }
            }
        }

    /**
     * Shared lifecycle for normal and debug runs: acquires the single-run slot, resets the
     * machine, drives publish ticks and cleans up afterwards.
     */
    private fun runSession(
        program: AssembledProgram,
        host: ARMv7SyscallHandler,
        screen: ARMv7ScreenHandler,
        debugHandle: DebugHandle?,
        loop: () -> Unit,
    ): Int {
        check(running.compareAndSet(false, true)) { "An ARMv7 program is already running in this project" }

        stopRequested = false
        publishRequested = false
        if (debugHandle?.isStopped == true) {
            stopRequested = true
            status = EmulatorStatus.TERMINATED
            running.set(false)
            return 0
        }

        activeHost = host
        activeDebugHandle = debugHandle

        // A timer only raises a flag. Snapshots are still captured on the emulation thread at an
        // instruction boundary, so the update rate no longer depends on how fast instructions run.
        val publishTimer = Executors.newSingleThreadScheduledExecutor { runnable ->
            Thread(runnable, "armv7-emulator-publish").apply { isDaemon = true }
        }
        val publishTask = publishTimer.scheduleAtFixedRate(
            { if (status == EmulatorStatus.RUNNING) publishRequested = true },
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

            loop()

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
            activeDebugHandle = null
            activeHost = null
            running.set(false)
        }
    }

    override fun createDebugHandle(
        program: AssembledProgram,
        host: ARMv7SyscallHandler,
        screen: ARMv7ScreenHandler,
        onPaused: (EmulatorSnapshot) -> Unit,
    ): ARMv7DebugHandle = DebugHandle(program, host, screen, onPaused)

    override fun stop() {
        stopRequested = true
        // A guest may be blocked inside read() or sleep; wake it so the run loop can observe stopRequested.
        activeHost?.cancelBlockingCalls()
        activeDebugHandle?.wakeStop()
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
    private fun publish(): EmulatorSnapshot? {
        if (project.isDisposed) return null

        val snapshot = emulator.snapshot(status, version.incrementAndGet(), memoryWindow)
        lastSnapshot = snapshot

        ToolWindowManager.getInstance(project).invokeLater { notifyListeners(snapshot) }
        return snapshot
    }

    private fun notifyListeners(snapshot: EmulatorSnapshot) {
        if (project.isDisposed) return

        project.messageBus
            .syncPublisher(EmulatorStateNotifier.EMULATOR_STATE_TOPIC)
            .onEmulatorStateChanged(snapshot)
    }

    private inner class DebugHandle(
        private val program: AssembledProgram,
        private val host: ARMv7SyscallHandler,
        private val screen: ARMv7ScreenHandler,
        private val onPaused: (EmulatorSnapshot) -> Unit,
    ) : ARMv7DebugHandle {
        @Volatile
        private var breakpointAddresses: IntArray = IntArray(0)

        @Volatile
        override var breakpoints: Set<Int> = emptySet()
            set(value) {
                field = value
                breakpointAddresses = value.toIntArray().also { it.sort() }
            }

        @Volatile
        private var pauseRequested = false

        @Volatile
        private var paused = false

        @Volatile
        private var stopped = false

        val isStopped: Boolean
            get() = stopped

        private val commandLock = ReentrantLock()
        private val commandAvailable = commandLock.newCondition()
        private var command = DebugCommand.NONE

        override fun resume() {
            if (paused) setCommand(DebugCommand.RESUME)
        }

        override fun step() {
            if (paused) setCommand(DebugCommand.STEP)
        }

        override fun pause() {
            pauseRequested = true
        }

        override fun stop() {
            stopped = true
            stopRequested = true
            activeHost?.cancelBlockingCalls()
            setCommand(DebugCommand.STOP)
        }

        fun wakeStop() {
            stopped = true
            stopRequested = true
            setCommand(DebugCommand.STOP)
        }

        override fun run(): Int = runSession(program, host, screen, this) {
            debugLoop()
        }

        private fun debugLoop() {
            var skipBreakpointPc = -1
            while (!stopRequested && emulator.inBounds()) {
                val pc = emulator.registers.getPC()
                val skipBreakpoint = pc == skipBreakpointPc
                if (skipBreakpoint) skipBreakpointPc = -1

                if (!skipBreakpoint && (pauseRequested || isBreakpoint(pc))) {
                    pauseRequested = false
                    if (pauseAndWait()) break
                    resumeFromPause()
                    skipBreakpointPc = emulator.registers.getPC()
                    continue
                }

                emulator.forward()

                if (pauseRequested) {
                    pauseRequested = false
                    if (pauseAndWait()) break
                    resumeFromPause()
                    skipBreakpointPc = emulator.registers.getPC()
                }

                if (publishRequested) {
                    publishRequested = false
                    publish()
                }
            }
        }

        private fun resumeFromPause() {
            publishRequested = false
            status = EmulatorStatus.RUNNING
            publish()
        }

        /** Binary search over sorted addresses so the instruction loop never boxes the PC. */
        private fun isBreakpoint(pc: Int): Boolean {
            val addresses = breakpointAddresses
            var low = 0
            var high = addresses.size - 1
            while (low <= high) {
                val mid = (low + high) ushr 1
                val address = addresses[mid]
                when {
                    address < pc -> low = mid + 1
                    address > pc -> high = mid - 1
                    else -> return true
                }
            }
            return false
        }

        /**
         * Publishes a paused snapshot and waits for resume, step or stop. Returns true on stop.
         */
        private fun pauseAndWait(): Boolean {
            while (true) {
                if (stopRequested) return true

                paused = true
                pauseRequested = false
                publishRequested = false
                status = EmulatorStatus.PAUSED
                val snapshot = publish()
                if (snapshot != null) onPaused(snapshot)

                val action = awaitCommand()
                paused = false
                when (action) {
                    DebugCommand.STOP -> return true
                    DebugCommand.RESUME -> return false
                    DebugCommand.STEP -> {
                        if (stopRequested || !emulator.inBounds()) return true
                        emulator.forward()
                        if (!emulator.inBounds()) return true
                    }
                    DebugCommand.NONE -> Unit
                }
            }
        }

        private fun awaitCommand(): DebugCommand = commandLock.withLock {
            while (command == DebugCommand.NONE && !stopRequested) {
                try {
                    commandAvailable.await()
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    return DebugCommand.STOP
                }
            }
            val result = if (stopRequested) DebugCommand.STOP else command
            command = DebugCommand.NONE
            result
        }

        private fun setCommand(action: DebugCommand) {
            commandLock.withLock {
                command = action
                commandAvailable.signalAll()
            }
        }
    }

    private companion object {
        const val PUBLISH_INTERVAL_MS = 33L // ~30 Hz
    }
}

private enum class DebugCommand {
    NONE,
    RESUME,
    STEP,
    STOP,
}
