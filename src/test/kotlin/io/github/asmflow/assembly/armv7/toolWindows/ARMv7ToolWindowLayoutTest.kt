package io.github.asmflow.assembly.armv7.toolWindows

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.toolWindow.ToolWindowDefaultLayoutManager
import io.github.asmflow.assembly.armv7.toolWindows.memory.ARMv7MemoryViewToolWindowFactory
import io.github.asmflow.assembly.armv7.toolWindows.register.ARMv7RegisterViewToolWindowFactory

class ARMv7ToolWindowLayoutTest : BasePlatformTestCase() {
    fun testAsmFlowToolWindowsHaveStripeButtonsInTheDefaultLayout() {
        val layout = ToolWindowDefaultLayoutManager.getInstance().getFactoryDefaultLayoutCopy()

        val register = layout.getInfo(ARMv7RegisterViewToolWindowFactory.TOOL_WINDOW_ID)
        val documentation = layout.getInfo(ARMv7MnemonicDocumentationToolWindowFactory.TOOL_WINDOW_ID)
        val memory = layout.getInfo(ARMv7MemoryViewToolWindowFactory.TOOL_WINDOW_ID)

        assertNotNull("Register tool window should be in the default layout", register)
        assertNotNull("Documentation tool window should be in the default layout", documentation)
        assertNotNull("Memory tool window should be in the default layout", memory)
        assertTrue("Register stripe button should be visible", register!!.isShowStripeButton)
        assertTrue("Documentation stripe button should be visible", documentation!!.isShowStripeButton)
        assertTrue("Memory stripe button should be visible", memory!!.isShowStripeButton)
    }
}
