package io.github.asmflow.assembly.armv7.emulator.decoder

import io.github.asmflow.assembly.armv7.emulator.ARMv7RegisterState
import io.github.asmflow.assembly.armv7.execution.ARMv7InstructionConditionCode
import io.github.asmflow.assembly.armv7.emulator.EmulationException

object ARMv7ConditionCodeDecoder {
    /**
     * Indexed by the four condition bits. Synonyms (CS/HS, CC/LO) share a code and have identical
     * behaviour, so whichever entry is written last is fine.
     */
    private val BY_CODE = arrayOfNulls<ARMv7InstructionConditionCode>(16).also { table ->
        for (code in ARMv7InstructionConditionCode.entries) {
            table[code.code] = code
        }
    }

    fun shouldExecute(instruction: Int, registers: ARMv7RegisterState): Boolean {
        val condBits = (instruction ushr 28) and 0xF
        val code = BY_CODE[condBits]
            ?: throw EmulationException("Invalid condition code: $condBits")
        val cpsr = registers.getCPSR()
        return code.checkCondition(cpsr)
    }
}