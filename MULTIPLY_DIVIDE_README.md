# Phase 5 plan: multiply and divide

Plan for adding MUL, MLA, MLS, UMULL, SMULL, UMLAL, SMLAL, SDIV and UDIV to both the assembler and
the emulator. It expands Phase 5 of `INSTRUCTION_ROADMAP.md`.

Code paths are relative to `src/main/kotlin/io/github/asmflow/assembly/armv7/`. Spec references are
sections of `INSTRUCTIONS.md` (open by line number; only read the `Encoding A1` blocks).

## Why this set

AsmFlow is used like MARS, by students who have already learnt how a hardware multiplier and
divider work. The instruction set should let them use that knowledge directly, and show where ARM
differs from MIPS.

- **MUL** is the basic instruction. `muls` sets only N and Z, with no overflow trap. The low 32
  bits of the product are the same whether the inputs are signed or unsigned.
- **UMULL / SMULL** give the full 64-bit product (32 × 32 → 64 bits) in two registers the student
  chooses. They're ARM's version of MIPS `mult`/`multu` with HI/LO, and they're how you detect
  overflow on ARM: check whether the high word is just the sign of the low word.
- **MLA / MLS** cost little, since they use the same encoding family. MLS is how you get a
  remainder (see below).
- **UMLAL / SMLAL** come almost free once UMULL/SMULL work: they decode the same way and only add
  an accumulate.
- **SDIV / UDIV** are optional in ARMv7-A (present in ARMv7-R and ARMv7VE cores), but students
  expect a divide instruction, as MARS has one. Without them, even converting a number to decimal
  needs a division loop.

ARM divide semantics are kept exactly, not copied from MIPS, because the differences are worth
teaching:

| Case | Result |
|---|---|
| Division by zero | 0, no trap (`IntegerZeroDivideTrappingEnabled()` is treated as false) |
| `INT_MIN / -1` (SDIV) | `INT_MIN` |
| Rounding | Towards zero, so `-7 / 2 = -3` |
| Remainder | There's no remainder register. Compute it with `mls Rr, Rq, Rdivisor, Rdividend` (dividend − quotient × divisor) |

**Out of scope:** the DSP multiplies (SMULxy, SMLAxy, SMULW, SMMUL, SMUAD, …) and UMAAL. Results
appear in one step, with no cycle-level view of the multiplier or divider, as in MARS. No
register-view changes are needed: unlike MIPS HI/LO, every result goes to a normal register.

A good optional teaching example for later: restoring division written as a shift-subtract loop and
checked against `udiv`.

## Current state

- **Assembler:** none of these mnemonics has a `format` in `InstructionDatabase.xml`, so they default
  to `Psuedo`. Using `mul` gives "No psuedo-encoder implemented for mul". The `InstructionFormat.MULTIPLY`
  enum entry already exists but nothing uses it.
- **Emulator, multiplies:** bits 27:24 = `0000` with bits 7:4 = `1001` aren't caught by the
  memory check in `ARMv7Emulator.forward()` (that check needs bits 6:5 ≠ 0), so they fall through to
  the data-processing executor and **run as AND** (opcode `0000`).
- **Emulator, divides:** bits 27:25 = `011` go straight to `ARMv7MemoryExecutor`, so SDIV/UDIV would
  run as a register-offset load or store.
- **Mnemonic parsing:** already works. `partitionMnemonic` is database-driven, and its doc comment
  names `smlal`/`umlal` (ending in the condition `al`) as cases it handles. `mls` and `muls`/`mlas`
  resolve correctly because `supportsFlags` is false for `mls` and true for `mul`/`mla`. Still check
  them in the smoke test.

## Encodings and semantics

All are `cond` in bits 31:28. The destination is at **19:16**, not 15:12 as in data processing.

| Instruction | Syntax | Bits 27:0 | Operation | Spec |
|---|---|---|---|---|
| MUL | `mul{s} Rd, Rn{, Rm}` | `0000 000S Rd 0000 Rm 1001 Rn` | `Rd = (Rn * Rm)[31:0]` | A8.8.115 (L21350) |
| MLA | `mla{s} Rd, Rn, Rm, Ra` | `0000 001S Rd Ra Rm 1001 Rn` | `Rd = Rn * Rm + Ra` | A8.8.101 (L19008) |
| MLS | `mls Rd, Rn, Rm, Ra` | `0000 0110 Rd Ra Rm 1001 Rn` | `Rd = Ra - Rn * Rm` (no S) | A8.8.102 (L19201) |
| UMULL | `umull{s} RdLo, RdHi, Rn, Rm` | `0000 100S RdHi RdLo Rm 1001 Rn` | `RdHi:RdLo = UInt(Rn) * UInt(Rm)` | A8.8.258 (L48862) |
| UMLAL | `umlal{s} RdLo, RdHi, Rn, Rm` | `0000 101S RdHi RdLo Rm 1001 Rn` | `RdHi:RdLo += UInt(Rn) * UInt(Rm)` | A8.8.257 (L48671) |
| SMULL | `smull{s} RdLo, RdHi, Rn, Rm` | `0000 110S RdHi RdLo Rm 1001 Rn` | `RdHi:RdLo = SInt(Rn) * SInt(Rm)` | A8.8.190 (L35827) |
| SMLAL | `smlal{s} RdLo, RdHi, Rn, Rm` | `0000 111S RdHi RdLo Rm 1001 Rn` | `RdHi:RdLo += SInt(Rn) * SInt(Rm)` | A8.8.179 (L33713) |
| SDIV | `sdiv {Rd,} Rn, Rm` | `0111 0001 Rd 1111 Rm 0001 Rn` | `Rd = RoundTowardsZero(SInt(Rn) / SInt(Rm))` | A8.8.166 (L31377) |
| UDIV | `udiv {Rd,} Rn, Rm` | `0111 0011 Rd 1111 Rm 0001 Rn` | `Rd = UInt(Rn) / UInt(Rm)` | A8.8.249 (L47180) |

Notes:

- **Operand order differs from the bit order.** `mul Rd, Rn, Rm` puts Rn in bits 3:0 and Rm in 11:8.
  The long multiplies are written `RdLo, RdHi`, but RdHi is the one in bits 19:16.
- **Optional operands:** in `mul Rd, Rn`, Rm defaults to Rd (A8.8.115: "If omitted, `<Rd>` is
  used"). In `sdiv Rn, Rm` and `udiv Rn, Rm`, Rd defaults to Rn.
- **Flags (S = 1):** N and Z come from the result. C and V are unchanged (ARMv7). For the long forms,
  N = RdHi bit 31 and Z = (RdHi:RdLo == 0).
- **UNPREDICTABLE, rejected by the assembler and the emulator:**
  - Any operand is PC (all of them).
  - RdHi == RdLo (UMULL/UMLAL/SMULL/SMLAL).
  - The `ArchVersion() < 6 && d == n` rule doesn't apply to ARMv7, so `mul r0, r0, r1` is allowed.
- **Accumulate operands are read before any write**, so `umlal r0, r1, r0, r1` uses the old values.
- **Emulator arithmetic:** compute the long forms in `Long` and mask:
  - UMULL: `(Rn.toLong() and 0xFFFFFFFF) * (Rm.toLong() and 0xFFFFFFFF)`.
  - SMULL: `Rn.toLong() * Rm.toLong()`.
  - For UMULL the full 64-bit unsigned product can exceed `Long.MAX_VALUE`, but the low 64 bits of a
    two's-complement multiply are still correct, which is all we need.

## Changes

### 1. Instruction database
`src/main/resources/armv7/InstructionDatabase.xml`: add `format="Multiply"` to the nine entries
(`mul`, `mla`, `mls`, `umull`, `umlal`, `smull`, `smlal`, `sdiv`, `udiv`). No `opcode` attributes;
the encoder uses its own tables (see below), like `ARMv7MemoryAccessEncoder`.

### 2. Assembler: `assembler/encoder/ARMv7MultiplyEncoder.kt` (new)
An `object` like `ARMv7DataProcessingEncoder`, with one table and one encode function per
instruction shape, rather than one function with mode flags:

- `shortMultiplies = mapOf("mul" to 0b000, "mla" to 0b001, "mls" to 0b011)` (bits 23:21).
  `encodeMultiply` handles `mul` (2 or 3 operands). `encodeMultiplyAccumulate` handles `mla`/`mls`
  (4 operands).
- `longMultiplies = mapOf("umull" to 0b100, "umlal" to 0b101, "smull" to 0b110, "smlal" to 0b111)`.
  `encodeLongMultiply` takes 4 operands and checks RdHi ≠ RdLo.
- `divides = mapOf("sdiv" to 0b001, "udiv" to 0b011)` (bits 22:20). `encodeDivide` takes 2 or 3
  operands.
- A shared `registersOnly(instruction, operands, count)` helper. It checks the operand count, that
  every operand is a plain register (no shift, no `!`), and that none is PC. It returns the
  `ARMv7Register` list.
- Error messages in the existing style, e.g. "MLS expects 4 operands, received 3.", "UMULL RdHi
  and RdLo must be different registers (UNPREDICTABLE).", "PC cannot be used in MUL (UNPREDICTABLE)."

`assembler/ARMv7Assembler.kt` `getEncoderFromInstruction`: add `InstructionFormat.MULTIPLY -> ARMv7MultiplyEncoder`.

### 3. Emulator: decoding and routing
`emulator/decoder/ARMv7MultiplyDecoder.kt` (new): `decodeMultiply(raw)` and `decodeDivide(raw)`
return small data classes with the register numbers, S, and which operation it is. Both throw
`EmulationException` for PC operands, RdHi == RdLo, and the unallocated patterns in the multiply
space (bits 23:21 = `010`, which is UMAAL and out of scope, and `0110` with S = 1).

`emulator/ARMv7Emulator.kt` `forward()`: two new checks, each as a small named helper so the `when`
stays readable:

- `isMultiply(raw)`: bits 27:24 == `0000` and bits 7:4 == `1001`. Check it first in the `0b000`
  branch, before the BX check and the memory "ugly expression".
- `isDivide(raw)`: bits 27:25 == `011` and bit 4 == 1. Check it in the `0b011` branch before the
  memory executor. Real loads and stores in this space always have bit 4 = 0. If `isDivide` matches
  but bits 24:20 aren't `10001`/`10011`, throw "Unsupported media instruction" instead of running it
  as a load.

### 4. Emulator: `emulator/executor/ARMv7MultiplyExecutor.kt` (new)
`executeMultiply(raw)` and `executeDivide(raw)`, one `when` arm per operation, written straight
from the spec pseudocode. Flags are set through `registers.getCPSR()` the same way
`ARMv7DataProcessingExecutor.execLogical` does: N and Z only.

### 5. Roadmap and README
Mark Phase 5 done in `INSTRUCTION_ROADMAP.md` (same format as Phases 1–4), and tick the
instructions in the README checklist.

## Smoke test: `src/test/resources/armv7/multiply_smoke.arm`

Same style as `pseudo_smoke.arm`: each check adds 1 to r5, and the program exits with r5.
**Expected exit code: 6.**

```
.global main

@ Phase 5: MUL, UMULL, SMULL, UDIV, MLS.
@ Expected: exit code 6.
@ To check the assembler errors, change the `umull r2, r3, r0, r1` line to one of:
@   umull r2, r2, r0, r1   -> UMULL RdHi and RdLo must be different registers (UNPREDICTABLE).
@   mul pc, r0, r1         -> PC cannot be used in MUL (UNPREDICTABLE).
@   mls r3, r2, r1         -> MLS expects 4 operands, received 3.
main:
  mov r5, #0

  @ MUL keeps the low 32 bits
  mov r0, #7
  mov r1, #6
  mul r2, r0, r1            @ e0020190: r2 = 42
  cmp r2, #42
  addeq r5, r5, #1          @ check 1

  @ UMULL keeps all 64 bits: 0x10000 * 0x10000 = 0x1_00000000
  mov r0, #0x10000
  mov r1, #0x10000
  umull r2, r3, r0, r1      @ e0832190: r2 (lo) = 0, r3 (hi) = 1
  cmp r3, #1
  addeq r5, r5, #1          @ check 2: the high word holds the overflow

  @ SMULL sign-extends: -2 * 3 = -6, so the high word is all ones
  mvn r0, #1                @ r0 = -2
  mov r1, #3
  smull r2, r3, r0, r1      @ e0c32190: r2 = -6, r3 = -1
  cmn r3, #1
  addeq r5, r5, #1          @ check 3

  @ UDIV gives the quotient; MLS gives the remainder (47 = 9 * 5 + 2)
  mov r0, #47
  mov r1, #5
  udiv r2, r0, r1           @ e732f110: r2 = 9
  cmp r2, #9
  addeq r5, r5, #1          @ check 4
  mls r3, r2, r1, r0        @ e0630192: r3 = 47 - 9 * 5 = 2
  cmp r3, #2
  addeq r5, r5, #1          @ check 5

  @ Division by zero gives 0 on ARM; it does not trap
  mov r1, #0
  udiv r2, r0, r1
  cmp r2, #0
  addeq r5, r5, #1          @ check 6

  mov r0, r5
  mov r7, #1
  svc #0                    @ exit(6)
```

Recheck the encodings in the comments against the `Encoded … -> 0x…` debug output when
implementing.

## Verification

1. `./gradlew compileKotlin`.
2. Run `multiply_smoke.arm` and expect exit code 6. Swap in each error line and check the message.
   (Headless option: a temporary `BasePlatformTestCase` that assembles and emulates the file, deleted
   before committing.)
3. Re-run the earlier smoke tests to catch routing regressions, since the new checks sit in front of
   the BX, memory and data-processing paths:

   | File | Expected exit code |
   |---|---|
   | `pseudo_smoke.arm` | 4 |
   | `memory_byte_half_smoke.arm` | 9 |
   | `dp_arith_smoke.arm` | 10 |
   | `dp_smoke.arm` | 191 |
   | `branch_smoke.arm` | 143 |
   | `svc_smoke.arm` | 3 |
