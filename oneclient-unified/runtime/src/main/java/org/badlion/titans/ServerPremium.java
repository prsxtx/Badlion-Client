package org.badlion.titans;

import com.google.gson.*;
import org.badlion.titans.cosmetics.Selection;
import java.util.*;

/** Authenticated dashboard authority, bound to a live account and never restored from a config. */
public final class ServerPremium {
    private static final Set<String> EDITIONS=Set.of("royal","eclipse","verdant","astral");
    private final ServerAccount account;
    private final JsonObject dashboard;
    private final long received=System.nanoTime();
    private final long serverTime;
    private final Set<String> owned=new HashSet<>();
    private final Map<String,Long> loans=new HashMap<>();

    private ServerPremium(JsonObject input,ServerAccount account) {
        this.account=Objects.requireNonNull(account);
        dashboard=Selection.copy(input);
        serverTime=input.get("now").getAsBigDecimal().longValueExact();
        if(serverTime<0||!input.get("eligible").getAsJsonPrimitive().isBoolean())throw new IllegalArgumentException("Invalid premium dashboard");
        int stage=input.get("petStage").getAsInt();if(stage<1||stage>3)throw new IllegalArgumentException("Invalid pet stage");
        JsonArray ownedItems=input.getAsJsonArray("owned"),loanItems=input.getAsJsonArray("loans");
        if(ownedItems.size()>EDITIONS.size()||loanItems.size()>500)throw new IllegalArgumentException("Premium dashboard budget");
        for(JsonElement item:ownedItems){String id=item.getAsString();if(!EDITIONS.contains(id))throw new IllegalArgumentException("Unknown edition");owned.add(id);}
        for(JsonElement value:loanItems){
            JsonObject loan=value.getAsJsonObject();String edition=loan.get("item").getAsString();
            UUID recipient=UUID.fromString(loan.get("to").getAsString());
            if(!EDITIONS.contains(edition)||!loan.get("accepted").getAsJsonPrimitive().isBoolean())throw new IllegalArgumentException("Invalid loan");
            long expiry=loan.get("expiresAt").getAsBigDecimal().longValueExact();
            if(recipient.equals(account.uuid())&&loan.get("accepted").getAsBoolean())loans.merge(edition,expiry,Math::max);
        }
    }
    static ServerPremium verified(JsonObject input,ServerAccount account){return new ServerPremium(input,account);}
    public JsonObject dashboard(){return Selection.copy(dashboard);}
    public boolean confirmed(){return System.nanoTime()-received<30_000_000_000L&&account.premiumConfirmed()&&dashboard.get("eligible").getAsBoolean();}
    private long now(){return serverTime+Math.max(0,(System.nanoTime()-received)/1_000_000);}
    public boolean owns(String edition){return confirmed()&&(owned.contains(edition)||loans.getOrDefault(edition,0L)>now());}
    public int petStage(){return confirmed()?dashboard.get("petStage").getAsInt():1;}
    public Selection apply(Selection selection){
        if(!confirmed())return selection.withoutPremium();
        if(!selection.hasPremium())return selection;
        JsonObject look=selection.json();
        JsonElement value=look.get("premium");
        if(value!=null&&!value.isJsonNull()){
            JsonObject premium=value.getAsJsonObject();String edition=Selection.nullable(premium,"edition");
            if(edition!=null&&!edition.equals("none")&&!owns(edition))premium.addProperty("edition","none");
            if("comet".equals(Selection.nullable(premium,"charm"))&&!dashboard.get("beta").getAsBoolean())premium.addProperty("charm","none");
        }
        return new Selection(look);
    }
}
