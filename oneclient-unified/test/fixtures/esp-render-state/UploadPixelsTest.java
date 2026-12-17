package badlion.test.guard;

import com.google.gson.JsonObject;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import javax.imageio.ImageIO;
import org.badlion.titans.geometry.CapeFrames;
import org.badlion.titans.cosmetics.StaffCosmetics;

/** Exact colors/alpha and real decoder output, independent of the graphics driver. */
public final class UploadPixelsTest {
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    public static void main(String[] args)throws Exception{
        for(int type:new int[]{BufferedImage.TYPE_INT_ARGB,BufferedImage.TYPE_INT_ARGB_PRE,
                BufferedImage.TYPE_4BYTE_ABGR,BufferedImage.TYPE_3BYTE_BGR,BufferedImage.TYPE_BYTE_INDEXED}){
            BufferedImage source=new BufferedImage(32,24,type);
            for(int y=0;y<24;y++)for(int x=0;x<32;x++)source.setRGB(x,y,((x*8)<<24)|((y*11)<<16)|((x*7)<<8)|(y*9));
            int[] expected=source.getRGB(0,0,32,24,null,0,32);
            BufferedImage packed=CapeFrames.uploadImage(source);
            check(packed.getType()==BufferedImage.TYPE_INT_ARGB,"Upload format "+type);
            check(Arrays.equals(expected,(int[])packed.getRaster().getDataElements(0,0,32,24,null)),"Pixels/alpha changed "+type);
            if(type==BufferedImage.TYPE_INT_ARGB)check(packed==source,"Packed frame was copied again");
        }
        BufferedImage privateSource=new BufferedImage(512,512,BufferedImage.TYPE_4BYTE_ABGR);
        privateSource.setRGB(10,20,0x8045ac23);
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();ImageIO.write(privateSource,"png",bytes);
        JsonObject payload=new JsonObject();payload.addProperty("png",Base64.getEncoder().encodeToString(bytes.toByteArray()));
        payload.addProperty("sha256",HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray())));
        BufferedImage decoded=StaffCosmetics.decode("shield",payload,false);
        check(decoded.getType()==BufferedImage.TYPE_INT_ARGB&&decoded.getRGB(10,20)==privateSource.getRGB(10,20),"Private decoder upload pixels");
        try(CapeFrames frames=new CapeFrames()){
            CapeFrames.Frame frame=null;long deadline=System.nanoTime()+5_000_000_000L;
            while(frame==null&&System.nanoTime()<deadline){frame=frames.requestShield("solar_lion",0,30,0xffffff);Thread.sleep(5);}
            check(frame!=null&&frame.image().getType()==BufferedImage.TYPE_INT_ARGB,"Bundled shield decoder upload pixels");
            check(frames.requestShield("solar_lion",0,30,0xffffff)==frame,"Decoded frame was not reused");
        }
        System.out.println("BADLION_UPLOAD_PIXELS_PASS exact colors, alpha, packed reuse, bundled/private decoder");
    }
}
