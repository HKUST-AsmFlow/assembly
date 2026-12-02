package io.github.asmflow.assembly.armv7.emulator

import io.github.asmflow.assembly.armv7.assembler.AssembledProgram
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Opt-in throughput check for the core interpreter.
 *
 * Run with `ASMFLOW_BENCHMARK=true ./gradlew test --tests '*EmulatorBenchmarkTest'`.
 */
class EmulatorBenchmarkTest {
    @Test
    fun `measure tight add sub bne loop`() {
        assumeTrue(System.getenv("ASMFLOW_BENCHMARK") == "true")

        val loopCount = 0x00FFFFFF
        val program = AssembledProgram(
            listOf(
                0xE30F1FFF.toInt(), // movw r1, #0xFFFF
                0xE34010FF.toInt(), // movt r1, #0x00FF -> r1 = 0x00FFFFFF
                0xE2800001.toInt(), // add  r0, r0, #1
                0xE2511001.toInt(), // subs r1, r1, #1
                0x1AFFFFFC.toInt(), // bne  loop
            ),
            byteArrayOf(),
            emptyMap(),
        )

        val emulator = ARMv7Emulator(program)
        var executed = 0L
        val started = System.nanoTime()
        while (emulator.inBounds()) {
            emulator.forward()
            executed++
        }
        val elapsedNanos = System.nanoTime() - started

        assertEquals(loopCount, emulator.registers.get(0))
        assertEquals(0, emulator.registers.get(1))

        val instructionsPerSecond = executed * 1_000_000_000L / elapsedNanos.coerceAtLeast(1)
        println(
            "Executed $executed instructions in ${elapsedNanos / 1_000_000} ms " +
                "($instructionsPerSecond instructions/s)"
        )
    }
}
