package io.github.asmflow.assembly.armv7.assembler.encoder.pseudo

import io.github.asmflow.assembly.armv7.assembler.AssemblySyntaxException
import io.github.asmflow.assembly.armv7.assembler.encoder.ARMv7DataProcessingEncoder
import io.github.asmflow.assembly.armv7.assembler.utils.ARMv7Immediate
import io.github.asmflow.assembly.armv7.database.ARMv7InstructionDatabase.getOpcode
import io.github.asmflow.assembly.armv7.emulator.ARMv7AddressSpace
import io.github.asmflow.assembly.armv7.execution.ARMv7InstructionOperand
import io.github.asmflow.assembly.armv7.execution.ARMv7Register
import io.github.asmflow.assembly.armv7.psi.ARMv7InstructionMixin
import io.github.asmflow.assembly.armv7.psi.ARMv7Operand

/**
 * Encodes `adr Rd, label` as `add Rd, pc, #offset` (A1) or `sub Rd, pc, #-offset` (A2),
 * where offset = label - (address of this instruction + 8). See A8.8.12.
 */
class AdrEncoder(val symbols: Map<String, UInt>) : ARMv7PseudoEncoder {
    override val expandsTo: Int
        get() = 1 // Either add or sub

    override fun encode(
        instruction: ARMv7InstructionMixin,
        operands: List<ARMv7Operand>,
        addrCounter: Int
    ): List<Int> {
        if (operands.size != 2) {
            throw AssemblySyntaxException("ADR expects 2 operands, received ${operands.size}.")
        }

        val rd = operands[0].operand as? ARMv7InstructionOperand.Register
            ?: throw AssemblySyntaxException("ADR requires a register as the first operand.")
        if (rd.shift.isSome()) {
            throw AssemblySyntaxException("Shift operators are not permitted on the ADR destination register.")
        }

        val label = (operands[1].operand as? ARMv7InstructionOperand.Label)?.label
            ?: throw AssemblySyntaxException("ADR requires a label as the second operand.")
        val target = symbols[label] ?: throw AssemblySyntaxException("Label $label does not exist")

        val pc = ARMv7AddressSpace.TEXT_BASE.addr + (addrCounter * 4).toUInt() + 8u
        val offset = target.toLong() - pc.toLong()

        val opcode = getOpcode(if (offset >= 0) "add" else "sub")
        val imm12 = try {
            ARMv7Immediate.encode12bitImmediate(kotlin.math.abs(offset).toUInt())
        } catch (_: AssemblySyntaxException) {
            throw AssemblySyntaxException(
                "ADR target $label is $offset bytes from PC, which is not encodable as a modified immediate; " +
                        "use `ldr ${rd.register.name.lowercase()}, =$label` instead."
            )
        }

        return listOf(
            ARMv7DataProcessingEncoder.encodeImmediateVariant(
                instruction.conditionCode, opcode, false, ARMv7Register.PC, rd.register, imm12
            )
        )
    }
}
