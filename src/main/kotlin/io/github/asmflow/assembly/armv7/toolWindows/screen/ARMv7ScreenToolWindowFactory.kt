package io.github.asmflow.assembly.armv7.toolWindows.screen

import com.intellij.openapi.project.Project
import com.intellij.openapi.wm.ToolWindow
import com.intellij.openapi.wm.ToolWindowFactory
import com.intellij.openapi.wm.ToolWindowType
import io.github.asmflow.assembly.armv7.emulator.screen.ARMv7ScreenNotifier
import io.github.asmflow.assembly.armv7.emulator.screen.ARMv7ScreenService
import io.github.asmflow.assembly.armv7.emulator.screen.ScreenFrame

class ARMv7ScreenToolWindowFactory : ToolWindowFactory {
    override fun createToolWindowContent(project: Project, toolWindow: ToolWindow) {
        val service = project.getService(ARMv7ScreenService::class.java)
        val screenView = ARMv7ScreenToolWindow()
        val contentManager = toolWindow.contentManager
        contentManager.addContent(
            contentManager.factory.createContent(screenView.getContent(), null, false),
        )

        project.messageBus.connect(toolWindow.disposable)
            .subscribe(ARMv7ScreenNotifier.ARMv7_SCREEN_TOPIC, object : ARMv7ScreenNotifier {
                override fun onFramePresented(frame: ScreenFrame) {
                    screenView.updateFrame(frame)
                }
            })

        screenView.updateFrame(service.currentFrame)

        // MARS-style separate window by default; users can still dock it via the view mode menu.
        toolWindow.setType(ToolWindowType.WINDOWED, null)
    }

    companion object {
        const val TOOL_WINDOW_ID = "ARMv7 Screen"
    }
}
