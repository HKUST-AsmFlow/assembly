package io.github.asmflow.assembly.armv7.emulator.util

/**
 * Small open-addressing map from primitive `Int` keys to object values.
 *
 * Emulation hot paths use instruction words as keys. A regular `HashMap<Int, V>` boxes every key
 * on every lookup, which shows up quickly in allocation profiles; this map keeps the keys in an
 * `IntArray` instead.
 *
 * The cache is intentionally minimal: it only supports [get] and [put] and is not thread-safe.
 * Callers own one instance per emulator/decoder.
 */
internal class IntObjectCache<V>(initialCapacity: Int = DEFAULT_CAPACITY) {
    private var keys: IntArray
    private var values: Array<Any?>
    private var mask: Int
    private var size = 0

    init {
        val capacity = nextPowerOfTwo(initialCapacity.coerceAtLeast(4))
        keys = IntArray(capacity)
        values = arrayOfNulls(capacity)
        mask = capacity - 1
    }

    @Suppress("UNCHECKED_CAST")
    operator fun get(key: Int): V? {
        var index = mix(key) and mask
        while (true) {
            val value = values[index] ?: return null
            if (keys[index] == key) return value as V
            index = (index + 1) and mask
        }
    }

    fun put(key: Int, value: V) {
        if ((size + 1) * 4 >= values.size * 3) {
            resize(values.size shl 1)
        }

        var index = mix(key) and mask
        while (true) {
            val existing = values[index]
            if (existing == null) {
                keys[index] = key
                values[index] = value
                size++
                return
            }
            if (keys[index] == key) {
                values[index] = value
                return
            }
            index = (index + 1) and mask
        }
    }

    private fun resize(newCapacity: Int) {
        val oldKeys = keys
        val oldValues = values

        keys = IntArray(newCapacity)
        values = arrayOfNulls(newCapacity)
        mask = newCapacity - 1
        size = 0

        for (i in oldKeys.indices) {
            val value = oldValues[i] ?: continue
            @Suppress("UNCHECKED_CAST")
            put(oldKeys[i], value as V)
        }
    }

    private companion object {
        const val DEFAULT_CAPACITY = 256

        fun nextPowerOfTwo(value: Int): Int {
            var result = 1
            while (result < value) result = result shl 1
            return result
        }

        fun mix(key: Int): Int {
            var hash = key * -0x61c88647 // 0x9E3779B9
            hash = hash xor (hash ushr 16)
            return hash
        }
    }
}
