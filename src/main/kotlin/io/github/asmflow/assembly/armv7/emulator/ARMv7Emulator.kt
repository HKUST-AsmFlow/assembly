package io.github.asmflow.assembly.armv7.emulator

import com.intellij.openapi.project.Project
import io.github.asmflow.assembly.armv7.assembler.AssembledProgram
import io.github.asmflow.assembly.armv7.emulator.decoder.ARMv7BranchDecoder
import io.github.asmflow.assembly.armv7.emulator.decoder.ARMv7ConditionCodeDecoder
import io.github.asmflow.assembly.armv7.emulator.decoder.ARMv7MultiplyDecoder
import io.github.asmflow.assembly.armv7.emulator.executor.ARMv7BranchExecutor
import io.github.asmflow.assembly.armv7.emulator.executor.ARMv7DataProcessingExecutor
import io.github.asmflow.assembly.armv7.emulator.executor.ARMv7MemoryExecutor
import io.github.asmflow.assembly.armv7.emulator.executor.ARMv7MultiplyExecutor
import io.github.asmflow.assembly.armv7.emulator.executor.ARMv7SupervisorCallExecutor

class ARMv7Emulator(
    val project: Project,
    program: AssembledProgram,
    private val host: ARMv7SyscallHandler = ARMv7SyscallHandler.None,
) : Emulator {
    val publisher: EmulatorStateNotifier = project.messageBus.syncPublisher(EmulatorStateNotifier.EMULATOR_STATE_TOPIC)

    val registers = ARMv7RegisterState().apply {
        setPC(ARMv7AddressSpace.TEXT_BASE.addr.toInt())
        setSP(ARMv7AddressSpace.STACK_TOP.addr.toInt())
    }
    val memory = ARMv7MemoryState(program.text, program.data)
    override val name = "armv7"

    // Executors and decoders are stateless apart from the state objects they hold, so keep one of
    // each for the lifetime of the emulator instead of allocating them per instruction.
    private val branchExecutor = ARMv7BranchExecutor(registers)
    private val dataProcessingExecutor = ARMv7DataProcessingExecutor(registers)
    private val memoryExecutor = ARMv7MemoryExecutor(registers, memory)
    private val multiplyExecutor = ARMv7MultiplyExecutor(registers)
    private val supervisorCallExecutor =
        ARMv7SupervisorCallExecutor(registers, memory, host) { exitCode = it }

    /**
     * The exit code passed to the `exit` syscall, or null while the program is still running.
     */
    var exitCode: Int? = null
        private set

    override val currentIdx: Int
        get() = ((registers.getPC().toUInt() - ARMv7AddressSpace.TEXT_BASE.addr) / 4u).toInt()

    override fun forward() {
        val currentPC = registers.getPC()
        val instruction = memory.fetchInstruction(currentPC.toUInt())
        if (ARMv7ConditionCodeDecoder.shouldExecute(instruction, registers)) {
            // PC reads as the current instruction + 8; executors that branch overwrite it
            registers.setPC(currentPC + 8)
            registers.clearPCWritten()

            val router = (instruction ushr 25) and 0b111
            when (router) {
                0b101 -> branchExecutor.execute(instruction)
                // 0b010 -> Immediate-type
                // 0b011 -> Register-type
                // 0b100 -> LDM / STM
                // SDIV / UDIV sit in the media space, which shares 0b011 with register-offset loads and stores
                0b011 -> {
                    if (ARMv7MultiplyDecoder.isMedia(instruction))
                        multiplyExecutor.executeDivide(instruction)
                    else
                        memoryExecutor.execute(instruction)
                }
                0b010, 0b100 -> memoryExecutor.execute(instruction)
                0b000 -> {
                    if (ARMv7MultiplyDecoder.isMultiply(instruction))
                        multiplyExecutor.executeMultiply(instruction)
                    // BX / BLX (register) sit in the TEQ opcode space with S = 0
                    else if (ARMv7BranchDecoder.isBranchRegister(instruction))
                        branchExecutor.executeRegister(instruction)
                    // Annoyingly, MUL / SWP (from data) overlaps into the memory space
                    // We use this ugly expression to check for it
                    else if (((instruction ushr 7) and 1) == 1
                        && (((instruction ushr 4) and 1) == 1)
                        && (((instruction ushr 5) and 0b11) != 0))
                        memoryExecutor.execute(instruction)
                    else dataProcessingExecutor.execute(instruction)
                }
                0b001 -> {
                    // NOP sits in the TEQ (immediate) opcode space with S = 0; it does nothing
                    if (!isNop(instruction))
                        dataProcessingExecutor.execute(instruction)
                }
                0b111 -> supervisorCallExecutor.execute(instruction)
            }

            if (!registers.pcWritten) {
                registers.setPC(currentPC + 4)
            }
        } else {
            registers.setPC(currentPC + 4)
        }

        publisher.onRegisterStateChanged(registers)
        publisher.onMemoryStateChanged(memory)
    }

    /**
     * Whether [raw] is NOP (`cond 0011 0010 0000 1111 0000 0000 0000`), ignoring the condition.
     */
    private fun isNop(raw: Int): Boolean = (raw and 0x0FFFFFFF) == 0x0320F000

    override fun backward() {
        TODO("Not yet implemented")
    }

    override fun inBounds(): Boolean = exitCode == null && memory.canFetch(registers.getPC().toUInt())
}
