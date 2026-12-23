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
import com.intellij.execution.ui.ConsoleViewContentType
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.util.text.StringUtil
import com.intellij.openapi.vfs.VirtualFileManager
import com.intellij.openapi.wm.ToolWindowManager
import com.intellij.psi.PsiManager
import io.github.asmflow.assembly.armv7.assembler.ARMv7Assembler
import io.github.asmflow.assembly.armv7.assembler.AssembledProgram
import io.github.asmflow.assembly.armv7.emulator.ARMv7EmulatorService
import io.github.asmflow.assembly.armv7.emulator.ConsoleInputBuffer
import io.github.asmflow.assembly.armv7.emulator.IDEAProcessSyscallHandler
import io.github.asmflow.assembly.armv7.emulator.ProjectFileResolver
import io.github.asmflow.assembly.armv7.emulator.screen.ARMv7ScreenService
import io.github.asmflow.assembly.armv7.emulator.sound.SoundPlayer
import io.github.asmflow.assembly.armv7.toolWindows.register.ARMv7RegisterViewToolWindowFactory
import io.github.asmflow.assembly.armv7.toolWindows.screen.ARMv7ScreenWindowController
import io.github.asmflow.assembly.armv7.assembler.AssemblerError
import io.github.asmflow.assembly.armv7.assembler.AssemblerResult
import io.github.asmflow.assembly.armv7.execution.AssemblyExecutionResult
import io.github.asmflow.assembly.armv7.execution.process.AssemblyEmulatorProcessHandler
import io.github.asmflow.assembly.armv7.util.functional.toOption
import java.nio.file.Paths

class AssemblyRunProfileState(
    private val environment: ExecutionEnvironment,
    private val config: AssemblyRunConfiguration
) : RunProfileState {
    val consoleBuilder = TextConsoleBuilderFactory.getInstance().createBuilder(environment.project)

    override fun execute(executor: Executor, runner: ProgramRunner<*>): ExecutionResult {
        val path = config.getScriptPath()
        val scriptVirtualFile = VirtualFileManager.getInstance().findFileByNioPath(Paths.get(path!!))!!
        val psiFile = PsiManager.getInstance(environment.project).findFile(scriptVirtualFile) ?: throw RuntimeException(
            "Cannot find PSI file"
        )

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
                when (config.getEmulatorFlavour()) {
                    AssemblyRunConfigurationOptions.EmulatorFlavour.ARMv7 -> {
                        screenService.reset()
                        val assembler = ARMv7Assembler(console)
                        val result = ApplicationManager.getApplication().runReadAction<AssemblerResult<AssembledProgram, List<AssemblerError>>> {
                            return@runReadAction assembler.assemble(listOf(psiFile))
                        }

                        if (!result.isErr()) {
                            val sound = SoundPlayer(
                                ProjectFileResolver(environment.project),
                                reportError = { notifyTextAvailable("$it\n", ProcessOutputTypes.STDERR) },
                            )
                            sound.use {
                                val host = IDEAProcessSyscallHandler(this, consoleInput, emulatorService, sound)
                                val screen = screenWindow.openOnFirstPresent(this, screenService)
                                exitCode = emulatorService.run(result.unwrap(), host, screen)
                            }
                        } else {
                            val messages = ApplicationManager.getApplication().runReadAction<List<String>> {
                                result.unwrapErr().map { formatAssemblerError(scriptVirtualFile.name, it) }
                            }
                            messages.forEach { notifyTextAvailable(it, ProcessOutputTypes.STDERR) }
                            exitCode = 1
                        }
                    }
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
