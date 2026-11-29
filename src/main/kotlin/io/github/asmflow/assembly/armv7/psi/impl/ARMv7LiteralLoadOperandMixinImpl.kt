package io.github.asmflow.assembly.armv7.psi.impl

import com.intellij.extapi.psi.ASTWrapperPsiElement
import com.intellij.lang.ASTNode
import io.github.asmflow.assembly.armv7.execution.ARMv7InstructionOperand
import io.github.asmflow.assembly.armv7.psi.ARMv7LiteralLoad
import io.github.asmflow.assembly.armv7.psi.ARMv7NumberMixin

abstract class ARMv7LiteralLoadOperandMixinImpl(node: ASTNode) : ASTWrapperPsiElement(node), ARMv7LiteralLoad {
    override val operand: ARMv7InstructionOperand
        get() {
            label?.let { return ARMv7InstructionOperand.LiteralLoad.Label(it.text) }

            val literal = children.filterIsInstance<ARMv7NumberMixin>().single()
            return ARMv7InstructionOperand.LiteralLoad.Value((sign?.multiplier ?: 1) * literal.value)
        }
}
