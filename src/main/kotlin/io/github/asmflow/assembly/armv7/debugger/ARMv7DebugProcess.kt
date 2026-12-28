package io.github.asmflow.assembly.armv7.debugger

import com.intellij.execution.process.ProcessHandler
import com.intellij.execution.process.ProcessOutputTypes
import com.intellij.execution.ui.ConsoleView
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.ModalityState
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiFile
import com.intellij.xdebugger.XDebugProcess
import com.intellij.xdebugger.XDebugSession
import com.intellij.xdebugger.XDebuggerUtil
import com.intellij.xdebugger.XSourcePosition
import com.intellij.xdebugger.breakpoints.XBreakpointHandler
import com.intellij.xdebugger.evaluation.XDebuggerEditorsProvider
import com.intellij.xdebugger.frame.XSuspendContext
import io.github.asmflow.assembly.armv7.assembler.AssembledProgram
import io.github.asmflow.assembly.armv7.debugger.breakpoints.ARMv7BreakpointHandler
import io.github.asmflow.assembly.armv7.debugger.evaluation.ARMv7DebugEditorsProvider
import io.github.asmflow.assembly.armv7.emulator.ARMv7DebugHandle
import io.github.asmflow.assembly.armv7.emulator.ARMv7EmulatorService
import io.github.asmflow.assembly.armv7.emulator.ARMv7SyscallHandler
import io.github.asmflow.assembly.armv7.emulator.ConsoleInputBuffer
import io.github.asmflow.assembly.armv7.emulator.EmulatorSnapshot
import io.github.asmflow.assembly.armv7.emulator.screen.ARMv7ScreenHandler
import io.github.asmflow.assembly.armv7.emulator.screen.ARMv7ScreenService
import io.github.asmflow.assembly.armv7.execution.configurations.AssemblyRunProfileState
import io.github.asmflow.assembly.armv7.execution.process.AssemblyEmulatorProcessHandler
import io.github.asmflow.assembly.armv7.toolWindows.screen.ARMv7ScreenWindowController

class ARMv7DebugProcess(
    debugSession: XDebugSession,
    private val runState: AssemblyRunProfileState,
) : XDebugProcess(debugSession) {
    private val project = debugSession.project
    private val console: ConsoleView = runState.consoleBuilder.console
    private val debugEditorsProvider = ARMv7DebugEditorsProvider()
    private val consoleInput = ConsoleInputBuffer()
    private val emulatorService = project.getService(ARMv7EmulatorService::class.java)
    private val screenService = project.getService(ARMv7ScreenService::class.java)
    private val screenWindow = project.getService(ARMv7ScreenWindowController::class.java)
    private val breakpointHandler = ARMv7BreakpointHandler { updateBreakpoints() }

    private val processHandler: AssemblyEmulatorProcessHandler = AssemblyEmulatorProcessHandler(
        runEmulation = { runDebugProgram() },
        stopEmulation = { stopDebugRun() },
        processInput = consoleInput.asOutputStream(),
    )

    @Volatile
    private var debugHandle: ARMv7DebugHandle? = null

    @Volatile
    private var sourceMap: ARMv7SourceMap? = null

    @Volatile
    private var temporaryBreakpointPc: Int? = null

    @Volatile
    private var pausedPc: Int = -1

    override fun getEditorsProvider(): XDebuggerEditorsProvider = debugEditorsProvider

    override fun getBreakpointHandlers(): Array<out XBreakpointHandler<*>?> = arrayOf(breakpointHandler)

    override fun createConsole(): ConsoleView {
        console.attachToProcess(processHandler)
        return console
    }

    override fun doGetProcessHandler(): ProcessHandler = processHandler

    override fun resume(context: XSuspendContext?) {
        debugHandle?.resume()
    }

    override fun startStepOver(context: XSuspendContext?) {
        debugHandle?.step()
    }

    override fun startStepInto(context: XSuspendContext?) {
        debugHandle?.step()
    }

    override fun startStepOut(context: XSuspendContext?) {
        // There is no call stack to unwind; step one instruction instead.
        debugHandle?.step()
    }

    override fun runToPosition(position: XSourcePosition, context: XSuspendContext?) {
        val handle = debugHandle ?: return
        val pc = sourceMap?.pcForLine(position.line) ?: return
        if (pc == pausedPc) return
        temporaryBreakpointPc = pc
        updateBreakpoints()
        handle.resume()
    }

    override fun startPausing() {
        debugHandle?.pause()
    }

    override fun stop() {
        processHandler.destroyProcess()
    }

    private fun stopDebugRun() {
        debugHandle?.stop()
        emulatorService.stop()
        consoleInput.close()
    }

    private fun runDebugProgram() {
        if (processHandler.isProcessTerminated || processHandler.isProcessTerminating) return

        val psiFile = ApplicationManager.getApplication().runReadAction<PsiFile> { runState.resolvePsiFile() }
        val sourceFile = ApplicationManager.getApplication().runReadAction<VirtualFile?> { psiFile.virtualFile }
        val psiFileName = ApplicationManager.getApplication().runReadAction<String> { psiFile.name }

        processHandler.notifyTextAvailable("Assembling $psiFileName...\n", ProcessOutputTypes.STDOUT)
        processHandler.exitCode = runState.assembleAndExecute(
            psiFile = psiFile,
            scriptFileName = psiFileName,
            console = console,
            processHandler = processHandler,
            consoleInput = consoleInput,
            emulatorService = emulatorService,
            screenService = screenService,
            screenWindow = screenWindow,
        ) { program, host, screen ->
            if (sourceFile != null) {
                sourceMap = ARMv7SourceMap.from(program, sourceFile)
            }
            runDebugHandle(program, host, screen)
        }
    }

    private fun runDebugHandle(
        program: AssembledProgram,
        host: ARMv7SyscallHandler,
        screen: ARMv7ScreenHandler,
    ): Int {
        val handle = emulatorService.createDebugHandle(program, host, screen) { snapshot ->
            onPaused(snapshot)
        }
        debugHandle = handle

        if (processHandler.isProcessTerminated || processHandler.isProcessTerminating) {
            handle.stop()
            return 0
        }

        updateBreakpoints()
        return try {
            handle.run()
        } finally {
            debugHandle = null
        }
    }

    private fun updateBreakpoints() {
        val handle = debugHandle ?: return
        val breakpoints = mutableSetOf<Int>()
        val map = sourceMap
        if (map != null) {
            breakpointHandler.breakpointLines.mapNotNullTo(breakpoints) { map.pcForLine(it) }
        }
        temporaryBreakpointPc?.let(breakpoints::add)
        handle.breakpoints = breakpoints
    }

    private fun onPaused(snapshot: EmulatorSnapshot) {
        pausedPc = snapshot.pc
        if (temporaryBreakpointPc != null) {
            temporaryBreakpointPc = null
            updateBreakpoints()
        }

        val map = sourceMap
        val mapFile = map?.file
        val line = map?.lineForPc(snapshot.pc) ?: -1
        ApplicationManager.getApplication().invokeLater({
            if (project.isDisposed || processHandler.isProcessTerminated) return@invokeLater
            val position = if (mapFile != null && line >= 0) {
                XDebuggerUtil.getInstance().createPosition(mapFile, line)
            } else {
                null
            }
            getSession().positionReached(createARMv7SuspendContext(snapshot, position))
        }, ModalityState.any())
    }
}
