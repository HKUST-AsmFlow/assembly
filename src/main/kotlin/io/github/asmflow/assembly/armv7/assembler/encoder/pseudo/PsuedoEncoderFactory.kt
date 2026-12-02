package io.github.asmflow.assembly.armv7.assembler.encoder.pseudo

import io.github.asmflow.assembly.armv7.assembler.AssemblySyntaxException

/**
 * Factory for converting mnemonics to their corresponding encoders.
 *
 * Currently, this is implemented for:
 * - adr
 * - ldr
 */
object PsuedoEncoderFactory {
    fun getEncoder(mnemonic: String, symbols: Map<String, UInt>): ARMv7PseudoEncoder {
        return when (mnemonic.lowercase()) {
            "adr" -> AdrEncoder(symbols)
            "ldr" -> LdrPseudoEncoder(symbols)
            else -> throw AssemblySyntaxException("No psuedo-encoder implemented for $mnemonic")
        }
    }
}