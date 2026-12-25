package io.github.asmflow.assembly.armv7.assembler

import com.intellij.execution.filters.TextConsoleBuilderFactory
import com.intellij.openapi.application.ApplicationManager
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

class ARMv7AssemblerSourceLineTest : BasePlatformTestCase() {
    fun testRecordsSourceLinesForInstructions() {
        val file = myFixture.configureByText(
            "test.arm",
            """
            .text
            mov r0, #1
            mov r0, #2
            """.trimIndent(),
        )
        val console = TextConsoleBuilderFactory.getInstance().createBuilder(project).console
        val result = ApplicationManager.getApplication().runReadAction<AssemblerResult<AssembledProgram, List<AssemblerError>>> {
            ARMv7Assembler(console).assemble(listOf(file))
        }

        assertFalse(result.isErr())
        val program = result.unwrap()
        assertEquals(2, program.text.size)
        assertArrayEquals(intArrayOf(1, 2), program.sourceLines)
    }

    fun testUnknownSourceLineForSyntheticInstructions() {
        val file = myFixture.configureByText("synthetic.arm", "mov r0, #1\n")
        val console = TextConsoleBuilderFactory.getInstance().createBuilder(project).console
        val result = ApplicationManager.getApplication().runReadAction<AssemblerResult<AssembledProgram, List<AssemblerError>>> {
            ARMv7Assembler(console).assemble(listOf(file))
        }

        assertFalse(result.isErr())
        val program = result.unwrap()
        assertEquals(program.text.size, program.sourceLines.size)
        assertTrue(program.sourceLines[0] >= 0)
    }
}
