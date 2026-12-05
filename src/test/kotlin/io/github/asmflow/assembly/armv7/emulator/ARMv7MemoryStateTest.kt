package io.github.asmflow.assembly.armv7.emulator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ARMv7MemoryStateTest {
    private val textBase = ARMv7AddressSpace.TEXT_BASE.addr
    private val dataBase = ARMv7AddressSpace.DATA_BASE.addr
    private val stackTop = ARMv7AddressSpace.STACK_TOP.addr

    @Test
    fun `reads instruction words from text`() {
        val memory = ARMv7MemoryState(listOf(0x11223344, 0x55667788))

        assertEquals(0x11223344, memory.fetchInstruction(textBase))
        assertEquals(0x55667788, memory.fetchInstruction(textBase + 4u))
        assertEquals(0x11223344u, memory.getWord(textBase))
    }

    @Test
    fun `reads unaligned text bytes in little endian order`() {
        val memory = ARMv7MemoryState(listOf(0x11223344, 0))

        assertEquals(0x44, memory.getByte(textBase).toInt())
        assertEquals(0x33, memory.getByte(textBase + 1u).toInt())
        assertEquals(0x00112233u, memory.getWord(textBase + 1u))
    }

    @Test
    fun `loads data section and reads it back`() {
        val memory = ARMv7MemoryState(emptyList(), byteArrayOf(1, 2, 3, 4))

        assertEquals(0x04030201u, memory.getWord(dataBase))
        assertEquals(2, memory.getByte(dataBase + 1u).toInt())
    }

    @Test
    fun `unwritten writable memory reads as zero`() {
        val memory = ARMv7MemoryState(emptyList())

        assertEquals(0, memory.getByte(dataBase + 123u).toInt())
        assertEquals(0u, memory.getWord(stackTop - 4u))
    }

    @Test
    fun `word writes round-trip across a page boundary`() {
        val memory = ARMv7MemoryState(emptyList())
        val address = dataBase + 4094u

        memory.setWord(address, 0xDEADBEEFu)

        assertEquals(0xDEADBEEFu, memory.getWord(address))
        assertEquals(0xEF, memory.getByte(address).toInt())
        assertEquals(0xDEAD, memory.getHalf(address + 2u).toInt())
    }

    @Test
    fun `half writes round-trip across a page boundary`() {
        val memory = ARMv7MemoryState(emptyList())
        val address = dataBase + 4095u

        memory.setHalf(address, 0xBEEFu)

        assertEquals(0xBEEF, memory.getHalf(address).toInt())
    }

    @Test
    fun `writes to the top of the stack`() {
        val memory = ARMv7MemoryState(emptyList())
        val address = stackTop - 4u

        memory.setWord(address, 0xCAFEBABEu)

        assertEquals(0xCAFEBABEu, memory.getWord(address))
    }

    @Test
    fun `rejects writes to text and outside writable memory`() {
        val memory = ARMv7MemoryState(listOf(0))

        assertThrows(EmulationException::class.java) {
            memory.setWord(textBase, 0u)
        }
        assertThrows(EmulationException::class.java) {
            memory.setWord(stackTop, 0u)
        }
    }

    @Test
    fun `rejects unaligned instruction fetch`() {
        val memory = ARMv7MemoryState(listOf(0))

        assertThrows(EmulationException::class.java) {
            memory.fetchInstruction(textBase + 2u)
        }
    }

    @Test
    fun `limits the number of writable pages`() {
        val memory = ARMv7MemoryState()

        for (page in 0 until 1024) {
            memory.setByte(dataBase + (page * 4096).toUInt(), 1u.toUByte())
        }

        assertEquals(1024, memory.allocatedPageCount)
        assertThrows(EmulationException::class.java) {
            memory.setByte(dataBase + (1024 * 4096).toUInt(), 1u.toUByte())
        }
    }

    @Test
    fun `rejects data that exceeds the writable page budget`() {
        assertThrows(EmulationException::class.java) {
            ARMv7MemoryState(emptyList(), ByteArray(1024 * 4096 + 1))
        }
    }

    @Test
    fun `loading a new program clears the page budget`() {
        val memory = ARMv7MemoryState(emptyList(), ByteArray(4096))

        assertEquals(1, memory.allocatedPageCount)
        memory.loadProgram(emptyList(), byteArrayOf(1))
        assertEquals(1, memory.allocatedPageCount)
    }
}
