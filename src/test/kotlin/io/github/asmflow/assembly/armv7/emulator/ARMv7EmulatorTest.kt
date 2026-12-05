package io.github.asmflow.assembly.armv7.emulator

import io.github.asmflow.assembly.armv7.assembler.AssembledProgram
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ARMv7EmulatorTest {
    private fun program(vararg words: Int, data: ByteArray = byteArrayOf()) =
        AssembledProgram(words.toList(), data, emptyMap())

    @Test
    fun `reset initialises the program counter and stack pointer`() {
        val emulator = ARMv7Emulator(program(0xE3A0002A.toInt()))

        assertEquals(ARMv7AddressSpace.TEXT_BASE.addr.toInt(), emulator.registers.getPC())
        assertEquals(ARMv7AddressSpace.STACK_TOP.addr.toInt(), emulator.registers.getSP())
        assertTrue(emulator.inBounds())
    }

    @Test
    fun `executes an instruction and stops at the end of text`() {
        val emulator = ARMv7Emulator(program(0xE3A0002A.toInt()))

        emulator.forward()

        assertEquals(42, emulator.registers.get(0))
        assertFalse(emulator.inBounds())
    }

    @Test
    fun `reset clears registers and memory from the previous program`() {
        val emulator = ARMv7Emulator(
            program(0xE3A0002A.toInt(), data = byteArrayOf(0x12, 0x34))
        )
        emulator.forward()
        assertEquals(42, emulator.registers.get(0))
        assertEquals(0x12, emulator.memory.getByte(ARMv7AddressSpace.DATA_BASE.addr).toInt())

        emulator.reset(program(0xE3A00007.toInt()))

        assertEquals(0, emulator.registers.get(0))
        assertEquals(0, emulator.memory.getByte(ARMv7AddressSpace.DATA_BASE.addr).toInt())
        assertEquals(ARMv7AddressSpace.TEXT_BASE.addr.toInt(), emulator.registers.getPC())
    }

    @Test
    fun `snapshot contains a copy of the register file`() {
        val emulator = ARMv7Emulator(program(0xE3A0002A.toInt()))
        emulator.forward()

        val snapshot = emulator.snapshot(EmulatorStatus.RUNNING, 1L, null)

        assertEquals(42, snapshot.register(0))
        assertEquals(emulator.registers.getPC(), snapshot.pc)
    }
}
