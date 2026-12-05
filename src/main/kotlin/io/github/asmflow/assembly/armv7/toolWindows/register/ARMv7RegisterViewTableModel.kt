package io.github.asmflow.assembly.armv7.toolWindows.register

import io.github.asmflow.assembly.armv7.emulator.EmulatorSnapshot
import io.github.asmflow.assembly.armv7.toolWindows.ARMv7ViewNumberRepresentation
import javax.swing.table.AbstractTableModel

class ARMv7RegisterViewTableModel(
    var base: ARMv7ViewNumberRepresentation
) : AbstractTableModel() {
    private var snapshot: EmulatorSnapshot? = null

    fun setNumberRepresentation(repr: ARMv7ViewNumberRepresentation) {
        if (base == repr) return

        base = repr
        fireTableDataChanged()
    }

    override fun getColumnName(column: Int): String? = when (column) {
        0 -> "Register"
        1 -> "Value"
        else -> null
    }

    override fun getColumnCount(): Int = 2

    override fun getRowCount(): Int = 20

    override fun getValueAt(rowIndex: Int, columnIndex: Int): Any =
        when (columnIndex) {
            0 -> when (rowIndex) {
                13 -> "R13 (SP)"
                14 -> "R14 (LR)"
                15 -> "R15 (PC)"
                16 -> "N (CPSR)"
                17 -> "Z (CPSR)"
                18 -> "C (CPSR)"
                19 -> "V (CPSR)"
                else -> "R$rowIndex"
            }

            1 -> {
                val current = snapshot
                when (rowIndex) {
                    16 -> if (current?.flags?.n == true) 1 else 0
                    17 -> if (current?.flags?.z == true) 1 else 0
                    18 -> if (current?.flags?.c == true) 1 else 0
                    19 -> if (current?.flags?.v == true) 1 else 0
                    else -> when (base) {
                        ARMv7ViewNumberRepresentation.Hexadecimal -> "0x%08X".format(
                            current?.register(rowIndex) ?: 0
                        )

                        ARMv7ViewNumberRepresentation.Decimal -> current?.register(rowIndex) ?: 0
                    }
                }
            }

            else -> throw IllegalArgumentException("Unexpected column index: $columnIndex")
        }

    override fun isCellEditable(rowIndex: Int, columnIndex: Int): Boolean {
        return super.isCellEditable(rowIndex, columnIndex)
    }

    override fun setValueAt(aValue: Any?, rowIndex: Int, columnIndex: Int) {
        super.setValueAt(aValue, rowIndex, columnIndex)
    }

    fun updateState(newSnapshot: EmulatorSnapshot) {
        snapshot = newSnapshot
        fireTableDataChanged()
    }
}
