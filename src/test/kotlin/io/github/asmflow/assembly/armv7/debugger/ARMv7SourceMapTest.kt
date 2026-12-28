package io.github.asmflow.assembly.armv7.debugger

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import io.github.asmflow.assembly.armv7.assembler.AssembledProgram
import io.github.asmflow.assembly.armv7.emulator.ARMv7AddressSpace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull

class ARMv7SourceMapTest : BasePlatformTestCase() {
    fun testMapsLinesAndFallsBackToNextInstruction() {
        val file = myFixture.configureByText("map.arm", ".text\n").virtualFile
        val base = ARMv7AddressSpace.TEXT_BASE.addr.toInt()
        val program = AssembledProgram(
            listOf(0xE3A00001.toInt(), 0xE3A01002.toInt(), 0xE3A02003.toInt()),
            byteArrayOf(),
            emptyMap(),
            intArrayOf(2, 3, 5),
        )
        val map = ARMv7SourceMap.from(program, file)

        assertEquals(base, map.pcForLine(2))
        assertEquals(base + 4, map.pcForLine(3))
        assertEquals(base + 8, map.pcForLine(5))

        // Label and blank lines bind to the next instruction.
        assertEquals(base, map.pcForLine(1))
        assertEquals(base + 8, map.pcForLine(4))
        assertNull(map.pcForLine(6))

        assertEquals(2, map.lineForPc(base))
        assertEquals(3, map.lineForPc(base + 4))
        assertEquals(5, map.lineForPc(base + 8))
        assertEquals(-1, map.lineForPc(base + 12))
    }
}
