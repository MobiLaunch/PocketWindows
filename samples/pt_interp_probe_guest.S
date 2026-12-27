/* Dynamic AArch64 guest whose entry point must be reached by the
 * freestanding PT_INTERP test interpreter after zproot maps it. */
.section .text
.global _start
.type _start, %function
_start:
    mov x0, #1
    adr x1, .Lmessage
    mov x2, #25
    mov x8, #64
    svc #0
    mov x0, #0
    mov x8, #94
    svc #0
.size _start, .-_start

.section .rodata
.Lmessage:
    .ascii "DYNAMIC_GUEST_ENTRY_PASS\n"
