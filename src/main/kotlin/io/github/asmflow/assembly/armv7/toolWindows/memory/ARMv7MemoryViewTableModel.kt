package io.github.asmflow.assembly.armv7.toolWindows.memory

import io.github.asmflow.assembly.armv7.emulator.ARMv7AddressSpace
import io.github.asmflow.assembly.armv7.emulator.EmulatorSnapshot
import javax.swing.table.AbstractTableModel

class ARMv7MemoryViewTableModel(
    private val onWindowChanged: (base: Int, words: Int) -> Unit,
) : AbstractTableModel() {
    val wordsPerRow = 8
    val rows = 16

    val windowWordCount: Int
        get() = rows * wordsPerRow

    var baseAddress = ARMv7AddressSpace.DATA_BASE.addr.toInt()
        private set

    private var snapshot: EmulatorSnapshot? = null

    override fun getColumnCount(): Int = wordsPerRow + 1

    override fun getColumnName(column: Int): String? =
        when (column) {
            0 -> "Address"

            in 1..wordsPerRow ->
                "+%02X".format((column - 1) * 4)

            else -> null
        }

    override fun getRowCount(): Int = rows

    override fun getValueAt(rowIndex: Int, columnIndex: Int): Any {
        return when (columnIndex) {
            0 -> {
                val address = (baseAddress + (rowIndex * wordsPerRow * 4)).toLong()
                "0x%08X".format(address)
            }

            in 1..wordsPerRow -> {
                val index = rowIndex * wordsPerRow + (columnIndex - 1)
                val window = snapshot?.memory
                val word = if (window != null && window.base == baseAddress && index < window.words.size) {
                    window.words[index]
                } else {
                    0
                }
                "0x%08X".format(word.toLong() and 0xFFFFFFFFL)
            }

            else -> throw IllegalArgumentException("Unexpected column index: $columnIndex")
        }
    }

    override fun isCellEditable(rowIndex: Int, columnIndex: Int): Boolean {
        return super.isCellEditable(rowIndex, columnIndex)
    }

    override fun setValueAt(aValue: Any?, rowIndex: Int, columnIndex: Int) {
        super.setValueAt(aValue, rowIndex, columnIndex)
    }

    fun canMovePage(by: Int): Boolean = when {
        by < 0 ->
            baseAddress > ARMv7AddressSpace.TEXT_BASE.addr.toInt()

        by > 0 ->
            baseAddress < ARMv7AddressSpace.KERNEL_BASE.addr.toInt()

        else ->
            false
    }

    fun movePage(by: Int) {
        when {
            by < 0 -> baseAddress -= 0x200
            by > 0 -> baseAddress += 0x200
        }

        windowChanged()
    }

    fun updateState(newSnapshot: EmulatorSnapshot) {
        snapshot = newSnapshot
        fireTableDataChanged()
    }

    fun setBaseAddress(addr: Int) {
        baseAddress = addr
        windowChanged()
    }

    private fun windowChanged() {
        onWindowChanged(baseAddress, windowWordCount)
        fireTableDataChanged()
    }
}
