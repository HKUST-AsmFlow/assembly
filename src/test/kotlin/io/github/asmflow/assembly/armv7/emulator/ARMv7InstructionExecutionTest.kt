package io.github.asmflow.assembly.armv7.emulator

import io.github.asmflow.assembly.armv7.assembler.AssembledProgram
import org.junit.Assert.assertEquals
import org.junit.Test

class ARMv7InstructionExecutionTest {
    private fun run(vararg words: Int): ARMv7Emulator {
        val emulator = ARMv7Emulator(
            AssembledProgram(words.toList(), byteArrayOf(), emptyMap())
        )
        while (emulator.inBounds()) {
            emulator.forward()
        }
        return emulator
    }

    @Test
    fun `stores and loads a word through the data section`() {
        val emulator = run(
            0xE3000000.toInt(), // movw r0, #0
            0xE3410000.toInt(), // movt r0, #0x1000 -> r0 = 0x10000000
            0xE3A0102A.toInt(), // mov  r1, #42
            0xE5801000.toInt(), // str  r1, [r0]
            0xE5902000.toInt(), // ldr  r2, [r0]
        )

        assertEquals(42, emulator.registers.get(2))
        assertEquals(42, emulator.memory.getWord(ARMv7AddressSpace.DATA_BASE.addr).toInt())
    }

    @Test
    fun `adds with carry and updates the condition flags`() {
        val emulator = run(
            0xE3E00000.toInt(), // mvn  r0, #0       -> r0 = 0xFFFFFFFF
            0xE2901001.toInt(), // adds r1, r0, #1   -> 0 with carry
        )

        assertEquals(0, emulator.registers.get(1))
        assertEquals(true, emulator.registers.getCPSR().Z)
        assertEquals(true, emulator.registers.getCPSR().C)
    }

    @Test
    fun `branches backwards until the counter reaches zero`() {
        val emulator = run(
            0xE3A01003.toInt(), // mov  r1, #3
            0xE2800001.toInt(), // add  r0, r0, #1
            0xE2511001.toInt(), // subs r1, r1, #1
            0x1AFFFFFC, // bne  add
        )

        assertEquals(3, emulator.registers.get(0))
        assertEquals(0, emulator.registers.get(1))
    }
}
