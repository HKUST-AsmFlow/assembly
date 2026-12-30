package io.github.asmflow.assembly.armv7.toolWindows

import com.intellij.toolWindow.DefaultToolWindowLayoutBuilder
import com.intellij.toolWindow.DefaultToolWindowLayoutExtension
import io.github.asmflow.assembly.armv7.toolWindows.memory.ARMv7MemoryViewToolWindowFactory
import io.github.asmflow.assembly.armv7.toolWindows.register.ARMv7RegisterViewToolWindowFactory

/**
 * Seeds the AsmFlow tool windows into the default tool window layout.
 *
 * In the New UI, tool windows of bundled plugins do not get a stripe button unless the default
 * layout contains them. The Screen window is intentionally left out: it opens automatically as a
 * separate window on the program's first `present`, and its default state is set by its factory.
 */
class ARMv7DefaultToolWindowLayoutExtension : DefaultToolWindowLayoutExtension {
    override fun buildV1Layout(builder: DefaultToolWindowLayoutBuilder) {
        addToolWindows(builder)
    }

    override fun buildV2Layout(builder: DefaultToolWindowLayoutBuilder) {
        addToolWindows(builder)
    }

    private fun addToolWindows(builder: DefaultToolWindowLayoutBuilder) {
        builder.right.addOrUpdate(ARMv7RegisterViewToolWindowFactory.TOOL_WINDOW_ID)
        builder.right.addOrUpdate(ARMv7MnemonicDocumentationToolWindowFactory.TOOL_WINDOW_ID)
        builder.bottom.addOrUpdate(ARMv7MemoryViewToolWindowFactory.TOOL_WINDOW_ID)
    }
}
