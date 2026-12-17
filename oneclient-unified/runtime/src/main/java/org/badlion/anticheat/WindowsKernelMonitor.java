package org.badlion.anticheat;

import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.nio.file.Path;

/** Queries the optional BAC driver through its read-only, own-process device interface. */
public final class WindowsKernelMonitor implements AutoCloseable {
    private static final int GENERIC_READ = 0x80000000;
    private static final int OPEN_EXISTING = 3;
    private static final int IOCTL_SNAPSHOT = 0x00226004;
    private static final int SNAPSHOT_SIZE = 24;
    private WeakReference<Object> connection = new WeakReference<>(null);
    private Object handle;
    private Object read;
    private Object close;
    private Object snapshot;
    private Object returned;
    private Method invokeInt;
    private Method getInt;
    private Method getLong;
    private long previousDllLoads;
    private boolean sampled;

    public synchronized void disconnected(Object session) {
        if (connection.get() == session) {
            close();
            connection.clear();
        }
    }

    public synchronized boolean observedNewDlls(Object session) {
        if (connection.get() != session) {
            close();
            connection = new WeakReference<>(session);
            open();
        }
        if (handle == null) return false;
        try {
            int ok = (int) invokeInt.invoke(read, (Object) new Object[]{
                handle, IOCTL_SNAPSHOT, null, 0, snapshot, SNAPSHOT_SIZE, returned, null,
            });
            if (ok == 0 || (int) getInt.invoke(returned, 0L) != SNAPSHOT_SIZE || (int) getInt.invoke(snapshot, 0L) != 1
                    || (int) getInt.invoke(snapshot, 4L) != SNAPSHOT_SIZE) {
                close();
                return false;
            }
            long dllLoads = (long) getLong.invoke(snapshot, 16L);
            boolean changed = sampled && Long.compareUnsigned(dllLoads, previousDllLoads) > 0;
            previousDllLoads = dllLoads;
            sampled = true;
            return changed;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            close();
            return false;
        }
    }

    private void open() {
        if (!System.getProperty("os.name", "").startsWith("Windows")) return;
        try {
            Class<?> library = Class.forName("com.sun.jna.NativeLibrary");
            Class<?> function = Class.forName("com.sun.jna.Function");
            Class<?> pointer = Class.forName("com.sun.jna.Pointer");
            Class<?> memory = Class.forName("com.sun.jna.Memory");
            var wideString = Class.forName("com.sun.jna.WString").getConstructor(String.class);

            String systemLibrary = Path.of(System.getenv("SystemRoot"), "System32", "kernel32.dll").toString();
            Object api = library.getMethod("getInstance", String.class).invoke(null, systemLibrary);
            Method resolve = library.getMethod("getFunction", String.class, int.class);
            int convention = function.getField("ALT_CONVENTION").getInt(null);
            Object create = resolve.invoke(api, "CreateFileW", convention);
            read = resolve.invoke(api, "DeviceIoControl", convention);
            close = resolve.invoke(api, "CloseHandle", convention);
            snapshot = memory.getConstructor(long.class).newInstance((long) SNAPSHOT_SIZE);
            returned = memory.getConstructor(long.class).newInstance(4L);
            invokeInt = function.getMethod("invokeInt", Object[].class);
            getInt = memory.getMethod("getInt", long.class);
            getLong = memory.getMethod("getLong", long.class);
            var pointerValue = pointer.getMethod("nativeValue", pointer);
            Object opened = function.getMethod("invoke", Class.class, Object[].class).invoke(create, pointer,
                new Object[]{wideString.newInstance("\\\\.\\BadlionBacMonitor"), GENERIC_READ, 3, null, OPEN_EXISTING, 0, null});
            long address = (long) pointerValue.invoke(null, opened);
            if (address != 0 && address != -1L && address != 0xffffffffL) handle = opened;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            close();
        }
    }

    @Override
    public synchronized void close() {
        if (handle != null) {
            try {
                invokeInt.invoke(close, (Object) new Object[]{handle});
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
                // Windows closes the handle when the process exits.
            }
        }
        handle = null;
        sampled = false;
    }
}
