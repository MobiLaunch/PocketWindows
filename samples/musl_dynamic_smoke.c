#include <stdio.h>
#include <stdlib.h>
#include <string.h>

int main(void) {
    const char *payload = "PocketWindows musl dynamic runtime";
    size_t length = strlen(payload) + 1;
    char *buffer = malloc(length);
    if (buffer == NULL) return 10;

    memcpy(buffer, payload, length);
    puts("MUSL_DYNAMIC_LIBC_PASS");
    if (strcmp(buffer, payload) != 0) {
        free(buffer);
        return 11;
    }

    free(buffer);
    return 0;
}
