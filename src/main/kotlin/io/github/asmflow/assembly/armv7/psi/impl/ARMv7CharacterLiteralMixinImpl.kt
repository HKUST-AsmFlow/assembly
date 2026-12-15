package io.github.asmflow.assembly.armv7.psi.impl

import com.intellij.extapi.psi.ASTWrapperPsiElement
import com.intellij.lang.ASTNode
import io.github.asmflow.assembly.armv7.assembler.AssemblySyntaxException
import io.github.asmflow.assembly.armv7.psi.ARMv7CharacterLiteral

abstract class ARMv7CharacterLiteralMixinImpl(node: ASTNode) : ASTWrapperPsiElement(node), ARMv7CharacterLiteral {
    override val value: Int
        get() {
            val chars = text.substring(1, text.length - 1).unescape()
            if (chars.length != 1) {
                throw AssemblySyntaxException(
                    "Character literal $text must be a single character; use .ascii for several bytes."
                )
            }
            val code = chars[0].code
            if (code > 0xFF) {
                throw AssemblySyntaxException("Character literal $text is not a single byte.")
            }
            return code
        }
}
