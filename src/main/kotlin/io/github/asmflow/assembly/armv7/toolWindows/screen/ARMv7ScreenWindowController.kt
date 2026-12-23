package io.github.asmflow.assembly.armv7.toolWindows.screen

import com.intellij.execution.process.ProcessHandler
import com.intellij.openapi.components.Service
import com.intellij.openapi.project.Project
import com.intellij.openapi.wm.ToolWindow
import com.intellij.openapi.wm.ToolWindowManager
import com.intellij.openapi.wm.ToolWindowType
import io.github.asmflow.assembly.armv7.emulator.screen.ARMv7ScreenHandler

/**
 * Opens and focuses the screen tool window when a run first calls `present`, and closes it when the run ends if
 * it is popped out. A docked window stays open and keeps showing the last frame.
 */
@Service(Service.Level.PROJECT)
class ARMv7ScreenWindowController(private val project: Project) {
    /** The run that last opened the window. Only used on the EDT. */
    private var currentRun: ProcessHandler? = null

    /**
     * Wraps [screen] so that the first `present` of [run] opens the window.
     */
    fun openOnFirstPresent(run: ProcessHandler, screen: ARMv7ScreenHandler): ARMv7ScreenHandler =
        object : ARMv7ScreenHandler by screen {
            private var presented = false

            override fun present(): Int {
                val result = screen.present()
                if (!presented) {
                    presented = true
                    onEdt { open(run) }
                }
                return result
            }
        }

    /**
     * Safe to call from any thread.
     */
    fun runEnded(run: ProcessHandler) = onEdt { closeIfPoppedOut(run) }

    private fun open(run: ProcessHandler) {
        val window = screenWindow() ?: return
        // The run may already be over, and then nothing would close a popped-out window
        if (run.isProcessTerminated && isPoppedOut(window)) return

        currentRun = run
        // Unlike show(), this also gives the window the keyboard, for key_down
        window.activate(null)
    }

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
