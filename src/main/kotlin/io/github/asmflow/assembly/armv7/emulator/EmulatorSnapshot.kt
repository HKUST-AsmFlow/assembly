package io.github.asmflow.assembly.armv7.emulator

enum class EmulatorStatus {
    IDLE,
    RUNNING,
    WAITING_FOR_INPUT,
    PAUSED,
    TERMINATED,
    ERROR
}

data class EmulatorFlags(
    val n: Boolean,
    val z: Boolean,
    val c: Boolean,
    val v: Boolean
)

/**
 * A fixed-size window of memory captured at a safe point during execution.
 */
class MemoryWindowSnapshot(
    val base: Int,
    val words: IntArray
)

/**
 * The region of memory the UI wants to see in the next snapshot.
 */
data class MemoryWindow(
    val base: Int,
    val words: Int
)

/**
 * Immutable view of the emulator at one point in time.
 *
 * The emulation thread creates snapshots and the EDT only ever reads them, so UI code never
 * touches the live register file or memory.
 */
class EmulatorSnapshot(
    val status: EmulatorStatus,
    val registers: IntArray,
    val flags: EmulatorFlags,
    val pc: Int,
    val exitCode: Int?,
    val memory: MemoryWindowSnapshot?,
    val version: Long
) {
    fun register(id: Int): Int = registers[id]
}
