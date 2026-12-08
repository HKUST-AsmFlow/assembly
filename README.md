# AsmFlow: ARMv7 assembler and emulator


### Instructions currently supported by AsmFlow
### DP
- [x] ADC 
- [x] ADD
- [x] AND
- [x] SUB
- [x] MOV
- [x] MOVW / MOVT
- [x] MVN
- [x] CMP
- [x] EOR
- [x] ORR
- [x] BIC
- [x] RSB / SBC / RSC
- [x] CMN / TST / TEQ
- [x] LSL / LSR / ASR / ROR / RRX (aliases for MOV with a shift)

### Multiply / divide
- [x] MUL / MLA / MLS
- [x] UMULL / SMULL / UMLAL / SMLAL
- [x] SDIV / UDIV (divide by zero gives 0)

### Hints
- [x] NOP

### Branch
- [x] B
- [x] BL
- [x] BX
- [x] BLX (register)

### Memory
- [x] LDR
- [x] STR
- [x] Byte / Halfword / Signed versions
- [x] LDM
- [x] STM

### Misc.
- [x] SVC

### Psuedo
- [x] ADR
- [x] LDR
- [x] PUSH
- [x] POP

### Syscalls currently supported by emulator
Linux ARM EABI convention: syscall number in r7, arguments in r0-r2, result in r0 (the `SVC` immediate is ignored).
- [x] exit (r7 = 1), exit code taken from r0
- [x] read (r7 = 3), fd 0 only; blocks until console input or EOF
- [x] write (r7 = 4), fd 1 (stdout) and fd 2 (stderr) only
