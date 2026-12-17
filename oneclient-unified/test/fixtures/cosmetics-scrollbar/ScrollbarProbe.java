package badlion.test;

import net.fabricmc.api.ClientModInitializer;
import java.lang.reflect.*;
import java.util.*;

/** Native, offline UI regression: drag, track click, and hide/reappear on an empty filter. */
public class ScrollbarProbe implements ClientModInitializer {
    protected static Object mc,screen;
    private int tick;
    private float x,top,bottom;
    private double before,dragged;
    private boolean done;
    private static String waitingScreen;
    protected static boolean worldReady() throws Exception {
        if(field(mc,"player")!=null)return true;
        Object current=call(platform(),"currentScreen");
        String name=current==null?"none":current.getClass().getName();
        if(!name.equals(waitingScreen)){
            waitingScreen=name;System.out.println("BADLION_PROBE_WAITING_SCREEN "+name);
            if(current!=null)System.out.println("BADLION_PROBE_SCREEN_TITLE "+call(call(current,"getTitle"),"getString"));
        }
        if(name.equals("net.minecraft.client.gui.screens.ConfirmScreen")&&
            List.of("Upgrading World Completed","Hochstufen der Welt abgeschlossen").contains(call(call(current,"getTitle"),"getString"))){
            call(field(current,"callback"),"accept",true);
            System.out.println("BADLION_PROBE_CONFIRMED_TEST_WORLD_UPGRADE");return false;
        }
        // These warnings concern only the disposable world copied by the runner.
        if(name.equals("net.minecraft.client.gui.screens.worldselection.ConfirmExperimentalFeaturesScreen")||name.equals("net.minecraft.client.gui.screens.BackupConfirmScreen")){
            for(Object child:(List<?>)call(current,"children")){
                try{
                    String label=(String)call(call(child,"getMessage"),"getString");
                    if(label.equals("Proceed")||label.equals("I know what I'm doing!")||label.equals("Continue")){
                        call(child,"onPress");System.out.println("BADLION_PROBE_CONFIRMED_TEST_WORLD_WARNING "+name);break;
                    }
                }catch(NoSuchMethodException notButton){}
            }
        }
        return false;
    }
    protected static Object call(Object object,String name,Object...args)throws Exception {
        Class<?> root=object instanceof Class<?>?(Class<?>)object:object.getClass();
        List<Class<?>> types=new ArrayList<>();types.add(root);
        for(int i=0;i<types.size();i++){
            Class<?> type=types.get(i);if(type.getSuperclass()!=null&&!types.contains(type.getSuperclass()))types.add(type.getSuperclass());
            for(Class<?> face:type.getInterfaces())if(!types.contains(face))types.add(face);
        }
        for(Class<?> type:types)for(Method method:type.getDeclaredMethods())if(method.getName().equals(name)&&method.getParameterCount()==args.length){
            method.setAccessible(true);
            try{return method.invoke(object instanceof Class<?>?null:object,args);}catch(IllegalArgumentException wrongOverload){}
        }
        throw new NoSuchMethodException(root+" "+name+"/"+args.length);
    }
    protected static Object field(Object object,String name)throws Exception {
        for(Class<?> type=object.getClass();type!=null;type=type.getSuperclass())try{
            Field f=type.getDeclaredField(name);f.setAccessible(true);return f.get(object);
        }catch(NoSuchFieldException ignored){}
        throw new NoSuchFieldException(name);
    }
    protected static Object singleton(String name)throws Exception{return Class.forName(name).getField("INSTANCE").get(null);}
    protected static Object platform()throws Exception{return singleton("org.polyfrost.polyplus.client.utils.ClientPlatform");}
    private static Object property(String name)throws Exception{return call(singleton("androidx.compose.ui.semantics.SemanticsProperties"),"get"+name);}
    protected static Object config(Object node,String name)throws Exception {
        try{return call(call(node,"getConfig"),"get",property(name));}catch(InvocationTargetException missing){return null;}
    }
    private static String text(Object node)throws Exception {
        Object value=config(node,"Text");if(value==null)value=config(node,"EditableText");if(value==null)value=config(node,"ContentDescription");
        return value instanceof List<?> list?String.join("",list.stream().map(Object::toString).toList()):value==null?null:value.toString();
    }
    private static void collect(Object node,List<Object> list)throws Exception {
        list.add(node);for(Object child:(List<?>)call(node,"getChildren"))collect(child,list);
    }
    protected static List<Object> nodes()throws Exception {
        screen=call(platform(),"currentScreen");if(screen==null)return List.of();
        Object scene=field(screen,"sceneOrNull");if(scene==null)return List.of();
        List<Object> owners=new ArrayList<>();owners.add(field(scene,"mainOwner"));
        for(Object layer:(List<?>)field(scene,"layers"))owners.add(field(layer,"owner"));
        List<Object> result=new ArrayList<>();
        for(Object owner:owners)if(owner!=null)collect(call(call(owner,"getSemanticsOwner"),"getUnmergedRootSemanticsNode"),result);
        return result;
    }
    protected static Object find(String label)throws Exception {for(Object node:nodes())if(label.equals(text(node)))return node;return null;}
    protected static float bound(Object node,String side)throws Exception{return ((Number)call(call(node,"getBoundsInWindow"),"get"+side)).floatValue();}
    protected static void setText(String placeholder,String value)throws Exception {
        Object node=find(placeholder);check(node!=null,"Missing text field: "+placeholder);
        Object key=call(singleton("androidx.compose.ui.semantics.SemanticsActions"),"getSetText");
        Object text=Class.forName("androidx.compose.ui.text.AnnotatedString").getConstructor(String.class,List.class,List.class).newInstance(value,List.of(),List.of());
        while(node!=null){
            try {
                Object action=call(call(call(node,"getConfig"),"get",key),"getAction");
                if(action!=null){check(Boolean.TRUE.equals(call(action,"invoke",text)),"Text field edit failed");return;}
            }catch(InvocationTargetException missing){}
            node=call(node,"getParent");
        }
        throw new AssertionError("No edit action for "+placeholder);
    }
    private static void move(float px,float py)throws Exception {
        Object packed=call(Class.forName("androidx.compose.ui.geometry.OffsetKt"),"Offset",px,py);
        Object offset=call(Class.forName("androidx.compose.ui.geometry.Offset"),"box-impl",packed);
        for(Class<?> c=screen.getClass();c!=null;c=c.getSuperclass())try{Field f=c.getDeclaredField("testPointer");f.setAccessible(true);f.set(screen,offset);return;}catch(NoSuchFieldException ignored){}
        throw new NoSuchFieldException("testPointer");
    }
    protected static void button(boolean down)throws Exception {
        int left=Class.forName("com.mojang.blaze3d.platform.InputConstants").getField("MOUSE_BUTTON_LEFT").getInt(null);
        Class<?> info=Class.forName("net.minecraft.client.input.MouseButtonInfo");
        Object button=info.getConstructor(int.class,int.class).newInstance(left,0);
        Object offset=field(screen,"testPointer");
        long packed=((Number)call(offset,"unbox-impl")).longValue();
        float px=Float.intBitsToFloat((int)(packed>>32)),py=Float.intBitsToFloat((int)packed);
        Object event=Class.forName("net.minecraft.client.input.MouseButtonEvent").getConstructor(double.class,double.class,info).newInstance((double)px,(double)py,button);
        if(down)call(screen,"mouseClicked",event,false);else call(screen,"mouseReleased",event);
    }
    protected static void click(String label)throws Exception {
        Object node=find(label);check(node!=null,"Missing button: "+label);
        move((bound(node,"Left")+bound(node,"Right"))/2,(bound(node,"Top")+bound(node,"Bottom"))/2);button(true);
    }
    private void search(String value)throws Exception {
        Object key=call(singleton("androidx.compose.ui.semantics.SemanticsActions"),"getSetText");
        Object text=Class.forName("androidx.compose.ui.text.AnnotatedString").getConstructor(String.class,List.class,List.class).newInstance(value,List.of(),List.of());
        for(Object node:nodes()){
            if(bound(node,"Top")<top-100||bound(node,"Top")>top||bound(node,"Left")<300||bound(node,"Right")>x+10)continue;
            Object action;
            try{action=call(call(node,"getConfig"),"get",key);}catch(InvocationTargetException missing){continue;}
            Object setter=call(action,"getAction");
            check(setter!=null&&Boolean.TRUE.equals(call(setter,"invoke",text)),"Search text action failed");return;
        }
        throw new AssertionError("Cosmetic search field not found");
    }
    private double scrollPosition()throws Exception {
        for(Object node:nodes()){
            Object range=config(node,"VerticalScrollAxisRange");
            if(range!=null&&bound(node,"Right")>x-40&&bound(node,"Left")<x-50&&Math.abs(bound(node,"Top")-top)<15&&Math.abs(bound(node,"Bottom")-bottom)<15)
                return ((Number)call(call(range,"getValue"),"invoke")).doubleValue();
        }
        throw new AssertionError("Cosmetic list scroll semantics missing");
    }
    protected static void shot()throws Exception{call(Class.forName("net.minecraft.client.Screenshot"),"grab",mc,false);}
    protected static void check(boolean value,String reason){if(!value)throw new AssertionError(reason);}
    @Override public void onInitializeClient(){
        try{
            mc=net.fabricmc.loader.api.FabricLoader.getInstance().getGameInstance();
            Class.forName("org.polyfrost.oneconfig.api.event.v1.EventManager").getMethod("register",Class.class,Runnable.class)
                .invoke(null,Class.forName("org.polyfrost.oneconfig.api.event.v1.events.TickEvent$End"),(Runnable)this::step);
        }catch(Exception e){throw new IllegalStateException(e);}
    }
    private void step(){
        if(done)return;
        try{
            if(field(mc,"player")==null)return;
            tick++;
            if(tick==40)call(singleton("org.polyfrost.polyplus.client.gui.PolyPlusOneConfigIntegration"),"openCosmetics");
            if(tick==75){check(find("Scroll cosmetics")!=null,"No scrollbar on hats");click("Capes");}
            if(tick==77)button(false);
            if(tick==100){
                Object bar=find("Scroll cosmetics");check(bar!=null,"No scrollbar on capes");
                x=(bound(bar,"Left")+bound(bar,"Right"))/2;top=bound(bar,"Top");bottom=bound(bar,"Bottom");
                before=scrollPosition();check(bottom-top>60,"Scrollbar has no usable height");shot();
                System.out.println("BADLION_SCROLLBAR_TOP x="+x+" top="+top+" bottom="+bottom+" position="+before);
            }
            if(tick==105){move(x,top+16);button(true);}
            if(tick>105&&tick<=125)move(x,top+16+(bottom-top-40)*(tick-105)/20f);
            if(tick==128)button(false);
            if(tick==150){dragged=scrollPosition();check(dragged>before+1,"Dragging the thumb did not scroll the cosmetics");shot();move(x,top+40);button(true);}
            if(tick==153)button(false);
            if(tick==175){check(scrollPosition()<dragged,"Clicking the track did not scroll back");search("___scrollbar-empty-fixture___");}
            if(tick==200){check(find("Scroll cosmetics")==null,"Scrollbar remained interactive for an empty list");shot();search("");}
            if(tick==225){check(find("Scroll cosmetics")!=null,"Scrollbar did not return after clearing the filter");System.out.println("BADLION_COSMETICS_SCROLLBAR_PASS {\"dragged\":true,\"trackClick\":true,\"emptyFilter\":true,\"restored\":true}");done=true;System.exit(0);}
        }catch(Throwable failure){failure.printStackTrace();System.out.println("BADLION_COSMETICS_SCROLLBAR_FAIL "+failure);done=true;System.exit(1);}
    }
}
