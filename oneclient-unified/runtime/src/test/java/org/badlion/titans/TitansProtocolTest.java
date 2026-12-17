package org.badlion.titans;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/** Exercises the actual local Node service; no Minecraft credentials or production mutations. */
public final class TitansProtocolTest {
    private static final UUID A=UUID.fromString("11111111-1111-4111-8111-111111111111"), B=UUID.fromString("22222222-2222-4222-8222-222222222222");
    private static int checks;
    private static void check(boolean condition,String description){checks++;if(!condition)throw new AssertionError(description);}
    private static JsonObject json(String text){return new JsonParser().parse(text).getAsJsonObject();}
    private static SocialState social(TitansApi client,UUID owner)throws Exception{return SocialState.parse(client.friends(),client.community(json("{\"action\":\"parties\"}")),owner);}
    private static JsonObject partyAction(String action,SocialState.Party party){JsonObject body=new JsonObject();body.addProperty("action",action);body.addProperty("party",party.id());body.addProperty("revision",party.revision());return body;}
    private static JsonObject local(String endpoint,String route,JsonObject body)throws Exception{
        HttpResponse<String> response=HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create(endpoint+route)).timeout(Duration.ofSeconds(5))
            .header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(body.toString())).build(),HttpResponse.BodyHandlers.ofString());
        check(response.statusCode()==200,"local fixture action");return json(response.body());
    }
    private static TitansApi client(String endpoint,UUID id,String name,AtomicInteger joins){
        return new TitansApi(endpoint,id,name,hash->{joins.incrementAndGet();JsonObject proof=new JsonObject();proof.addProperty("uuid",id.toString());proof.addProperty("name",name);proof.addProperty("serverId",hash);local(endpoint,"/__test/join",proof);});
    }
    public static void main(String[] args)throws Exception{
        String endpoint=args[0];check(URI.create(endpoint).getHost().equals("127.0.0.1"),"loopback fixture only");
        for(String invalid:List.of("http://169.58.79.130","https://user:secret@example.com","https://example.com/#x","https://example.com/?x=1","file:///tmp/a")){
            try{TitansApi.endpoint(invalid);throw new AssertionError("unsafe endpoint accepted");}catch(IllegalArgumentException expected){checks++;}
        }
        for(Rank rank:Rank.values())check(Rank.parse(rank.id())==rank&&rank.label()!=null,"shared rank IDs and labels");
        check(Rank.parse("future_rank")==Rank.USER,"unknown ranks are user");
        check(Rank.OWNER.isAdministrator()&&Rank.ADMIN.isAdministrator(),"Owner inherits Admin permissions");
        check(Rank.VIP.canUseStaffCosmetics()&&!Rank.VIP.isAdministrator(),"VIP can use private cosmetics");
        check(!Rank.BETA.canUseStaffCosmetics()&&!Rank.INSIDERPLUS.canUseStaffCosmetics(),"private cosmetics require a separate grant");
        var joins=new AtomicInteger();
        try(TitansApi alice=client(endpoint,A,"AdinAlice",joins);TitansApi bob=client(endpoint,B,"AdinBob",joins)){
            check(alice.account().uuid().equals(A),"verified account A");
            check(bob.account().uuid().equals(B),"verified account B");
            check(alice.account().rank()==Rank.USER&&!alice.account().premiumConfirmed(),"default user is not premium");
            check(joins.get()==2,"proof sessions reused independently");
            check(alice.snapshot(List.of(A,B)).getAsJsonObject("profiles").entrySet().isEmpty(),"account lookup does not publish cosmetics");
            JsonObject grant=json("{\"uuid\":\""+A+"\",\"name\":\"AdinAlice\",\"rank\":\"insider\",\"durationSeconds\":60,\"actor\":\"123456789012345678\"}");
            local(endpoint,"/__test/grant",grant);
            ServerAccount insider=alice.account();check(insider.rank()==Rank.INSIDER&&insider.premiumConfirmed(),"server-confirmed temporary premium");
            check(bob.account().rank()==Rank.USER&&!bob.account().premiumConfirmed(),"account switch cannot borrow A's rank");
            JsonObject selection=json("{\"cape\":\"adin\",\"shield\":null,\"shieldSize\":100}");
            alice.publish(selection);
            check(bob.snapshot(List.of(A)).getAsJsonObject("profiles").getAsJsonObject(A.toString()).get("cape").getAsString().equals("adin"),"stable cosmetic selection shared between independent clients");
            JsonObject subscribed = bob.cosmeticActivity(List.of(A), null);
            var incoming = java.util.concurrent.CompletableFuture.supplyAsync(() -> {
                try { return bob.cosmeticActivity(List.of(A), subscribed.get("cursor").getAsString()); }
                catch (Exception error) { throw new java.util.concurrent.CompletionException(error); }
            });
            alice.publish(json("{\"cape\":\"adin\",\"wardrobe\":{\"emote\":\"wave\",\"emoteNonce\":123,\"emoteAge\":0}}"));
            var activity = org.badlion.titans.cosmetics.RemoteProfiles.parseActivity(incoming.get(5, java.util.concurrent.TimeUnit.SECONDS), List.of(A));
            check(activity.events().get(A).emote().equals("wave"), "short emote is delivered by the waiting activity request");
            alice.friends();check(joins.get()==2,"friend API uses existing proof");
            check(!social(alice,A).visible()&&!social(bob,B).visible(),"presence starts private");
            alice.friendAction("POST","v1/friends/request",json("{\"name\":\"AdinBob\"}"));
            check(social(bob,B).incoming().get(0).uuid().equals(A)&&social(alice,A).friends().isEmpty(),"request is not a mutual friendship before acceptance");
            bob.friendAction("POST","v1/friends/respond",json("{\"uuid\":\""+A+"\",\"accept\":true}"));
            check(social(alice,A).friends().get(0).uuid().equals(B)&&!social(alice,A).friends().get(0).online(),"mutual friendship does not opt into presence");
            bob.friendAction("PUT","v1/friends/presence",json("{\"visible\":true}"));
            check(social(alice,A).friends().get(0).online(),"presence is visible to accepted friends after opt-in");
            bob.offline();check(!social(alice,A).friends().get(0).online()&&joins.get()==2,"shutdown removes heartbeat without a new Mojang proof");
            alice.community(json("{\"action\":\"createParty\",\"name\":\"Test workspace\"}"));
            var workspace=social(alice,A).parties().get(0);
            JsonObject invite=partyAction("invite",workspace);invite.addProperty("member",B.toString());alice.community(invite);
            var invitation=social(bob,B).parties().get(0);
            check(invitation.invited()&&invitation.members().isEmpty()&&invitation.points().isEmpty(),"invitation never exposes private workspace data");
            JsonObject accept=partyAction("respondInvite",invitation);accept.addProperty("accept",true);bob.community(accept);
            workspace=social(alice,A).parties().get(0);check(workspace.members().size()==2&&workspace.invites().isEmpty(),"accepted group membership shared between clients");
            JsonObject point=partyAction("sharePoint",workspace);point.add("point",json("{\"world\":\""+"a".repeat(64)+"\",\"dimension\":\"minecraft:overworld\",\"x\":12,\"y\":64,\"z\":-9,\"name\":\"Build site\"}"));alice.community(point);
            workspace=social(bob,B).parties().get(0);check(workspace.points().size()==1&&workspace.points().get(0).x()==12,"explicit scoped waypoint shared with accepted group member");
            JsonObject materials=partyAction("materials",workspace);materials.add("materials",new JsonParser().parse("[{\"item\":\"minecraft:stone\",\"count\":64,\"done\":12}]").getAsJsonArray());bob.community(materials);
            check(social(alice,A).parties().get(0).materials().get(0).done()==12,"shared material progress synchronized");
            try{SocialState.material(json("{\"item\":\"minecraft:stone\",\"count\":3,\"done\":4}"));throw new AssertionError("invalid progress accepted");}catch(IllegalArgumentException expected){checks++;}
            try{SocialState.point(json("{\"world\":\"server:secret\",\"dimension\":\"minecraft:overworld\",\"x\":1,\"y\":2,\"z\":3,\"name\":\"No\"}"));throw new AssertionError("raw scope accepted");}catch(IllegalArgumentException expected){checks++;}
            check(joins.get()==2,"friend and community operations share the bounded authenticated proof sessions");
            local(endpoint,"/__test/advance",json("{\"millis\":61000}"));
            check(alice.account().rank()==Rank.USER&&!alice.account().premiumConfirmed(),"service rank expiry is reflected immediately");
            alice.withdraw();check(bob.snapshot(List.of(A)).getAsJsonObject("profiles").entrySet().isEmpty(),"withdraw stops sharing");
        }
        for(String prefix:List.of("wrong","redirect")){
            var called=new AtomicInteger();
            try(TitansApi api=new TitansApi(endpoint+"/"+prefix,A,"AdinAlice",hash->called.incrementAndGet())){
                try{api.account();throw new AssertionError("unsafe proof accepted");}catch(java.io.IOException expected){checks++;}
                check(called.get()==0,"unrelated hash and redirects never reach Mojang joiner");
            }
        }
        try(TitansApi api=new TitansApi(endpoint+"/large",A,"AdinAlice",hash->{})){
            try{api.catalog();throw new AssertionError("oversized response accepted");}catch(java.io.IOException expected){checks++;}
        }
        long started=System.nanoTime();
        try(TitansApi api=new TitansApi(endpoint+"/slow",A,"AdinAlice",hash->{})){
            try{api.catalog();throw new AssertionError("never-ending body accepted");}catch(java.net.http.HttpTimeoutException expected){checks++;}
        }
        check(System.nanoTime()-started<Duration.ofSeconds(12).toNanos(),"body timeout is bounded after headers");
        try(var first=SessionJoinCoordinator.acquire(A,Duration.ofSeconds(1))){
            try{SessionJoinCoordinator.acquire(A,Duration.ofMillis(35));throw new AssertionError("overlapping proof acquired");}catch(java.io.IOException expected){checks++;}
            try(var other=SessionJoinCoordinator.acquire(B,Duration.ofMillis(100))){checks++;}
        }
        try(var next=SessionJoinCoordinator.acquire(A,Duration.ofMillis(100))){checks++;}
        JsonObject state=json("{\"uuid\":\""+A+"\",\"name\":\"AdinAlice\",\"now\":1000,\"rank\":\"insider\",\"rankExpiresAt\":999,\"premium\":{\"eligible\":true,\"expiresAt\":999},\"validForSeconds\":30}");
        ServerAccount expired=ServerAccount.verified(state,A,"AdinAlice");check(expired.rank()==Rank.USER&&!expired.premiumConfirmed(),"offline client enforces service expiry");
        try{ServerAccount.verified(state,B,"AdinBob");throw new AssertionError("wrong account accepted");}catch(IllegalArgumentException expected){checks++;}
        System.out.println("TitansProtocolTest passed "+checks+" checks");
    }
}
