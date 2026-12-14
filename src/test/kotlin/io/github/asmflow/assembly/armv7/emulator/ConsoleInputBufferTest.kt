package io.github.asmflow.assembly.armv7.emulator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class ConsoleInputBufferTest {
    @Test
    fun `reads bytes written through the output stream`() {
        val input = ConsoleInputBuffer()
        input.asOutputStream().write("abc".toByteArray())

        val destination = ByteArray(2)

        assertEquals(2, input.read(destination))
        assertEquals("ab", String(destination))
    }

    @Test
    fun `returns zero after close when drained`() {
        val input = ConsoleInputBuffer()
        input.asOutputStream().write(byteArrayOf(1))
        input.close()

        val destination = ByteArray(4)

        assertEquals(1, input.read(destination))
        assertEquals(0, input.read(destination))
    }

    @Test
    fun `returns EINTR after cancel`() {
        val input = ConsoleInputBuffer()
        input.cancel()

        assertEquals(-ARMv7Errno.EINTR, input.read(ByteArray(1)))
    }

    @Test
    fun `blocks until input arrives`() {
        val input = ConsoleInputBuffer()
        val started = CountDownLatch(1)
        val result = arrayOfNulls<Int>(1)

        val reader = Thread {
            started.countDown()
            result[0] = input.read(ByteArray(1))
        }
        reader.start()

        assertTrue(started.await(2, TimeUnit.SECONDS))
        assertTrue(reader.isAlive)

        input.asOutputStream().write(byteArrayOf(0x2A))
        reader.join(2000)

        assertFalse(reader.isAlive)
        assertEquals(1, result[0])
    }
}
