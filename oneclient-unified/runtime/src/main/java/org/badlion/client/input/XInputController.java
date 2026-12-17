package org.badlion.client.input;

import java.lang.reflect.Method;
import java.nio.file.Path;

/** Optional Windows XInput reader, using Minecraft's existing JNA at runtime. Does not send OS input. */
public final class XInputController {
    public record State(int buttons, int leftTrigger, int rightTrigger, double leftX, double leftY, double rightX, double rightY) {}
    private Object function, memory;
    private Method invoke, getShort, getByte;
    private boolean attempted;
    public State read(int device) {
        if (device < 0 || device > 3) return null;
        if (!attempted) initialize();
        if (function == null) return null;
        try {
            int result = ((Number)invoke.invoke(function, (Object)new Object[]{device, memory})).intValue();
            if (result != 0) return null;
            return new State(word(4) & 0xFFFF, ((Number)getByte.invoke(memory, 6L)).intValue() & 255,
                ((Number)getByte.invoke(memory, 7L)).intValue() & 255, axis(word(8)), axis(word(10)), axis(word(12)), axis(word(14)));
        } catch (ReflectiveOperationException | LinkageError unavailable) { function = null; return null; }
    }
    public static double axis(short value) { return value < 0 ? value / 32768.0 : value / 32767.0; }
    private short word(long offset) throws ReflectiveOperationException { return ((Number)getShort.invoke(memory, offset)).shortValue(); }
    private void initialize() {
        attempted = true;
        if (!System.getProperty("os.name", "").startsWith("Windows")) return;
        try {
            Class<?> library = Class.forName("com.sun.jna.NativeLibrary"), mem = Class.forName("com.sun.jna.Memory"), fn = Class.forName("com.sun.jna.Function");
            for (String dll : new String[]{"XInput1_4.dll", "XInput9_1_0.dll"}) {
                try {
                    Object loaded = library.getMethod("getInstance", String.class).invoke(null, Path.of(System.getenv("SystemRoot"), "System32", dll).toString());
                    function = library.getMethod("getFunction", String.class, int.class).invoke(loaded, "XInputGetState", fn.getField("ALT_CONVENTION").getInt(null)); break;
                } catch (ReflectiveOperationException ignored) { }
            }
            if (function == null) return;
            memory = mem.getConstructor(long.class).newInstance(16L);
            getShort = mem.getMethod("getShort", long.class); getByte = mem.getMethod("getByte", long.class);
            invoke = fn.getMethod("invokeInt", Object[].class);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) { function = null; }
    }
}
