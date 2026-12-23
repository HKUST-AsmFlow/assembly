package io.github.asmflow.assembly.armv7.emulator.sound

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import io.github.asmflow.assembly.armv7.emulator.ProjectFileResolver
import java.io.File
import java.io.IOException
import org.junit.Assert.assertFalse
import org.junit.Assert.fail

class SoundPlayerTest : BasePlatformTestCase() {
    private val root: File
        get() = File(checkNotNull(project.basePath)).also {
            assertTrue("Project base path should be available", it.exists() || it.mkdirs())
        }

    fun testRejectsOversizedSoundsBeforeOpeningAudio() {
        val file = File(root, "sound-too-large.wav").apply { writeBytes(ByteArray(5)) }
        try {
            val player = SoundPlayer(
                ProjectFileResolver(project),
                SoundLimits(maxSourceBytes = 4),
            ) {}
            player.use {
                try {
                    it.play(file.name, loop = false, volume = 50)
                    fail("expected oversized sound to be rejected")
                } catch (e: IOException) {
                    assertTrue(e.message?.contains("too large") == true)
                }
            }
        } finally {
            file.delete()
        }
    }

    fun testRejectsNewSoundsAfterClipLimit() {
        val file = File(root, "sound-limit.wav").apply { writeBytes(ByteArray(1)) }
        try {
            val player = SoundPlayer(
                ProjectFileResolver(project),
                SoundLimits(maxClips = 0),
            ) {}
            player.use {
                try {
                    it.play(file.name, loop = false, volume = 50)
                    fail("expected sound clip limit to be enforced")
                } catch (e: IOException) {
                    assertTrue(e.message?.contains("sound limit reached") == true)
                }
            }
        } finally {
            file.delete()
        }
    }

    fun testUnknownStopHandle() {
        val player = SoundPlayer(ProjectFileResolver(project)) {}
        player.use {
            assertFalse(it.stop(0))
        }
    }
}
