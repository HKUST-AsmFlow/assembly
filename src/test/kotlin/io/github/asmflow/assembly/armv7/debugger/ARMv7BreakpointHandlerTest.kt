package io.github.asmflow.assembly.armv7.debugger

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.xdebugger.XDebuggerManager
import io.github.asmflow.assembly.armv7.debugger.breakpoints.ARMv7BreakpointHandler
import io.github.asmflow.assembly.armv7.debugger.breakpoints.ARMv7BreakpointType
import org.junit.Assert.assertEquals

class ARMv7BreakpointHandlerTest : BasePlatformTestCase() {
    fun testTracksRegisteredBreakpointLines() {
        val file = myFixture.configureByText("test.arm", "mov r0, #1\nmov r1, #2\n")
        val updates = mutableListOf<Set<Int>>()
        val handler = ARMv7BreakpointHandler { updates.add(it) }
        val manager = XDebuggerManager.getInstance(project).breakpointManager
        val breakpoint = manager.addLineBreakpoint(ARMv7BreakpointType(), file.virtualFile.url, 1, null)

        handler.registerBreakpoint(breakpoint)
        assertEquals(setOf(1), handler.breakpointLines)

        handler.unregisterBreakpoint(breakpoint, false)
        assertTrue(handler.breakpointLines.isEmpty())
        assertEquals(listOf(setOf(1), emptySet<Int>()), updates)
    }

    fun testTracksMultipleBreakpointsAndIgnoresDuplicateRegistration() {
        val file = myFixture.configureByText("multiple.arm", "mov r0, #1\nmov r1, #2\nmov r2, #3\n")
        val updates = mutableListOf<Set<Int>>()
        val handler = ARMv7BreakpointHandler { updates.add(it) }
        val manager = XDebuggerManager.getInstance(project).breakpointManager
        val first = manager.addLineBreakpoint(ARMv7BreakpointType(), file.virtualFile.url, 1, null)
        val second = manager.addLineBreakpoint(ARMv7BreakpointType(), file.virtualFile.url, 2, null)

        handler.registerBreakpoint(first)
        handler.registerBreakpoint(first)
        handler.registerBreakpoint(second)
        assertEquals(setOf(1, 2), handler.breakpointLines)

        handler.unregisterBreakpoint(first, false)
        assertEquals(setOf(2), handler.breakpointLines)
        assertEquals(listOf(setOf(1), setOf(1, 2), setOf(2)), updates)
    }
}
