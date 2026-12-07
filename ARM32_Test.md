# ARM32 编译器测试题与答案

共 **30 题：10 道简单题、10 道中等题、10 道难题**。所有代码均为可独立汇编的 **ARM32 / ARMv7-A / A32 / GNU unified syntax**，不包含 ARM64 指令。题目同时提供完整测试程序和预期状态，可用于编译器、汇编器、链接器及执行器的回归测试。

## 使用约定

1. **每题单独构建、单独加载。** 每题都定义自己的 `test_entry` 和 `result`；不要把 30 段代码直接拼到同一源文件。每次运行恢复 `.data` 初值，并将 `.bss` 清零。
2. **运行环境：** 小端序，32 位寄存器，A32 状态。代码区可读可执行，数据和栈可读写；word 自然对齐到 4 字节，halfword 对齐到 2 字节。建议提供至少 16 KiB 可用栈。
3. **入口与结束：** 由测试框架调用无参数函数 `test_entry`，入口 SP 必须 8 字节对齐，LR 必须指向有效的 A32 返回位置。执行 `BX lr` 回到框架即结束；这些代码不是 Linux `_start` 程序，没有系统调用或标准库依赖。
4. **比较内容：** 检查返回的 `r0`、`result` 各 word 及每题列出的额外内存断言。所有题还应检查 SP、r4-r11 在 `test_entry` 返回后恢复。除明确列出的值外，不要求 r1-r3、r12、LR、NZCV 与调用前相同。
5. **地址与重定位：** `LDR rN, =label` 是装载地址的伪指令；`.word label` 存储需链接/加载器重定位的地址。答案用 `&label` 表示实际符号地址，不规定 `.text`、`.data` 的固定基址。不能把尚未链接的 `.o` 直接当作可运行映像。
6. **整数解释：** `result` 的 word 按 32 位位模式比较；十进制负数使用补码。一般加减乘只保留低 32 位，比较的有符号性按条件码确定。H09 的 64 位运算用两个 32 位 word 实现。
7. **语法范围：** 需支持 `.syntax unified`、`.arch armv7-a`、`.arm`、`.data`、`.text`、`.bss`、`.balign`、`.word`、`.hword`、`.byte`、`.asciz`、`.space`、`.global`、`.type` 和 ``。其中 `.type` 是符号元信息；教学汇编器可忽略其属性，但不能忽略分段、对齐、数据初始化、伪指令和重定位的语义。
8. **失败判定：** 汇编/链接失败、非法访存、未正常返回、无限循环、返回值或内存不匹配均为失败。不要只比较校验和；数组顺序、指针字段、哨兵和保存寄存器也要比较。

函数调用按 ARM 的 [AAPCS32 规范](https://github.com/ARM-software/abi-aa/blob/main/aapcs32/aapcs32.rst) 组织：前四个简单整数参数使用 r0-r3，其余参数通过栈传递；本套代码在每次 BL/BLX 时保持 SP 8 字节对齐。r9 不作为通用临时寄存器使用。

## 答案速查

`result` 一列按地址递增顺序列出 32 位 word；额外数组、字节和指针断言详见各题。

| 编号 | 测试主题 | 返回 r0 | result 的 word 位模式 |
|---|---|---|---|
| E01 | 全局变量相加 | `0x0000002A` | `[0x0000002A]` |
| E02 | 正、负立即数偏移 | `0x00000042` | `[0x00000042]` |
| E03 | 寄存器保存字节偏移 | `0x0000000C` | `[0x0000000C]` |
| E04 | 数组下标与移位寻址 | `0x0000001C` | `[0x0000001C]` |
| E05 | 前变址及基址回写 | `0x00000014` | `[0x00000014, 0x00000004]` |
| E06 | 后变址及基址回写 | `0x0000000A` | `[0x0000000A, 0x00000004]` |
| E07 | 字节的零扩展和符号扩展 | `0x00000080` | `[0x00000080, 0xFFFFFF80]` |
| E08 | 半字的零扩展和符号扩展 | `0x0000FFFE` | `[0x0000FFFE, 0xFFFFFFFE]` |
| E09 | 部分宽度写入与小端序 | `0xBBCCAA44` | `[0xBBCCAA44]` |
| E10 | 简单叶函数调用 | `0x0000000C` | `[0x0000000C]` |
| M01 | 混合正负数的数组求和 | `0x0000000A` | `[0x0000000A]` |
| M02 | 反向读取、正向写入 | `0x00000014` | `[0x00000014]` |
| M03 | 字符串复制与边界哨兵 | `0x00000006` | `[0x00000006]` |
| M04 | 混合宽度结构体数组 | `0x00000019` | `[0x00000019]` |
| M05 | 多寄存器块复制 | `0x0000001E` | `[0x0000001E, 0x00000010, 0x00000010]` |
| M06 | 进位与有符号溢出 | `0x80000000` | `[0x00000000, 0x00000005, 0x80000000, 0x0000000A]` |
| M07 | 同一位模式的两种比较 | `0x00000000` | `[0x00000003, 0x00000003, 0x00000000]` |
| M08 | 数组处理中的嵌套调用 | `0x0000000F` | `[0x0000000F]` |
| M09 | 第五个参数通过栈传递 | `0x0000000F` | `[0x0000000F, 0x00000055]` |
| M10 | 数据段指针表与二级间接访问 | `0x00000014` | `[0x00000014]` |
| H01 | 递归阶乘和多组输入 | `0x00009DFA` | `[0x00009DFA]` |
| H02 | 双递归 Fibonacci | `0x00000040` | `[0x00000040]` |
| H03 | 六参数、局部栈帧与嵌套调用 | `0x0000005B` | `[0x0000005B]` |
| H04 | 数据段函数指针表 | `0xFFFFFFFD` | `[0xFFFFFFFD]` |
| H05 | 矩阵乘法与 BSS 输出区 | `0x0000019F` | `[0x0000019F]` |
| H06 | 重叠区域的 memmove | `0x00000048` | `[0x00000048]` |
| H07 | 有符号插入排序 | `0x00000050` | `[0x00000050]` |
| H08 | 静态链表的原地反转 | `0x0000000D` | `[0x0000000D, 0x00000003]` |
| H09 | 64 位整数的多字加减 | `0x00000001` | `[0x00000000, 0x00000002, 0x00000000, 0x00000000, 0x00000000, 0x00000001, 0xFFFFFFFF, 0x00000001, 0x00000001]` |
| H10 | 调用约定和栈完整性综合检查 | `0x000003FF` | `[0x00000045, 0x000003FF]` |

## 简单题：10 题

### E01｜全局变量相加

**测试点：** 数据段、标签地址、间接寻址。

**题目：** 读取 a 和 b，相加后写入 result，并通过 r0 返回。

**测试程序：**

```asm
.syntax unified
.arch armv7-a
.arm

.data
.balign 4
a: .word 17
b: .word 25
.global result
result: .word 0

.text
.balign 4
.global test_entry
.type test_entry, %function
test_entry:
LDR r1, =a
LDR r0, [r1]
LDR r1, =b
LDR r2, [r1]
ADD r0, r0, r2
LDR r1, =result
STR r0, [r1]
BX lr
```

**答案与校验：**

17 + 25 = 42。LDR r1, =a 取得地址，随后 LDR r0, [r1] 才读取变量值。

- 返回 `r0 = 0x0000002A`。
- 内存 `result = [0x0000002A]`。

### E02｜正、负立即数偏移

**测试点：** 基址加立即数、不回写基址。

**题目：** 让基址指向数组第三个元素，分别读取前后一个元素并相加。

**测试程序：**

```asm
.syntax unified
.arch armv7-a
.arm

.data
.balign 4
values: .word 11, 22, 33, 44
.global result
result: .word 0

.text
.balign 4
.global test_entry
.type test_entry, %function
test_entry:
LDR r1, =values
ADD r1, r1, #8
LDR r0, [r1, #-4]
LDR r2, [r1, #4]
ADD r0, r0, r2
LDR r3, =result
STR r0, [r3]
BX lr

```

**答案与校验：**

读取 values[1] = 22 和 values[3] = 44，结果为 66。返回时 r1 = &values + 8，两个 LDR 均不改变基址。

- 返回 `r0 = 0x00000042`。
- 内存 `result = [0x00000042]`。

### E03｜寄存器保存字节偏移

**测试点：** 寄存器偏移寻址。

**题目：** 从数据段读取字节偏移 12，再访问 values 中对应的 word。

**测试程序：**

```asm
.syntax unified
.arch armv7-a
.arm

.data
.balign 4
values: .word 3, 6, 9, 12, 15
byte_offset: .word 12
.global result
result: .word 0

.text
.balign 4
.global test_entry
.type test_entry, %function
test_entry:
LDR r1, =values
LDR r2, =byte_offset
LDR r2, [r2]
LDR r0, [r1, r2]
LDR r3, =result
STR r0, [r3]
BX lr

```

**答案与校验：**

字节偏移 12 对应下标 3，读取 12。偏移不会被指令自动乘以 4。

- 返回 `r0 = 0x0000000C`。
- 内存 `result = [0x0000000C]`。

### E04｜数组下标与移位寻址

**测试点：** 寄存器偏移、LSL #2。

**题目：** 从数据段读取元素下标 3，用缩放寻址访问 32 位数组。

**测试程序：**

```asm
.syntax unified
.arch armv7-a
.arm

.data
.balign 4
values: .word 7, 14, 21, 28, 35
index: .word 3
.global result
result: .word 0

.text
.balign 4
.global test_entry
.type test_entry, %function
test_entry:
LDR r1, =values
LDR r2, =index
LDR r2, [r2]
LDR r0, [r1, r2, LSL #2]
LDR r3, =result
STR r0, [r3]
BX lr

```

**答案与校验：**

有效地址为 &values + 3 × 4，结果为 28。r1 和 r2 均不发生回写。

- 返回 `r0 = 0x0000001C`。
- 内存 `result = [0x0000001C]`。

### E05｜前变址及基址回写

**测试点：** LDR [Rn, #imm]!。

**题目：** 前变址读取第二个元素；将读取值和基址移动的字节数分别写入 result[0..1]。

**测试程序：**

```asm
.syntax unified
.arch armv7-a
.arm

.data
.balign 4
values: .word 10, 20, 30
.global result
result: .word 0, 0

.text
.balign 4
.global test_entry
.type test_entry, %function
test_entry:
LDR r1, =values
MOV r2, r1
LDR r0, [r1, #4]!
SUB r2, r1, r2
LDR r3, =result
STR r0, [r3]
STR r2, [r3, #4]
BX lr

```

**答案与校验：**

先把访问地址加 4，再读取 20，并把新地址写回 r1。result = [20, 4]。

- 返回 `r0 = 0x00000014`。
- 内存 `result = [0x00000014, 0x00000004]`。

### E06｜后变址及基址回写

**测试点：** LDR [Rn], #imm。

**题目：** 后变址读取第一个元素；将读取值和基址移动的字节数分别写入 result[0..1]。

**测试程序：**

```asm
.syntax unified
.arch armv7-a
.arm

.data
.balign 4
values: .word 10, 20, 30
.global result
result: .word 0, 0

.text
.balign 4
.global test_entry
.type test_entry, %function
test_entry:
LDR r1, =values
MOV r2, r1
LDR r0, [r1], #4
SUB r2, r1, r2
LDR r3, =result
STR r0, [r3]
STR r2, [r3, #4]
BX lr

```

**答案与校验：**

先在旧地址读取 10，再将 r1 加 4。result = [10, 4]。与 E05 的最终基址相同，但读取值不同。

- 返回 `r0 = 0x0000000A`。
- 内存 `result = [0x0000000A, 0x00000004]`。

### E07｜字节的零扩展和符号扩展

**测试点：** LDRB、LDRSB。

**题目：** 把字节 0x80 分别按无符号、有符号方式装载并保存。

**测试程序：**

```asm
.syntax unified
.arch armv7-a
.arm

.data
.balign 4
bytes: .byte 0x80, 0x7F, 0xFF, 0
.balign 4
.global result
result: .word 0, 0

.text
.balign 4
.global test_entry
.type test_entry, %function
test_entry:
LDR r1, =bytes
LDRB r0, [r1]
LDRSB r2, [r1]
LDR r3, =result
STR r0, [r3]
STR r2, [r3, #4]
BX lr

```

**答案与校验：**

result = [0x00000080, 0xFFFFFF80]，分别表示 128 和 -128；r0 返回无符号装载结果 128。

- 返回 `r0 = 0x00000080`。
- 内存 `result = [0x00000080, 0xFFFFFF80]`。

### E08｜半字的零扩展和符号扩展

**测试点：** LDRH、LDRSH、半字对齐。

**题目：** 从偏移 2 读取 0xFFFE，分别保存零扩展和符号扩展结果。

**测试程序：**

```asm
.syntax unified
.arch armv7-a
.arm

.data
.balign 4
halves: .hword 0x1234, 0xFFFE
.balign 4
.global result
result: .word 0, 0

.text
.balign 4
.global test_entry
.type test_entry, %function
test_entry:
LDR r1, =halves
LDRH r0, [r1, #2]
LDRSH r2, [r1, #2]
LDR r3, =result
STR r0, [r3]
STR r2, [r3, #4]
BX lr

```

**答案与校验：**

result = [0x0000FFFE, 0xFFFFFFFE]，分别表示 65534 和 -2。r0 返回 65534。

- 返回 `r0 = 0x0000FFFE`。
- 内存 `result = [0x0000FFFE, 0xFFFFFFFE]`。

### E09｜部分宽度写入与小端序

**测试点：** STRB、STRH、MOVW。

**题目：** 修改一个 word 的第二个字节和高半字，检查未被覆盖的字节。

**测试程序：**

```asm
.syntax unified
.arch armv7-a
.arm

.data
.balign 4
target: .word 0x11223344
.global result
result: .word 0

.text
.balign 4
.global test_entry
.type test_entry, %function
test_entry:
LDR r1, =target
MOV r2, #0xAA
STRB r2, [r1, #1]
MOVW r2, #0xBBCC
STRH r2, [r1, #2]
LDR r0, [r1]
LDR r3, =result
STR r0, [r3]
BX lr

```

**答案与校验：**

target 的地址递增字节最终为 [0x44, 0xAA, 0xCC, 0xBB]，即 word 0xBBCCAA44。STRB/STRH 不得覆盖整个 word。

- 返回 `r0 = 0xBBCCAA44`。
- 内存 `result = [0xBBCCAA44]`。
- 额外断言：target = 0xBBCCAA44。

### E10｜简单叶函数调用

**测试点：** BL、BX LR、有符号条件执行。

**题目：** 从数据段读取 -7 和 12，调用 max_signed 返回较大值。

**测试程序：**

```asm
.syntax unified
.arch armv7-a
.arm

.data
.balign 4
args: .word -7, 12
.global result
result: .word 0

.text
.balign 4
.global test_entry
.type test_entry, %function
test_entry:
PUSH {r4, lr}
LDR r2, =args
LDR r0, [r2]
LDR r1, [r2, #4]
BL max_signed
LDR r2, =result
STR r0, [r2]
POP {r4, lr}
BX lr

.type max_signed, %function
max_signed:
CMP r0, r1
MOVLT r0, r1
BX lr

```

**答案与校验：**

有符号最大值为 12。test_entry 保存自身 LR；max_signed 为叶函数，无需再次保存 LR。

- 返回 `r0 = 0x0000000C`。
- 内存 `result = [0x0000000C]`。

## 中等题：10 题

### M01｜混合正负数的数组求和

**测试点：** 后变址、循环、零长度分支。

**题目：** 读取 length 和数组，对全部元素求和。循环必须先检查长度，再读取内存。

**测试程序：**

```asm
.syntax unified
.arch armv7-a
.arm

.data
.balign 4
values: .word 3, -2, 5, 8, -4
length: .word 5
.global result
result: .word 0

.text
.balign 4
.global test_entry
.type test_entry, %function
test_entry:
LDR r1, =values
LDR r2, =length
LDR r2, [r2]
MOV r0, #0
sum_loop:
CMP r2, #0
BEQ sum_done
LDR r3, [r1], #4
ADD r0, r0, r3
SUB r2, r2, #1
B sum_loop
sum_done:
LDR r3, =result
STR r0, [r3]
BX lr

```

**答案与校验：**

3 - 2 + 5 + 8 - 4 = 10。主测试 result = [10]；单独把 length 改为 0 后，返回 0 且不读取 values。

- 返回 `r0 = 0x0000000A`。
- 内存 `result = [0x0000000A]`。

### M02｜反向读取、正向写入

**测试点：** 负偏移前变址、正偏移后变址。

**题目：** 把 source 的四个元素逆序复制到 destination，同时返回元素和。

**测试程序：**

```asm
.syntax unified
.arch armv7-a
.arm

.data
.balign 4
source: .word 2, 4, 6, 8
destination: .word 0, 0, 0, 0
.global result
result: .word 0

.text
.balign 4
.global test_entry
.type test_entry, %function
test_entry:
PUSH {r4, lr}
LDR r1, =source
ADD r1, r1, #16
LDR r2, =destination
MOV r3, #4
MOV r0, #0
reverse_loop:
LDR r4, [r1, #-4]!
STR r4, [r2], #4
ADD r0, r0, r4
SUBS r3, r3, #1
BNE reverse_loop
LDR r3, =result
STR r0, [r3]
POP {r4, lr}
BX lr

```

**答案与校验：**

destination = [8, 6, 4, 2]，返回 20。source 保持 [2, 4, 6, 8]。

- 返回 `r0 = 0x00000014`。
- 内存 `result = [0x00000014]`。
- 额外断言：destination 四个 word 为 [8, 6, 4, 2]；source 不变。

### M03｜字符串复制与边界哨兵

**测试点：** 数据段字符串、字节后变址、零终止。

**题目：** 复制包括结尾零字节的字符串，返回不包含结尾零的长度，且不得修改 guard。

**测试程序：**

```asm
.syntax unified
.arch armv7-a
.arm

.data
.balign 4
source: .asciz "Arm32!"
destination: .space 7, 0xCC
guard: .byte 0xA5
.balign 4
.global result
result: .word 0

.text
.balign 4
.global test_entry
.type test_entry, %function
test_entry:
LDR r1, =source
LDR r2, =destination
MOV r0, #0
copy_loop:
LDRB r3, [r1], #1
STRB r3, [r2], #1
CMP r3, #0
BEQ copy_done
ADD r0, r0, #1
B copy_loop
copy_done:
LDR r3, =result
STR r0, [r3]
BX lr

```

**答案与校验：**

返回 6；destination 的七个字节为 [65, 114, 109, 51, 50, 33, 0]。guard 仍为 0xA5。

- 返回 `r0 = 0x00000006`。
- 内存 `result = [0x00000006]`。
- 额外断言：destination = ASCII "Arm32!" 后接 0；guard = 0xA5。

### M04｜混合宽度结构体数组

**测试点：** 12 字节步长、LDRSH、LDRB、字段偏移。

**题目：** 每条记录为 id:u32、score:i16、active:u8、pad:u8、weight:u32。只累计 active 非零记录的 score × weight。

**测试程序：**

```asm
.syntax unified
.arch armv7-a
.arm

.data
.balign 4
records:
.word 1
.hword -3
.byte 1, 0
.word 5
.word 2
.hword 9
.byte 0, 0
.word 7
.word 3
.hword 4
.byte 1, 0
.word 10
.global result
result: .word 0

.text
.balign 4
.global test_entry
.type test_entry, %function
test_entry:
PUSH {r4, lr}
LDR r1, =records
MOV r2, #3
MOV r0, #0
record_loop:
LDRB r3, [r1, #6]
CMP r3, #0
BEQ record_next
LDRSH r3, [r1, #4]
LDR r4, [r1, #8]
MLA r0, r3, r4, r0
record_next:
ADD r1, r1, #12
SUBS r2, r2, #1
BNE record_loop
LDR r1, =result
STR r0, [r1]
POP {r4, lr}
BX lr

```

**答案与校验：**

字段偏移依次为 0、4、6、7、8，记录总长 12。结果为 (-3) × 5 + 4 × 10 = 25；第二条记录必须跳过。

- 返回 `r0 = 0x00000019`。
- 内存 `result = [0x00000019]`。

### M05｜多寄存器块复制

**测试点：** LDMIA、STMIA、回写和寄存器顺序。

**题目：** 一次装载四个 word，再一次存储到目标；记录和、源指针增量和目标指针增量。

**测试程序：**

```asm
.syntax unified
.arch armv7-a
.arm

.data
.balign 4
source: .word 9, 8, 7, 6
destination: .word 0, 0, 0, 0
.global result
result: .word 0, 0, 0

.text
.balign 4
.global test_entry
.type test_entry, %function
test_entry:
PUSH {r4-r8, lr}
LDR r1, =source
LDR r2, =destination
MOV r3, r1
MOV r8, r2
LDMIA r1!, {r4-r7}
STMIA r2!, {r4-r7}
ADD r0, r4, r5
ADD r0, r0, r6
ADD r0, r0, r7
SUB r1, r1, r3
SUB r2, r2, r8
LDR r3, =result
STR r0, [r3]
STR r1, [r3, #4]
STR r2, [r3, #8]
POP {r4-r8, lr}
BX lr

```

**答案与校验：**

destination = [9, 8, 7, 6]，result = [30, 16, 16]。低编号寄存器对应低地址，基址不在回写寄存器列表中。

- 返回 `r0 = 0x0000001E`。
- 内存 `result = [0x0000001E, 0x00000010, 0x00000010]`。
- 额外断言：destination = [9, 8, 7, 6]。

### M06｜进位与有符号溢出

**测试点：** ADDS、条件执行、无 S 指令保持标志。

**题目：** 计算两组加法。每组保存结果和标志掩码：bit0=C，bit1=V，bit2=Z，bit3=N。

**测试程序：**

```asm
.syntax unified
.arch armv7-a
.arm

.data
.balign 4
pairs: .word 0xFFFFFFFF, 1, 0x7FFFFFFF, 1
.global result
result: .word 0, 0, 0, 0

.text
.balign 4
.global test_entry
.type test_entry, %function
test_entry:
LDR r1, =pairs
LDR r12, =result
LDR r0, [r1]
LDR r2, [r1, #4]
ADDS r0, r0, r2
MOV r3, #0
ORRCS r3, r3, #1
ORRVS r3, r3, #2
ORREQ r3, r3, #4
ORRMI r3, r3, #8
STR r0, [r12]
STR r3, [r12, #4]
LDR r0, [r1, #8]
LDR r2, [r1, #12]
ADDS r0, r0, r2
MOV r3, #0
ORRCS r3, r3, #1
ORRVS r3, r3, #2
ORREQ r3, r3, #4
ORRMI r3, r3, #8
STR r0, [r12, #8]
STR r3, [r12, #12]
BX lr

```

**答案与校验：**

第一组结果 0，NZCV=0110，掩码 5；第二组结果 0x80000000，NZCV=1001，掩码 10。中间的 MOV/ORR 没有 S，必须保留 ADDS 的标志。

- 返回 `r0 = 0x80000000`。
- 内存 `result = [0x00000000, 0x00000005, 0x80000000, 0x0000000A]`。

### M07｜同一位模式的两种比较

**测试点：** CMP、LT、HI、有符号和无符号分支条件。

**题目：** 逐组比较 a 与 b；若 signed(a)<signed(b) 则置 bit0，若 unsigned(a)>unsigned(b) 则置 bit1。

**测试程序：**

```asm
.syntax unified
.arch armv7-a
.arm

.data
.balign 4
pairs: .word 0xFFFFFFFF, 1, 0x80000000, 0x7FFFFFFF, 5, 5
.global result
result: .word 0, 0, 0

.text
.balign 4
.global test_entry
.type test_entry, %function
test_entry:
PUSH {r4, lr}
LDR r1, =pairs
LDR r2, =result
MOV r4, #3
compare_loop:
LDR r3, [r1], #4
LDR r12, [r1], #4
CMP r3, r12
MOV r0, #0
ORRLT r0, r0, #1
ORRHI r0, r0, #2
STR r0, [r2], #4
SUBS r4, r4, #1
BNE compare_loop
POP {r4, lr}
BX lr

```

**答案与校验：**

前两组均满足两个条件，第三组相等：result = [3, 3, 0]。r0 返回最后一组结果 0。

- 返回 `r0 = 0x00000000`。
- 内存 `result = [0x00000003, 0x00000003, 0x00000000]`。

### M08｜数组处理中的嵌套调用

**测试点：** 非叶函数保存 LR、callee-saved、caller-saved。

**题目：** 对数组逐个计算 transform(x)=twice(x)+3，保存转换后的数组并返回其和。twice 会覆盖多个临时寄存器。

**测试程序：**

```asm
.syntax unified
.arch armv7-a
.arm

.data
.balign 4
values: .word 1, 4, -2
destination: .word 0, 0, 0
.global result
result: .word 0

.text
.balign 4
.global test_entry
.type test_entry, %function
test_entry:
PUSH {r4-r8, lr}
LDR r4, =values
LDR r5, =destination
MOV r6, #3
MOV r7, #0
map_loop:
LDR r0, [r4], #4
BL transform
STR r0, [r5], #4
ADD r7, r7, r0
SUBS r6, r6, #1
BNE map_loop
MOV r0, r7
LDR r1, =result
STR r0, [r1]
POP {r4-r8, lr}
BX lr

.type transform, %function
transform:
PUSH {r4, lr}
MOV r4, #3
BL twice
ADD r0, r0, r4
POP {r4, lr}
BX lr

.type twice, %function
twice:
ADD r0, r0, r0
MOV r1, #101
MOV r2, #102
MOV r3, #103
MOV r12, #104
BX lr

```

**答案与校验：**

destination = [5, 11, 0xFFFFFFFF]，最后一个 word 表示 -1，总和为 15。循环指针、计数和累加值不能依赖 r1-r3、r12 跨调用保持。

- 返回 `r0 = 0x0000000F`。
- 内存 `result = [0x0000000F]`。
- 额外断言：destination = [5, 11, 0xFFFFFFFF]。

### M09｜第五个参数通过栈传递

**测试点：** AAPCS32、栈参数、8 字节对齐。

**题目：** 调用 add5(1,2,3,4,5)。在额外栈槽写入哨兵 0x55，并在调用后检查其值。

**测试程序：**

```asm
.syntax unified
.arch armv7-a
.arm

.data
.balign 4
args: .word 1, 2, 3, 4, 5
.global result
result: .word 0, 0

.text
.balign 4
.global test_entry
.type test_entry, %function
test_entry:
PUSH {r4, lr}
SUB sp, sp, #8
LDR r12, =args
LDR r4, [r12, #16]
STR r4, [sp]
MOV r4, #0x55
STR r4, [sp, #4]
LDMIA r12, {r0-r3}
BL add5
LDR r1, =result
STR r0, [r1]
LDR r2, [sp, #4]
STR r2, [r1, #4]
ADD sp, sp, #8
POP {r4, lr}
BX lr

.type add5, %function
add5:
LDR r12, [sp]
ADD r0, r0, r1
ADD r0, r0, r2
ADD r0, r0, r3
ADD r0, r0, r12
BX lr

```

**答案与校验：**

result = [15, 85]。add5 入口的 [sp] 是第五个参数；额外的 4 字节槽用于保持调用时 SP 的 8 字节对齐，哨兵不可改变。

- 返回 `r0 = 0x0000000F`。
- 内存 `result = [0x0000000F, 0x00000055]`。

### M10｜数据段指针表与二级间接访问

**测试点：** .word label 重定位、缩放寻址、指针解引用。

**题目：** 根据指针表读取三个独立变量并求和。指针表中的元素是地址，不是变量值。

**测试程序：**

```asm
.syntax unified
.arch armv7-a
.arm

.data
.balign 4
a: .word -5
b: .word 17
c: .word 8
pointers: .word a, b, c
.global result
result: .word 0

.text
.balign 4
.global test_entry
.type test_entry, %function
test_entry:
LDR r1, =pointers
MOV r2, #0
MOV r0, #0
pointer_loop:
LDR r3, [r1, r2, LSL #2]
LDR r3, [r3]
ADD r0, r0, r3
ADD r2, r2, #1
CMP r2, #3
BLO pointer_loop
LDR r1, =result
STR r0, [r1]
BX lr

```

**答案与校验：**

-5 + 17 + 8 = 20。链接后 pointers 必须依次保存 a、b、c 的地址；不能把重定位项当成常量 0。

- 返回 `r0 = 0x00000014`。
- 内存 `result = [0x00000014]`。

## 难题：10 题

### H01｜递归阶乘和多组输入

**测试点：** 递归、每层栈帧、跨调用保存参数。

**题目：** 对输入 [0,1,5,8] 分别调用递归 fact，保存四个答案并返回它们的和。

**测试程序：**

```asm
.syntax unified
.arch armv7-a
.arm

.data
.balign 4
inputs: .word 0, 1, 5, 8
factorials: .word 0, 0, 0, 0
.global result
result: .word 0

.text
.balign 4
.global test_entry
.type test_entry, %function
test_entry:
PUSH {r4-r8, lr}
LDR r4, =inputs
LDR r5, =factorials
MOV r6, #4
MOV r7, #0
factorial_loop:
LDR r0, [r4], #4
BL fact
STR r0, [r5], #4
ADD r7, r7, r0
SUBS r6, r6, #1
BNE factorial_loop
MOV r0, r7
LDR r1, =result
STR r0, [r1]
POP {r4-r8, lr}
BX lr

.type fact, %function
fact:
CMP r0, #1
MOVLS r0, #1
BXLS lr
PUSH {r4, lr}
MOV r4, r0
SUB r0, r0, #1
BL fact
MUL r0, r0, r4
POP {r4, lr}
BX lr

```

**答案与校验：**

factorials = [1, 1, 120, 40320]，总和为 40442。每层都必须保存自己的 n 和返回地址。输入限定为非负且结果可表示的整数。

- 返回 `r0 = 0x00009DFA`。
- 内存 `result = [0x00009DFA]`。
- 额外断言：factorials = [1, 1, 120, 40320]。

### H02｜双递归 Fibonacci

**测试点：** 双调用、保存第一项结果、递归基例。

**题目：** 用 F(0)=0、F(1)=1、F(n)=F(n-1)+F(n-2) 计算 [0,1,6,10]，保存结果并返回其和。

**测试程序：**

```asm
.syntax unified
.arch armv7-a
.arm

.data
.balign 4
inputs: .word 0, 1, 6, 10
fibonacci: .word 0, 0, 0, 0
.global result
result: .word 0

.text
.balign 4
.global test_entry
.type test_entry, %function
test_entry:
PUSH {r4-r8, lr}
LDR r4, =inputs
LDR r5, =fibonacci
MOV r6, #4
MOV r7, #0
fibonacci_loop:
LDR r0, [r4], #4
BL fib
STR r0, [r5], #4
ADD r7, r7, r0
SUBS r6, r6, #1
BNE fibonacci_loop
MOV r0, r7
LDR r1, =result
STR r0, [r1]
POP {r4-r8, lr}
BX lr

.type fib, %function
fib:
CMP r0, #1
BXLS lr
PUSH {r4-r6, lr}
MOV r4, r0
SUB r0, r4, #1
BL fib
MOV r5, r0
SUB r0, r4, #2
BL fib
ADD r0, r0, r5
POP {r4-r6, lr}
BX lr

```

**答案与校验：**

fibonacci = [0, 1, 8, 55]，总和为 64。第二次递归不能破坏第一项结果或原始 n。

- 返回 `r0 = 0x00000040`。
- 内存 `result = [0x00000040]`。
- 额外断言：fibonacci = [0, 1, 8, 55]。

### H03｜六参数、局部栈帧与嵌套调用

**测试点：** 栈参数重定位、STMIA SP、缩放栈访问。

**题目：** 计算 a+2b+3c+4d+5e+6f，输入为 [1,2,3,4,5,6]。被调函数先保存寄存器，再分配局部变量，并调用乘法 helper。

**测试程序：**

```asm
.syntax unified
.arch armv7-a
.arm

.data
.balign 4
args: .word 1, 2, 3, 4, 5, 6
.global result
result: .word 0

.text
.balign 4
.global test_entry
.type test_entry, %function
test_entry:
PUSH {r4, lr}
SUB sp, sp, #8
LDR r12, =args
LDR r4, [r12, #16]
STR r4, [sp]
LDR r4, [r12, #20]
STR r4, [sp, #4]
LDMIA r12, {r0-r3}
BL weighted6
ADD sp, sp, #8
LDR r1, =result
STR r0, [r1]
POP {r4, lr}
BX lr

.type weighted6, %function
weighted6:
PUSH {r4-r8, lr}
SUB sp, sp, #16
STMIA sp, {r0-r3}
MOV r4, #0
MOV r5, #0
weighted_loop:
CMP r5, #4
BHS weighted_stack_arg
LDR r0, [sp, r5, LSL #2]
B weighted_call
weighted_stack_arg:
ADD r6, sp, #40
SUB r7, r5, #4
LDR r0, [r6, r7, LSL #2]
weighted_call:
ADD r1, r5, #1
BL multiply
ADD r4, r4, r0
ADD r5, r5, #1
CMP r5, #6
BLO weighted_loop
MOV r0, r4
ADD sp, sp, #16
POP {r4-r8, lr}
BX lr

.type multiply, %function
multiply:
MUL r0, r0, r1
BX lr

```

**答案与校验：**

结果为 1+4+9+16+25+36=91。weighted6 保存 24 字节寄存器并分配 16 字节局部空间，因此第五、六个参数分别位于当前 [sp,#40]、[sp,#44]。

- 返回 `r0 = 0x0000005B`。
- 内存 `result = [0x0000005B]`。

### H04｜数据段函数指针表

**测试点：** 函数地址重定位、BLX Rm、间接调用。

**题目：** 按 operations=[0,1,2] 从表中选择 inc、double_value、negate，处理 inputs=[7,-3,5]，保存结果并求和。

**测试程序：**

```asm
.syntax unified
.arch armv7-a
.arm

.data
.balign 4
inputs: .word 7, -3, 5
operations: .word 0, 1, 2
functions: .word inc, double_value, negate
outputs: .word 0, 0, 0
.global result
result: .word 0

.text
.balign 4
.global test_entry
.type test_entry, %function
test_entry:
PUSH {r4-r8, lr}
LDR r4, =inputs
LDR r5, =operations
LDR r6, =outputs
MOV r7, #3
MOV r8, #0
dispatch_loop:
LDR r0, [r4], #4
LDR r1, [r5], #4
LDR r2, =functions
LDR r3, [r2, r1, LSL #2]
BLX r3
STR r0, [r6], #4
ADD r8, r8, r0
SUBS r7, r7, #1
BNE dispatch_loop
MOV r0, r8
LDR r1, =result
STR r0, [r1]
POP {r4-r8, lr}
BX lr

.type inc, %function
inc:
ADD r0, r0, #1
BX lr
.type double_value, %function
double_value:
ADD r0, r0, r0
BX lr
.type negate, %function
negate:
RSB r0, r0, #0
BX lr

```

**答案与校验：**

outputs = [8, 0xFFFFFFFA, 0xFFFFFFFB]，即 [8,-6,-5]；总和为 -3。表内都是 A32 函数地址，最低位应为 0，不人为设置 Thumb 状态位。

- 返回 `r0 = 0xFFFFFFFD`。
- 内存 `result = [0xFFFFFFFD]`。
- 额外断言：outputs = [8, 0xFFFFFFFA, 0xFFFFFFFB]。

### H05｜矩阵乘法与 BSS 输出区

**测试点：** 二维数组地址计算、MLA、BSS 初始清零。

**题目：** 计算行优先存储的 A(2×3) × B(3×2)，写入 .bss 中的 C(2×2)。以 C 的初始零值开始累加，并返回四个元素之和。

**测试程序：**

```asm
.syntax unified
.arch armv7-a
.arm

.data
.balign 4
matrix_a: .word 1, 2, 3, 4, 5, 6
matrix_b: .word 7, 8, 9, 10, 11, 12
.global result
result: .word 0
.bss
.balign 4
matrix_c: .space 16

.text
.balign 4
.global test_entry
.type test_entry, %function
test_entry:
PUSH {r4-r8, r10-r11, lr}
LDR r4, =matrix_a
LDR r5, =matrix_b
LDR r6, =matrix_c
MOV r7, #0
MOV r2, #0
row_loop:
MOV r8, #0
column_loop:
ADD r0, r8, r7, LSL #1
LDR r10, [r6, r0, LSL #2]
MOV r3, #0
product_loop:
ADD r0, r7, r7, LSL #1
ADD r0, r0, r3
LDR r11, [r4, r0, LSL #2]
ADD r1, r8, r3, LSL #1
LDR r12, [r5, r1, LSL #2]
MLA r10, r11, r12, r10
ADD r3, r3, #1
CMP r3, #3
BLO product_loop
ADD r0, r8, r7, LSL #1
STR r10, [r6, r0, LSL #2]
ADD r2, r2, r10
ADD r8, r8, #1
CMP r8, #2
BLO column_loop
ADD r7, r7, #1
CMP r7, #2
BLO row_loop
MOV r0, r2
LDR r1, =result
STR r0, [r1]
POP {r4-r8, r10-r11, lr}
BX lr

```

**答案与校验：**

matrix_c 按行展开为 [58,64,139,154]，总和为 415。例如 C[0,0]=1×7+2×9+3×11=58。若加载器没有清零 .bss，本题会暴露该错误。

- 返回 `r0 = 0x0000019F`。
- 内存 `result = [0x0000019F]`。
- 额外断言：matrix_c = [58, 64, 139, 154]。每次测试前重新清零 BSS，不在同一数据状态上重复调用。

### H06｜重叠区域的 memmove

**测试点：** 前向和后向复制、负偏移回写、零长度。

**题目：** 在 buffer_a 中把前六个字节移到偏移 2；在 buffer_b 中把偏移 2 开始的六个字节移到开头。另做一次长度 0、地址 0 的调用，验证不访问内存。

**测试程序：**

```asm
.syntax unified
.arch armv7-a
.arm

.data
.balign 4
buffer_a: .byte 1, 2, 3, 4, 5, 6, 7, 8
buffer_b: .byte 1, 2, 3, 4, 5, 6, 7, 8
.balign 4
.global result
result: .word 0

.text
.balign 4
.global test_entry
.type test_entry, %function
test_entry:
PUSH {r4, lr}
LDR r1, =buffer_a
ADD r0, r1, #2
MOV r2, #6
BL move_bytes
LDR r0, =buffer_b
ADD r1, r0, #2
MOV r2, #6
BL move_bytes
MOV r0, #0
MOV r1, #0
MOV r2, #0
BL move_bytes
LDR r1, =buffer_a
MOV r2, #16
MOV r0, #0
checksum_loop:
LDRB r3, [r1], #1
ADD r0, r0, r3
SUBS r2, r2, #1
BNE checksum_loop
LDR r1, =result
STR r0, [r1]
POP {r4, lr}
BX lr

.type move_bytes, %function
move_bytes:
MOV r3, r0
CMP r2, #0
BEQ move_done
CMP r0, r1
BLO move_forward
ADD r0, r0, r2
ADD r1, r1, r2
move_backward:
LDRB r12, [r1, #-1]!
STRB r12, [r0, #-1]!
SUBS r2, r2, #1
BNE move_backward
B move_done
move_forward:
LDRB r12, [r1], #1
STRB r12, [r0], #1
SUBS r2, r2, #1
BNE move_forward
move_done:
MOV r0, r3
BX lr

```

**答案与校验：**

buffer_a = [1,2,1,2,3,4,5,6]，buffer_b = [3,4,5,6,7,8,7,8]；两者校验和分别为 24、48，总返回值 72。零长度调用不得访问地址 0。

- 返回 `r0 = 0x00000048`。
- 内存 `result = [0x00000048]`。
- 额外断言：逐字节核对两个数组；仅比较总和不足以证明复制顺序正确。

### H07｜有符号插入排序

**测试点：** 负数、重复值、动态索引、嵌套循环。

**题目：** 调用函数对 [7,-2,7,0,-9,4] 原地升序排序，随后返回按 1..6 加权的元素和。

**测试程序：**

```asm
.syntax unified
.arch armv7-a
.arm

.data
.balign 4
values: .word 7, -2, 7, 0, -9, 4
.global result
result: .word 0

.text
.balign 4
.global test_entry
.type test_entry, %function
test_entry:
PUSH {r4, lr}
LDR r0, =values
MOV r1, #6
BL insertion_sort
LDR r1, =values
MOV r2, #0
MOV r0, #0
sorted_checksum:
LDR r3, [r1, r2, LSL #2]
ADD r12, r2, #1
MLA r0, r3, r12, r0
ADD r2, r2, #1
CMP r2, #6
BLO sorted_checksum
LDR r1, =result
STR r0, [r1]
POP {r4, lr}
BX lr

.type insertion_sort, %function
insertion_sort:
PUSH {r4-r8, lr}
MOV r4, r0
MOV r5, r1
MOV r6, #1
sort_outer:
CMP r6, r5
BHS sort_done
LDR r7, [r4, r6, LSL #2]
SUB r8, r6, #1
sort_inner:
CMP r8, #0
BLT sort_insert
LDR r2, [r4, r8, LSL #2]
CMP r2, r7
BLE sort_insert
ADD r3, r8, #1
STR r2, [r4, r3, LSL #2]
SUB r8, r8, #1
B sort_inner
sort_insert:
ADD r3, r8, #1
STR r7, [r4, r3, LSL #2]
ADD r6, r6, #1
B sort_outer
sort_done:
MOV r0, r4
POP {r4-r8, lr}
BX lr

```

**答案与校验：**

values = [-9,-2,0,4,7,7]。加权和为 -9-4+0+16+35+42=80。元素比较采用有符号条件，j=-1 时必须先退出再访存。

- 返回 `r0 = 0x00000050`。
- 内存 `result = [0x00000050]`。
- 额外断言：values 的 word 位模式为 [0xFFFFFFF7, 0xFFFFFFFE, 0, 4, 7, 7]。

### H08｜静态链表的原地反转

**测试点：** 数据段指针重定位、间接访问、指针字段写入。

**题目：** 节点格式为 {value:i32,next:pointer}。反转 head 指向的链表，更新 head，再返回节点值之和并记录节点数。

**测试程序：**

```asm
.syntax unified
.arch armv7-a
.arm

.data
.balign 4
node1: .word 10, node3
node2: .word -4, node1
node3: .word 7, 0
head: .word node2
.global result
result: .word 0, 0

.text
.balign 4
.global test_entry
.type test_entry, %function
test_entry:
PUSH {r4, lr}
LDR r4, =head
LDR r0, [r4]
BL reverse_list
STR r0, [r4]
MOV r1, r0
MOV r0, #0
MOV r2, #0
list_sum_loop:
CMP r1, #0
BEQ list_sum_done
LDR r3, [r1]
ADD r0, r0, r3
ADD r2, r2, #1
LDR r1, [r1, #4]
B list_sum_loop
list_sum_done:
LDR r1, =result
STR r0, [r1]
STR r2, [r1, #4]
POP {r4, lr}
BX lr

.type reverse_list, %function
reverse_list:
MOV r1, #0
list_reverse_loop:
CMP r0, #0
BEQ list_reverse_done
LDR r2, [r0, #4]
STR r1, [r0, #4]
MOV r1, r0
MOV r0, r2
B list_reverse_loop
list_reverse_done:
MOV r0, r1
BX lr

```

**答案与校验：**

初始顺序 node2→node1→node3，最终顺序 node3→node1→node2。result=[13,3]。head=&node3，node3.next=&node1，node1.next=&node2，node2.next=0。

- 返回 `r0 = 0x0000000D`。
- 内存 `result = [0x0000000D, 0x00000003]`。
- 额外断言：按最终符号地址核对 head 和三个 next 字段；节点 value 不变。

### H09｜64 位整数的多字加减

**测试点：** ARM32、ADDS/ADCS、SUBS/SBCS、跨 word 进位。

**题目：** 每个 64 位数用两个 word 表示，低字在前。执行两组加法和一组减法；每组输出 [低字,高字,C]，减法的 C 表示无借位。

**测试程序：**

```asm
.syntax unified
.arch armv7-a
.arm

.data
.balign 4
add_a1: .word 0xFFFFFFFF, 1
add_b1: .word 1, 0
add_a2: .word 0xFFFFFFFF, 0xFFFFFFFF
add_b2: .word 1, 0
sub_a: .word 0, 2
sub_b: .word 1, 0
.global result
result: .space 36, 0

.text
.balign 4
.global test_entry
.type test_entry, %function
test_entry:
PUSH {r4, lr}
LDR r4, =result
LDR r0, =add_a1
LDR r1, =add_b1
MOV r2, r4
BL add64
STR r0, [r4, #8]
LDR r0, =add_a2
LDR r1, =add_b2
ADD r2, r4, #12
BL add64
STR r0, [r4, #20]
LDR r0, =sub_a
LDR r1, =sub_b
ADD r2, r4, #24
BL sub64
STR r0, [r4, #32]
POP {r4, lr}
BX lr

.type add64, %function
add64:
LDR r3, [r0]
LDR r12, [r1]
ADDS r3, r3, r12
STR r3, [r2]
LDR r3, [r0, #4]
LDR r12, [r1, #4]
ADCS r3, r3, r12
STR r3, [r2, #4]
MOV r0, #0
ADC r0, r0, #0
BX lr

.type sub64, %function
sub64:
LDR r3, [r0]
LDR r12, [r1]
SUBS r3, r3, r12
STR r3, [r2]
LDR r3, [r0, #4]
LDR r12, [r1, #4]
SBCS r3, r3, r12
STR r3, [r2, #4]
MOV r0, #0
ADC r0, r0, #0
BX lr

```

**答案与校验：**

三组答案依次为 [0,2,0]、[0,0,1]、[0xFFFFFFFF,1,1]。SBC 使用 A-B-(1-C)，不能误写成 A-B-C。r0 返回最后一次减法的无借位标志 1。本题仍全部使用 ARM32 指令。

- 返回 `r0 = 0x00000001`。
- 内存 `result = [0x00000000, 0x00000002, 0x00000000, 0x00000000, 0x00000000, 0x00000001, 0xFFFFFFFF, 0x00000001, 0x00000001]`。

### H10｜调用约定和栈完整性综合检查

**测试点：** callee-saved、caller-saved、局部栈变量、SP 恢复。

**题目：** worker(a,b) 通过嵌套调用计算 (a+b)²+b。调用前设置寄存器哨兵、两个栈哨兵并保存 SP；返回后把十项检查编码成位掩码。

**测试程序：**

```asm
.syntax unified
.arch armv7-a
.arm

.data
.balign 4
args: .word 3, 5
sp_before: .word 0
.global result
result: .word 0, 0

.text
.balign 4
.global test_entry
.type test_entry, %function
test_entry:
PUSH {r4-r11, r12, lr}
SUB sp, sp, #8
LDR r0, =0x11223344
STR r0, [sp]
LDR r0, =0x55667788
STR r0, [sp, #4]
MOV r4, #0x44
MOV r5, #0x55
MOV r6, #0x66
MOV r7, #0x77
MOV r8, #0x88
MOV r10, #0xAA
MOV r11, #0xBB
LDR r2, =sp_before
MOV r3, sp
STR r3, [r2]
LDR r2, =args
LDR r0, [r2]
LDR r1, [r2, #4]
BL worker
LDR r12, =result
STR r0, [r12]
MOV r0, #0
CMP r4, #0x44
ORREQ r0, r0, #1
CMP r5, #0x55
ORREQ r0, r0, #2
CMP r6, #0x66
ORREQ r0, r0, #4
CMP r7, #0x77
ORREQ r0, r0, #8
CMP r8, #0x88
ORREQ r0, r0, #16
CMP r10, #0xAA
ORREQ r0, r0, #32
CMP r11, #0xBB
ORREQ r0, r0, #64
LDR r1, =sp_before
LDR r1, [r1]
MOV r2, sp
CMP r1, r2
ORREQ r0, r0, #128
LDR r1, [sp]
LDR r2, =0x11223344
CMP r1, r2
ORREQ r0, r0, #256
LDR r1, [sp, #4]
LDR r2, =0x55667788
CMP r1, r2
ORREQ r0, r0, #512
STR r0, [r12, #4]
ADD sp, sp, #8
POP {r4-r11, r12, lr}
BX lr

.type worker, %function
worker:
PUSH {r4-r6, lr}
SUB sp, sp, #8
STR r0, [sp]
STR r1, [sp, #4]
ADD r4, r0, r1
MOV r0, r4
BL square_and_clobber
LDR r5, [sp, #4]
ADD r0, r0, r5
ADD sp, sp, #8
POP {r4-r6, lr}
BX lr

.type square_and_clobber, %function
square_and_clobber:
MUL r0, r0, r0
MOV r1, #201
MOV r2, #202
MOV r3, #203
MOV r12, #204
CMP r1, r2
BX lr

```

**答案与校验：**

worker 返回 (3+5)²+5=69。检查位 0..6 对应 r4,r5,r6,r7,r8,r10,r11，位 7 对应 SP，位 8..9 对应两个栈哨兵；全部通过时 result=[69,1023]，r0=0x3FF。r9 保留原值，不假定平台赋予它的用途。

- 返回 `r0 = 0x000003FF`。
- 内存 `result = [0x00000045, 0x000003FF]`。
- 额外断言：test_entry 返回后 r4-r11 和 SP 均等于调用前值。发生返回地址或 SP 严重损坏时可能直接异常/超时，也应判为失败。

