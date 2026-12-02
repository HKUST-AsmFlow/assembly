package io.github.asmflow.assembly.armv7.emulator

import io.github.asmflow.assembly.armv7.assembler.AssembledProgram

/**
 * Project-level owner of the ARMv7 emulator.
 *
 * Exactly one emulator service exists per project. It coordinates execution, cancellation and
 * (later) the shared state consumed by the register/memory tool windows and the debugger.
 */
interface ARMv7EmulatorService {
    /**
     * The emulator for the current or most recent run, or `null` before the first run.
     */
    val emulator: ARMv7Emulator?

    /**
     * Runs [program] to completion on the calling thread and returns the program's exit code.
     * Only one run may be active at a time.
     */
    fun run(program: AssembledProgram, host: ARMv7SyscallHandler = ARMv7SyscallHandler.None): Int

    /**
     * Requests that the active run stops. Safe to call from any thread.
     */
    fun stop()
}
