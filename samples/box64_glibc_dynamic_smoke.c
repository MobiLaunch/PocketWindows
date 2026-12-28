#include <stdio.h>
#include <stdlib.h>
#include <string.h>

int main(void) {
    static const char payload[] = "PocketWindows x86-64 glibc guest";
    char *copy = malloc(sizeof(payload));
    if (copy == NULL) return 10;

    memcpy(copy, payload, sizeof(payload));
    if (strcmp(copy, payload) != 0) {
        free(copy);
        return 11;
    }

    puts("BOX64_X86_64_GLIBC_DYNAMIC_PASS");
    free(copy);
    return 0;
}
