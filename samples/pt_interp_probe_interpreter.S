/* Freestanding ET_DYN interpreter stub for the PT_INTERP mapping probe.
 * zproot's loader must map this file from the app-private rootfs and jump here.
 * It intentionally does not implement libc or transfer to the guest entry. */
.section .text
.global _start
.type _start, %function
_start:
    mov x0, #1
    adr x1, .Lmessage
    mov x2, #28
    mov x8, #64
    svc #0
    mov x0, #0
    mov x8, #94
    svc #0
.size _start, .-_start

.section .rodata
.Lmessage:
    .ascii "PT_INTERP_LOADER_ENTRY_PASS\n"
