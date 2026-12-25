package io.github.asmflow.assembly.armv7.emulator

import io.github.asmflow.assembly.armv7.assembler.AssembledProgram
import io.github.asmflow.assembly.armv7.emulator.screen.ARMv7ScreenHandler

/**
 * Project-level owner of the ARMv7 emulator.
 *
 * Exactly one emulator service exists per project. It owns the machine, coordinates execution and
 * cancellation, and publishes coalesced snapshots for the register/memory views and the debugger.
 */
interface ARMv7EmulatorService {
    /**
     * The machine owned by this project. It is reset when a run starts.
     */
    val emulator: ARMv7Emulator

    val status: EmulatorStatus

    /**
     * Runs [program] to completion on the calling thread and returns the program's exit code.
     * Only one run may be active at a time.
     */
    fun run(
        program: AssembledProgram,
        host: ARMv7SyscallHandler = ARMv7SyscallHandler.None,
        screen: ARMv7ScreenHandler = ARMv7ScreenHandler.None,
    ): Int

    /**
     * Creates a handle for a debug run without starting it. The caller resets the screen and
     * invokes [ARMv7DebugHandle.run] on an emulation thread.
     */
    fun createDebugHandle(
        program: AssembledProgram,
        host: ARMv7SyscallHandler = ARMv7SyscallHandler.None,
        screen: ARMv7ScreenHandler = ARMv7ScreenHandler.None,
        onPaused: (EmulatorSnapshot) -> Unit,
    ): ARMv7DebugHandle

    /**
     * Requests that the active run stops. Safe to call from any thread.
     */
    fun stop()

    /**
     * Updates the memory region captured in subsequent snapshots.
     */
    fun setMemoryWindow(base: Int, words: Int)

    /**
     * Requests an early snapshot at the next instruction boundary. Useful before a blocking
     * operation (such as `read`) so the UI shows the current state while the program waits.
     */
    fun requestPublish()

    /**
     * Marks the run as waiting for console input. Must be called on the emulation thread.
     */
    fun enterWaitingForInput()

    /**
     * Marks the run as running again after [enterWaitingForInput]. Must be called on the
     * emulation thread.
     */
    fun leaveWaitingForInput()

    /**
     * Captures the current state. Safe while the machine is paused or terminated.
     */
    fun snapshot(): EmulatorSnapshot
}
