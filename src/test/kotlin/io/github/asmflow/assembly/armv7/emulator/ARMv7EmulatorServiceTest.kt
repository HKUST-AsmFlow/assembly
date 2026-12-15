package io.github.asmflow.assembly.armv7.emulator

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import io.github.asmflow.assembly.armv7.assembler.AssembledProgram
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class ARMv7EmulatorServiceTest : BasePlatformTestCase() {
    private val service: ARMv7EmulatorService
        get() = project.getService(ARMv7EmulatorService::class.java)

    fun testServiceIsAProjectSingleton() {
        assertSame(service, project.getService(ARMv7EmulatorService::class.java))
    }

    fun testRunsAProgramToCompletion() {
        val exitCode = service.run(
            AssembledProgram(
                listOf(0xE3A0002A.toInt()), // mov r0, #42
                byteArrayOf(),
                emptyMap(),
            )
        )

        assertEquals(0, exitCode)
        assertEquals(42, service.emulator.registers.get(0))
        assertEquals(EmulatorStatus.TERMINATED, service.status)
    }

    fun testSecondRunResetsTheSameMachine() {
        service.run(AssembledProgram(listOf(0xE3A0002A.toInt()), byteArrayOf(), emptyMap()))
        assertEquals(42, service.emulator.registers.get(0))

        service.run(AssembledProgram(listOf(0xE3A00007.toInt()), byteArrayOf(), emptyMap()))

        assertEquals(7, service.emulator.registers.get(0))
        assertEquals(EmulatorStatus.TERMINATED, service.status)
    }

    fun testChangingMemoryWindowAfterRunPublishesTheNewWindow() {
        service.run(
            AssembledProgram(
                listOf(0xE3A0002A.toInt()), // mov r0, #42
                byteArrayOf(0x2A),
                emptyMap(),
            )
        )

        val base = ARMv7AddressSpace.DATA_BASE.addr.toInt()
        service.setMemoryWindow(base, 1)

        val snapshot = service.snapshot()
        assertEquals(base, snapshot.memory?.base)
        assertEquals(0x2A, snapshot.memory?.words?.get(0)?.and(0xFF))
    }

    fun testReportsWaitingForInputWhenReadBlocks() {
        val waiting = CountDownLatch(1)
        val release = CountDownLatch(1)
        val host = object : ARMv7SyscallHandler {
            override fun write(fd: Int, text: String) = Unit

            override fun read(fd: Int, buffer: ByteArray): Int {
                service.enterWaitingForInput()
                waiting.countDown()
                try {
                    release.await()
                    buffer[0] = 'x'.code.toByte()
                    return 1
                } finally {
                    service.leaveWaitingForInput()
                }
            }

            override fun cancelBlockingCalls() {
                release.countDown()
            }
        }

        val program = AssembledProgram(
            listOf(
                0xE3A00000.toInt(), // mov r0, #0
                0xE1A0100D.toInt(), // mov r1, sp
                0xE2411004.toInt(), // sub r1, r1, #4
                0xE3A02001.toInt(), // mov r2, #1
                0xE3A07003.toInt(), // mov r7, #3
                0xEF000000.toInt(), // svc #0
            ),
            byteArrayOf(),
            emptyMap(),
        )

        val runner = Thread { service.run(program, host) }
        runner.start()

        try {
            assertTrue(waiting.await(2, TimeUnit.SECONDS))
            assertEquals(EmulatorStatus.WAITING_FOR_INPUT, service.status)
            assertEquals(EmulatorStatus.WAITING_FOR_INPUT, service.snapshot().status)
        } finally {
            release.countDown()
            runner.join(2000)
        }

        assertFalse(runner.isAlive)
        assertEquals(EmulatorStatus.TERMINATED, service.status)
    }
}
