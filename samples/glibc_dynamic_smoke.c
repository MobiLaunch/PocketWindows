#include <stdio.h>
#include <stdlib.h>
#include <string.h>

int main(int argc, char **argv) {
    static const char payload[] = "PocketWindows glibc dynamic runtime";
    char *copy = malloc(sizeof(payload));
    if (copy == NULL) return 10;

    memcpy(copy, payload, sizeof(payload));
    if (strcmp(copy, payload) != 0) {
        free(copy);
        return 11;
    }

    if (argc > 1 && strcmp(argv[1], "--check-rootfs-file") == 0) {
        char marker[64] = {0};
        FILE *file = fopen("/etc/pocketwindows-glibc-marker", "r");
        if (file == NULL) {
            free(copy);
            return 12;
        }
        if (fgets(marker, sizeof(marker), file) == NULL) {
            fclose(file);
            free(copy);
            return 13;
        }
        fclose(file);
        if (strcmp(marker, "glibc-rootfs-ok\n") != 0) {
            free(copy);
            return 14;
        }
        puts("GLIBC_ROOTFS_PATH_PASS");
    }

    puts("GLIBC_DYNAMIC_LIBC_PASS");
    free(copy);
    return 0;
}
