package io.github.asmflow.assembly.armv7.emulator

/**
 * Controls one debug run. All methods are safe to call from the EDT; [run] blocks on the
 * emulation thread and must only be called once.
 */
interface ARMv7DebugHandle {
    /** Absolute text addresses where execution should pause. */
    var breakpoints: Set<Int>

    /** Runs until termination, a breakpoint or a pause request. */
    fun run(): Int

    /** Resumes from a paused state. */
    fun resume()

    /** Executes one instruction from a paused state and pauses again. */
    fun step()

    /** Requests a pause after the current instruction if the machine is running. */
    fun pause()

    /** Terminates the run, waking it if paused. */
    fun stop()
}
