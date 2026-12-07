package io.github.asmflow.assembly.armv7.psi.impl

import com.intellij.extapi.psi.ASTWrapperPsiElement
import com.intellij.lang.ASTNode
import io.github.asmflow.assembly.armv7.assembler.directives.ARMv7DirectiveParameter
import io.github.asmflow.assembly.armv7.psi.ARMv7Directive
import io.github.asmflow.assembly.armv7.psi.ARMv7DirectiveNumber
import io.github.asmflow.assembly.armv7.psi.ARMv7NumberMixin
import io.github.asmflow.assembly.armv7.psi.ARMv7Parameter

abstract class ARMv7DirectiveMixinImpl(node: ASTNode) : ASTWrapperPsiElement(node), ARMv7Directive {
    override val parameters: List<ARMv7DirectiveParameter>
        get() = directiveParameterList?.parameterList.orEmpty().map { it.toParameter() }

    fun ARMv7Parameter.toParameter(): ARMv7DirectiveParameter = when {
        directiveNumber != null -> ARMv7DirectiveParameter.Number(directiveNumber!!.signedValue(), directiveNumber!!)
        label != null -> ARMv7DirectiveParameter.Label(label!!.text, label!!)
        stringLiteral != null -> ARMv7DirectiveParameter.StringLit(stringLiteral!!.value, stringLiteral!!)
        // Only meaningful to ignored directives; anywhere else it is rejected like an unknown label
        ignoredParameter != null -> ARMv7DirectiveParameter.Label(ignoredParameter!!.text, ignoredParameter!!)
        else -> error("invalid directive parameter")
    }

    private fun ARMv7DirectiveNumber.signedValue(): Int {
        val literal = children.filterIsInstance<ARMv7NumberMixin>().single()
        return (sign?.multiplier ?: 1) * literal.value
    }
}
