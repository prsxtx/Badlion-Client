package org.badlion.titans.geometry;

import org.badlion.titans.cosmetics.CosmeticCatalog;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import javax.imageio.ImageIO;

/** At most 64 CPU frames and 16 pending decodes, on one worker. Render callers never wait. */
public final class CapeFrames implements AutoCloseable {
    public static final int WIDTH=1024,HEIGHT=512;
    public record Frame(String key,BufferedImage image){}
    private record Key(String kind,String id,long step,int fps,int color,boolean compact){}
    private final Map<Key,CompletableFuture<Frame>> cache=new LinkedHashMap<>(64,.75f,true);
    private final AtomicInteger pending=new AtomicInteger();
    private final Set<String> broken=new HashSet<>();
    private long generation;
    private final ThreadPoolExecutor decoder=new ThreadPoolExecutor(1,1,0,TimeUnit.MILLISECONDS,new ArrayBlockingQueue<>(16),r->{Thread thread=new Thread(r,"badlion-cape-frames");thread.setDaemon(true);return thread;});
    public static boolean supported(String id){var entry=CosmeticCatalog.get("cape",id);return entry!=null&&(org.badlion.titans.cosmetics.StaffCosmetics.privateId(id)||!entry.frames().isEmpty()||id.equals("adin")||id.equals("adin_animated")||id.startsWith("collection/titans_")&&SetArtwork.IDS.contains(id.substring(18)));}
    public static boolean supportedShield(String id){var entry=CosmeticCatalog.get("shield",id);return entry!=null&&(org.badlion.titans.cosmetics.StaffCosmetics.privateId(id)||!entry.frames().isEmpty()||id.startsWith("titans_")&&SetArtwork.IDS.contains(id.substring(7)));}
    public static String shieldModel(String id){var entry=CosmeticCatalog.get("shield",id);if(entry==null)return null;if(entry.model()!=null)return entry.model();if(!supportedShield(id))return null;String set=id.substring(7);return SeasonalCollection.IDS.contains(set)?"festive_"+set:AtelierCollection.IDS.contains(set)?"atelier_"+set:"titans_aegis";}
    public Frame request(String id,double seconds,int fps,int color){return request(id,seconds,fps,color,false);}
    public Frame request(String id,double seconds,int fps,int color,boolean compact){return requestKind("cape",id,seconds,fps,color,compact);}
    public Frame requestShield(String id,double seconds,int fps,int color){return requestKind("shield",id,seconds,fps,color,false);}
    static BufferedImage thumbnailFrame(String kind, String id) throws IOException {
        var entry = CosmeticCatalog.get(kind, id);
        if (entry == null || !(kind.equals("cape") ? supported(id) : supportedShield(id))) return null;
        int fps = entry.fps();
        long step = entry.frames().isEmpty() ? (id.equals("adin_animated") ? fps * 5L : fps) : entry.frames().size() / 3;
        return decode(new Key(kind, id, step, fps, 0xffffff, false));
    }
    private synchronized Frame requestKind(String kind,String id,double seconds,int fps,int color,boolean compact){
        if(org.badlion.titans.cosmetics.StaffCosmetics.privateId(id)){
            var image=org.badlion.titans.cosmetics.StaffCosmetics.image(kind,id);
            return image==null?null:new Frame(kind+":"+id,image);
        }
        if(!(kind.equals("cape")?supported(id):supportedShield(id))||broken.contains(kind+":"+id)||decoder.isShutdown())return null;
        if(!Double.isFinite(seconds)||fps<1||fps>60||color<0||color>0xffffff)throw new IllegalArgumentException("Cape animation options");
        var entry=CosmeticCatalog.get(kind,id);
        long step=(long)(Math.max(0,seconds)*fps);
        if(!entry.frames().isEmpty())step=Math.floorMod(step,entry.frames().size());
        if(id.equals("adin"))step=0;
        Key key=new Key(kind,id,step,entry.frames().isEmpty()?fps:0,color,compact);CompletableFuture<Frame> future=cache.get(key);
        if(future==null){
            if(pending.get()>=16)return null;
            var created=new CompletableFuture<Frame>();future=created;cache.put(key,created);pending.incrementAndGet();
            long epoch=generation;
            try{decoder.execute(()->{try{created.complete(new Frame(key.toString(),decode(key)));}catch(Exception error){synchronized(this){if(generation==epoch)broken.add(kind+":"+id);}created.completeExceptionally(error);}finally{pending.decrementAndGet();}});}
            catch(RejectedExecutionException error){pending.decrementAndGet();cache.remove(key);return null;}
            trim();
        }
        try{return future.getNow(null);}catch(CompletionException error){return null;}
    }
    private void trim(){while(cache.size()>64){var iterator=cache.entrySet().iterator();boolean removed=false;while(iterator.hasNext()){var item=iterator.next();if(item.getValue().isDone()){iterator.remove();removed=true;break;}}if(!removed)break;}}
    private static BufferedImage decode(Key key)throws IOException{
        var entry=CosmeticCatalog.get(key.kind,key.id);BufferedImage image;
        if(!entry.frames().isEmpty()){
            String frame=entry.frames().get((int)key.step);
            try(var input=CapeFrames.class.getResourceAsStream(CosmeticCatalog.resource(frame))){if(input==null)throw new IOException("Missing bundled artwork");image=ImageIO.read(input);if(image==null||(long)image.getWidth()*image.getHeight()>16_777_216)throw new IOException("Artwork image budget");if(key.kind.equals("cape"))image=normalize(image,key.compact);}
        }else if(key.kind.equals("shield")){
            var surface=new NativeImage(256,256,true);synchronized(SetArtwork.class){SetArtwork.paint(key.id.substring(7),surface,0,0,256,256,key.step/(double)key.fps);}image=surface.image();
        }else if(key.id.startsWith("collection/titans_")){
            String set=key.id.substring(18);var surface=CapeLayout.canvas(16,0xff101523);
            synchronized(SetArtwork.class){SetArtwork.paint(set,surface,16,16,160,256,key.step/(double)key.fps);}
            for(int y=0;y<256;y++)for(int x=0;x<160;x++)surface.setPixel(192+159-x,16+y,surface.getPixel(16+x,16+y));image=surface.image();
        }else{
            var surface=CapeLayout.canvas(16,CapeArt.BACKGROUND);
            synchronized(CapeArt.class){CapeLayout.stamp(surface,CapeArt.paint(key.id.equals("adin")?5f:(float)((key.step/(double)key.fps)%8),0xff5ac8ed),16);}image=surface.image();
        }
        if(key.color!=0xffffff){int w=image.getWidth(),h=image.getHeight();int[] pixels=image.getRGB(0,0,w,h,null,0,w);for(int i=0;i<pixels.length;i++){int p=pixels[i];pixels[i]=(p&0xff000000)|((p>>16&255)*(key.color>>16&255)/255)<<16|((p>>8&255)*(key.color>>8&255)/255)<<8|(p&255)*(key.color&255)/255;}image.setRGB(0,0,w,h,pixels,0,w);}
        return uploadImage(image);
    }
    /** Decoder-side conversion: texture uploads must only copy packed pixels. */
    public static BufferedImage uploadImage(BufferedImage image){
        if(image.getType()==BufferedImage.TYPE_INT_ARGB)return image;
        int w=image.getWidth(),h=image.getHeight();
        BufferedImage packed=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);
        if(image.isAlphaPremultiplied()){
            packed.setRGB(0,0,w,h,image.getRGB(0,0,w,h,null,0,w),0,w);
        }else{
            Graphics2D graphics=packed.createGraphics();
            try{graphics.setComposite(AlphaComposite.Src);graphics.drawImage(image,0,0,null);}finally{graphics.dispose();}
        }
        return packed;
    }
    public static BufferedImage normalize(BufferedImage source){return normalize(source,false);}
    private static BufferedImage normalize(BufferedImage source,boolean smaller){
        if(source==null)throw new IllegalArgumentException("Invalid cape PNG");
        int w=source.getWidth(),h=source.getHeight();boolean compact=w%22==0&&h%23==0&&w/22==h/23;
        if((long)w*h>16_777_216||!compact&&(w!=2*h||w%64!=0))throw new IllegalArgumentException("Unsupported cape atlas");
        int scale = smaller ? 2 : 1;
        BufferedImage result=new BufferedImage(WIDTH/scale,HEIGHT/scale,BufferedImage.TYPE_INT_ARGB);Graphics2D graphics=result.createGraphics();
        try{graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);graphics.drawImage(source,0,0,(compact?352:WIDTH)/scale,(compact?368:HEIGHT)/scale,null);}finally{graphics.dispose();}
        return result;
    }
    public synchronized int cached(){return cache.size();}public int pending(){return pending.get();}
    public Frame latest(String id,int fps,int color){return latest(id,fps,color,false);}
    public Frame latest(String id,int fps,int color,boolean compact){return latestKind("cape",id,fps,color,compact);}
    public Frame latestShield(String id,int fps,int color){return latestKind("shield",id,fps,color,false);}
    private synchronized Frame latestKind(String kind,String id,int fps,int color,boolean compact){
        Frame found=null;
        for(var entry:cache.entrySet()) {
            Key key = entry.getKey();
            if(key.kind.equals(kind)&&key.id.equals(id)&&(key.fps==0||key.fps==fps)&&key.color==color&&key.compact==compact&&entry.getValue().isDone()&&!entry.getValue().isCompletedExceptionally())
                found=entry.getValue().getNow(null);
        }
        return found;
    }
    public synchronized Set<String> broken(){return Set.copyOf(broken);}
    public synchronized void clear(){generation++;cache.clear();broken.clear();}
    @Override public synchronized void close(){decoder.shutdownNow();cache.clear();broken.clear();}
}
