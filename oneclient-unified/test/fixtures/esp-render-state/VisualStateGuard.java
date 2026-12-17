package badlion.test.guard;

import java.lang.reflect.Field;
import java.util.Map;

/** Stops before unsafe native drawing, so the old release can fail without a GPU crash. */
public final class VisualStateGuard {
    public static int checkedModels;
    public static int checkedPasses;

    public static void beforeEffectDraw() {
        if (!"1.8.9".equals(System.getProperty("badlion.test.mc"))) return;
        try {
            boolean alpha = (boolean)Class.forName("org.lwjgl.opengl.GL11").getMethod("glIsEnabled", int.class).invoke(null, 3008);
            if (alpha) throw new AssertionError("ESP_ALPHA_LEAK: alpha test would discard distance-field pixels");
            checkedPasses++;
            if (checkedPasses == 4 || checkedPasses % 500 == 0)
                System.out.println("BADLION_ESP_ALPHA_GUARD_PASS passes=" + checkedPasses);
        } catch (ReflectiveOperationException error) { throw new IllegalStateException(error); }
    }

    public static void checkVisibleField() throws Exception {
        Class<?> renderer=Class.forName("org.polyfrost.polyplus.client.admin.visual.VisualGl");
        Field rows=renderer.getDeclaredField("rows");rows.setAccessible(true);
        Object target=rows.get(renderer.getField("INSTANCE").get(null));
        int texture=(int)target.getClass().getMethod("getTexture").invoke(target);
        int width=(int)target.getClass().getMethod("getWidth").invoke(target);
        int height=(int)target.getClass().getMethod("getHeight").invoke(target);
        Class<?> gl=Class.forName("org.lwjgl.opengl.GL11");
        var get=gl.getMethod("glGetInteger",int.class);var bind=gl.getMethod("glBindTexture",int.class,int.class);
        var store=gl.getMethod("glPixelStorei",int.class,int.class);
        int previous=(int)get.invoke(null,32873);int[] keys={3333,3330,3331,3332};int[] values=new int[keys.length];
        java.nio.ByteBuffer bytes=java.nio.ByteBuffer.allocateDirect(width*height*4);
        try {
            for(int i=0;i<keys.length;i++){values[i]=(int)get.invoke(null,keys[i]);store.invoke(null,keys[i],i==0?1:0);}
            bind.invoke(null,3553,texture);
            gl.getMethod("glGetTexImage",int.class,int.class,int.class,int.class,java.nio.ByteBuffer.class).invoke(null,3553,0,6408,5121,bytes);
        } finally {
            bind.invoke(null,3553,previous);
            for(int i=0;i<keys.length;i++)store.invoke(null,keys[i],values[i]);
        }
        int colored=0;for(int i=0;i<width*height;i++)if(bytes.get(i*4)!=0||bytes.get(i*4+1)!=0||bytes.get(i*4+2)!=0)colored++;
        if(colored<20)throw new AssertionError("ESP_FIELD_EMPTY: legacy glow silhouette was discarded");
        System.out.println("BADLION_ESP_VISIBLE_FIELD_PASS pixels="+colored);
    }

    public static void beforeModel() {
        if (!"1.8.9".equals(System.getProperty("badlion.test.mc"))) return;
        try {
            Class<?> renderer = Class.forName("org.polyfrost.polyplus.client.admin.visual.VisualGl");
            Object instance = renderer.getField("INSTANCE").get(null);
            Field vao = renderer.getDeclaredField("vao"); vao.setAccessible(true);
            Field programs = renderer.getDeclaredField("programs"); programs.setAccessible(true);
            var query = Class.forName("org.lwjgl.opengl.GL11").getMethod("glGetInteger", int.class);
            int actualVao = (int)query.invoke(null, 34229);
            int actualProgram = (int)query.invoke(null, 35725);
            int effectVao = vao.getInt(instance);
            if (effectVao != 0 && actualVao == effectVao)
                throw new AssertionError("ESP_STATE_LEAK: fullscreen VAO reached a native entity model");
            if (((Map<?, ?>)programs.get(instance)).containsValue(actualProgram))
                throw new AssertionError("ESP_STATE_LEAK: composite shader reached a native entity model");
            checkedModels++;
            if (checkedModels == 4 || checkedModels % 500 == 0)
                System.out.println("BADLION_ESP_STATE_GUARD_PASS models=" + checkedModels);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("ESP state regression guard failed", error);
        }
    }
}
