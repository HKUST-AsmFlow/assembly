package io.github.asmflow.assembly.armv7.execution.process

import com.intellij.execution.process.ProcessHandler
import com.intellij.execution.process.ProcessOutputTypes
import com.intellij.openapi.application.ApplicationManager
import java.io.OutputStream

class AssemblyEmulatorProcessHandler(
    private val runEmulation: AssemblyEmulatorProcessHandler.() -> Unit,
    private val stopEmulation: () -> Unit = {},
    private val processInput: OutputStream? = null,
) : ProcessHandler() {
    @Volatile
    var exitCode: Int = 0

    override fun detachIsDefault(): Boolean = true

    override fun getProcessInput(): OutputStream? = processInput

    override fun destroyProcessImpl() {
        stopEmulation()
        processInput?.close()
        notifyProcessTerminated(exitCode)
    }

    override fun detachProcessImpl() {
        stopEmulation()
        processInput?.close()
        notifyProcessTerminated(exitCode)
    }

    override fun startNotify() {
        super.startNotify()

        ApplicationManager.getApplication().executeOnPooledThread {
            try {
                runEmulation()
                detachProcess()
            } catch (e: Throwable) {
                notifyTextAvailable("Execution failed: ${e.message}\n", ProcessOutputTypes.STDERR)
                detachProcess()
            }
        }
    }
}
