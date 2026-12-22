package io.github.asmflow.assembly.armv7.emulator.screen

import com.intellij.openapi.project.Project
import com.intellij.openapi.wm.ToolWindowManager
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

class ARMv7ScreenServiceImpl(private val project: Project) : ARMv7ScreenService {
    private val spec = ScreenSpec()
    private val limits = ScreenLimits()

    private val loader = ProjectScreenImageLoader(project, limits)
    private val state = ScreenState(spec, limits, AwtScreenTextRenderer())

    @Volatile
    private var frame: ScreenFrame = ScreenFrame.empty(spec, 0)

    private val pendingFrame = AtomicReference<ScreenFrame?>(null)
    private val deliveryScheduled = AtomicBoolean(false)

    override val currentFrame: ScreenFrame
        get() = frame

    override val lastImageError: String?
        get() = state.lastImageError

    override fun loadImage(path: String): Int = state.loadImage(path, loader)

    override fun setBackground(imageHandle: Int): Int = state.setBackground(imageHandle)

    override fun createSprite(): Int = state.createSprite()

    override fun moveSprite(spriteId: Int, x: Int, y: Int): Int = state.moveSprite(spriteId, x, y)

    override fun setSprite(spriteId: Int, imageHandle: Int, flags: Int): Int =
        state.setSprite(spriteId, imageHandle, flags)

    override fun setText(slot: Int, x: Int, y: Int, text: String?): Int = state.setText(slot, x, y, text)

    override fun present(): Int {
        val next = state.present()
        frame = next
        publishLatest(next)
        return 0
    }

    override fun reset() {
        val blank = state.reset()
        frame = blank
        publishLatest(blank)
    }

    /**
     * Delivers only the newest frame to the EDT. A fast guest cannot build a frame backlog.
     */
    private fun publishLatest(newFrame: ScreenFrame) {
        if (project.isDisposed) return

        pendingFrame.set(newFrame)
        scheduleDelivery()
    }

    private fun scheduleDelivery() {
        if (project.isDisposed) return
        if (!deliveryScheduled.compareAndSet(false, true)) return

        val deliver = Runnable {
            val latest = pendingFrame.getAndSet(null)
            deliveryScheduled.set(false)
            if (latest != null && !project.isDisposed) {
                project.messageBus
                    .syncPublisher(ARMv7ScreenNotifier.ARMv7_SCREEN_TOPIC)
                    .onFramePresented(latest)
            }
            if (pendingFrame.get() != null) {
                scheduleDelivery()
            }
        }

        ToolWindowManager.getInstance(project).invokeLater(deliver)
    }
}
