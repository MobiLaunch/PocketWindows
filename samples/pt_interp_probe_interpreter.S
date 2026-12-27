/* Freestanding ET_DYN interpreter stub for the PT_INTERP handoff test.
 * It reports interpreter entry, scans the original initial stack for
 * AT_ENTRY, then transfers control to the dynamic guest's real _start.
 * It deliberately does not implement libc or shared-library relocation. */
.section .text
.global _start
.type _start, %function
_start:
    mov x0, #1
    adr x1, .Lmessage
    mov x2, #33
    mov x8, #64
    svc #0

    /* Initial stack: argc, argv[], NULL, envp[], NULL, auxv pairs. */
    mov x19, sp
    ldr x20, [x19]
    add x19, x19, #8
    add x19, x19, x20, lsl #3
    add x19, x19, #8

.Lskip_env:
    ldr x21, [x19], #8
    cbz x21, .Lfind_entry
    b .Lskip_env

.Lfind_entry:
    ldr x21, [x19], #8
    cbz x21, .Lfailed
    ldr x22, [x19], #8
    cmp x21, #9                 /* AT_ENTRY */
    b.eq .Ltransfer
    b .Lfind_entry

.Ltransfer:
    br x22

.Lfailed:
    mov x0, #127
    mov x8, #94
    svc #0
.size _start, .-_start

.section .rodata
.Lmessage:
    .ascii "PT_INTERP_INTERPRETER_ENTRY_PASS\n"
