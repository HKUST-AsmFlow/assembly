package io.github.asmflow.assembly.armv7.assembler

import com.intellij.execution.ui.ConsoleView
import com.intellij.psi.PsiFile
import io.github.asmflow.assembly.armv7.assembler.context.AssemblerContext
import io.github.asmflow.assembly.armv7.assembler.context.ProgramSection
import io.github.asmflow.assembly.armv7.assembler.context.ProgramSymbol
import io.github.asmflow.assembly.armv7.assembler.directives.ARMv7DirectiveHandlers
import io.github.asmflow.assembly.armv7.assembler.encoder.*
import io.github.asmflow.assembly.armv7.assembler.encoder.pseudo.ARMv7PseudoEncoder
import io.github.asmflow.assembly.armv7.assembler.encoder.pseudo.PsuedoEncoderFactory
import io.github.asmflow.assembly.armv7.database.ARMv7InstructionDatabase
import io.github.asmflow.assembly.armv7.database.InstructionFormat
import io.github.asmflow.assembly.armv7.execution.ARMv7InstructionConditionCode
import io.github.asmflow.assembly.armv7.execution.ARMv7InstructionOperand
import io.github.asmflow.assembly.armv7.psi.ARMv7Directive
import io.github.asmflow.assembly.armv7.psi.ARMv7Instruction
import io.github.asmflow.assembly.armv7.psi.ARMv7LabelWithColon
import io.github.asmflow.assembly.armv7.util.functional.Err
import io.github.asmflow.assembly.armv7.util.functional.Ok
import io.github.asmflow.assembly.armv7.util.functional.resultOfException

/**
 * Class representing a ARMv7 assembler which transforms assembly into encoded instructions (integers).
 *
 * After resolving all labels to a fixed address, the class delegates the task of encoding an instruction
 * to different encoders, depending on the type of instruction used.
 */
class ARMv7Assembler(console: ConsoleView) : Assembler(console) {
    /**
     * Gets the encoder for a single ARMv7 instruction, throwing an exception if it does not exist.
     */
    fun getEncoderFromInstruction(
        instruction: ARMv7Instruction,
        symbols: Map<String, UInt>
    ): ARMv7InstructionEncoder {
        // `ldr Rt, =value|label` is a pseudo-instruction, not a memory access
        if (isLiteralLoad(instruction)) return PsuedoEncoderFactory.getEncoder("ldr", symbols)

        val entry = ARMv7InstructionDatabase.get(instruction.baseMnemonic).unwrapOrThrow {
            AssemblySyntaxException("Instruction ${instruction.text} is not supported by AsmFlow.")
        }
        return when (entry.format) {
            InstructionFormat.DATA_PROCESSING -> ARMv7DataProcessingEncoder
            InstructionFormat.BRANCH -> ARMv7BranchEncoder(symbols)
            InstructionFormat.BRANCH_EXCHANGE -> ARMv7BranchExchangeEncoder
            InstructionFormat.MEMORY_ACCESS -> ARMv7MemoryAccessEncoder(symbols)
            InstructionFormat.SUPERVISOR_CALL -> ARMv7SupervisorCallEncoder
            InstructionFormat.MULTIPLY -> ARMv7MultiplyEncoder
            InstructionFormat.HINT -> ARMv7NopEncoder
            InstructionFormat.PSUEDO -> PsuedoEncoderFactory.getEncoder(instruction.baseMnemonic, symbols)
            else -> throw AssemblySyntaxException("Mnemonic for ${instruction.text} is invalid in the database.")
        }
    }

    /**
     * Checks the parse tree only, so the first pass never evaluates the literal's value.
     */
    private fun isLiteralLoad(instruction: ARMv7Instruction): Boolean {
        if (instruction.baseMnemonic != "ldr") return false
        val operands = instruction.operands?.operandList ?: return false
        return operands.getOrNull(1)?.literalLoad != null
    }

    /**
     * [getEncoderFromInstruction], with a failure recorded in [errors] (tied to the instruction) instead of thrown.
     */
    private fun encoderOrError(
        instruction: ARMv7Instruction,
        symbols: Map<String, UInt>,
        errors: MutableList<AssemblerError>
    ): ARMv7InstructionEncoder? {
        val result = resultOfException { getEncoderFromInstruction(instruction, symbols) }
        if (result.isErr()) {
            errors.add(AssemblerError(result.unwrapErr().message.orEmpty(), instruction))
            return null
        }
        return result.unwrap()
    }

    /**
     * Validates the existence and correctness of an instruction,
     * and converts it into (a sequence of) integers.
     */
    fun encodeInstruction(
        instruction: ARMv7Instruction,
        symbols: Map<String, UInt>,
        addrCounter: Int
    ): AssemblerResult<List<Int>, AssemblerError> {
        val databaseInstruction = ARMv7InstructionDatabase.get(instruction.baseMnemonic)
        if (databaseInstruction.isNone()) {
            return Err(AssemblerError("Instruction ${instruction.text} is not supported by AsmFlow.", instruction))
        }

        val instructionEntry = databaseInstruction.unwrap()

        // Only hints (NOP) are written without operands
        val operandList = instruction.operands?.operandList.orEmpty()
        if (operandList.isEmpty() && instructionEntry.format != InstructionFormat.HINT) {
            return Err(
                AssemblerError(
                    "Instruction ${instruction.text} has no operands.",
                    instruction
                )
            )
        }

        if (instruction.setsFlags && !instructionEntry.supportsFlags) {
            return Err(
                AssemblerError(
                    "Instruction ${instruction.text} does not support the S suffix.",
                    instruction
                )
            )
        }

        if (instruction.conditionCode != ARMv7InstructionConditionCode.AL && !instructionEntry.supportsConditionCodes) {
            return Err(
                AssemblerError(
                    "Instruction ${instruction.text} does not support condition codes.",
                    instruction
                )
            )
        }

        // Checks the parse tree only: evaluating `.operand` here would parse numbers outside the try below
        val hasWriteback = operandList.any { it.registerWithWriteback != null }
        if (hasWriteback && !ARMv7MemoryAccessEncoder.isBlockTransfer(instruction.baseMnemonic)) {
            return Err(
                AssemblerError(
                    "Instruction ${instruction.text} cannot use `!` on a register; it is only valid on the base register of LDM/STM.",
                    instruction
                )
            )
        }

        return try {
            resultOfException {
                getEncoderFromInstruction(instruction, symbols).encode(
                    instruction,
                    operandList.requireNoNulls(),
                    addrCounter
                )
            }
                .mapErr { AssemblerError(it.message.orEmpty(), instruction) }
        } catch (_: IllegalArgumentException) {
            throw Exception("This should not happen")
        }
    }

    fun collectSymbolsAndSizes(file: PsiFile, ctx: AssemblerContext, errors: MutableList<AssemblerError>) {
        file.children.forEach {
            when (it) {
                is ARMv7LabelWithColon -> defineLabel(it, ctx, errors)
                is ARMv7Instruction -> advance(it, ctx, errors)
                is ARMv7Directive -> advance(it, ctx, errors)
            }
        }
    }

    fun emitInstructions(file: PsiFile, ctx: AssemblerContext, errors: MutableList<AssemblerError>) {
        ctx.reset()

        val resolved = ctx.symbols.mapValues { it.value.absoluteAddress() }
        file.children.forEach {
            when (it) {
                is ARMv7Directive -> emitDirective(it, ctx, resolved, errors)
                is ARMv7Instruction -> emitInstruction(it, ctx, resolved, errors)
            }
        }
    }

    private fun advance(instruction: ARMv7Instruction, ctx: AssemblerContext, errors: MutableList<AssemblerError>) {
        if (ctx.section != ProgramSection.Text) {
            errors.add(AssemblerError("instructions can only be in the text section", instruction))
            return
        }

        // On an error, still count one word so later labels keep sensible addresses while errors are collected
        val encoder = encoderOrError(instruction, mapOf(), errors)
        val words = if (encoder is ARMv7PseudoEncoder) encoder.expandsTo else 1
        ctx.advanceText(words)
    }

    private fun advance(directive: ARMv7Directive, ctx: AssemblerContext, errors: MutableList<AssemblerError>) {
        val name = directive.directiveName.text.lowercase()
        val result = ARMv7DirectiveHandlers.get(name).okOr(AssemblerError("unknown directive $name", directive))
        if (result.isErr()) {
            errors.add(result.unwrapErr())
            return
        }

        val handler = result.unwrap()
        // A bad parameter value (e.g. `.byte 'ab'`) throws while it is read; report it like any other error
        val sized = resultOfException { handler.size(directive, ctx, errors) }
        if (sized.isErr()) {
            errors.add(AssemblerError(sized.unwrapErr().message.orEmpty(), directive))
            return
        }
        val n = sized.unwrap() ?: return

        if (n > 0) ctx.advanceData(n)
    }

    private fun defineLabel(label: ARMv7LabelWithColon, ctx: AssemblerContext, errors: MutableList<AssemblerError>) {
        val name = label.label.text
        if (name in ctx.symbols) {
            errors.add(AssemblerError("duplicate label $name", label))
            return
        }

        ctx.symbols[name] = ProgramSymbol(ctx.section, ctx.currentOffset())
    }

    private fun emitDirective(
        directive: ARMv7Directive,
        ctx: AssemblerContext,
        symbols: Map<String, UInt>,
        errors: MutableList<AssemblerError>
    ) {
        val name = directive.directiveName.text.lowercase()
        val result = ARMv7DirectiveHandlers.get(name).okOr(AssemblerError("unknown directive $name", directive))
        if (result.isErr()) {
            errors.add(result.unwrapErr())
            return
        }

        val handler = result.unwrap()
        val emitted = resultOfException { handler.emit(directive, ctx, symbols, errors) }
        if (emitted.isErr()) {
            errors.add(AssemblerError(emitted.unwrapErr().message.orEmpty(), directive))
        }
    }

    private fun emitInstruction(
        instruction: ARMv7Instruction,
        ctx: AssemblerContext,
        symbols: Map<String, UInt>,
        errors: MutableList<AssemblerError>
    ) {
        if (ctx.section != ProgramSection.Text) {
            errors.add(AssemblerError("instructions can only be in the text section", instruction))
            return
        }

        val encoder = encoderOrError(instruction, symbols, errors)
        if (encoder == null) {
            ctx.advanceText(1)
            return
        }
        val result = encodeInstruction(instruction, symbols, ctx.textOffsetWords)

        if (result.isErr()) {
            errors.add(result.unwrapErr())
            debug("Error: ${result.unwrapErr().message}\n")
        } else {
            val encoded = result.unwrap()
            encoded.forEach { word ->
                debug(
                    "Encoded ${instruction.text} -> 0x${
                        word.toUInt().toString(16).uppercase().padStart(8, '0')
                    }\n"
                )
            }

            val sourceLine = instruction.containingFile.viewProvider.document
                ?.getLineNumber(instruction.textOffset) ?: -1
            ctx.text.addAll(encoded)
            repeat(encoded.size) { ctx.sourceLines.add(sourceLine) }
        }

        val words = if (encoder is ARMv7PseudoEncoder) encoder.expandsTo else 1
        ctx.advanceText(words)
    }

    /**
     * Assembles a file.
     *
     * Currently, the implementation only supports a single file; multi-file support may be implemented in the future.
     */
    override fun assemble(files: List<PsiFile>): AssemblerResult<AssembledProgram, List<AssemblerError>> {
        val file = files[0] // For now support one file
        val context = AssemblerContext()
        val errors = mutableListOf<AssemblerError>()

        collectSymbolsAndSizes(file, context, errors)
        if (errors.isNotEmpty())
            return Err(errors)

        emitInstructions(file, context, errors)
        if (errors.isNotEmpty())
            return Err(errors)

        val sourceLines = IntArray(context.text.size) { index ->
            context.sourceLines.getOrElse(index) { -1 }
        }
        return Ok(
            AssembledProgram(
                context.text,
                context.data.toByteArray(),
                context.symbols,
                sourceLines,
            )
        )
    }
}
