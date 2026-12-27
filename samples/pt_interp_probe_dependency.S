/* A tiny shared dependency used only to force LLD to emit DT_NEEDED and
 * PT_INTERP for the handoff fixture. The freestanding interpreter does not
 * relocate or load this dependency; the test is explicitly not a libc test. */
.section .text
.global pw_probe_dependency
.type pw_probe_dependency, %function
pw_probe_dependency:
    mov x0, #42
    ret
.size pw_probe_dependency, .-pw_probe_dependency
