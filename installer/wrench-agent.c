// Windows x64 Normal Launch. Use the game's JRE without changing process DLL search paths.
#include <windows.h>
#include <stdio.h>
#include <wchar.h>

// JVM TI Agent_OnLoad ABI. The VM pointer passes through unchanged.
typedef int (WINAPI *AgentLoad)(void *, char *, void *);

__declspec(dllexport) int WINAPI Agent_OnLoad(void *vm, char *options, void *reserved)
{
    static wchar_t path[32768];
    const wchar_t suffix[] = L"jre64\\bin\\instrument.dll";
    DWORD length = GetModuleFileNameW(NULL, path, ARRAYSIZE(path));
    if (!length || length >= ARRAYSIZE(path)) return -1;
    wchar_t *name = wcsrchr(path, L'\\');
    if (!name || name + 1 - path + ARRAYSIZE(suffix) > ARRAYSIZE(path)) return -1;
    wcscpy(name + 1, suffix);

    // Retain the module for the lifetime of the JVM and its instrumentation callbacks.
    HMODULE instrument = LoadLibraryExW(path, NULL,
        LOAD_LIBRARY_SEARCH_DLL_LOAD_DIR | LOAD_LIBRARY_SEARCH_SYSTEM32);
    AgentLoad load = instrument ? (AgentLoad)GetProcAddress(instrument, "Agent_OnLoad") : NULL;
    if (!load) {
        fprintf(stderr, "[Wrench] Cannot load JRE instrumentation (Windows error %lu)\n", GetLastError());
        return -1;
    }
    char jar[] = "wrench/wrench-bootstrap.jar";
    return load(vm, jar, reserved);
}
