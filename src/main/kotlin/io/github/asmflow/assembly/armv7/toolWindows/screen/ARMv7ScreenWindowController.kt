package io.github.asmflow.assembly.armv7.toolWindows.screen

import com.intellij.execution.process.ProcessHandler
import com.intellij.openapi.components.Service
import com.intellij.openapi.project.Project
import com.intellij.openapi.wm.ToolWindow
import com.intellij.openapi.wm.ToolWindowManager
import com.intellij.openapi.wm.ToolWindowType

/**
 * Opens the screen tool window when a run starts, and closes it when the run ends if it is popped
 * out. A docked window stays open and keeps showing the last frame.
 */
@Service(Service.Level.PROJECT)
class ARMv7ScreenWindowController(private val project: Project) {
    /** The run the window belongs to. Only used on the EDT. */
    private var currentRun: ProcessHandler? = null

    /**
     * Must be called on the EDT.
     */
    fun runStarted(run: ProcessHandler) {
        currentRun = run
        screenWindow()?.show()
    }

    /**
     * Safe to call from any thread.
     */
    fun runEnded(run: ProcessHandler) = onEdt { closeIfPoppedOut(run) }

    private fun closeIfPoppedOut(run: ProcessHandler) {
        // After a quick rerun the window already belongs to the new run
        if (currentRun !== run) return
        currentRun = null

        val window = screenWindow() ?: return
        if (isPoppedOut(window)) window.hide()
    }

    private fun isPoppedOut(window: ToolWindow): Boolean =
        window.type == ToolWindowType.FLOATING || window.type == ToolWindowType.WINDOWED

    private fun screenWindow(): ToolWindow? =
        ToolWindowManager.getInstance(project).getToolWindow(ARMv7ScreenToolWindowFactory.TOOL_WINDOW_ID)

    private fun onEdt(action: () -> Unit) {
        if (project.isDisposed) return
        ToolWindowManager.getInstance(project).invokeLater {
            if (!project.isDisposed) action()
        }
    }
}
