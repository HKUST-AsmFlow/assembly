package io.github.asmflow.assembly.armv7.assembler.encoder

import io.github.asmflow.assembly.armv7.assembler.AssemblySyntaxException
import io.github.asmflow.assembly.armv7.assembler.utils.ARMv7Immediate
import io.github.asmflow.assembly.armv7.database.ARMv7InstructionDatabase.getOpcode
import io.github.asmflow.assembly.armv7.execution.ARMv7InstructionConditionCode
import io.github.asmflow.assembly.armv7.execution.ARMv7InstructionOperand
import io.github.asmflow.assembly.armv7.execution.ARMv7Register
import io.github.asmflow.assembly.armv7.execution.ARMv7ShiftType
import io.github.asmflow.assembly.armv7.psi.ARMv7InstructionMixin
import io.github.asmflow.assembly.armv7.psi.ARMv7Operand
import io.github.asmflow.assembly.armv7.util.functional.Option
import io.github.asmflow.assembly.armv7.util.functional.Some

/**
 * Object providing support for encoding data processing instructions.
 */
object ARMv7DataProcessingEncoder : ARMv7InstructionEncoder {
    private val binaryDataProcessingMnemonics = setOf("adc", "add", "and", "bic", "eor", "orr", "rsb", "rsc", "sbc", "sub")

    // Compare / test instructions: no Rd, S always set
    private val compareMnemonics = setOf("cmn", "cmp", "teq", "tst")

    // LSL, LSR, ASR and ROR are aliases for MOV with a shifted register operand
    private val shiftAliases = mapOf(
        "lsl" to ARMv7ShiftType.LSL,
        "lsr" to ARMv7ShiftType.LSR,
        "asr" to ARMv7ShiftType.ASR,
        "ror" to ARMv7ShiftType.ROR,
    )

    fun Boolean.toInt() = if (this) 1 else 0
    fun encodeRegisterVariant(
        condition: ARMv7InstructionConditionCode,
        opcode: Int,
        S: Boolean,
        Rn: ARMv7Register,
        Rd: ARMv7Register,
        Rm: ARMv7Register,
        shift: Option<ARMv7InstructionOperand.Register.Shift>
    ): Int {
        // A shift by a register amount is the register-shifted register (RSR) form
        val shiftByRegister = if (shift.isSome()) shift.unwrap().shiftBy as? ARMv7InstructionOperand.Register else null
        if (shiftByRegister != null) {
            return encodeRSRVariant(condition, opcode, S, Rn, Rd, shiftByRegister.register, Rm, shift.unwrap().shiftType)
        }

        val shiftType = shift.map { it.shiftType }.unwrapOr(ARMv7ShiftType.LSL)
        val shiftImmediate = if (shift.isSome()) {
            val number = shift.unwrap().shiftBy as? ARMv7InstructionOperand.Number
                ?: throw AssemblySyntaxException("No amount provided for $shiftType shift.")
            ARMv7Immediate.encode5bitImmediate(
                number.value.toString(),
                shiftType
            )
        } else 0

        val instruction =
            ((condition.code shl 28) or (0b000 shl 25) or (opcode shl 21) or (S.toInt() shl 20) or (Rn.getIDSafe() shl 16)
                    or (Rd.getIDSafe() shl 12) or (shiftImmediate shl 7) or (shiftType.code shl 5) or (0b0 shl 4) or (Rm.getIDSafe()))
        return instruction
    }

    fun encodeImmediateVariant(
        condition: ARMv7InstructionConditionCode,
        opcode: Int,
        S: Boolean,
        Rn: ARMv7Register,
        Rd: ARMv7Register,
        imm12: Int
    ): Int {
        val instruction =
            ((condition.code shl 28) or (0b001 shl 25) or (opcode shl 21) or (S.toInt() shl 20) or (Rn.getIDSafe() shl 16)
                    or (Rd.getIDSafe() shl 12) or imm12)
        return instruction
    }

    fun encodeRSRVariant(
        condition: ARMv7InstructionConditionCode,
        opcode: Int,
        S: Boolean,
        Rn: ARMv7Register,
        Rd: ARMv7Register,
        Rs: ARMv7Register,
        Rm: ARMv7Register,
        shiftType: ARMv7ShiftType,
    ): Int {
        if (shiftType == ARMv7ShiftType.RRX) {
            throw AssemblySyntaxException("RRX does not take a shift amount.")
        }
        if (ARMv7Register.PC in setOf(Rn, Rd, Rs, Rm)) {
            throw AssemblySyntaxException("PC cannot be used in a register-shifted register operation (UNPREDICTABLE).")
        }

        val instruction =
            ((condition.code shl 28) or (0b000 shl 25) or (opcode shl 21) or (S.toInt() shl 20) or (Rn.getIDSafe() shl 16) or
                    (Rd.getIDSafe() shl 12) or (Rs.getIDSafe() shl 8) or (0b0 shl 7) or (shiftType.code shl 5) or (0b1 shl 4) or (Rm.getIDSafe()))
        return instruction
    }

    fun processRegisterVariant(
        instruction: ARMv7InstructionMixin,
        Rn: ARMv7InstructionOperand.Register,
        Rd: ARMv7InstructionOperand.Register,
        Rm: ARMv7InstructionOperand.Register
    ) =
        when {
            instruction.baseMnemonic in binaryDataProcessingMnemonics -> encodeRegisterVariant(
                instruction.conditionCode,
                getOpcode(instruction.baseMnemonic),
                instruction.setsFlags,
                Rn.register,
                Rd.register,
                Rm.register,
                Rm.shift
            )

            else -> throw AssemblySyntaxException("Invalid mnemonic for register DP format: ${instruction.baseMnemonic}")
        }

    fun processTwoArgRegisterVariant(
        instruction: ARMv7InstructionMixin,
        Rm: ARMv7InstructionOperand.Register,
        Rd: ARMv7InstructionOperand.Register
    ) = when {
        instruction.baseMnemonic in binaryDataProcessingMnemonics -> encodeRegisterVariant(
            instruction.conditionCode,
            getOpcode(instruction.baseMnemonic),
            instruction.setsFlags,
            Rd.register,
            Rd.register,
            Rm.register,
            Rm.shift
        )
        // Fuck the UAL
        instruction.baseMnemonic in setOf("mov", "mvn") -> encodeRegisterVariant(
            instruction.conditionCode,
            getOpcode(instruction.baseMnemonic),
            instruction.setsFlags,
            ARMv7Register.R0,
            Rd.register,
            Rm.register,
            Rm.shift
        )
        else -> throw AssemblySyntaxException("Invalid mnemonic for two-argument register DP format: ${instruction.baseMnemonic}")
    }

    // TODO also support negative immediate for MVN/SUB
    // Maybe in a cleaner way in code :)
    fun processTwoArgImmediateVariant(
        instruction: ARMv7InstructionMixin,
        Rd: ARMv7InstructionOperand.Register,
        immediateNumber: Int
    ) = when {
        instruction.baseMnemonic == "add" && immediateNumber < 0 -> encodeImmediateVariant(
            instruction.conditionCode,
            getOpcode("sub"),
            instruction.setsFlags,
             Rd.register,
            Rd.register,
            ARMv7Immediate.encode12bitImmediate((-immediateNumber).toUInt())
        )
        instruction.baseMnemonic == "mov" -> processMovImmediate(instruction, Rd, immediateNumber)
        instruction.baseMnemonic in binaryDataProcessingMnemonics -> encodeImmediateVariant(
            instruction.conditionCode,
            getOpcode(instruction.baseMnemonic),
            instruction.setsFlags,
            Rd.register,
            Rd.register,
            ARMv7Immediate.encode12bitImmediate(immediateNumber.toUInt())
        )
        instruction.baseMnemonic == "mvn" -> encodeImmediateVariant(
            instruction.conditionCode,
            getOpcode("mvn"),
            instruction.setsFlags,
            ARMv7Register.R0,
            Rd.register,
            ARMv7Immediate.encode12bitImmediate(immediateNumber.toUInt())
        )
        else -> throw AssemblySyntaxException("Invalid mnemonic for two-argument immediate format: ${instruction.baseMnemonic}")
    }

    /**
     * `mov Rd, #n`: MOV if n is encodable, otherwise MVN with NOT n (e.g. `mov r0, #-1` is `mvn r0, #0`).
     *
     * The sign of n can't be used to choose: hex literals from 0x80000000 up arrive as negative Ints,
     * and many of them (0x80000000, 0xFF000000) only encode as MOV. `inv()` is used for NOT n
     * because `-n - 1` overflows for Int.MIN_VALUE.
     */
    private fun processMovImmediate(
        instruction: ARMv7InstructionMixin,
        Rd: ARMv7InstructionOperand.Register,
        immediateNumber: Int
    ): Int {
        val movImmediate = ARMv7Immediate.find12bitImmediate(immediateNumber.toUInt())
        if (movImmediate != null) {
            return encodeImmediateVariant(
                instruction.conditionCode, getOpcode("mov"), instruction.setsFlags, ARMv7Register.R0, Rd.register, movImmediate
            )
        }

        val mvnImmediate = ARMv7Immediate.find12bitImmediate(immediateNumber.inv().toUInt())
        if (mvnImmediate != null) {
            return encodeImmediateVariant(
                instruction.conditionCode, getOpcode("mvn"), instruction.setsFlags, ARMv7Register.R0, Rd.register, mvnImmediate
            )
        }

        val hex = immediateNumber.toUInt().toString(16).uppercase()
        throw AssemblySyntaxException(
            "Value 0x$hex cannot be encoded as MOV or MVN. Use `ldr ${Rd.register.name.lowercase()}, =0x$hex` instead."
        )
    }

    fun processImmediateVariant(
        instruction: ARMv7InstructionMixin,
        Rn: ARMv7InstructionOperand.Register,
        Rd: ARMv7InstructionOperand.Register,
        immediateNumber: Int
    ) = when {
        // No need to support certain weird psuedos with negative immediates since
        // these are not required to be supported by ARM standards
        instruction.baseMnemonic == "add" && immediateNumber < 0 -> encodeImmediateVariant(
            instruction.conditionCode,
            getOpcode("sub"),
            instruction.setsFlags,
            Rn.register,
            Rd.register,
            ARMv7Immediate.encode12bitImmediate((-immediateNumber).toUInt())
        ) // Support add with negative immediate by encoding as SUB
        instruction.baseMnemonic in binaryDataProcessingMnemonics -> encodeImmediateVariant(
            instruction.conditionCode,
            getOpcode(instruction.baseMnemonic),
            instruction.setsFlags,
            Rn.register,
            Rd.register,
            ARMv7Immediate.encode12bitImmediate(immediateNumber.toUInt())
        )

        else -> throw AssemblySyntaxException("Invalid mnemonic for immediate DP format: ${instruction.baseMnemonic}")
    }

    fun processCmpRegisterVariant(
        instruction: ARMv7InstructionMixin,
        Rn: ARMv7InstructionOperand.Register,
        Rm: ARMv7InstructionOperand.Register
    ) = encodeRegisterVariant(
        instruction.conditionCode,
        getOpcode(instruction.baseMnemonic),
        true,
        Rn.register,
        ARMv7Register.R0,
        Rm.register,
        Rm.shift
    )

    fun processCmpImmediateVariant(
        instruction: ARMv7InstructionMixin,
        Rn: ARMv7InstructionOperand.Register,
        immediateNumber: Int
    ) = encodeImmediateVariant(
        instruction.conditionCode,
        getOpcode(instruction.baseMnemonic),
        true,
        Rn.register,
        ARMv7Register.R0,
        ARMv7Immediate.encode12bitImmediate(immediateNumber.toUInt())
    )


    // cond .... 0011 ... 0000 ... imm4 ... Rd .. imm12 MOVW
    // cond .... 0011 ... 0100 ... imm4 ... Rd ... imm12 MOVT

    fun processMovTWVariants(
        instruction: ARMv7InstructionMixin,
        Rd: ARMv7InstructionOperand.Register,
        immediateNumber: Int
    ) = encodeMovWide(instruction.conditionCode, instruction.baseMnemonic == "movt", Rd.register, immediateNumber)

    /**
     * Encodes MOVW (`top` = false) or MOVT (`top` = true) with a 16-bit immediate.
     */
    fun encodeMovWide(
        condition: ARMv7InstructionConditionCode,
        top: Boolean,
        Rd: ARMv7Register,
        imm16: Int
    ): Int {
        val (imm4, imm12) = ARMv7Immediate.encode16bitImmediate(imm16.toUInt())
        return ((condition.code shl 28) or (0b00110 shl 23) or (top.toInt() shl 22)
                or (0b00 shl 20) or (imm4 shl 16) or (Rd.getIDSafe() shl 12) or imm12)
    }

    /**
     * Encodes `lsl Rd, Rm, #n|Rs` as `mov Rd, Rm, lsl #n|Rs` (same for LSR, ASR and ROR).
     * The two-operand form `lsl Rd, #n|Rs` shifts Rd in place.
     */
    fun processShiftAlias(
        instruction: ARMv7InstructionMixin,
        operands: List<ARMv7InstructionOperand>
    ): Int {
        val (rd, rm, amount) = when (operands.size) {
            2 -> Triple(operands[0], operands[0], operands[1])
            3 -> Triple(operands[0], operands[1], operands[2])
            else -> throw invalidOperands(instruction)
        }
        if (rd !is ARMv7InstructionOperand.Register || rm !is ARMv7InstructionOperand.Register) {
            throw invalidOperands(instruction)
        }

        // A register amount is encoded as the RSR form by encodeRegisterVariant
        val shiftType = shiftAliases.getValue(instruction.baseMnemonic)
        val shift = ARMv7InstructionOperand.Register.Shift(shiftType, amount)
        return encodeMovWithShift(instruction, rd, rm, shift)
    }

    /**
     * Encodes `rrx Rd, Rm` as `mov Rd, Rm, rrx`.
     */
    fun processRrxAlias(
        instruction: ARMv7InstructionMixin,
        operands: List<ARMv7InstructionOperand>
    ): Int {
        if (operands.size != 2) throw invalidOperands(instruction)
        val (rd, rm) = operands
        if (rd !is ARMv7InstructionOperand.Register || rm !is ARMv7InstructionOperand.Register) {
            throw invalidOperands(instruction)
        }

        val shift = ARMv7InstructionOperand.Register.Shift(ARMv7ShiftType.RRX, ARMv7InstructionOperand.Number(0))
        return encodeMovWithShift(instruction, rd, rm, shift)
    }

    private fun encodeMovWithShift(
        instruction: ARMv7InstructionMixin,
        Rd: ARMv7InstructionOperand.Register,
        Rm: ARMv7InstructionOperand.Register,
        shift: ARMv7InstructionOperand.Register.Shift
    ) = encodeRegisterVariant(
        instruction.conditionCode,
        getOpcode("mov"),
        instruction.setsFlags,
        ARMv7Register.R0,
        Rd.register,
        Rm.register,
        Some(shift)
    )

    private fun invalidOperands(instruction: ARMv7InstructionMixin) =
        AssemblySyntaxException("Invalid operands for ${instruction.baseMnemonic.uppercase()}")

    override fun encode(
        instruction: ARMv7InstructionMixin,
        operands: List<ARMv7Operand>,
        addrCounter: Int
    ): List<Int> {
        //val cond = instruction.conditionCode

        // For now, make the following assumptions:
        // 1. All data processing instructions have [27:26] = 00 (by definition)
        // 2. All instructions can be executed conditionally, so always parse the instruction codes into bits [31: 28]
        // 3. The S suffix encoded as [20] is either supported (use the sBit variable), or not supported (forced as either 0 or 1)
        // 4. Ignore certain instructions such as MUL, LDRH, BX, MOVW etc. that use [27:26] = 00 but do not have the standard format for now.
        // 5. All instructions require at least one register. For instructions that require two, they are written as Rd, Rn and encoded Rn-Rd till bit 12.
        // Otherwise, for instructions that require only one register, either Rn or Rd must be encoded as 0b0000.
        // 6. Bits [11: 0] are the complicated part. For now, we assume each instruction has one of the following 3 encodings:
        // a) The bottom 12 bits are an immediate. The I bit must be set to 1 and, it is split into an 8 bit immediate and 4 bit rotate right multipler.
        // b) Register shift encoding: Bottom 12 bits specify another register, type of shift, and 5 bit immediate for shift amount
        // c) Register shifted register: Bottom 12 bits specify a register, which is shifted by the amount specified in another register, according to a certain type.

        if (instruction.baseMnemonic in shiftAliases) {
            return listOf(processShiftAlias(instruction, operands.map { it.operand }))
        }
        if (instruction.baseMnemonic == "rrx") {
            return listOf(processRrxAlias(instruction, operands.map { it.operand }))
        }

        if (operands.size !in 1..3) throw AssemblySyntaxException("Too few or too little operands in instruction ${instruction.baseMnemonic}") // Register with shift is encoded as one operand
        // TODO: perform some common checks on operands,
        // for this type of instructions
        // Check for register variant
        if (operands.size == 3) {
            val (rd, rn, rm) = operands.map { it.operand }
            if (rd is ARMv7InstructionOperand.Register && rn is ARMv7InstructionOperand.Register && rm is ARMv7InstructionOperand.Register) {
                if (!rd.shift.isSome() && !rn.shift.isSome()) return listOf(
                    processRegisterVariant(
                        instruction,
                        rn,
                        rd,
                        rm
                    )
                )
            }
        }

        // Register variant with only two arguments
        // Two cases: either <Rn> = <Rd>
        // Or instruction itself requires two arguments, e.g. mov

        if (operands.size == 2){
            val (rd, rm) = operands.map{it.operand}
            if (instruction.baseMnemonic in compareMnemonics && rd is ARMv7InstructionOperand.Register && rm is ARMv7InstructionOperand.Register) {
                return listOf(processCmpRegisterVariant(instruction, rd, rm))
            }

            if (rd is ARMv7InstructionOperand.Register && rm is ARMv7InstructionOperand.Register){
                if (!rd.shift.isSome()){
                    return listOf(processTwoArgRegisterVariant(
                        instruction,
                        rm,
                        rd
                    ))
                }
            }
        }

        // Immediate variant with only two arguments
        if (operands.size == 2){
            val (rd, imm) = operands.map{it.operand}
            if (rd is ARMv7InstructionOperand.Register && imm is ARMv7InstructionOperand.Number && !rd.shift.isSome()){
                if (instruction.baseMnemonic in compareMnemonics) return listOf(processCmpImmediateVariant(instruction, rd, imm.value))
                if (instruction.baseMnemonic in setOf("movw", "movt")) return listOf(processMovTWVariants(instruction, rd, imm.value))
                return listOf(processTwoArgImmediateVariant(instruction, rd, imm.value))
            }
        }

        // Check for immediate variant
        if (operands.size == 3) {
            val (rd , rn, imm) = operands.map { it.operand }
            if (rd is ARMv7InstructionOperand.Register && rn is ARMv7InstructionOperand.Register && imm is ARMv7InstructionOperand.Number) {
                if (!rd.shift.isSome() && !rn.shift.isSome()) return listOf(
                    processImmediateVariant(
                        instruction,
                        rn,
                        rd,
                        imm.value
                    )
                )
            }
        }

        throw AssemblySyntaxException("Invalid or unsupported format for mnemonic ${instruction.baseMnemonic}")
    }
}
