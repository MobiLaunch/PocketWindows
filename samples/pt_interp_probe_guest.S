/* A deliberately inert dynamic ARM64 ELF. Its PT_INTERP is exercised by zproot;
 * the guest entry point should not run in this first loader-mapping probe. */
.section .text
.global _start
.type _start, %function
_start:
    mov x0, #0
    mov x8, #94
    svc #0
.size _start, .-_start
