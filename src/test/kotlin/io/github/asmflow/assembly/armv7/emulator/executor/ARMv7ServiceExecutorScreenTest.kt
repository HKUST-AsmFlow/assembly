package io.github.asmflow.assembly.armv7.emulator.executor

import io.github.asmflow.assembly.armv7.assembler.AssembledProgram
import io.github.asmflow.assembly.armv7.emulator.ARMv7Emulator
import io.github.asmflow.assembly.armv7.emulator.ARMv7MemoryState
import io.github.asmflow.assembly.armv7.emulator.ARMv7RegisterState
import io.github.asmflow.assembly.armv7.emulator.ARMv7SyscallHandler
import io.github.asmflow.assembly.armv7.emulator.screen.ARMv7ScreenHandler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ARMv7ServiceExecutorScreenTest {
    private val memory = ARMv7MemoryState()
    private val registers = ARMv7RegisterState()
    private val screen = RecordingScreen()
    private val executor = ARMv7ServiceExecutor(registers, memory, ARMv7SyscallHandler.None, screen)

    @Test
    fun `image_load passes a guest string path and returns the handle`() {
        writeCString(0x1000_0000, "img.png")
        registers.set(0, 0x1000_0000)

        executor.execute(110)

        assertEquals("img.png", screen.loadedPath)
        assertEquals(7, registers.get(0))
    }

    @Test
    fun `image load failures are reported to stderr`() {
        val writes = mutableListOf<Pair<Int, String>>()
        val host = object : ARMv7SyscallHandler {
            override fun write(fd: Int, text: String) {
                writes += fd to text
            }
        }
        val failingScreen = object : ARMv7ScreenHandler {
            override fun loadImage(path: String): Int = -1
            override val lastImageError: String = "missing image"
        }
        val localExecutor = ARMv7ServiceExecutor(registers, memory, host, failingScreen)
        writeCString(0x1000_0000, "missing.png")
        registers.set(0, 0x1000_0000)

        localExecutor.execute(110)

        assertEquals(-1, registers.get(0))
        assertEquals(listOf(2 to "image_load: missing image\n"), writes)
    }

    @Test
    fun `background and sprite services pass r0-r2`() {
        registers.set(0, 3)
        executor.execute(111)
        assertEquals(3, screen.backgroundHandle)
        assertEquals(0, registers.get(0))

        executor.execute(112)
        assertEquals(5, registers.get(0))

        registers.set(0, 5)
        registers.set(1, 10)
        registers.set(2, 20)
        executor.execute(113)
        assertEquals(Triple(5, 10, 20), screen.movedSprite)
        assertEquals(0, registers.get(0))

        registers.set(0, 5)
        registers.set(1, 3)
        registers.set(2, 2)
        executor.execute(114)
        assertEquals(Triple(5, 3, 2), screen.setSpriteArgs)
        assertEquals(0, registers.get(0))
    }

    @Test
    fun `text_set passes x, y and a null-terminated string`() {
        writeCString(0x1000_0100, "hi")
        registers.set(0, 2)
        registers.set(1, 11)
        registers.set(2, 22)
        registers.set(3, 0x1000_0100)

        executor.execute(115)

        assertEquals(2, screen.textSlot)
        assertEquals(11, screen.textX)
        assertEquals(22, screen.textY)
        assertEquals("hi", screen.text)
        assertEquals(0, registers.get(0))
    }

    @Test
    fun `text_set with a null pointer clears the slot`() {
        registers.set(0, 2)
        registers.set(3, 0)

        executor.execute(115)

        assertEquals(2, screen.textSlot)
        assertNull(screen.text)
        assertEquals(0, registers.get(0))
    }

    @Test
    fun `present calls the screen host`() {
        executor.execute(116)

        assertEquals(1, screen.presentCount)
        assertEquals(0, registers.get(0))
    }

    @Test
    fun `the emulator routes numbered services to the screen handler`() {
        val emulator = ARMv7Emulator(
            AssembledProgram(
                listOf(
                    0xE3A00000.toInt(), // mov r0, #0
                    0xEF000070.toInt(), // svc #112: sprite_create
                    0xE3A07001.toInt(), // mov r7, #1
                    0xEF000000.toInt(), // svc #0: exit
                ),
                byteArrayOf(),
                emptyMap(),
            ),
            ARMv7SyscallHandler.None,
            screen,
        )

        while (emulator.inBounds()) emulator.forward()

        assertEquals(1, screen.createSpriteCount)
        assertEquals(5, emulator.exitCode)
    }

    private fun writeCString(address: Int, value: String) {
        val bytes = value.toByteArray(Charsets.UTF_8)
        for (i in bytes.indices) {
            memory.setByte((address + i).toUInt(), bytes[i].toUByte())
        }
        memory.setByte((address + bytes.size).toUInt(), 0u)
    }

    private class RecordingScreen : ARMv7ScreenHandler {
        var loadedPath: String? = null
        var backgroundHandle = -1
        var movedSprite: Triple<Int, Int, Int>? = null
        var setSpriteArgs: Triple<Int, Int, Int>? = null
        var textSlot = -1
        var textX = -1
        var textY = -1
        var text: String? = null
        var presentCount = 0
        var createSpriteCount = 0

        override fun loadImage(path: String): Int {
            loadedPath = path
            return 7
        }

        override fun setBackground(imageHandle: Int): Int {
            backgroundHandle = imageHandle
            return 0
        }

        override fun createSprite(): Int {
            createSpriteCount++
            return 5
        }

        override fun moveSprite(spriteId: Int, x: Int, y: Int): Int {
            movedSprite = Triple(spriteId, x, y)
            return 0
        }

        override fun setSprite(spriteId: Int, imageHandle: Int, flags: Int): Int {
            setSpriteArgs = Triple(spriteId, imageHandle, flags)
            return 0
        }

        override fun setText(slot: Int, x: Int, y: Int, text: String?): Int {
            textSlot = slot
            textX = x
            textY = y
            this.text = text
            return 0
        }

        override fun present(): Int {
            presentCount++
            return 0
        }
    }
}
