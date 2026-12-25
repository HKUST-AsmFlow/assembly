package io.github.asmflow.assembly.armv7.debugger

import com.intellij.openapi.vfs.VirtualFile
import io.github.asmflow.assembly.armv7.assembler.AssembledProgram
import io.github.asmflow.assembly.armv7.emulator.ARMv7AddressSpace

/**
 * Immutable mapping between source lines and instruction addresses for one assembled program.
 *
 * Lookups are array based: [lineForPc] is O(1) and [pcForLine] is a binary search over the
 * sorted source lines. Lines without an instruction (labels, blanks, directives) resolve to the
 * next instruction when asked for a breakpoint location.
 */
class ARMv7SourceMap private constructor(
    val file: VirtualFile,
    private val sourceLines: IntArray,
    private val lineKeys: IntArray,
    private val linePcs: IntArray,
) {
    fun pcForLine(line: Int): Int? {
        val index = lowerBound(line)
        return if (index < lineKeys.size) linePcs[index] else null
    }

    fun lineForPc(pc: Int): Int {
        val offset = pc.toLong() - ARMv7AddressSpace.TEXT_BASE.addr.toLong()
        if (offset < 0 || offset % 4 != 0L) return -1
        val index = (offset / 4).toInt()
        return sourceLines.getOrElse(index) { -1 }
    }

    private fun lowerBound(target: Int): Int {
        var low = 0
        var high = lineKeys.size
        while (low < high) {
            val mid = (low + high) ushr 1
            if (lineKeys[mid] < target) low = mid + 1 else high = mid
        }
        return low
    }

    companion object {
        fun from(program: AssembledProgram, file: VirtualFile): ARMv7SourceMap {
            val sourceLines = program.sourceLines.copyOf()
            val textBase = ARMv7AddressSpace.TEXT_BASE.addr.toInt()
            val lineToPc = HashMap<Int, Int>()
            sourceLines.forEachIndexed { index, line ->
                if (line >= 0) {
                    lineToPc.putIfAbsent(line, textBase + index * 4)
                }
            }

            val sortedLines = lineToPc.keys.sorted()
            val lineKeys = sortedLines.toIntArray()
            val linePcs = IntArray(lineKeys.size) { lineToPc.getValue(lineKeys[it]) }
            return ARMv7SourceMap(file, sourceLines, lineKeys, linePcs)
        }
    }
}
