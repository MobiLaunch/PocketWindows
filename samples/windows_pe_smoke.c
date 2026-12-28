#define WIN32_LEAN_AND_MEAN
#include <windows.h>

int main(void) {
    static const char marker[] = "POCKETWINDOWS_WINDOWS_PE_PASS\r\n";
    HANDLE output = GetStdHandle(STD_OUTPUT_HANDLE);
    DWORD written = 0;

    if (output == NULL || output == INVALID_HANDLE_VALUE) {
        return 20;
    }
    if (!WriteFile(output, marker, (DWORD)(sizeof(marker) - 1), &written, NULL)) {
        return 21;
    }
    return written == (DWORD)(sizeof(marker) - 1) ? 0 : 22;
}
