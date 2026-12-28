package io.github.asmflow.assembly.armv7.debugger.breakpoints

import com.intellij.xdebugger.breakpoints.XBreakpointHandler
import com.intellij.xdebugger.breakpoints.XBreakpointProperties
import com.intellij.xdebugger.breakpoints.XLineBreakpoint

class ARMv7BreakpointHandler(
    private val onLinesChanged: (Set<Int>) -> Unit = {},
) : XBreakpointHandler<XLineBreakpoint<XBreakpointProperties<*>>>(
    ARMv7BreakpointType::class.java
) {
    private val breakpointsByLine = linkedMapOf<XLineBreakpoint<XBreakpointProperties<*>>, Int>()

    val breakpointLines: Set<Int>
        get() = synchronized(this) { breakpointsByLine.values.toSet() }

    override fun registerBreakpoint(breakpoint: XLineBreakpoint<XBreakpointProperties<*>>) {
        val snapshot = synchronized(this) {
            if (breakpointsByLine.put(breakpoint, breakpoint.line) == null) {
                breakpointsByLine.values.toSet()
            } else {
                null
            }
        } ?: return
        onLinesChanged(snapshot)
    }

    override fun unregisterBreakpoint(breakpoint: XLineBreakpoint<XBreakpointProperties<*>>, temporary: Boolean) {
        val snapshot = synchronized(this) {
            if (breakpointsByLine.remove(breakpoint) != null) {
                breakpointsByLine.values.toSet()
            } else {
                null
            }
        } ?: return
        onLinesChanged(snapshot)
    }
}
