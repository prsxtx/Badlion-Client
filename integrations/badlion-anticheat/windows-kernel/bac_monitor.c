#include <ntifs.h>
#include <wdmsec.h>
#include "bac_monitor.h"

#define BAC_SESSION_LIMIT 32u
#define BAC_POOL_TAG 'sCaB'

typedef struct _BAC_SESSION {
    LIST_ENTRY Link;
    PEPROCESS Owner;
    HANDLE ProcessId;
    ULONGLONG ImageLoads;
    ULONGLONG DllLoads;
} BAC_SESSION;

static const GUID BacDeviceClass = { 0x6ab192d9, 0xdff9, 0x4b6a, { 0xaa, 0x3c, 0x18, 0xf0, 0xd3, 0x23, 0x95, 0x13 } };
static UNICODE_STRING BacDeviceName = RTL_CONSTANT_STRING(L"\\Device\\BadlionBacMonitor");
static UNICODE_STRING BacLinkName = RTL_CONSTANT_STRING(L"\\DosDevices\\Global\\BadlionBacMonitor");
static UNICODE_STRING BacDeviceAcl = RTL_CONSTANT_STRING(L"D:P(A;;GA;;;SY)(A;;GA;;;BA)(A;;GR;;;AU)");
static LIST_ENTRY BacSessions;
static KSPIN_LOCK BacLock;
static ULONG BacSessionCount;

DRIVER_INITIALIZE DriverEntry;
DRIVER_UNLOAD BacUnload;
DRIVER_DISPATCH BacCreate;
DRIVER_DISPATCH BacCleanup;
DRIVER_DISPATCH BacClose;
DRIVER_DISPATCH BacControl;
DRIVER_DISPATCH BacUnsupported;

static NTSTATUS BacComplete(PIRP Irp, NTSTATUS Status, ULONG_PTR Written)
{
    Irp->IoStatus.Status = Status;
    Irp->IoStatus.Information = Written;
    IoCompleteRequest(Irp, IO_NO_INCREMENT);
    return Status;
}

static VOID BacImageLoad(PUNICODE_STRING Name, HANDLE ProcessId, PIMAGE_INFO Info)
{
    if (ProcessId == NULL || Info->SystemModeImage) return;

    UNICODE_STRING extension = RTL_CONSTANT_STRING(L".dll");
    BOOLEAN isDll = FALSE;
    if (Name != NULL && Name->Buffer != NULL && Name->Length >= extension.Length
            && (Name->Length % sizeof(WCHAR)) == 0) {
        UNICODE_STRING suffix;
        suffix.Buffer = Name->Buffer + ((Name->Length - extension.Length) / sizeof(WCHAR));
        suffix.Length = extension.Length;
        suffix.MaximumLength = extension.Length;
        isDll = RtlEqualUnicodeString(&suffix, &extension, TRUE);
    }

    KIRQL prior;
    KeAcquireSpinLock(&BacLock, &prior);
    for (PLIST_ENTRY entry = BacSessions.Flink; entry != &BacSessions; entry = entry->Flink) {
        BAC_SESSION *session = CONTAINING_RECORD(entry, BAC_SESSION, Link);
        if (session->ProcessId != ProcessId) continue;
        session->ImageLoads++;
        if (isDll) session->DllLoads++;
    }
    KeReleaseSpinLock(&BacLock, prior);
}

NTSTATUS BacCreate(PDEVICE_OBJECT Device, PIRP Irp)
{
    UNREFERENCED_PARAMETER(Device);
    PFILE_OBJECT file = IoGetCurrentIrpStackLocation(Irp)->FileObject;
    PEPROCESS owner = IoGetRequestorProcess(Irp);
    if (Irp->RequestorMode != UserMode || file == NULL || file->FileName.Length != 0 || owner == NULL) {
        return BacComplete(Irp, STATUS_ACCESS_DENIED, 0);
    }

    BAC_SESSION *session = ExAllocatePool2(POOL_FLAG_NON_PAGED, sizeof(*session), BAC_POOL_TAG);
    if (session == NULL) return BacComplete(Irp, STATUS_INSUFFICIENT_RESOURCES, 0);
    ObReferenceObject(owner);
    session->Owner = owner;
    session->ProcessId = PsGetProcessId(owner);

    KIRQL prior;
    KeAcquireSpinLock(&BacLock, &prior);
    BOOLEAN full = BacSessionCount >= BAC_SESSION_LIMIT;
    if (!full) {
        file->FsContext = session;
        InsertTailList(&BacSessions, &session->Link);
        BacSessionCount++;
    }
    KeReleaseSpinLock(&BacLock, prior);
    if (full) {
        ObDereferenceObject(owner);
        ExFreePoolWithTag(session, BAC_POOL_TAG);
        return BacComplete(Irp, STATUS_DEVICE_BUSY, 0);
    }
    return BacComplete(Irp, STATUS_SUCCESS, 0);
}

NTSTATUS BacCleanup(PDEVICE_OBJECT Device, PIRP Irp)
{
    UNREFERENCED_PARAMETER(Device);
    PFILE_OBJECT file = IoGetCurrentIrpStackLocation(Irp)->FileObject;
    if (file == NULL) return BacComplete(Irp, STATUS_INVALID_HANDLE, 0);
    KIRQL prior;
    KeAcquireSpinLock(&BacLock, &prior);
    BAC_SESSION *session = file->FsContext;
    if (session != NULL) {
        file->FsContext = NULL;
        RemoveEntryList(&session->Link);
        BacSessionCount--;
    }
    KeReleaseSpinLock(&BacLock, prior);
    if (session != NULL) {
        ObDereferenceObject(session->Owner);
        ExFreePoolWithTag(session, BAC_POOL_TAG);
    }
    return BacComplete(Irp, STATUS_SUCCESS, 0);
}

NTSTATUS BacClose(PDEVICE_OBJECT Device, PIRP Irp)
{
    UNREFERENCED_PARAMETER(Device);
    return BacComplete(Irp, STATUS_SUCCESS, 0);
}

NTSTATUS BacControl(PDEVICE_OBJECT Device, PIRP Irp)
{
    UNREFERENCED_PARAMETER(Device);
    PIO_STACK_LOCATION stack = IoGetCurrentIrpStackLocation(Irp);
    if (Irp->RequestorMode != UserMode || stack->FileObject == NULL) {
        return BacComplete(Irp, STATUS_ACCESS_DENIED, 0);
    }
    if (stack->Parameters.DeviceIoControl.IoControlCode != IOCTL_BAC_MONITOR_SNAPSHOT
            || stack->Parameters.DeviceIoControl.InputBufferLength != 0) {
        return BacComplete(Irp, STATUS_INVALID_DEVICE_REQUEST, 0);
    }
    if (stack->Parameters.DeviceIoControl.OutputBufferLength < sizeof(BAC_MONITOR_SNAPSHOT)
            || Irp->AssociatedIrp.SystemBuffer == NULL) {
        return BacComplete(Irp, STATUS_BUFFER_TOO_SMALL, 0);
    }

    PEPROCESS owner = IoGetRequestorProcess(Irp);
    BAC_MONITOR_SNAPSHOT snapshot = { BAC_MONITOR_VERSION, sizeof(snapshot), 0, 0 };
    KIRQL prior;
    KeAcquireSpinLock(&BacLock, &prior);
    BAC_SESSION *session = stack->FileObject->FsContext;
    BOOLEAN permitted = session != NULL && session->Owner == owner;
    if (permitted) {
        snapshot.ImageLoads = session->ImageLoads;
        snapshot.DllLoads = session->DllLoads;
    }
    KeReleaseSpinLock(&BacLock, prior);
    if (!permitted) return BacComplete(Irp, STATUS_ACCESS_DENIED, 0);

    RtlCopyMemory(Irp->AssociatedIrp.SystemBuffer, &snapshot, sizeof(snapshot));
    return BacComplete(Irp, STATUS_SUCCESS, sizeof(snapshot));
}

NTSTATUS BacUnsupported(PDEVICE_OBJECT Device, PIRP Irp)
{
    UNREFERENCED_PARAMETER(Device);
    return BacComplete(Irp, STATUS_INVALID_DEVICE_REQUEST, 0);
}

VOID BacUnload(PDRIVER_OBJECT Driver)
{
    PsRemoveLoadImageNotifyRoutine(BacImageLoad);
    IoDeleteSymbolicLink(&BacLinkName);
    IoDeleteDevice(Driver->DeviceObject);
}

NTSTATUS DriverEntry(PDRIVER_OBJECT Driver, PUNICODE_STRING RegistryPath)
{
    UNREFERENCED_PARAMETER(RegistryPath);
    InitializeListHead(&BacSessions);
    KeInitializeSpinLock(&BacLock);
    BacSessionCount = 0;
    for (ULONG index = 0; index <= IRP_MJ_MAXIMUM_FUNCTION; index++) Driver->MajorFunction[index] = BacUnsupported;
    Driver->MajorFunction[IRP_MJ_CREATE] = BacCreate;
    Driver->MajorFunction[IRP_MJ_CLEANUP] = BacCleanup;
    Driver->MajorFunction[IRP_MJ_CLOSE] = BacClose;
    Driver->MajorFunction[IRP_MJ_DEVICE_CONTROL] = BacControl;
    Driver->DriverUnload = BacUnload;

    PDEVICE_OBJECT device = NULL;
    NTSTATUS status = IoCreateDeviceSecure(Driver, 0, &BacDeviceName, FILE_DEVICE_UNKNOWN,
        FILE_DEVICE_SECURE_OPEN, FALSE, &BacDeviceAcl, &BacDeviceClass, &device);
    if (!NT_SUCCESS(status)) return status;

    status = PsSetLoadImageNotifyRoutine(BacImageLoad);
    if (!NT_SUCCESS(status)) {
        IoDeleteDevice(device);
        return status;
    }
    status = IoCreateSymbolicLink(&BacLinkName, &BacDeviceName);
    if (!NT_SUCCESS(status)) {
        PsRemoveLoadImageNotifyRoutine(BacImageLoad);
        IoDeleteDevice(device);
        return status;
    }
    device->Flags &= ~DO_DEVICE_INITIALIZING;
    return STATUS_SUCCESS;
}
