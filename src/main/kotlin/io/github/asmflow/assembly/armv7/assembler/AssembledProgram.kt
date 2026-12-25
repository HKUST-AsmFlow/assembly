package io.github.asmflow.assembly.armv7.assembler

import io.github.asmflow.assembly.armv7.assembler.context.ProgramSymbol

data class AssembledProgram(
    val text: List<Int>,
    val data: ByteArray,
    val symbols: Map<String, ProgramSymbol>,
    /** Zero-based source line for each word in [text], or -1 when unknown. */
    val sourceLines: IntArray,
) {
    constructor(
        text: List<Int>,
        data: ByteArray,
        symbols: Map<String, ProgramSymbol>,
    ) : this(text, data, symbols, IntArray(0))
}
