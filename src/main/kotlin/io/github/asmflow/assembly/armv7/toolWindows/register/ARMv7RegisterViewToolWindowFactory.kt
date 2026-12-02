package io.github.asmflow.assembly.armv7.toolWindows.register

import com.intellij.openapi.project.Project
import com.intellij.openapi.wm.ToolWindow
import com.intellij.openapi.wm.ToolWindowFactory
import io.github.asmflow.assembly.armv7.emulator.ARMv7EmulatorService
import io.github.asmflow.assembly.armv7.emulator.EmulatorSnapshot
import io.github.asmflow.assembly.armv7.emulator.EmulatorStateNotifier

class ARMv7RegisterViewToolWindowFactory : ToolWindowFactory {
    override fun createToolWindowContent(project: Project, toolWindow: ToolWindow) {
        toolWindow.setStripeShortTitleProvider { "ARMv7 Registers" }

        val service = project.getService(ARMv7EmulatorService::class.java)
        val registerComponentManager = ARMv7RegisterViewToolWindow()
        val content = toolWindow.contentManager.factory.createContent(
            registerComponentManager.getContent(),
            null,
            false
        )
        toolWindow.contentManager.addContent(content)

        project.messageBus.connect()
            .subscribe(EmulatorStateNotifier.EMULATOR_STATE_TOPIC, object : EmulatorStateNotifier {
                override fun onEmulatorStateChanged(snapshot: EmulatorSnapshot) {
                    registerComponentManager.updateState(snapshot)
                }
            })

        registerComponentManager.updateState(service.snapshot())
    }

    companion object {
        const val TOOL_WINDOW_ID = "ARMv7 Register View"
    }
}
