package badlion.test.guard;

import java.util.*;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL33;
import static badlion.test.TabPerformanceProbe.*;

/** CPU, asynchronous GPU and whole-frame samples in the same owned offline scene. */
public final class VisualBenchmark {
    private static final Map<String,List<Double>> cpu=new LinkedHashMap<>(),gpu=new LinkedHashMap<>(),frames=new LinkedHashMap<>();
    private static final ArrayDeque<int[]> pending=new ArrayDeque<>();
    private static final List<String> labels=new ArrayList<>();
    private static String mode="";
    private static int age;
    private static long start,lastFrame;
    private static int begin,end;
    private static boolean measuring;
    public static void phase(String name,int ticks) {mode=name;age=ticks;if(ticks==0)lastFrame=0;}
    public static void begin() {
        measuring=age>=Integer.getInteger("badlion.test.visualWarmupTicks",40);
        if(!measuring)return;
        start=System.nanoTime();
        if(pending.size()<64){begin=GL15.glGenQueries();end=GL15.glGenQueries();GL33.glQueryCounter(begin,36392);}
    }
    public static void end() {
        if(!measuring)return;
        cpu.computeIfAbsent(mode,k->new ArrayList<>()).add((System.nanoTime()-start)/1e6);
        if(begin!=0){GL33.glQueryCounter(end,36392);int label=labels.indexOf(mode);if(label<0){label=labels.size();labels.add(mode);}pending.add(new int[]{begin,end,label});begin=end=0;}
    }
    public static void frame() {
        long now=System.nanoTime();
        if(age>=Integer.getInteger("badlion.test.visualWarmupTicks",40)&&lastFrame!=0)frames.computeIfAbsent(mode,k->new ArrayList<>()).add((now-lastFrame)/1e6);
        lastFrame=now;
        while(!pending.isEmpty()&&GL15.glGetQueryObjecti(pending.peek()[1],34919)!=0){
            int[] q=pending.remove();double elapsed=(GL33.glGetQueryObjectui64(q[1],34918)-GL33.glGetQueryObjectui64(q[0],34918))/1e6;
            gpu.computeIfAbsent(labels.get(q[2]),k->new ArrayList<>()).add(elapsed);GL15.glDeleteQueries(q[0]);GL15.glDeleteQueries(q[1]);
        }
    }
    private static String stats(List<Double> input){
        if(input==null||input.isEmpty())return "null";
        double[] a=input.stream().mapToDouble(Double::doubleValue).sorted().toArray();
        return "{\"samples\":"+a.length+",\"p50Millis\":"+a[a.length/2]+",\"p95Millis\":"+a[(int)(a.length*.95)]+"}";
    }
    public static void finish(){
        var all=new LinkedHashSet<String>();all.addAll(cpu.keySet());all.addAll(frames.keySet());
        for(String name:all)System.out.println("BADLION_VISUAL_PERFORMANCE {\"mode\":\""+name+"\",\"cpu\":"+stats(cpu.get(name))+",\"gpu\":"+stats(gpu.get(name))+",\"frame\":"+stats(frames.get(name))+"}");
    }
}
