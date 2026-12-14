package io.github.asmflow.assembly.armv7.emulator

/**
 * ARMv7 program memory.
 *
 * Text is kept as a word array and is read-only. Writable memory (`.data` and the stack) uses
 * lazily allocated 4 KiB pages instead of a boxed `Map<UInt, UByte>`, so a word access is normally
 * one page lookup plus four array reads.
 */
class ARMv7MemoryState(text: List<Int> = emptyList(), data: ByteArray = byteArrayOf()) {
    private var textWords: IntArray = text.toIntArray()
    private val writableBase: Int = ARMv7AddressSpace.DATA_BASE.addr.toInt()

    /**
     * Two-level page table: `pageSegments[pageIndex ushr 10][pageIndex and 0x3FF]`.
     * Segments and pages are allocated on first write, so empty stack address space costs nothing.
     */
    private val pageSegments = arrayOfNulls<Array<ByteArray?>>(PAGE_SEGMENT_COUNT)

    private var allocatedPages = 0

    val allocatedPageCount: Int
        get() = allocatedPages

    private var textEnd: UInt =
        ARMv7AddressSpace.TEXT_BASE.addr + (textWords.size * 4).toUInt()

    init {
        loadData(data)
    }

    fun loadProgram(text: List<Int>, data: ByteArray = byteArrayOf()) {
        textWords = text.toIntArray()
        textEnd = ARMv7AddressSpace.TEXT_BASE.addr + (textWords.size * 4).toUInt()
        pageSegments.fill(null)
        allocatedPages = 0
        loadData(data)
    }

    private fun loadData(data: ByteArray) {
        val base = ARMv7AddressSpace.DATA_BASE.addr
        val end = base + data.size.toUInt()
        if (end > ARMv7AddressSpace.STACK_TOP.addr) {
            throw EmulationException(
                ".data (${data.size} bytes) exceeds available space below STACK_TOP"
            )
        }

        var sourceOffset = 0
        var address = writableBase
        while (sourceOffset < data.size) {
            val page = writablePage(pageIndex(address))
            val pageOffset = pageOffset(address)
            val chunk = minOf(PAGE_SIZE - pageOffset, data.size - sourceOffset)
            System.arraycopy(data, sourceOffset, page, pageOffset, chunk)
            sourceOffset += chunk
            address += chunk
        }
    }

    private fun inText(addr: UInt): Boolean =
        addr in ARMv7AddressSpace.TEXT_BASE.addr until textEnd

    private fun inWritable(addr: UInt): Boolean =
        addr in ARMv7AddressSpace.DATA_BASE.addr until ARMv7AddressSpace.STACK_TOP.addr

    private fun pageIndex(address: Int): Int = (address - writableBase) ushr PAGE_SHIFT

    private fun pageOffset(address: Int): Int = (address - writableBase) and PAGE_OFFSET_MASK

    private fun pageAt(index: Int): ByteArray? =
        pageSegments[index ushr PAGE_SEGMENT_SHIFT]?.get(index and PAGE_SEGMENT_MASK)

    private fun writablePage(index: Int): ByteArray {
        val segmentIndex = index ushr PAGE_SEGMENT_SHIFT
        val pageIndexInSegment = index and PAGE_SEGMENT_MASK
        val segment = pageSegments[segmentIndex]

        val existing = segment?.get(pageIndexInSegment)
        if (existing != null) return existing

        if (allocatedPages >= MAX_WRITABLE_PAGES) {
            throw EmulationException(
                "Out of writable memory: the emulator allows at most " +
                    "$MAX_WRITABLE_PAGES pages (${MAX_WRITABLE_PAGES * PAGE_SIZE / (1024 * 1024)} MiB)"
            )
        }

        val targetSegment = segment ?: arrayOfNulls<ByteArray?>(PAGE_SEGMENT_SIZE).also {
            pageSegments[segmentIndex] = it
        }
        val page = ByteArray(PAGE_SIZE)
        targetSegment[pageIndexInSegment] = page
        allocatedPages++
        return page
    }

    fun canFetch(pc: UInt): Boolean =
        pc % 4u == 0u && inText(pc) && inText(pc + 3u)

    /**
     * Whether [size] bytes starting at [addr] are all writable. A size of 0 is always valid.
     */
    fun isWritableRange(addr: UInt, size: Int): Boolean {
        if (size < 0) return false
        if (size == 0) return true
        return inWritable(addr) && inWritable(addr + (size - 1).toUInt())
    }

    private fun requireWritable(addr: UInt, size: Int) {
        if (!isWritableRange(addr, size)) {
            throw EmulationException(
                "Write to non-writable address 0x${addr.toString(16).uppercase()}"
            )
        }
    }

    private fun textByte(addr: UInt): UByte {
        val offset = (addr - ARMv7AddressSpace.TEXT_BASE.addr).toInt()
        val word = textWords[offset / 4].toUInt()
        return ((word shr ((offset % 4) * 8)) and 0xFFu).toUByte()
    }

    fun setByte(addr: UInt, value: UByte) {
        requireWritable(addr, 1)
        val address = addr.toInt()
        val page = writablePage(pageIndex(address))
        page[pageOffset(address)] = value.toByte()
    }

    fun setHalf(addr: UInt, value: UShort) {
        requireWritable(addr, 2)

        val address = addr.toInt()
        val offset = pageOffset(address)
        if (offset <= PAGE_SIZE - 2) {
            val page = writablePage(pageIndex(address))
            page[offset] = value.toByte()
            page[offset + 1] = (value.toInt() ushr 8).toByte()
            return
        }

        setByte(addr, (value.toInt() and 0xFF).toUByte())
        setByte(addr + 1u, (value.toInt() ushr 8).toUByte())
    }

    fun setWord(addr: UInt, value: UInt) {
        requireWritable(addr, 4)

        val address = addr.toInt()
        val offset = pageOffset(address)
        if (offset <= PAGE_SIZE - 4) {
            val page = writablePage(pageIndex(address))
            page[offset] = value.toByte()
            page[offset + 1] = (value shr 8).toByte()
            page[offset + 2] = (value shr 16).toByte()
            page[offset + 3] = (value shr 24).toByte()
            return
        }

        setByte(addr, (value and 0xFFu).toUByte())
        setByte(addr + 1u, (value shr 8 and 0xFFu).toUByte())
        setByte(addr + 2u, (value shr 16 and 0xFFu).toUByte())
        setByte(addr + 3u, (value shr 24 and 0xFFu).toUByte())
    }

    fun getByte(addr: UInt): UByte {
        if (inText(addr)) return textByte(addr)
        if (!inWritable(addr)) return 0u

        val address = addr.toInt()
        val page = pageAt(pageIndex(address)) ?: return 0u
        return page[pageOffset(address)].toUByte()
    }

    fun getHalf(addr: UInt): UShort {
        if (inWritable(addr) && inWritable(addr + 1u)) {
            val address = addr.toInt()
            val offset = pageOffset(address)
            if (offset <= PAGE_SIZE - 2) {
                val page = pageAt(pageIndex(address)) ?: return 0u
                val lo = page[offset].toInt() and 0xFF
                val hi = page[offset + 1].toInt() and 0xFF
                return (hi shl 8 or lo).toUShort()
            }
        }

        val lo = getByte(addr).toUShort()
        val hi = getByte(addr + 1u).toUShort()
        return (hi.toInt() shl 8 or lo.toInt()).toUShort()
    }

    fun getWord(addr: UInt): UInt {
        // Aligned text reads are the common case for constants loaded with `ldr =value`.
        if (inText(addr) && inText(addr + 3u)) {
            val offset = (addr - ARMv7AddressSpace.TEXT_BASE.addr).toInt()
            if (offset and 3 == 0) {
                return textWords[offset ushr 2].toUInt()
            }
        }

        if (inWritable(addr) && inWritable(addr + 3u)) {
            val address = addr.toInt()
            val offset = pageOffset(address)
            if (offset <= PAGE_SIZE - 4) {
                val page = pageAt(pageIndex(address)) ?: return 0u
                val b0 = page[offset].toInt() and 0xFF
                val b1 = page[offset + 1].toInt() and 0xFF
                val b2 = page[offset + 2].toInt() and 0xFF
                val b3 = page[offset + 3].toInt() and 0xFF
                return (b0 or (b1 shl 8) or (b2 shl 16) or (b3 shl 24)).toUInt()
            }
        }

        val b0 = getByte(addr).toUInt()
        val b1 = getByte(addr + 1u).toUInt()
        val b2 = getByte(addr + 2u).toUInt()
        val b3 = getByte(addr + 3u).toUInt()
        return b0 or (b1 shl 8) or (b2 shl 16) or (b3 shl 24)
    }

    fun fetchInstruction(pc: UInt): Int {
        if (!canFetch(pc)) {
            throw EmulationException("Cannot fetch instruction at 0x${pc.toString(16).uppercase()}")
        }
        return textWords[((pc - ARMv7AddressSpace.TEXT_BASE.addr) / 4u).toInt()]
    }

    /**
     * Copies [count] consecutive words starting at [base]. Must be called from the emulation thread
     * at a point where memory is not being mutated.
     */
    fun snapshotWords(base: UInt, count: Int): IntArray {
        val words = IntArray(count)
        var address = base
        for (i in 0 until count) {
            words[i] = getWord(address).toInt()
            address += 4u
        }
        return words
    }

    private companion object {
        const val PAGE_SIZE = 4096
        const val PAGE_SHIFT = 12
        const val PAGE_OFFSET_MASK = PAGE_SIZE - 1

        /**
         * Upper bound on writable data + stack pages. 1,024 pages is 4 MiB, enough for normal
         * coursework programs while keeping a runaway allocation from exhausting IDE memory.
         */
        const val MAX_WRITABLE_PAGES = 1024

        const val PAGE_SEGMENT_SHIFT = 10
        const val PAGE_SEGMENT_SIZE = 1 shl PAGE_SEGMENT_SHIFT
        const val PAGE_SEGMENT_MASK = PAGE_SEGMENT_SIZE - 1

        /**
         * The writable window is [DATA_BASE, STACK_TOP), i.e. 0x7000_0000 bytes or 458,752 pages.
         * With 1,024 pages per segment this needs 448 segments; 512 leaves a little headroom.
         */
        const val PAGE_SEGMENT_COUNT = 512
    }
}
