#define WIN32_LEAN_AND_MEAN
#include <windows.h>
#include <winioctl.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <wchar.h>
#include "bac_monitor.h"

static BOOL ReadSnapshot(HANDLE device, BAC_MONITOR_SNAPSHOT *snapshot)
{
    DWORD written = 0;
    return DeviceIoControl(device, IOCTL_BAC_MONITOR_SNAPSHOT, NULL, 0, snapshot,
        sizeof(*snapshot), &written, NULL) && written == sizeof(*snapshot)
        && snapshot->Version == BAC_MONITOR_VERSION && snapshot->Size == sizeof(*snapshot);
}

static int TestInheritedHandle(HANDLE device)
{
    BAC_MONITOR_SNAPSHOT snapshot;
    DWORD written = 0;
    if (DeviceIoControl(device, IOCTL_BAC_MONITOR_SNAPSHOT, NULL, 0, &snapshot, sizeof(snapshot), &written, NULL)) {
        return 2;
    }
    return GetLastError() == ERROR_ACCESS_DENIED ? 0 : 3;
}

static BOOL CheckCrossProcess(HANDLE device)
{
    WCHAR executable[MAX_PATH];
    WCHAR command[MAX_PATH + 96];
    if (!GetModuleFileNameW(NULL, executable, ARRAYSIZE(executable))
            || swprintf_s(command, ARRAYSIZE(command), L"\"%ls\" --foreign %llu", executable,
                (unsigned long long)(uintptr_t)device) < 0) {
        return FALSE;
    }
    STARTUPINFOW startup = { 0 };
    PROCESS_INFORMATION process = { 0 };
    startup.cb = sizeof(startup);
    if (!SetHandleInformation(device, HANDLE_FLAG_INHERIT, HANDLE_FLAG_INHERIT)) return FALSE;
    BOOL created = CreateProcessW(executable, command, NULL, NULL, TRUE, CREATE_NO_WINDOW, NULL, NULL, &startup, &process);
    SetHandleInformation(device, HANDLE_FLAG_INHERIT, 0);
    if (!created) return FALSE;
    DWORD exitCode = 1;
    if (WaitForSingleObject(process.hProcess, 10000) == WAIT_OBJECT_0) GetExitCodeProcess(process.hProcess, &exitCode);
    CloseHandle(process.hThread);
    CloseHandle(process.hProcess);
    return exitCode == 0;
}

static BOOL CheckDllLoads(HANDLE device)
{
    BAC_MONITOR_SNAPSHOT before, after;
    if (!ReadSnapshot(device, &before) || before.ImageLoads != 0 || before.DllLoads != 0) return FALSE;
    const WCHAR *libraries[] = { L"winhttp.dll", L"winmm.dll", L"version.dll" };
    for (size_t index = 0; index < ARRAYSIZE(libraries); index++) {
        if (GetModuleHandleW(libraries[index])) continue;
        HMODULE library = LoadLibraryExW(libraries[index], NULL, LOAD_LIBRARY_SEARCH_SYSTEM32);
        if (!library) continue;
        BOOL observed = ReadSnapshot(device, &after) && after.ImageLoads > before.ImageLoads
            && after.DllLoads > before.DllLoads && after.ImageLoads >= after.DllLoads;
        FreeLibrary(library);
        if (observed) return TRUE;
    }
    return FALSE;
}

int wmain(int argc, WCHAR **argv)
{
    if (argc == 3 && wcscmp(argv[1], L"--foreign") == 0) {
        return TestInheritedHandle((HANDLE)(uintptr_t)_wcstoui64(argv[2], NULL, 10));
    }
    const WCHAR *devicePath = L"\\\\.\\BadlionBacMonitor";
    HANDLE device = CreateFileW(devicePath, GENERIC_READ, FILE_SHARE_READ | FILE_SHARE_WRITE, NULL, OPEN_EXISTING, 0, NULL);
    if (device == INVALID_HANDLE_VALUE) {
        fprintf(stderr, "FAIL device open %lu\n", GetLastError());
        return 1;
    }
    DWORD written = 0;
    BYTE small = 0;
    BOOL smallRejected = !DeviceIoControl(device, IOCTL_BAC_MONITOR_SNAPSHOT, NULL, 0, &small, sizeof(small), &written, NULL)
        && GetLastError() == ERROR_INSUFFICIENT_BUFFER;
    BOOL dllObserved = CheckDllLoads(device);
    BOOL foreignRejected = CheckCrossProcess(device);
    CloseHandle(device);
    device = CreateFileW(devicePath, GENERIC_READ, FILE_SHARE_READ | FILE_SHARE_WRITE, NULL, OPEN_EXISTING, 0, NULL);
    BAC_MONITOR_SNAPSHOT reopened;
    BOOL resets = device != INVALID_HANDLE_VALUE && ReadSnapshot(device, &reopened) && reopened.ImageLoads == 0 && reopened.DllLoads == 0;
    if (device != INVALID_HANDLE_VALUE) CloseHandle(device);
    printf("small-output=%s dll-load=%s foreign-process=%s reopen=%s\n", smallRejected ? "PASS" : "FAIL",
        dllObserved ? "PASS" : "FAIL", foreignRejected ? "PASS" : "FAIL", resets ? "PASS" : "FAIL");
    return smallRejected && dllObserved && foreignRejected && resets ? 0 : 1;
}
