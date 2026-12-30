package io.github.asmflow.assembly.armv7.toolWindows.screen

import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.ModalityState
import com.intellij.openapi.project.Project
import com.intellij.openapi.wm.ToolWindow
import com.intellij.openapi.wm.ToolWindowFactory
import com.intellij.openapi.wm.ToolWindowType
import io.github.asmflow.assembly.armv7.emulator.screen.ARMv7ScreenNotifier
import io.github.asmflow.assembly.armv7.emulator.screen.ARMv7ScreenService
import io.github.asmflow.assembly.armv7.emulator.screen.ScreenFrame

class ARMv7ScreenToolWindowFactory : ToolWindowFactory {
    /**
     * Pops the window out by default. Ignored once the user has their own saved layout for it.
     *
     * `setDefaultState` calls `ToolWindowManagerImpl.setToolWindowType`, which requires the tool
     * window to be registered already. Registration finishes after `init` returns, so apply the
     * default on the next EDT turn instead of inside `init`.
     */
    override fun init(toolWindow: ToolWindow) {
        ApplicationManager.getApplication().invokeLater({
            if (!toolWindow.isDisposed) {
                toolWindow.setDefaultState(null, ToolWindowType.WINDOWED, null)
            }
        }, ModalityState.any())
    }

    override fun createToolWindowContent(project: Project, toolWindow: ToolWindow) {
        val service = project.getService(ARMv7ScreenService::class.java)
        val screenView = ARMv7ScreenToolWindow(service)
        val contentManager = toolWindow.contentManager
        val content = contentManager.factory.createContent(screenView.getContent(), null, false)
        content.preferredFocusableComponent = screenView.getFocusComponent()
        contentManager.addContent(content)

        project.messageBus.connect(toolWindow.disposable)
            .subscribe(ARMv7ScreenNotifier.ARMv7_SCREEN_TOPIC, object : ARMv7ScreenNotifier {
                override fun onFramePresented(frame: ScreenFrame) {
                    screenView.updateFrame(frame)
                }
            })

        screenView.updateFrame(service.currentFrame)

        toolWindow.setTitleActions(
            listOf(object : AnAction("Open in Separate Window") {
                override fun actionPerformed(event: AnActionEvent) {
                    toolWindow.setType(ToolWindowType.WINDOWED, null)
                }
            })
        )
    }

    companion object {
        const val TOOL_WINDOW_ID = "ARMv7 Screen"
    }
}
