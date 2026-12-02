package io.github.asmflow.assembly.armv7.emulator

import com.intellij.openapi.project.Project
import io.github.asmflow.assembly.armv7.assembler.AssembledProgram
import java.util.concurrent.atomic.AtomicBoolean

class ARMv7EmulatorServiceImpl(private val project: Project) : ARMv7EmulatorService {
    @Volatile
    override var emulator: ARMv7Emulator? = null
        private set

    @Volatile
    private var stopRequested = false

    private val running = AtomicBoolean(false)

    override fun run(program: AssembledProgram, host: ARMv7SyscallHandler): Int {
        check(running.compareAndSet(false, true)) { "An ARMv7 program is already running in this project" }

        stopRequested = false
        val current = ARMv7Emulator(project, program, host)
        emulator = current

        try {
            while (!stopRequested && current.inBounds()) {
                current.forward()
            }
            return current.exitCode ?: 0
        } finally {
            running.set(false)
        }
    }

    override fun stop() {
        stopRequested = true
    }
}
