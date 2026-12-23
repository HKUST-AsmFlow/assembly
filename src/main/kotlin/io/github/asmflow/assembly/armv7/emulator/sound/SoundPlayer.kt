package io.github.asmflow.assembly.armv7.emulator.sound

import io.github.asmflow.assembly.armv7.emulator.ProjectFileResolver
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.sound.midi.MidiSystem
import javax.sound.midi.Synthesizer
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.Clip
import javax.sound.sampled.FloatControl
import kotlin.math.log10

/**
 * Plays WAV files and MIDI notes for a single run. [close] stops everything.
 *
 * [play], [stop], [midiNote] and [close] are called on the emulation thread.
 */
class SoundPlayer(
    private val files: ProjectFileResolver,
    private val limits: SoundLimits = SoundLimits(),
    private val reportError: (String) -> Unit,
) : AutoCloseable {
    /** A clip's index is its handle. */
    private val clips = ArrayList<Clip>()
    private val handlesByFile = HashMap<Path, Int>()

    /**
     * Opening the synthesizer can be slow, so all MIDI work happens here instead of holding up a
     * frame of the program.
     */
    private val midiThread = Executors.newSingleThreadScheduledExecutor { runnable ->
        Thread(runnable, "armv7-midi").apply { isDaemon = true }
    }

    /** Null if this machine has no synthesizer. Only used on [midiThread]. */
    private val synthesizer = lazy { openSynthesizer() }

    /**
     * Plays a WAV file from the start and returns its handle. Playing the same file again restarts
     * it. Throws if the file cannot be played.
     */
    fun play(path: String, loop: Boolean, volume: Int): Int {
        val file = files.resolve(path)
        if (file !in handlesByFile) {
            if (clips.size >= limits.maxClips) {
                throw IOException("sound limit reached (${limits.maxClips} clips)")
            }
            val sourceBytes = Files.size(file)
            if (sourceBytes > limits.maxSourceBytes) {
                throw IOException("sound file is too large ($sourceBytes bytes)")
            }
        }
        val handle = handlesByFile.getOrPut(file) {
            clips.add(openClip(file))
            clips.lastIndex
        }

        val clip = clips[handle]
        clip.stop()
        clip.framePosition = 0
        setVolume(clip, volume)
        clip.loop(if (loop) Clip.LOOP_CONTINUOUSLY else 0)
        return handle
    }

    /**
     * Returns false if [handle] is unknown.
     */
    fun stop(handle: Int): Boolean {
        val clip = clips.getOrNull(handle) ?: return false
        clip.stop()
        return true
    }

    /**
     * Starts a note and returns immediately.
     */
    fun midiNote(pitch: Int, durationMs: Int, instrument: Int, volume: Int) {
        midiThread.execute {
            try {
                val channel = synthesizer.value?.channels?.firstOrNull() ?: return@execute
                val note = pitch.coerceIn(MIDI_RANGE)
                channel.programChange(instrument.coerceIn(MIDI_RANGE))
                channel.noteOn(note, volume.coerceIn(MIDI_RANGE))
                midiThread.schedule(
                    { channel.noteOff(note) },
                    durationMs.coerceAtLeast(0).toLong(),
                    TimeUnit.MILLISECONDS,
                )
            } catch (e: Exception) {
                reportError("midi_note: ${e.message ?: e.javaClass.simpleName}")
            }
        }
    }

    override fun close() {
        clips.forEach { clip ->
            try {
                clip.close()
            } catch (e: Exception) {
                reportError("sound close: ${e.message ?: e.javaClass.simpleName}")
            }
        }
        try {
            midiThread.submit {
                if (synthesizer.isInitialized()) synthesizer.value?.close()
            }.get()
        } catch (e: Exception) {
            reportError("midi close: ${e.message ?: e.javaClass.simpleName}")
            if (e is InterruptedException) Thread.currentThread().interrupt()
        } finally {
            midiThread.shutdownNow()
        }
    }

    private fun openClip(file: Path): Clip {
        val clip = AudioSystem.getClip()
        try {
            AudioSystem.getAudioInputStream(file.toFile()).use { clip.open(it) }
        } catch (e: Exception) {
            clip.close()
            throw e
        }
        return clip
    }

    /**
     * [volume] is 0-100; the clip's control is in decibels.
     */
    private fun setVolume(clip: Clip, volume: Int) {
        if (!clip.isControlSupported(FloatControl.Type.MASTER_GAIN)) return

        val gain = clip.getControl(FloatControl.Type.MASTER_GAIN) as FloatControl
        val decibels = 20 * log10(volume.coerceIn(0, 100) / 100f)
        gain.value = decibels.coerceIn(gain.minimum, gain.maximum)
    }

    private fun openSynthesizer(): Synthesizer? =
        try {
            MidiSystem.getSynthesizer().apply { open() }
        } catch (e: Exception) {
            reportError("midi_note: no synthesizer available: ${e.message}")
            null
        }

    private companion object {
        val MIDI_RANGE = 0..127
    }
}
