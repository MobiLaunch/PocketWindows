#define WIN32_LEAN_AND_MEAN
#include <windows.h>

int WINAPI wWinMain(HINSTANCE instance, HINSTANCE previous, PWSTR commandLine, int showCommand) {
    (void)instance;
    (void)previous;
    (void)commandLine;
    (void)showCommand;

    MessageBoxW(
        NULL,
        L"PocketWindows has launched its first Windows test program.",
        L"PocketWindows Runtime Test",
        MB_OK | MB_ICONINFORMATION
    );
    return 0;
}
