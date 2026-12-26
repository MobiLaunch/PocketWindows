#define _GNU_SOURCE
#include <errno.h>
#include <fcntl.h>
#include <stdio.h>
#include <string.h>
#include <unistd.h>

int main(void) {
    static const char expected[] = "POCKETWINDOWS_ROOTFS_V1\n";
    char actual[sizeof(expected)] = {0};
    int fd = open("/etc/pocketwindows-rootfs-marker", O_RDONLY | O_CLOEXEC);
    if (fd < 0) {
        fprintf(stderr, "ROOTFS_OPEN_FAIL errno=%d (%s)\n", errno, strerror(errno));
        return 10;
    }
    ssize_t count = read(fd, actual, sizeof(actual) - 1);
    close(fd);
    if (count != (ssize_t)(sizeof(expected) - 1) ||
        memcmp(actual, expected, sizeof(expected) - 1) != 0) {
        fprintf(stderr, "ROOTFS_MARKER_MISMATCH bytes=%ld\n", (long)count);
        return 11;
    }
    puts("ROOTFS_PATH_TRANSLATION_PASS");
    return 0;
}
