package io.github.asmflow.assembly.armv7.emulator.executor

import io.github.asmflow.assembly.armv7.emulator.ARMv7MemoryState
import io.github.asmflow.assembly.armv7.emulator.ARMv7RegisterState
import io.github.asmflow.assembly.armv7.emulator.ARMv7SyscallHandler
import io.github.asmflow.assembly.armv7.emulator.EmulationException
import io.github.asmflow.assembly.armv7.emulator.screen.ARMv7ScreenHandler
import kotlin.random.Random

/**
 * Executes AsmFlow services: `svc #N` with N != 0. Arguments are in R0-R3 and the result is
 * returned in R0. Service numbers follow MARS where MARS has the same service.
 *
 * `svc #0` is not handled here; it is a Linux syscall (see [ARMv7SupervisorCallExecutor]).
 */
class ARMv7ServiceExecutor(
    private val registers: ARMv7RegisterState,
    private val memory: ARMv7MemoryState,
    private val host: ARMv7SyscallHandler,
    private val screen: ARMv7ScreenHandler = ARMv7ScreenHandler.None,
) {
    fun execute(service: Int) {
        when (service) {
            PRINT_INT -> printInt()
            PRINT_STRING -> printString()
            READ_INT -> readInt()
            READ_STRING -> readString()
            PRINT_CHAR -> printChar()
            READ_CHAR -> readChar()
            TIME_MS -> timeMs()
            MIDI_NOTE -> host.midiNote(registers.get(0), registers.get(1), registers.get(2), registers.get(3))
            SLEEP -> sleep()
            RANDOM_RANGE -> randomRange()
            IMAGE_LOAD -> loadImage()
            SET_BACKGROUND -> registers.set(0, screen.setBackground(registers.get(0)))
            SPRITE_CREATE -> registers.set(0, screen.createSprite())
            SPRITE_MOVE -> registers.set(
                0,
                screen.moveSprite(registers.get(0), registers.get(1), registers.get(2))
            )
            SPRITE_SET -> registers.set(
                0,
                screen.setSprite(registers.get(0), registers.get(1), registers.get(2))
            )
            TEXT_SET -> setText()
            PRESENT -> registers.set(0, screen.present())
            KEY_DOWN -> keyDown()
            SOUND_PLAY -> playSound()
            SOUND_STOP -> registers.set(0, host.stopSound(registers.get(0)))
            else -> throw EmulationException("Unknown service svc #$service")
        }
    }

    private fun printInt() {
        host.write(STDOUT, registers.get(0).toString())
    }

    private fun printString() {
        host.write(STDOUT, readCString(registers.get(0)))
    }

    private fun printChar() {
        val byte = (registers.get(0) and 0xFF).toByte()
        host.write(STDOUT, String(byteArrayOf(byte), Charsets.UTF_8))
    }

    private fun loadImage() {
        val path = readCString(registers.get(0))
        val handle = screen.loadImage(path)
        if (handle < 0) {
            screen.lastImageError?.let { reason ->
                host.write(STDERR, "image_load: $reason\n")
            }
        }
        registers.set(0, handle)
    }

    private fun setText() {
        val slot = registers.get(0)
        val x = registers.get(1)
        val y = registers.get(2)
        val address = registers.get(3)
        val text = if (address == 0) null else readCString(address)
        registers.set(0, screen.setText(slot, x, y, text))
    }

    /**
     * Letter keys are identified by their uppercase ASCII code; lowercase is accepted too.
     */
    private fun keyDown() {
        val code = registers.get(0)
        val keyCode = if (code in 'a'.code..'z'.code) code - 'a'.code + 'A'.code else code
        registers.set(0, if (screen.isKeyDown(keyCode)) 1 else 0)
    }

    private fun playSound() {
        val path = readCString(registers.get(0))
        val loop = registers.get(1) != 0
        val volume = registers.get(2)
        registers.set(0, host.playSound(path, loop, volume))
    }

    /**
     * Reads one line and parses it as a decimal integer, like MARS: anything else is a runtime error.
     */
    private fun readInt() {
        val line = readLine().trim()
        val value = line.toIntOrNull()
            ?: throw EmulationException("read_int: \"$line\" is not an integer")
        registers.set(0, value)
    }

    /**
     * fgets-style, like MARS: for a buffer of n bytes, reads at most n - 1 characters, stopping
     * after a newline (which is kept), then adds a null byte. Unread input stays for the next read.
     */
    private fun readString() {
        val buffer = registers.get(0).toUInt()
        val size = registers.get(1)
        if (size < 1) return

        var count = 0
        while (count < size - 1) {
            val byte = readByte() ?: break
            memory.setByte(buffer + count.toUInt(), byte.toUByte())
            count++
            if (byte == NEWLINE) break
        }
        memory.setByte(buffer + count.toUInt(), 0u)
    }

    /**
     * Returns the next input byte in R0, or -1 at the end of input.
     */
    private fun readChar() {
        val byte = readByte()
        registers.set(0, byte?.toInt()?.and(0xFF) ?: -1)
    }

    /**
     * Milliseconds since the Unix epoch: low word in R0, high word in R1.
     */
    private fun timeMs() {
        val now = System.currentTimeMillis()
        registers.set(0, now.toInt())
        registers.set(1, (now ushr 32).toInt())
    }

    private fun sleep() {
        val ms = registers.get(0)
        if (ms > 0) host.sleep(ms)
    }

    /**
     * A random integer in [0, R0).
     */
    private fun randomRange() {
        val bound = registers.get(0)
        if (bound <= 0) {
            throw EmulationException("random_range: the upper bound must be positive, got $bound")
        }
        registers.set(0, Random.nextInt(bound))
    }

    /**
     * Reads input up to and including the next newline, or until the end of input.
     */
    private fun readLine(): String {
        val bytes = mutableListOf<Byte>()
        while (true) {
            val byte = readByte() ?: break
            if (byte == NEWLINE) break
            bytes.add(byte)
        }
        return String(bytes.toByteArray(), Charsets.UTF_8)
    }

    /**
     * One byte at a time, so a service never takes input beyond what it uses.
     * Returns null at the end of input or when the run is stopped.
     */
    private fun readByte(): Byte? {
        val buffer = ByteArray(1)
        return if (host.read(STDIN, buffer) == 1) buffer[0] else null
    }

    private fun readCString(address: Int): String {
        val bytes = mutableListOf<Byte>()
        var addr = address.toUInt()
        while (true) {
            val byte = memory.getByte(addr).toByte()
            if (byte == 0.toByte()) break
            if (bytes.size == MAX_STRING_LENGTH) {
                throw EmulationException("String at 0x${address.toUInt().toString(16)} has no null terminator")
            }
            bytes.add(byte)
            addr++
        }
        return String(bytes.toByteArray(), Charsets.UTF_8)
    }

    private companion object {
        const val PRINT_INT = 1
        const val PRINT_STRING = 4
        const val READ_INT = 5
        const val READ_STRING = 8
        const val PRINT_CHAR = 11
        const val READ_CHAR = 12
        const val TIME_MS = 30
        const val MIDI_NOTE = 31
        const val SLEEP = 32
        const val RANDOM_RANGE = 42

        const val IMAGE_LOAD = 110
        const val SET_BACKGROUND = 111
        const val SPRITE_CREATE = 112
        const val SPRITE_MOVE = 113
        const val SPRITE_SET = 114
        const val TEXT_SET = 115
        const val PRESENT = 116
        const val KEY_DOWN = 120

        const val SOUND_PLAY = 130
        const val SOUND_STOP = 131

        const val STDIN = 0
        const val STDOUT = 1
        const val STDERR = 2
        const val NEWLINE = '\n'.code.toByte()
        const val MAX_STRING_LENGTH = 1 shl 20
    }
}
