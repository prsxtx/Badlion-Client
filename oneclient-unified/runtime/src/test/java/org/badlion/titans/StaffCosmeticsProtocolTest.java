package org.badlion.titans;

import com.google.gson.*;
import org.badlion.titans.cosmetics.*;
import org.badlion.titans.geometry.CapeFrames;
import java.net.*;
import java.net.http.*;
import java.util.*;

/** Real local HTTP authentication, role transitions and bounded PNG transport. */
public final class StaffCosmeticsProtocolTest {
    private static final UUID A=UUID.fromString("11111111-1111-4111-8111-111111111111"),B=UUID.fromString("22222222-2222-4222-8222-222222222222");
    private static JsonObject json(String text){return new JsonParser().parse(text).getAsJsonObject();}
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static JsonObject local(String root,String route,JsonObject body)throws Exception{
        var response=HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create(root+route)).header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(body.toString())).build(),HttpResponse.BodyHandlers.ofString());
        check(response.statusCode()==200,"Local authority fixture failed");return json(response.body());
    }
    private static void grant(String root,UUID id,String name,String rank)throws Exception{local(root,"/__test/grant",json("{\"uuid\":\""+id+"\",\"name\":\""+name+"\",\"rank\":\""+rank+"\",\"actor\":\"123456789012345678\"}"));}
    private static TitansApi client(String root,UUID id,String name){return new TitansApi(root,id,name,hash->{JsonObject proof=new JsonObject();proof.addProperty("uuid",id.toString());proof.addProperty("name",name);proof.addProperty("serverId",hash);local(root,"/__test/join",proof);});}
    private static void denied(TitansApi api)throws Exception{try{api.staffCosmetics(json("{\"action\":\"catalog\"}"));throw new AssertionError("Non-staff private asset access");}catch(TitansApi.Failure error){check(error.status()==403,"Incorrect staff denial");}}
    public static void main(String[] args)throws Exception{
        String root=args[0];
        try(var alice=client(root,A,"AdinAlice");var bob=client(root,B,"AdinBob")){
            check(alice.account().rank()==Rank.USER,"Wrong default rank");denied(alice);
            grant(root,A,"AdinAlice","admin");grant(root,B,"AdinBob","srmod");
            check(alice.account().rank()==Rank.ADMIN&&bob.account().rank()==Rank.SRMOD,"Staff account proof");
            JsonObject catalog=alice.staffCosmetics(json("{\"action\":\"catalog\"}"));StaffCosmetics.catalog(catalog);
            check(!StaffCosmetics.entries("cape").isEmpty(),"No private entries transported");
            alice.publish(json("{\"cape\":\"staff/photo_001\",\"shield\":\"staff/photo_001\"}"));
            check(bob.snapshot(List.of(A)).getAsJsonObject("profiles").getAsJsonObject(A.toString()).get("cape").isJsonNull(),"Public snapshot disclosed private choice");
            var profiles=bob.staffCosmetics(json("{\"action\":\"profiles\",\"uuids\":[\""+A+"\"]}"));
            check(profiles.getAsJsonObject("profiles").getAsJsonObject(A.toString()).get("cape").getAsString().equals("staff/photo_001"),"Staff viewer could not see authorized wearer");
            for(String kind:List.of("cape","shield"))for(String part:List.of("texture","preview")){
                JsonObject payload=bob.staffCosmetics(json("{\"action\":\"asset\",\"kind\":\""+kind+"\",\"id\":\"staff/photo_001\",\"part\":\""+part+"\"}"));
                var image=StaffCosmetics.decode(kind,payload,part.equals("preview"));StaffCosmetics.image(kind,"staff/photo_001",image,part.equals("preview"));
                check(image.getWidth()>0&&image.getHeight()>0,"Private PNG transport failed");
            }
            try(var frames=new CapeFrames()){
                check(frames.request("staff/photo_001",0,1,0xffffff)!=null,"Private cape frame missing");
                check(frames.requestShield("staff/photo_001",0,1,0xffffff)!=null,"Private shield frame missing");
                check(CapeFrames.shieldModel("staff/photo_001").equals("titans_aegis"),"Private shield geometry missing");
            }
            grant(root,A,"AdinAlice","mod");denied(alice);
            check(bob.staffCosmetics(json("{\"action\":\"profiles\",\"uuids\":[\""+A+"\"]}")).getAsJsonObject("profiles").entrySet().isEmpty(),"Revoked wearer still visible");
            StaffCosmetics.clear();check(StaffCosmetics.image("cape","staff/photo_001")==null,"Session memory not cleared");
            System.out.println("Private staff protocol passed: verified Admin/SrMod, private catalog/PNG transport, public redaction, revocation and frame decoding.");
        }finally{StaffCosmetics.clear();}
    }
}
