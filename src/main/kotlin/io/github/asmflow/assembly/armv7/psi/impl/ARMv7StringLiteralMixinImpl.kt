package io.github.asmflow.assembly.armv7.psi.impl

import com.intellij.extapi.psi.ASTWrapperPsiElement
import com.intellij.lang.ASTNode
import io.github.asmflow.assembly.armv7.psi.ARMv7StringLiteral

fun String.unquote(): String {
    require(length >= 2 && first() == '"' && last() == '"') {
        "malformed string literal: $this"
    }
    return substring(1, length - 1)
}

/**
 * Replaces the GNU as escapes `\n`, `\t`, `\r`, `\0`, `\\` and `\"`. Any other escaped character is kept as is.
 */
fun String.unescape(): String {
    val result = StringBuilder()
    var i = 0
    while (i < length) {
        val ch = this[i]
        if (ch != '\\' || i == lastIndex) {
            result.append(ch)
            i++
            continue
        }

        val escaped = this[i + 1]
        result.append(
            when (escaped) {
                'n' -> '\n'
                't' -> '\t'
                'r' -> '\r'
                '0' -> '\u0000'
                else -> escaped
            }
        )
        i += 2
    }
    return result.toString()
}

abstract class ARMv7StringLiteralMixinImpl(node: ASTNode) : ASTWrapperPsiElement(node), ARMv7StringLiteral {
    override val value: String
        get() = text.unquote().unescape()
}
