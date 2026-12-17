package badlion.test;

import java.util.*;

/** Local integrated-world experiment; never connects to a multiplayer server. */
public final class F5FrameProbe extends ScrollbarProbe {
    private static F5FrameProbe active;
    public static void nativeFrame(){if(active!=null)active.frame();}
    private int ticks, phase = -1;
    private long started, previous, excludeUntil;
    private Object look, empty;
    private Object expectedCamera;
    private Object hud;
    private final long[][] samples = new long[3][30000];
    private final int[] counts = new int[3];
    private boolean done, captured;
    @Override public void onInitializeClient() {
        try {
            mc=net.fabricmc.loader.api.FabricLoader.getInstance().getGameInstance();
            active=this;
            Class<?> events=Class.forName("org.polyfrost.oneconfig.api.event.v1.EventManager");
            events.getMethod("register",Class.class,Runnable.class).invoke(null,Class.forName("org.polyfrost.oneconfig.api.event.v1.events.TickEvent$End"),(Runnable)this::step);
        } catch(Exception error){throw new IllegalStateException(error);}
    }
    private void perspective(boolean third) throws Exception {
        Object options=field(mc,"options");Class<?> type=Class.forName("net.minecraft.client.CameraType");
        expectedCamera=type.getField(third?"THIRD_PERSON_BACK":"FIRST_PERSON").get(null);
        call(options,"setCameraType",expectedCamera);
    }
    private void equip(Object selected) throws Exception {
        Object service=singleton("org.polyfrost.polyplus.client.titans.TitansService");
        call(service,"equip",selected);
        Object actual=call(service,"selection");
        // Equip normalizes optional emote/hologram fields. Compare the rendered
        // slots rather than requiring identical presence of unrelated nulls.
        for(String kind:List.of("cape","hat","wings","shield","companion")) {
            String accessor=kind.equals("hat")||kind.equals("companion")?"wardrobeId":"id";
            check(Objects.equals(call(selected,accessor,kind),call(actual,accessor,kind)),
                "The local test slot "+kind+" was not retained: expected="+selected+" actual="+actual);
        }
    }
    private void step(){
        if(done)return;
        try {
            if(!worldReady())return;
            if(++ticks==20){
                check(call(mc,"getSingleplayerServer")!=null,"Frame experiment requires an integrated server");
                call(platform(),"setScreen",(Object)null);
            }
            if(ticks>=40 && phase<0){
                // Player creation can precede the end of the loading screen. Only
                // start warmup after the game actually presents an unobstructed view.
                Object loading = call(platform(),"currentScreen");
                if (loading != null) {
                    if (ticks == 40) System.out.println("BADLION_FRAME_WAIT " + loading.getClass().getName());
                    check(ticks < 600, "World still covered by " + loading.getClass().getName());
                    return;
                }
                Object options=field(mc,"options");
                call(call(options,"framerateLimit"),"set",Integer.valueOf(240));
                call(call(options,"enableVsync"),"set",false);
                call(call(options,"renderDistance"),"set",Integer.valueOf(6));
                call(call(options,"simulationDistance"),"set",Integer.valueOf(5));
                Class<?> inactivity=Class.forName("net.minecraft.client.InactivityFpsLimit");
                call(call(options,"inactivityFpsLimit"),"set",inactivity.getField("MINIMIZED").get(null));
                var pause=options.getClass().getDeclaredField("pauseOnLostFocus");pause.setAccessible(true);pause.setBoolean(options,false);
                hud=field(field(mc,"gui"),"hud");
                if(!(Boolean)call(hud,"isHidden"))call(hud,"toggle");
                Object player=field(mc,"player");
                call(player,"setNoGravity",true);
                call(player,"setDeltaMovement",0d,0d,0d);
                call(player,"setPos",0.5d,90d,0.5d);
                call(player,"setYRot",0f);call(player,"setXRot",10f);call(player,"setYHeadRot",0f);call(player,"setYBodyRot",0f);
                Object server=call(mc,"getSingleplayerServer");
                Object uuid=call(player,"getUUID");
                call(server,"execute",(Runnable)()->{
                    try{
                        Object remote=call(call(server,"getPlayerList"),"getPlayer",uuid);
                        call(remote,"setNoGravity",true);
                        call(remote,"setDeltaMovement",0d,0d,0d);
                        call(remote,"setYRot",0f);call(remote,"setXRot",10f);
                        call(remote,"teleportTo",0.5d,90d,0.5d);
                    }
                    catch(Exception failure){throw new IllegalStateException(failure);}
                });
                Class<?> config=Class.forName("org.polyfrost.polyplus.client.PolyPlusCosmeticsConfig");
                call(config,"setTitansShareLook",false);
                Class<?> selection=Class.forName("org.badlion.titans.cosmetics.Selection");
                empty=call(selection,"empty");look=empty;
                Class<?> catalog=Class.forName("org.badlion.titans.cosmetics.CosmeticCatalog");
                for(String kind:List.of("cape","hat","wings","shield","companion")) {
                    for(Object entry:(List<?>)call(catalog,"entries",kind)) {
                        String id=(String)call(entry,"id");
                        if(id.startsWith("staff_")||call(catalog,"seasonalTheme",id)!=null)continue;
                        if(kind.equals("hat")&&call(entry,"model")==null)continue;
                        look=call(look,"withId",kind,id);break;
                    }
                }
                equip(look);perspective(true);started=System.nanoTime();phase=0;
                System.out.println("BADLION_FRAME_LOOK "+look);
            }
            if(phase<0)return;
            Object current = call(platform(),"currentScreen");
            if (current != null) throw new AssertionError("Unexpected screen during benchmark: " + current.getClass().getName());
            Object options=field(mc,"options");
            check(call(options,"getCameraType")==expectedCamera,"Perspective changed during the benchmark");
            check((Boolean)call(hud,"isHidden"),"HUD state changed during the benchmark");
            Object player=field(mc,"player");
            long elapsed=System.nanoTime()-started;
            if (phase==0 && elapsed<2_000_000_000L) return; // settle the integrated server's spawn correction
            double x=((Number)call(player,"getX")).doubleValue(), y=((Number)call(player,"getY")).doubleValue(), z=((Number)call(player,"getZ")).doubleValue();
            if (Math.abs(x-.5)>=.05 || Math.abs(y-90)>=.05 || Math.abs(z-.5)>=.05)
                throw new AssertionError("Player moved during the benchmark: "+x+" "+y+" "+z);
            if(phase==0&&elapsed>=60_000_000_000L){phase=1;started=System.nanoTime();previous=0;perspective(false);}
            else if(phase==1&&elapsed>=30_000_000_000L){phase=2;started=System.nanoTime();previous=0;equip(empty);perspective(true);captured=false;}
            else if(phase==2&&elapsed>=30_000_000_000L){phase=3;started=System.nanoTime();previous=0;equip(look);perspective(true);captured=false;}
            else if(phase==3&&elapsed>=30_000_000_000L){
                for(int count:counts)check(count>=100,"Too few native frame samples: "+Arrays.toString(counts));
                System.out.println("BADLION_FRAME_RESULT {\"firstPerson\":"+summary(0)+",\"thirdPersonEmpty\":"+summary(1)+",\"thirdPersonCosmetics\":"+summary(2)+"}");
                done=true;System.exit(0);
            }
            if((phase==2||phase==3)&&System.nanoTime()-started>=15_000_000_000L&&!captured){excludeUntil=System.nanoTime()+1_000_000_000L;shot();captured=true;}
        }catch(Throwable error){error.printStackTrace();System.out.println("BADLION_FRAME_FAIL "+error);done=true;System.exit(1);}
    }
    private void frame(){
        long now=System.nanoTime();
        if(phase>=1&&phase<=3&&now-started>=3_000_000_000L&&previous>=excludeUntil&&previous!=0){
            int index=phase-1;if(counts[index]<samples[index].length)samples[index][counts[index]++]=now-previous;
            if(now-previous>50_000_000L)System.out.println("BADLION_FRAME_SLOW phase="+phase+" ms="+((now-previous)/1_000_000d)+" epochMs="+System.currentTimeMillis());
        }
        previous=now;
    }
    private String summary(int index){
        long[] values=Arrays.copyOf(samples[index],counts[index]);Arrays.sort(values);long total=0;int slow=0;
        for(long value:values){total+=value;if(value>50_000_000L)slow++;}
        return String.format(Locale.ROOT,"{\"frames\":%d,\"fps\":%.2f,\"medianMs\":%.3f,\"p95Ms\":%.3f,\"p99Ms\":%.3f,\"maxMs\":%.3f,\"over50ms\":%d}",values.length,values.length*1e9/total,values[values.length/2]/1e6,values[(int)Math.ceil(values.length*.95)-1]/1e6,values[(int)Math.ceil(values.length*.99)-1]/1e6,values[values.length-1]/1e6,slow);
    }
}
