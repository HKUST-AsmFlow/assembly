package io.github.asmflow.assembly.armv7.toolWindows.screen

import com.intellij.openapi.wm.ToolWindow
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import java.lang.reflect.Proxy
import java.util.concurrent.atomic.AtomicInteger

class ARMv7ScreenToolWindowFactoryTest : BasePlatformTestCase() {
    fun testInitDefersDefaultStateUntilToolWindowIsRegistered() {
        val defaultStateCalls = AtomicInteger()
        val toolWindow = Proxy.newProxyInstance(
            javaClass.classLoader,
            arrayOf(ToolWindow::class.java),
        ) { _, method, _ ->
            when (method.name) {
                "isDisposed" -> false
                "setDefaultState" -> {
                    defaultStateCalls.incrementAndGet()
                    null
                }
                else -> when (method.returnType) {
                    java.lang.Boolean.TYPE -> false
                    java.lang.Integer.TYPE -> 0
                    else -> null
                }
            }
        } as ToolWindow

        ARMv7ScreenToolWindowFactory().init(toolWindow)
        assertEquals("init must not call setDefaultState before registration", 0, defaultStateCalls.get())

        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        assertEquals("setDefaultState should run after registration", 1, defaultStateCalls.get())
    }
}
