package io.github.asmflow.assembly.armv7.emulator

import io.github.asmflow.assembly.armv7.assembler.AssembledProgram
import org.junit.Assert.assertEquals
import org.junit.Test

class ARMv7ReadSyscallTest {
    private val stackTop = ARMv7AddressSpace.STACK_TOP.addr

    private fun readProgram(count: Int = 3): AssembledProgram =
        AssembledProgram(
            listOf(
                0xE3A00000.toInt(), // mov r0, #0       fd = stdin
                0xE1A0100D.toInt(), // mov r1, sp       one word below the top of stack
                0xE2411004.toInt(), // sub r1, r1, #4
                0xE3A02000.toInt() or count, // mov r2, #count
                0xE3A07003.toInt(), // mov r7, #3       read
                0xEF000000.toInt(), // svc #0
            ),
            byteArrayOf(),
            emptyMap(),
        )

    private class TestHost(private val input: ByteArray) : ARMv7SyscallHandler {
        var reads = 0

        override fun write(fd: Int, text: String) = Unit

        override fun read(fd: Int, buffer: ByteArray): Int {
            reads++
            if (fd != 0) return -ARMv7Errno.EBADF
            val count = minOf(input.size, buffer.size)
            input.copyInto(buffer, 0, 0, count)
            return count
        }
    }

    private fun run(program: AssembledProgram, host: ARMv7SyscallHandler): ARMv7Emulator {
        val emulator = ARMv7Emulator(program, host)
        while (emulator.inBounds()) emulator.forward()
        return emulator
    }

    @Test
    fun `reads stdin into the guest buffer`() {
        val host = TestHost("abc".toByteArray())
        val emulator = run(readProgram(), host)

        assertEquals(3, emulator.registers.get(0))
        assertEquals('a'.code, emulator.memory.getByte(stackTop - 4u).toInt())
        assertEquals('b'.code, emulator.memory.getByte(stackTop - 3u).toInt())
        assertEquals('c'.code, emulator.memory.getByte(stackTop - 2u).toInt())
        assertEquals(1, host.reads)
    }

    @Test
    fun `returns the number of bytes actually read`() {
        val host = TestHost("ab".toByteArray())
        val emulator = run(readProgram(count = 3), host)

        assertEquals(2, emulator.registers.get(0))
        assertEquals(0, emulator.memory.getByte(stackTop - 2u).toInt())
    }

    @Test
    fun `returns zero at end of input`() {
        val emulator = run(readProgram(), TestHost(byteArrayOf()))

        assertEquals(0, emulator.registers.get(0))
    }

    @Test
    fun `rejects an invalid file descriptor`() {
        val host = object : ARMv7SyscallHandler {
            override fun write(fd: Int, text: String) = Unit
            override fun read(fd: Int, buffer: ByteArray): Int = -ARMv7Errno.EBADF
        }
        val emulator = run(readProgram(), host)

        assertEquals(-ARMv7Errno.EBADF, emulator.registers.get(0))
    }

    @Test
    fun `does not call the host for a zero-length read`() {
        val host = TestHost("abc".toByteArray())
        val emulator = run(readProgram(count = 0), host)

        assertEquals(0, emulator.registers.get(0))
        assertEquals(0, host.reads)
    }

    @Test
    fun `rejects a read buffer outside writable memory`() {
        val host = TestHost("abc".toByteArray())
        val program = AssembledProgram(
            listOf(
                0xE3A00000.toInt(), // mov r0, #0
                0xE3001000.toInt(), // movw r1, #0
                0xE3401040.toInt(), // movt r1, #0x0040 -> r1 = 0x00400000 (text)
                0xE3A02003.toInt(), // mov r2, #3
                0xE3A07003.toInt(), // mov r7, #3
                0xEF000000.toInt(), // svc #0
            ),
            byteArrayOf(),
            emptyMap(),
        )
        val emulator = run(program, host)

        assertEquals(-ARMv7Errno.EFAULT, emulator.registers.get(0))
    }
}
