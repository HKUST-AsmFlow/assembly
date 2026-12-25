package io.github.asmflow.assembly.armv7.debugger

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import io.github.asmflow.assembly.armv7.assembler.AssembledProgram
import io.github.asmflow.assembly.armv7.emulator.ARMv7AddressSpace
import io.github.asmflow.assembly.armv7.emulator.ARMv7EmulatorService
import io.github.asmflow.assembly.armv7.emulator.EmulatorSnapshot
import io.github.asmflow.assembly.armv7.emulator.EmulatorStatus
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class ARMv7DebugServiceTest : BasePlatformTestCase() {
    fun testPausesAtBreakpointStepsAndResumes() {
        val base = ARMv7AddressSpace.TEXT_BASE.addr.toInt()
        val service = project.getService(ARMv7EmulatorService::class.java)
        val snapshots = LinkedBlockingQueue<EmulatorSnapshot>()
        val program = AssembledProgram(
            listOf(
                0xE3A00001.toInt(), // mov r0, #1
                0xE3A01002.toInt(), // mov r1, #2
                0xE3A02003.toInt(), // mov r2, #3
                0xE3A03004.toInt(), // mov r3, #4
            ),
            byteArrayOf(),
            emptyMap(),
            intArrayOf(10, 11, 12, 13),
        )
        val handle = service.createDebugHandle(program) { snapshots.offer(it) }
        handle.breakpoints = setOf(base + 8)
        val exitCode = AtomicInteger(-1)

        val thread = Thread { exitCode.set(handle.run()) }
        thread.start()
        try {
            val paused = snapshots.poll(2, TimeUnit.SECONDS) ?: error("did not pause at breakpoint")
            assertEquals(EmulatorStatus.PAUSED, paused.status)
            assertEquals(base + 8, paused.pc)
            assertEquals(1, paused.register(0))
            assertEquals(2, paused.register(1))

            handle.step()

            val stepped = snapshots.poll(2, TimeUnit.SECONDS) ?: error("did not pause after step")
            assertEquals(EmulatorStatus.PAUSED, stepped.status)
            assertEquals(base + 12, stepped.pc)
            assertEquals(3, stepped.register(2))

            handle.resume()
            thread.join(2000)
            assertFalse(thread.isAlive)
            assertEquals(0, exitCode.get())
            assertEquals(EmulatorStatus.TERMINATED, service.status)
        } finally {
            handle.stop()
            thread.join(1000)
        }
    }

    fun testPauseAndStopWhilePaused() {
        val base = ARMv7AddressSpace.TEXT_BASE.addr.toInt()
        val service = project.getService(ARMv7EmulatorService::class.java)
        val snapshots = LinkedBlockingQueue<EmulatorSnapshot>()
        val program = AssembledProgram(
            // b . (branch to self), so the program only terminates when stopped.
            listOf(0xEAFFFFFE.toInt()),
            byteArrayOf(),
            emptyMap(),
            intArrayOf(0),
        )
        val handle = service.createDebugHandle(program) { snapshots.offer(it) }
        val thread = Thread { handle.run() }
        thread.start()
        try {
            handle.pause()
            val paused = snapshots.poll(2, TimeUnit.SECONDS) ?: error("did not pause")
            assertEquals(EmulatorStatus.PAUSED, paused.status)
            assertEquals(base, paused.pc)

            handle.stop()
            thread.join(2000)
            assertFalse(thread.isAlive)
            assertEquals(EmulatorStatus.TERMINATED, service.status)
        } finally {
            handle.stop()
            thread.join(1000)
        }
    }

    fun testBreakpointAddedWhileRunningIsHit() {
        val base = ARMv7AddressSpace.TEXT_BASE.addr.toInt()
        val service = project.getService(ARMv7EmulatorService::class.java)
        val snapshots = LinkedBlockingQueue<EmulatorSnapshot>()
        val program = AssembledProgram(
            // b . (branch to self), so the program keeps running until the breakpoint fires.
            listOf(0xEAFFFFFE.toInt()),
            byteArrayOf(),
            emptyMap(),
            intArrayOf(0),
        )
        val handle = service.createDebugHandle(program) { snapshots.offer(it) }
        val thread = Thread { handle.run() }
        thread.start()
        try {
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2)
            while (service.status != EmulatorStatus.RUNNING && System.nanoTime() < deadline) {
                Thread.sleep(1)
            }
            assertEquals(EmulatorStatus.RUNNING, service.status)

            handle.breakpoints = setOf(base)
            val paused = snapshots.poll(2, TimeUnit.SECONDS) ?: error("did not pause at added breakpoint")
            assertEquals(EmulatorStatus.PAUSED, paused.status)
            assertEquals(base, paused.pc)

            handle.stop()
            thread.join(2000)
            assertFalse(thread.isAlive)
        } finally {
            handle.stop()
            thread.join(1000)
        }
    }

    fun testStopBeforeRunDoesNotExecuteProgram() {
        val service = project.getService(ARMv7EmulatorService::class.java)
        val paused = AtomicInteger()
        val program = AssembledProgram(
            listOf(0xE3A0002A.toInt()), // mov r0, #42
            byteArrayOf(),
            emptyMap(),
        )
        val handle = service.createDebugHandle(program) { paused.incrementAndGet() }
        handle.stop()

        assertEquals(0, handle.run())
        assertEquals(0, paused.get())
        assertEquals(EmulatorStatus.TERMINATED, service.status)
    }
}
