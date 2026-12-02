package io.github.asmflow.assembly.armv7.emulator

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import io.github.asmflow.assembly.armv7.assembler.AssembledProgram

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
}
