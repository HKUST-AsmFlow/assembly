package io.github.asmflow.assembly.armv7.assembler.encoder

import io.github.asmflow.assembly.armv7.assembler.AssemblySyntaxException
import io.github.asmflow.assembly.armv7.execution.ARMv7InstructionOperand
import io.github.asmflow.assembly.armv7.execution.ARMv7Register
import io.github.asmflow.assembly.armv7.psi.ARMv7InstructionMixin
import io.github.asmflow.assembly.armv7.psi.ARMv7Operand

/**
 * Encodes the multiplies (MUL, MLA, MLS, UMULL, UMLAL, SMULL, SMLAL) and the divides (SDIV, UDIV).
 * Every operand is a plain register, and none may be PC.
 */
object ARMv7MultiplyEncoder : ARMv7InstructionEncoder {
    // Bits 23:21
    private val shortMultiplies = mapOf("mul" to 0b000, "mla" to 0b001, "mls" to 0b011)
    private val longMultiplies = mapOf("umull" to 0b100, "umlal" to 0b101, "smull" to 0b110, "smlal" to 0b111)

    // Bits 22:20
    private val divides = mapOf("sdiv" to 0b001, "udiv" to 0b011)

    private fun Boolean.toInt() = if (this) 1 else 0

    override fun encode(
        instruction: ARMv7InstructionMixin,
        operands: List<ARMv7Operand>,
        addrCounter: Int
    ): List<Int> {
        val values = operands.map { it.operand }
        val word = when (instruction.baseMnemonic) {
            "mul" -> encodeMultiply(instruction, values)
            "mla", "mls" -> encodeMultiplyAccumulate(instruction, values)
            in longMultiplies -> encodeLongMultiply(instruction, values)
            in divides -> encodeDivide(instruction, values)
            else -> throw AssemblySyntaxException("Invalid mnemonic ${instruction.baseMnemonic} for multiply instruction.")
        }
        return listOf(word)
    }

    /**
     * `mul{s} Rd, Rn{, Rm}`: Rm defaults to Rd.
     */
    private fun encodeMultiply(instruction: ARMv7InstructionMixin, operands: List<ARMv7InstructionOperand>): Int {
        val count = if (operands.size == 2) 2 else 3
        val registers = registersOnly(instruction, operands, count)
        val rd = registers[0]
        val rn = registers[1]
        val rm = if (count == 2) rd else registers[2]
        return encodeMultiplyFields(instruction, shortMultiplies.getValue("mul"), rd, ARMv7Register.R0, rm, rn)
    }

    /**
     * `mla{s} Rd, Rn, Rm, Ra` and `mls Rd, Rn, Rm, Ra`.
     */
    private fun encodeMultiplyAccumulate(instruction: ARMv7InstructionMixin, operands: List<ARMv7InstructionOperand>): Int {
        val (rd, rn, rm, ra) = registersOnly(instruction, operands, 4)
        val opcode = shortMultiplies.getValue(instruction.baseMnemonic)
        return encodeMultiplyFields(instruction, opcode, rd, ra, rm, rn)
    }

    /**
     * `umull{s} RdLo, RdHi, Rn, Rm` (and UMLAL, SMULL, SMLAL). RdHi goes in bits 19:16.
     */
    private fun encodeLongMultiply(instruction: ARMv7InstructionMixin, operands: List<ARMv7InstructionOperand>): Int {
        val (rdLo, rdHi, rn, rm) = registersOnly(instruction, operands, 4)
        if (rdLo == rdHi) {
            throw AssemblySyntaxException("${instruction.baseMnemonic.uppercase()} RdHi and RdLo must be different registers (UNPREDICTABLE).")
        }
        val opcode = longMultiplies.getValue(instruction.baseMnemonic)
        return encodeMultiplyFields(instruction, opcode, rdHi, rdLo, rm, rn)
    }

    /**
     * `cond 0000 oooS hi lo Rm 1001 Rn`, shared by every multiply. `hi` is bits 19:16 (Rd or RdHi)
     * and `lo` is bits 15:12 (Ra, RdLo, or 0 for MUL).
     */
    private fun encodeMultiplyFields(
        instruction: ARMv7InstructionMixin,
        opcode: Int,
        hi: ARMv7Register,
        lo: ARMv7Register,
        rm: ARMv7Register,
        rn: ARMv7Register,
    ): Int = (instruction.conditionCode.code shl 28) or (opcode shl 21) or (instruction.setsFlags.toInt() shl 20) or
            (hi.getIDSafe() shl 16) or (lo.getIDSafe() shl 12) or (rm.getIDSafe() shl 8) or (0b1001 shl 4) or rn.getIDSafe()

    /**
     * `sdiv {Rd,} Rn, Rm` and `udiv {Rd,} Rn, Rm`: Rd defaults to Rn.
     * `cond 0111 0ooo Rd 1111 Rm 0001 Rn`.
     */
    private fun encodeDivide(instruction: ARMv7InstructionMixin, operands: List<ARMv7InstructionOperand>): Int {
        val count = if (operands.size == 2) 2 else 3
        val registers = registersOnly(instruction, operands, count)
        val rd = registers[0]
        val rn = if (count == 2) registers[0] else registers[1]
        val rm = if (count == 2) registers[1] else registers[2]
        val opcode = divides.getValue(instruction.baseMnemonic)
        return (instruction.conditionCode.code shl 28) or (0b0111 shl 24) or (opcode shl 20) or (rd.getIDSafe() shl 16) or
                (0b1111 shl 12) or (rm.getIDSafe() shl 8) or (0b0001 shl 4) or rn.getIDSafe()
    }

    /**
     * Checks that there are exactly [count] operands, each a plain register (no shift, no `!`) other
     * than PC, and returns the registers.
     */
    private fun registersOnly(
        instruction: ARMv7InstructionMixin,
        operands: List<ARMv7InstructionOperand>,
        count: Int
    ): List<ARMv7Register> {
        val name = instruction.baseMnemonic.uppercase()
        if (operands.size != count) {
            throw AssemblySyntaxException("$name expects $count operands, received ${operands.size}.")
        }
        return operands.map { operand ->
            if (operand !is ARMv7InstructionOperand.Register || operand.shift.isSome() || operand.writeBack) {
                throw AssemblySyntaxException("$name only accepts plain registers as operands.")
            }
            if (operand.register == ARMv7Register.PC) {
                throw AssemblySyntaxException("PC cannot be used in $name (UNPREDICTABLE).")
            }
            operand.register
        }
    }
}
