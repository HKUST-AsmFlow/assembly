package io.github.asmflow.assembly.armv7.emulator

import java.io.OutputStream
import java.util.ArrayDeque
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * Byte buffer bridging the run console's input stream and a blocking guest `read`.
 *
 * [read] waits until at least one byte is available, the buffer is closed (EOF), or [cancel] is
 * called. Only one guest thread reads at a time, which matches the emulator's single run thread.
 */
class ConsoleInputBuffer {
    private val lock = ReentrantLock()
    private val available = lock.newCondition()
    private val bytes = ArrayDeque<Byte>()

    private var closed = false
    private var cancelled = false

    fun hasData(): Boolean = lock.withLock { bytes.isNotEmpty() }

    fun isClosed(): Boolean = lock.withLock { closed }

    /**
     * Copies up to [destination].size bytes and returns the count, 0 on EOF, or -EINTR after
     * [cancel]. If no input is available this blocks.
     */
    fun read(destination: ByteArray): Int {
        if (destination.isEmpty()) return 0

        lock.withLock {
            while (bytes.isEmpty() && !closed && !cancelled) {
                try {
                    available.await()
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    return -ARMv7Errno.EINTR
                }
            }

            if (cancelled) return -ARMv7Errno.EINTR
            if (bytes.isEmpty()) return 0 // closed and drained: EOF

            val count = minOf(destination.size, bytes.size)
            for (i in 0 until count) {
                destination[i] = bytes.removeFirst()
            }
            return count
        }
    }

    /**
     * Signals EOF. Pending bytes remain readable; once drained, [read] returns 0.
     */
    fun close() {
        lock.withLock {
            closed = true
            available.signalAll()
        }
    }

    /**
     * Unblocks a pending read because the run was stopped.
     */
    fun cancel() {
        lock.withLock {
            cancelled = true
            available.signalAll()
        }
    }

    fun asOutputStream(): OutputStream = object : OutputStream() {
        override fun write(b: Int) {
            write(byteArrayOf(b.toByte()), 0, 1)
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            if (len <= 0) return
            lock.withLock {
                if (closed || cancelled) return

                val accepted = minOf(len, MAX_PENDING_BYTES - bytes.size)
                for (i in 0 until accepted) {
                    bytes.addLast(b[off + i])
                }
                available.signalAll()
            }
        }

        override fun close() {
            this@ConsoleInputBuffer.close()
        }
    }

    private companion object {
        const val MAX_PENDING_BYTES = 1 shl 20
    }
}
