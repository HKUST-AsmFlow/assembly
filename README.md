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

### Syscalls
`svc #0` is a Linux syscall (ARM EABI convention): the syscall number goes in r7, arguments in r0-r2, and the result comes back in r0.
- [x] exit (r7 = 1), exit code taken from r0
- [x] read (r7 = 3), fd 0 only; blocks until console input or EOF
- [x] write (r7 = 4), fd 1 (stdout) and fd 2 (stderr) only

### AsmFlow services
`svc #N` with N != 0 is an AsmFlow service, similar to MARS syscalls: arguments go in r0-r3 and the result comes back in r0.
Numbers match MARS where MARS has the same service. Strings are null-terminated.

Console
- [x] 1 print_int: r0 = value
- [x] 4 print_string: r0 = string address
- [x] 5 read_int: reads one line, returns r0; a runtime error if the line is not an integer
- [x] 8 read_string: r0 = buffer, r1 = buffer size; like `fgets` (keeps the newline, adds a null byte)
- [x] 11 print_char: r0 = character
- [x] 12 read_char: returns r0, or -1 at the end of input

Time and random
- [x] 30 time_ms: returns milliseconds since 1970, low word in r0 and high word in r1
- [x] 32 sleep: r0 = milliseconds; Stop ends it early
- [x] 42 random_range: r0 = upper bound, returns a random number in [0, r0)

Screen (320×240, origin at the top left)
`image_load` resolves paths inside the project directory only. Handles, sprite ids and text slots are zero-based; `-1` means failure. `present` publishes a frame to the Screen tool window, which opens on the program's first `present`.
- [x] 110 image_load: r0 = path (PNG/JPG), returns a handle or -1; loading the same path again returns the same handle
- [x] 111 set_background: r0 = image handle, stretched to fill the screen
- [x] 112 sprite_create: returns a sprite id; the sprite is invisible until `sprite_set`
- [x] 113 sprite_move: r0 = id, r1 = x, r2 = y
- [x] 114 sprite_set: r0 = id, r1 = image handle, r2 = flags (bit 0 = flip horizontally, bit 1 = hidden)
- [x] 115 text_set: r0 = slot, r1 = x, r2 = y, r3 = string address
- [x] 116 present: draws the frame (background, then sprites, then text)

Input
The Screen tool window takes the keyboard on the program's first `present`. If you click elsewhere, click it again to give the keyboard back.
- [x] 120 key_down: r0 = key code, returns 1 if the key is held or was pressed since the last `present`, else 0

Key codes: letters and digits are their ASCII codes (`#'X'`), Enter = 10, Shift = 16, Space = 32, Left = 37, Up = 38, Right = 39, Down = 40.

Sound (stops when the program ends)
`sound_play` resolves paths like `image_load`. Playing a file again restarts it and returns the same handle. Each run is limited to 32 sound clips and 8 MiB per file.
- [x] 31 midi_note: r0 = pitch, r1 = duration in ms, r2 = instrument, r3 = volume (all but the duration are 0-127); returns immediately
- [x] 130 sound_play: r0 = WAV path, r1 = loop flag, r2 = volume (0-100), returns a handle or -1
- [x] 131 sound_stop: r0 = handle, returns 0, or -1 if the handle is unknown
