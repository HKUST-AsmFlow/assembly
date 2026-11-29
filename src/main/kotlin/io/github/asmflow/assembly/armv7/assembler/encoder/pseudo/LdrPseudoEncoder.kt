package io.github.asmflow.assembly.armv7.assembler.encoder.pseudo

import io.github.asmflow.assembly.armv7.assembler.AssemblySyntaxException
import io.github.asmflow.assembly.armv7.assembler.encoder.ARMv7DataProcessingEncoder
import io.github.asmflow.assembly.armv7.execution.ARMv7InstructionOperand
import io.github.asmflow.assembly.armv7.execution.ARMv7Register
import io.github.asmflow.assembly.armv7.psi.ARMv7InstructionMixin
import io.github.asmflow.assembly.armv7.psi.ARMv7Operand

/**
 * Encodes `ldr Rt, =value` and `ldr Rt, =label` as `movw Rt, #low16` followed by `movt Rt, #high16`.
 *
 * It always emits both instructions, even when the top half is 0, so its size is known in the first pass.
 */
class LdrPseudoEncoder(val symbols: Map<String, UInt>) : ARMv7PseudoEncoder {
    override val expandsTo: Int
        get() = 2 // MOVW + MOVT

    override fun encode(
        instruction: ARMv7InstructionMixin,
        operands: List<ARMv7Operand>,
        addrCounter: Int
    ): List<Int> {
        if (operands.size != 2) {
            throw AssemblySyntaxException("LDR = expects 2 operands, received ${operands.size}.")
        }

        val rt = operands[0].operand as? ARMv7InstructionOperand.Register
            ?: throw AssemblySyntaxException("LDR = requires a register as the first operand.")
        if (rt.shift.isSome()) {
            throw AssemblySyntaxException("Shift operators are not permitted on the transfer register operand.")
        }
        if (rt.register == ARMv7Register.PC) {
            throw AssemblySyntaxException("LDR = cannot load into PC (MOVW/MOVT to PC is UNPREDICTABLE).")
        }

        val value = when (val literal = operands[1].operand) {
            is ARMv7InstructionOperand.LiteralLoad.Value -> literal.value
            is ARMv7InstructionOperand.LiteralLoad.Label -> symbols[literal.label]?.toInt()
                ?: throw AssemblySyntaxException("Label ${literal.label} does not exist")
            else -> throw AssemblySyntaxException("LDR = requires `=value` or `=label` as the second operand.")
        }

        val condition = instruction.conditionCode
        return listOf(
            ARMv7DataProcessingEncoder.encodeMovWide(condition, false, rt.register, value and 0xFFFF),
            ARMv7DataProcessingEncoder.encodeMovWide(condition, true, rt.register, value ushr 16),
        )
    }
}
