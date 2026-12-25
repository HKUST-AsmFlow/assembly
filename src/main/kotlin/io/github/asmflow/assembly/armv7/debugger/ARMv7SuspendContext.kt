package io.github.asmflow.assembly.armv7.debugger

import com.intellij.ui.ColoredTextContainer
import com.intellij.ui.SimpleTextAttributes
import com.intellij.xdebugger.XSourcePosition
import com.intellij.xdebugger.frame.XCompositeNode
import com.intellij.xdebugger.frame.XExecutionStack
import com.intellij.xdebugger.frame.XStackFrame
import com.intellij.xdebugger.frame.XSuspendContext
import com.intellij.xdebugger.frame.XValue
import com.intellij.xdebugger.frame.XValueChildrenList
import com.intellij.xdebugger.frame.XValueNode
import com.intellij.xdebugger.frame.XValuePlace
import io.github.asmflow.assembly.armv7.emulator.EmulatorSnapshot

/**
 * Minimal XDebugger suspend context for the single-threaded ARMv7 machine. The stack frame
 * exposes the registers and flags captured in the snapshot at the pause point.
 */
internal class ARMv7SuspendContext(
    private val stack: XExecutionStack,
) : XSuspendContext() {
    override fun getActiveExecutionStack(): XExecutionStack = stack
}

private class ARMv7ExecutionStack(
    private val frame: XStackFrame,
) : XExecutionStack("ARMv7") {
    override fun getTopFrame(): XStackFrame = frame

    override fun computeStackFrames(firstFrameIndex: Int, container: XStackFrameContainer) {
        if (firstFrameIndex == 0) {
            container.addStackFrames(listOf(frame), true)
        }
    }
}

fun createARMv7SuspendContext(
    snapshot: EmulatorSnapshot,
    position: XSourcePosition?,
): XSuspendContext = ARMv7SuspendContext(
    ARMv7ExecutionStack(ARMv7StackFrame(snapshot, position))
)

private class ARMv7StackFrame(
    private val snapshot: EmulatorSnapshot,
    private val position: XSourcePosition?,
) : XStackFrame() {
    override fun getSourcePosition(): XSourcePosition? = position

    override fun customizePresentation(container: ColoredTextContainer) {
        container.append("ARMv7", SimpleTextAttributes.REGULAR_ATTRIBUTES)
    }

    override fun computeChildren(node: XCompositeNode) {
        val children = XValueChildrenList()
        for (i in 0..15) {
            children.add("r$i", ARMv7Value(snapshot.register(i)))
        }
        children.add("N", ARMv7Value(if (snapshot.flags.n) 1 else 0))
        children.add("Z", ARMv7Value(if (snapshot.flags.z) 1 else 0))
        children.add("C", ARMv7Value(if (snapshot.flags.c) 1 else 0))
        children.add("V", ARMv7Value(if (snapshot.flags.v) 1 else 0))
        node.addChildren(children, true)
    }
}

private class ARMv7Value(private val value: Int) : XValue() {
    override fun computePresentation(node: XValueNode, place: XValuePlace) {
        node.setPresentation(null, "int", "0x%08X".format(value), false)
    }
}
