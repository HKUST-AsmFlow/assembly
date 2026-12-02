package io.github.asmflow.assembly.armv7.emulator

import com.intellij.util.messages.Topic

interface EmulatorStateNotifier {
    /**
     * Called on the EDT with an immutable snapshot. Listeners must not assume that every
     * instruction produced an event: snapshots are coalesced while the program runs.
     */
    fun onEmulatorStateChanged(snapshot: EmulatorSnapshot) {}

    companion object {
        @Topic.ProjectLevel
        val EMULATOR_STATE_TOPIC = Topic.create("EmulatorStateNotifier", EmulatorStateNotifier::class.java)
    }
}
