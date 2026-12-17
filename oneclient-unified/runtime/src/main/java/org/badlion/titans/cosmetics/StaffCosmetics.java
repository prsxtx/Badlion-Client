package org.badlion.titans.cosmetics;

import com.google.gson.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.security.MessageDigest;
import java.util.*;
import javax.imageio.ImageIO;

/** Authenticated session memory only. No private image is a classpath or disk resource. */
public final class StaffCosmetics {
    private static volatile Map<String, CosmeticCatalog.Entry> entries = Map.of();
    private static final Map<String, BufferedImage> images = new LinkedHashMap<>(32,.75f,true);
    private static final Map<String, byte[]> previews = new LinkedHashMap<>(128,.75f,true);
    private static volatile long revision;
    private StaffCosmetics() {}
    public static boolean privateId(String id) { return id != null && id.startsWith("staff/"); }
    public static boolean validId(String kind,String id) { return (kind.equals("cape") || kind.equals("shield")) && id != null && id.matches("staff/(photo|art)_[0-9]{3}"); }
    public static CosmeticCatalog.Entry get(String kind,String id) { return entries.get(kind+":"+id); }
    public static List<CosmeticCatalog.Entry> entries(String kind) { return entries.values().stream().filter(e->e.kind().equals(kind)).toList(); }
    public static long revision() { return revision; }
    public static synchronized void catalog(JsonObject input) {
        JsonArray list=input.getAsJsonArray("entries");
        if(list==null || list.size()>256)throw new IllegalArgumentException("Invalid private catalog");
        Map<String,CosmeticCatalog.Entry> next=new LinkedHashMap<>();
        for(JsonElement item:list){JsonObject value=item.getAsJsonObject();String kind=value.get("kind").getAsString(),id=value.get("id").getAsString(),label=value.get("label").getAsString();
            if(!validId(kind,id)||label.length()>64||label.chars().anyMatch(c->c<32))throw new IllegalArgumentException("Invalid private entry");
            if(next.put(kind+":"+id,new CosmeticCatalog.Entry(kind,id,label,kind.equals("shield")?"titans_aegis":null,"body",List.of(),1,false,new JsonObject()))!=null)throw new IllegalArgumentException("Duplicate private entry");
        }
        if(!next.equals(entries)){entries=Collections.unmodifiableMap(next);revision++;}
    }
    public static BufferedImage decode(String kind,JsonObject input,boolean preview)throws Exception {
        String encoded=input.get("png").getAsString();
        if(encoded.length()>430_000)throw new IOException("Private image budget");
        byte[] bytes=Base64.getDecoder().decode(encoded);
        if(bytes.length>320_000||!HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)).equals(input.get("sha256").getAsString()))throw new IOException("Private image checksum");
        try(var stream=ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))){
            var readers=ImageIO.getImageReaders(stream);if(!readers.hasNext())throw new IOException("Invalid private PNG");var reader=readers.next();
            try{if(!reader.getFormatName().equalsIgnoreCase("png"))throw new IOException("Private PNG required");reader.setInput(stream);
                int w=reader.getWidth(0),h=reader.getHeight(0);
                if(preview ? w<1||h<1||w>160||h>256 : kind.equals("cape") ? w!=1024||h!=512 : w!=512||h!=512)throw new IOException("Private image dimensions");
                return org.badlion.titans.geometry.CapeFrames.uploadImage(reader.read(0));
            }finally{reader.dispose();}
        }
    }
    public static synchronized void image(String kind,String id,BufferedImage image,boolean preview) {
        if(get(kind,id)==null)return;
        if(preview){try{var out=new ByteArrayOutputStream();ImageIO.write(image,"png",out);previews.put(kind+":"+id,out.toByteArray());}catch(IOException error){return;}trim(previews,160);}
        else{images.put(kind+":"+id,image);trim(images,32);}
        revision++;
    }
    private static void trim(Map<?,?> map,int limit){while(map.size()>limit)map.remove(map.keySet().iterator().next());}
    public static synchronized BufferedImage image(String kind,String id){return images.get(kind+":"+id);}
    public static synchronized byte[] preview(String kind,String id){byte[] data=previews.get(kind+":"+id);return data==null?null:data.clone();}
    public static synchronized void clear(){if(!entries.isEmpty()||!images.isEmpty()||!previews.isEmpty())revision++;entries=Map.of();images.clear();previews.clear();}
}
