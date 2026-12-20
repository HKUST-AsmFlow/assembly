package io.github.asmflow.assembly.armv7.toolWindows.screen

import com.intellij.openapi.project.Project
import com.intellij.openapi.wm.ToolWindow
import com.intellij.openapi.wm.ToolWindowFactory
import io.github.asmflow.assembly.armv7.emulator.screen.ARMv7ScreenNotifier
import io.github.asmflow.assembly.armv7.emulator.screen.ARMv7ScreenService
import io.github.asmflow.assembly.armv7.emulator.screen.ScreenFrame

class ARMv7ScreenToolWindowFactory : ToolWindowFactory {
    override fun createToolWindowContent(project: Project, toolWindow: ToolWindow) {
        toolWindow.setStripeShortTitleProvider { "ARMv7 Screen" }

        val service = project.getService(ARMv7ScreenService::class.java)
        val screenView = ARMv7ScreenToolWindow()
        val content = toolWindow.contentManager.factory.createContent(
            screenView.getContent(),
            null,
            false,
        )
        toolWindow.contentManager.addContent(content)

        project.messageBus.connect()
            .subscribe(ARMv7ScreenNotifier.ARMv7_SCREEN_TOPIC, object : ARMv7ScreenNotifier {
                override fun onFramePresented(frame: ScreenFrame) {
                    screenView.updateFrame(frame)
                }
            })

        screenView.updateFrame(service.currentFrame)
        toolWindow.setType(com.intellij.openapi.wm.ToolWindowType.WINDOWED, null)
    }

    companion object {
        const val TOOL_WINDOW_ID = "ARMv7 Screen"
    }
}
