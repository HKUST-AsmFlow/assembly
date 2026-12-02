package io.github.asmflow.assembly.armv7.assembler.encoder

import io.github.asmflow.assembly.armv7.assembler.AssemblySyntaxException
import io.github.asmflow.assembly.armv7.psi.ARMv7InstructionMixin
import io.github.asmflow.assembly.armv7.psi.ARMv7Operand

/**
 * Encodes NOP: `cond 0011 0010 0000 1111 0000 0000 0000`. It sits in the MSR (immediate) and hints
 * space, which shares bits 27:20 with TEQ (immediate) with S = 0.
 */
object ARMv7NopEncoder : ARMv7InstructionEncoder {
    const val NOP_OPCODE = 0x0320F000

    override fun encode(
        instruction: ARMv7InstructionMixin,
        operands: List<ARMv7Operand>,
        addrCounter: Int
    ): List<Int> {
        if (operands.isNotEmpty()) {
            throw AssemblySyntaxException("NOP takes no operands, received ${operands.size}.")
        }
        return listOf((instruction.conditionCode.code shl 28) or NOP_OPCODE)
    }
}
