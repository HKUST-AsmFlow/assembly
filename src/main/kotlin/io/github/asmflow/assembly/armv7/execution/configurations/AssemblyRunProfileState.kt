package io.github.asmflow.assembly.armv7.execution.configurations

import com.intellij.execution.ExecutionResult
import com.intellij.execution.Executor
import com.intellij.execution.configurations.RunProfileState
import com.intellij.execution.filters.TextConsoleBuilderFactory
import com.intellij.execution.process.ProcessEvent
import com.intellij.execution.process.ProcessListener
import com.intellij.execution.process.ProcessOutputTypes
import com.intellij.execution.runners.ExecutionEnvironment
import com.intellij.execution.runners.ProgramRunner
import com.intellij.execution.ui.ConsoleView
import com.intellij.execution.ui.ConsoleViewContentType
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.util.text.StringUtil
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.openapi.vfs.VirtualFileManager
import com.intellij.openapi.wm.ToolWindowManager
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiManager
import io.github.asmflow.assembly.armv7.assembler.ARMv7Assembler
import io.github.asmflow.assembly.armv7.assembler.AssemblerError
import io.github.asmflow.assembly.armv7.assembler.AssembledProgram
import io.github.asmflow.assembly.armv7.assembler.AssemblerResult
import io.github.asmflow.assembly.armv7.emulator.ARMv7EmulatorService
import io.github.asmflow.assembly.armv7.emulator.ARMv7SyscallHandler
import io.github.asmflow.assembly.armv7.emulator.ConsoleInputBuffer
import io.github.asmflow.assembly.armv7.emulator.IDEAProcessSyscallHandler
import io.github.asmflow.assembly.armv7.emulator.ProjectFileResolver
import io.github.asmflow.assembly.armv7.emulator.screen.ARMv7ScreenHandler
import io.github.asmflow.assembly.armv7.emulator.screen.ARMv7ScreenService
import io.github.asmflow.assembly.armv7.emulator.sound.SoundPlayer
import io.github.asmflow.assembly.armv7.toolWindows.register.ARMv7RegisterViewToolWindowFactory
import io.github.asmflow.assembly.armv7.toolWindows.screen.ARMv7ScreenWindowController
import io.github.asmflow.assembly.armv7.execution.AssemblyExecutionResult
import io.github.asmflow.assembly.armv7.execution.process.AssemblyEmulatorProcessHandler
import io.github.asmflow.assembly.armv7.util.functional.toOption
import java.nio.file.Paths

class AssemblyRunProfileState(
    private val environment: ExecutionEnvironment,
    private val config: AssemblyRunConfiguration
) : RunProfileState {
    val consoleBuilder = TextConsoleBuilderFactory.getInstance().createBuilder(environment.project)

    fun resolveScriptVirtualFile(): VirtualFile {
        val path = config.getScriptPath()
        return VirtualFileManager.getInstance().findFileByNioPath(Paths.get(path!!))!!
    }

    fun resolvePsiFile(): PsiFile {
        val scriptVirtualFile = resolveScriptVirtualFile()
        return PsiManager.getInstance(environment.project).findFile(scriptVirtualFile) ?: throw RuntimeException(
            "Cannot find PSI file"
        )
    }

    fun assemble(
        psiFile: PsiFile,
        console: ConsoleView,
    ): AssemblerResult<AssembledProgram, List<AssemblerError>> =
        ApplicationManager.getApplication().runReadAction<AssemblerResult<AssembledProgram, List<AssemblerError>>> {
            ARMv7Assembler(console).assemble(listOf(psiFile))
        }

    fun formatAssemblerErrors(fileName: String, errors: List<AssemblerError>): List<String> =
        ApplicationManager.getApplication().runReadAction<List<String>> {
            errors.map { formatAssemblerError(fileName, it) }
        }

    /**
     * Assembles [psiFile] and invokes [execute] with the shared screen, sound and syscall setup.
     * Assembler errors are reported to [processHandler] and yield exit code 1.
     */
    fun assembleAndExecute(
        psiFile: PsiFile,
        scriptFileName: String,
        console: ConsoleView,
        processHandler: AssemblyEmulatorProcessHandler,
        consoleInput: ConsoleInputBuffer,
        emulatorService: ARMv7EmulatorService,
        screenService: ARMv7ScreenService,
        screenWindow: ARMv7ScreenWindowController,
        execute: (AssembledProgram, ARMv7SyscallHandler, ARMv7ScreenHandler) -> Int,
    ): Int {
        val result = assemble(psiFile, console)
        if (result.isErr()) {
            val messages = formatAssemblerErrors(scriptFileName, result.unwrapErr())
            messages.forEach { processHandler.notifyTextAvailable(it, ProcessOutputTypes.STDERR) }
            return 1
        }

        val program = result.unwrap()
        screenService.reset()

        val sound = SoundPlayer(
            ProjectFileResolver(environment.project),
            reportError = { processHandler.notifyTextAvailable("$it\n", ProcessOutputTypes.STDERR) },
        )
        return sound.use {
            val host = IDEAProcessSyscallHandler(processHandler, consoleInput, emulatorService, sound)
            val screen = screenWindow.openOnFirstPresent(processHandler, screenService)
            execute(program, host, screen)
        }
    }

    override fun execute(executor: Executor, runner: ProgramRunner<*>): ExecutionResult {
        val scriptVirtualFile = resolveScriptVirtualFile()
        val psiFile = resolvePsiFile()

        val toolWindow = ToolWindowManager.getInstance(environment.project).getToolWindow(
            ARMv7RegisterViewToolWindowFactory.TOOL_WINDOW_ID
        ).toOption()
        toolWindow.isSomeThen {
            it.show()
        }

        val console = consoleBuilder.console
        console.print("Assembling ${scriptVirtualFile.name}...\n", ConsoleViewContentType.NORMAL_OUTPUT)

        val emulatorService = environment.project.getService(ARMv7EmulatorService::class.java)
        val screenService = environment.project.getService(ARMv7ScreenService::class.java)
        val screenWindow = environment.project.getService(ARMv7ScreenWindowController::class.java)
        val consoleInput = ConsoleInputBuffer()
        val processHandler = AssemblyEmulatorProcessHandler(
            runEmulation = {
                exitCode = assembleAndExecute(
                    psiFile = psiFile,
                    scriptFileName = scriptVirtualFile.name,
                    console = console,
                    processHandler = this,
                    consoleInput = consoleInput,
                    emulatorService = emulatorService,
                    screenService = screenService,
                    screenWindow = screenWindow,
                ) { program, host, screen ->
                    emulatorService.run(program, host, screen)
                }
            },
            stopEmulation = {
                emulatorService.stop()
                consoleInput.close()
            },
            processInput = consoleInput.asOutputStream(),
        )
        processHandler.addProcessListener(object : ProcessListener {
            override fun processTerminated(event: ProcessEvent) = screenWindow.runEnded(processHandler)
        })

        console.attachToProcess(processHandler)
        processHandler.startNotify()

        return AssemblyExecutionResult(console, processHandler)
    }

    /**
     * Formats an error as `file.arm:<line>: <message>`. Must be called inside a read action.
     */
    private fun formatAssemblerError(fileName: String, error: AssemblerError): String {
        val element = error.element
        val line = StringUtil.offsetToLineNumber(element.containingFile.text, element.textOffset) + 1
        return "$fileName:$line: ${error.message}\n"
    }
}
