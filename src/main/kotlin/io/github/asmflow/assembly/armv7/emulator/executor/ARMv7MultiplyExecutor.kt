package io.github.asmflow.assembly.armv7.emulator.executor

import io.github.asmflow.assembly.armv7.emulator.ARMv7RegisterState
import io.github.asmflow.assembly.armv7.emulator.decoder.ARMv7MultiplyDecoder
import io.github.asmflow.assembly.armv7.emulator.decoder.DecodedMultiply
import io.github.asmflow.assembly.armv7.emulator.decoder.MultiplyOperation

/**
 * Executes the multiplies and divides. With S set, the multiplies set N and Z only; C and V are
 * unchanged. Every operand is read before any result is written.
 */
class ARMv7MultiplyExecutor(private val registers: ARMv7RegisterState) {
    fun executeMultiply(raw: Int) {
        when (val decoded = ARMv7MultiplyDecoder.decodeMultiply(raw)) {
            is DecodedMultiply.Short -> executeShort(decoded)
            is DecodedMultiply.Long -> executeLong(decoded)
        }
    }

    /**
     * MUL, MLA and MLS keep only the low 32 bits of the result.
     *
     * No masking is needed: Kotlin `Int` arithmetic is 32-bit two's complement and wraps modulo
     * 2^32, exactly like the hardware, so `*`, `+` and `-` already drop everything above bit 31
     * (e.g. `0x10000 * 0x10000` is 0). This is also why there is no signed/unsigned MUL: the low
     * 32 bits of a product are the same either way. Use UMULL/SMULL to see the high bits.
     */
    private fun executeShort(inst: DecodedMultiply.Short) {
        // Wraps to the low 32 bits on its own (see above)
        val product = registers.get(inst.rn) * registers.get(inst.rm)
        val result = when (inst.operation) {
            MultiplyOperation.MUL -> product
            MultiplyOperation.MLA -> product + registers.get(inst.ra)
            MultiplyOperation.MLS -> registers.get(inst.ra) - product
            else -> error("${inst.operation} is not a 32-bit multiply")
        }

        registers.set(inst.rd, result)
        if (inst.setFlags) {
            val cpsr = registers.getCPSR()
            cpsr.N = result < 0
            cpsr.Z = result == 0
        }
    }

    /**
     * UMULL, UMLAL, SMULL and SMLAL compute the full 64-bit result in a `Long`, then split it
     * into RdHi (bits 63:32) and RdLo (bits 31:0).
     *
     * A 32 x 32 product always fits in 64 bits (the largest is (2^32 - 1)^2 = 0xFFFFFFFE_00000001),
     * but `Long` is signed, so a large unsigned product sets bit 63 and Kotlin shows it as negative.
     * That's fine: only the bits are used, never the `Long`'s value as a number.
     *
     * The accumulating forms can genuinely exceed 64 bits (product + a 64-bit accumulator). `Long`
     * addition wraps modulo 2^64, which matches the spec's `result<63:0>`: the carry out is lost.
     */
    private fun executeLong(inst: DecodedMultiply.Long) {
        val rn = registers.get(inst.rn)
        val rm = registers.get(inst.rm)

        // RdHi:RdLo as one 64-bit value. RdHi's sign extension from toLong() is pushed off the top
        // by `shl 32`, so it's harmless. RdLo must be zero-extended with unsigned(): sign-extended,
        // a set bit 31 would fill the top 32 bits with ones and the `or` would wipe out RdHi.
        val accumulator = (registers.get(inst.rdHi).toLong() shl 32) or unsigned(registers.get(inst.rdLo))

        // The only difference between the U and S forms is how the inputs are widened to 64 bits:
        // zero-extended (UInt) for UMULL/UMLAL, sign-extended (SInt) for SMULL/SMLAL. A signed
        // product never overflows a Long: the largest is (-2^31)^2 = 2^62.
        val result = when (inst.operation) {
            MultiplyOperation.UMULL -> unsigned(rn) * unsigned(rm)
            MultiplyOperation.UMLAL -> unsigned(rn) * unsigned(rm) + accumulator
            MultiplyOperation.SMULL -> rn.toLong() * rm.toLong()
            MultiplyOperation.SMLAL -> rn.toLong() * rm.toLong() + accumulator
            else -> error("${inst.operation} is not a 64-bit multiply")
        }

        // ushr (not shr) moves bits 63:32 down without caring about the sign; toInt() then keeps
        // the low 32 bits. For RdLo, toInt() alone keeps bits 31:0.
        val high = (result ushr 32).toInt()
        registers.set(inst.rdHi, high)
        registers.set(inst.rdLo, result.toInt())
        if (inst.setFlags) {
            val cpsr = registers.getCPSR()
            // N is bit 63 of the 64-bit result, i.e. bit 31 of RdHi
            cpsr.N = high < 0
            // Z checks the whole 64-bit result, not just one half
            cpsr.Z = result == 0L
        }
    }

    /**
     * SDIV and UDIV. Three cases differ from what you might expect:
     *
     * - Rounding: towards zero, so `-7 / 2` is -3 (not -4 as with floor). Kotlin's `/` on `Int`
     *   already truncates this way.
     * - Division by zero: ARM gives 0 and does not trap (we treat the spec's
     *   `IntegerZeroDivideTrappingEnabled()` as false). Kotlin would throw ArithmeticException, so
     *   this case is checked first, for both SDIV and UDIV.
     * - `INT_MIN / -1` (SDIV): the true answer is +2^31, one more than the largest Int (2^31 - 1).
     *   ARM keeps the low 32 bits, 0x80000000, which is INT_MIN again. The JVM defines this
     *   overflow the same way (the result is the dividend, with no exception), so plain `/` is
     *   already correct. (x86's IDIV would trap here, and in C it's undefined behaviour.)
     */
    fun executeDivide(raw: Int) {
        val inst = ARMv7MultiplyDecoder.decodeDivide(raw)
        val dividend = registers.get(inst.rn)
        val divisor = registers.get(inst.rm)

        val result = when {
            divisor == 0 -> 0
            inst.signed -> dividend / divisor
            else -> Integer.divideUnsigned(dividend, divisor)
        }
        registers.set(inst.rd, result)
    }

    /**
     * The spec's `UInt(x)`: reads a register's 32 bits as a number from 0 to 2^32 - 1.
     *
     * `toLong()` sign-extends (copies bit 31 into the top 32 bits); masking with 0xFFFFFFFF clears
     * those top bits, which zero-extends instead. For a register holding 0xFFFFFFFF:
     * - `toLong()`  -> 0xFFFFFFFF_FFFFFFFF = -1          (SInt)
     * - `unsigned()` -> 0x00000000_FFFFFFFF = 4294967295 (UInt)
     */
    private fun unsigned(value: Int): Long = value.toLong() and 0xFFFFFFFFL
}
