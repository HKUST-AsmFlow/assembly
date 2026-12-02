package io.github.asmflow.assembly.armv7.emulator.decoder

import io.github.asmflow.assembly.armv7.emulator.EmulationException

enum class MultiplyOperation { MUL, MLA, MLS, UMULL, UMLAL, SMULL, SMLAL }

/**
 * A decoded multiply: `cond 0000 oooS hi lo Rm 1001 Rn`.
 */
sealed class DecodedMultiply {
    abstract val operation: MultiplyOperation
    abstract val setFlags: Boolean

    /**
     * MUL, MLA and MLS. [ra] is unused by MUL.
     */
    data class Short(
        override val operation: MultiplyOperation,
        override val setFlags: Boolean,
        val rd: Int,
        val ra: Int,
        val rn: Int,
        val rm: Int,
    ) : DecodedMultiply()

    /**
     * UMULL, UMLAL, SMULL and SMLAL.
     */
    data class Long(
        override val operation: MultiplyOperation,
        override val setFlags: Boolean,
        val rdLo: Int,
        val rdHi: Int,
        val rn: Int,
        val rm: Int,
    ) : DecodedMultiply()
}

/**
 * A decoded SDIV or UDIV: `cond 0111 0ss1 Rd 1111 Rm 0001 Rn`.
 */
data class DecodedDivide(val signed: Boolean, val rd: Int, val rn: Int, val rm: Int)

object ARMv7MultiplyDecoder {
    private const val PC = 15

    /**
     * Whether [raw] is in the multiply space: bits 27:24 = 0000 and bits 7:4 = 1001.
     */
    fun isMultiply(raw: Int): Boolean = ((raw ushr 24) and 0b1111) == 0 && ((raw ushr 4) and 0b1111) == 0b1001

    /**
     * Whether [raw] is in the media space (bits 27:25 = 011 with bit 4 = 1), where SDIV and UDIV
     * live. Loads and stores in the same space always have bit 4 = 0.
     */
    fun isMedia(raw: Int): Boolean = ((raw ushr 25) and 0b111) == 0b011 && ((raw ushr 4) and 1) == 1

    fun decodeMultiply(raw: Int): DecodedMultiply {
        val opcode = (raw ushr 21) and 0b111
        val setFlags = ((raw ushr 20) and 1) == 1
        val hi = (raw ushr 16) and 0xF
        val lo = (raw ushr 12) and 0xF
        val rm = (raw ushr 8) and 0xF
        val rn = raw and 0xF

        val operation = when (opcode) {
            0b000 -> MultiplyOperation.MUL
            0b001 -> MultiplyOperation.MLA
            0b011 -> if (setFlags) throw unallocated(raw) else MultiplyOperation.MLS
            0b100 -> MultiplyOperation.UMULL
            0b101 -> MultiplyOperation.UMLAL
            0b110 -> MultiplyOperation.SMULL
            0b111 -> MultiplyOperation.SMLAL
            // 010 is UMAAL (S = 0), which is out of scope, or unallocated (S = 1)
            else -> throw unallocated(raw)
        }

        return when (operation) {
            MultiplyOperation.MUL -> decodeShort(operation, setFlags, hi, lo, rn, rm, usesRa = false)
            MultiplyOperation.MLA, MultiplyOperation.MLS -> decodeShort(operation, setFlags, hi, lo, rn, rm, usesRa = true)
            else -> decodeLong(operation, setFlags, lo, hi, rn, rm)
        }
    }

    private fun decodeShort(
        operation: MultiplyOperation,
        setFlags: Boolean,
        rd: Int,
        ra: Int,
        rn: Int,
        rm: Int,
        usesRa: Boolean,
    ): DecodedMultiply.Short {
        if (rd == PC || rn == PC || rm == PC || (usesRa && ra == PC)) {
            throw EmulationException("PC cannot be used in ${operation.name} (UNPREDICTABLE)")
        }
        return DecodedMultiply.Short(operation, setFlags, rd, ra, rn, rm)
    }

    private fun decodeLong(
        operation: MultiplyOperation,
        setFlags: Boolean,
        rdLo: Int,
        rdHi: Int,
        rn: Int,
        rm: Int,
    ): DecodedMultiply.Long {
        if (rdLo == PC || rdHi == PC || rn == PC || rm == PC) {
            throw EmulationException("PC cannot be used in ${operation.name} (UNPREDICTABLE)")
        }
        if (rdLo == rdHi) {
            throw EmulationException("${operation.name} RdHi and RdLo must be different registers (UNPREDICTABLE)")
        }
        return DecodedMultiply.Long(operation, setFlags, rdLo, rdHi, rn, rm)
    }

    /**
     * Decodes SDIV / UDIV. Any other instruction in the media space throws.
     */
    fun decodeDivide(raw: Int): DecodedDivide {
        val op = (raw ushr 20) and 0b11111
        val low = (raw ushr 4) and 0b1111
        val signed = when {
            op == 0b10001 && low == 0b0001 -> true
            op == 0b10011 && low == 0b0001 -> false
            else -> throw EmulationException("Unsupported media instruction 0x${raw.toUInt().toString(16)}")
        }

        val rd = (raw ushr 16) and 0xF
        val rm = (raw ushr 8) and 0xF
        val rn = raw and 0xF
        if (rd == PC || rn == PC || rm == PC) {
            throw EmulationException("PC cannot be used in ${if (signed) "SDIV" else "UDIV"} (UNPREDICTABLE)")
        }
        return DecodedDivide(signed, rd, rn, rm)
    }

    private fun unallocated(raw: Int) =
        EmulationException("Unsupported multiply instruction 0x${raw.toUInt().toString(16)}")
}
