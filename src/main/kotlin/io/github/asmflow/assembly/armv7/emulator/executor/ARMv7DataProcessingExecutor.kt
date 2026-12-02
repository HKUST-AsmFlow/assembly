package io.github.asmflow.assembly.armv7.emulator.executor

import io.github.asmflow.assembly.armv7.emulator.decoder.ARMv7DataProcessingDecoder
import io.github.asmflow.assembly.armv7.emulator.ARMv7RegisterState
import io.github.asmflow.assembly.armv7.emulator.EmulationException
import io.github.asmflow.assembly.armv7.emulator.decoder.DecodedDataProcessingInstruction
import io.github.asmflow.assembly.armv7.execution.ARMv7ShiftType

class ARMv7DataProcessingExecutor(private val registers: ARMv7RegisterState) {
    /**
     * Executor that:
     * 1) checks condition
     * 2) decodes data-processing instruction
     * 3) delegates by opcode to execution helpers
     *
     * Assumes ARMv7RegisterState exposes CPSR and has get/set register APIs.
     */
    val decoder: ARMv7DataProcessingDecoder = ARMv7DataProcessingDecoder(registers)

    fun execute(raw: Int) {
        val decoded = decoder.decode(raw)
        when (decoded.instruction.mnemonic) {
            "add" -> execArith(decoded, ArithmeticOp.ADD)
            "adc" -> execArith(decoded, ArithmeticOp.ADC)
            "sub" -> execArith(decoded, ArithmeticOp.SUB)
            "sbc" -> execArith(decoded, ArithmeticOp.SBC)
            "rsb" -> execArith(decoded, ArithmeticOp.RSB)
            "rsc" -> execArith(decoded, ArithmeticOp.RSC)
            "cmp" -> execArith(decoded, ArithmeticOp.SUB, writeResult = false)
            "cmn" -> execArith(decoded, ArithmeticOp.ADD, writeResult = false)
            "and" -> execLogical(decoded) { op1, op2 -> op1 and op2 }
            "eor" -> execLogical(decoded) { op1, op2 -> op1 xor op2 }
            "orr" -> execLogical(decoded) { op1, op2 -> op1 or op2 }
            "bic" -> execLogical(decoded) { op1, op2 -> op1 and op2.inv() }
            "tst" -> execLogical(decoded, writeResult = false) { op1, op2 -> op1 and op2 }
            "teq" -> execLogical(decoded, writeResult = false) { op1, op2 -> op1 xor op2 }
            "mov" -> execLogical(decoded) { _, op2 -> op2 }
            "mvn" -> execLogical(decoded) { _, op2 -> op2.inv() }
            "movw" -> registers.set(decoded.rd, decoded.operand2.evaluatePacked().toInt())
            "movt" -> {
                val low = registers.get(decoded.rd) and 0xFFFF
                val high = decoded.operand2.evaluatePacked().toInt()
                registers.set(decoded.rd, low or (high shl 16))
            }
            // Fail loudly: a silently skipped instruction is how missing MOV went unnoticed
            else -> throw EmulationException("Data-processing instruction ${decoded.instruction.mnemonic} is not executable yet")
        }
    }

    /**
     * Arithmetic operations, all expressed through the spec's AddWithCarry. [op] selects the
     * operand transform, e.g. SUB is Rn + NOT(op2) + 1. N and Z come from the result; C and V come
     * from AddWithCarry. CMP / CMN only set the flags.
     */
    private fun execArith(
        inst: DecodedDataProcessingInstruction,
        op: ArithmeticOp,
        writeResult: Boolean = true,
    ) {
        if (writeResult && inst.setFlags && inst.rd == 15) {
            throw EmulationException("${inst.instruction.mnemonic.uppercase()}S to PC (exception return) is not supported")
        }

        val cpsr = registers.getCPSR()
        // Read both operands before writing Rd, which may also be Rn or Rm
        val rn = registers.get(inst.rn)
        val op2 = inst.operand2.evaluatePacked().toInt()

        var x = 0
        var y = 0
        var carryIn = false
        when (op) {
            ArithmeticOp.ADD -> {
                x = rn
                y = op2
            }
            ArithmeticOp.ADC -> {
                x = rn
                y = op2
                carryIn = cpsr.C
            }
            ArithmeticOp.SUB -> {
                x = rn
                y = op2.inv()
                carryIn = true
            }
            ArithmeticOp.SBC -> {
                x = rn
                y = op2.inv()
                carryIn = cpsr.C
            }
            ArithmeticOp.RSB -> {
                x = rn.inv()
                y = op2
                carryIn = true
            }
            ArithmeticOp.RSC -> {
                x = rn.inv()
                y = op2
                carryIn = cpsr.C
            }
        }

        val packed = addWithCarry(x, y, carryIn)
        val result = packed.toInt()

        if (writeResult) registers.set(inst.rd, result)
        if (inst.setFlags) {
            cpsr.N = result < 0
            cpsr.Z = result == 0
            cpsr.C = (packed and CARRY_BIT) != 0L
            cpsr.V = (packed and OVERFLOW_BIT) != 0L
        }
    }

    /**
     * The spec's AddWithCarry(x, y, carry_in).
     *
     * The result is packed into a `Long` instead of returning a `Triple`: low 32 bits are the
     * result, bit 32 is carry-out and bit 33 is overflow. This keeps the hottest arithmetic path
     * allocation-free.
     */
    private fun addWithCarry(x: Int, y: Int, carryIn: Boolean): Long {
        val unsignedSum = (x.toLong() and 0xFFFFFFFFL) + (y.toLong() and 0xFFFFFFFFL) + (if (carryIn) 1 else 0)
        val signedSum = x.toLong() + y.toLong() + (if (carryIn) 1 else 0)
        val result = unsignedSum.toInt()
        val carryOut = unsignedSum != (result.toLong() and 0xFFFFFFFFL)
        val overflow = signedSum != result.toLong()

        var packed = result.toLong() and 0xFFFFFFFFL
        if (carryOut) packed = packed or CARRY_BIT
        if (overflow) packed = packed or OVERFLOW_BIT
        return packed
    }

    /**
     * Logical operations (AND, EOR, ORR, BIC, MOV, MVN). With S set, N and Z come from the result,
     * C is the barrel shifter's carry-out, and V is left unchanged. MOV / MVN ignore Rn.
     * TST / TEQ only set the flags.
     */
    private fun execLogical(
        inst: DecodedDataProcessingInstruction,
        writeResult: Boolean = true,
        operation: (Int, Int) -> Int
    ) {
        if (writeResult && inst.setFlags && inst.rd == 15) {
            throw EmulationException("${inst.instruction.mnemonic.uppercase()}S to PC (exception return) is not supported")
        }

        val op1 = registers.get(inst.rn)
        // Evaluate the shifter once, before writing Rd, which may also be Rm or Rs
        val shiftedPacked = inst.operand2.evaluatePacked()

        val result = operation(op1, shiftedPacked.toInt())
        if (writeResult) registers.set(inst.rd, result)
        if (inst.setFlags) {
            val cpsr = registers.getCPSR()
            cpsr.N = result < 0
            cpsr.Z = result == 0
            cpsr.C = (shiftedPacked and ARMv7ShiftType.CARRY_BIT) != 0L
        }
    }

    private enum class ArithmeticOp {
        ADD,
        ADC,
        SUB,
        SBC,
        RSB,
        RSC,
    }

    private companion object {
        const val CARRY_BIT = 1L shl 32
        const val OVERFLOW_BIT = 1L shl 33
    }
}