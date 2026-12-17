package org.badlion.titans.cosmetics;

import com.google.gson.JsonObject;

/** Validated appearance data only; account/rank authority never comes from a saved look. */
public record PremiumLook(String hologramEffect, int primary, int secondary, String trail,
        String footprints, String aura, String welcome, String shieldFx, String petName,
        String secondPet, String petTrick, int trickAge, String material, String charm,
        String edition, int petStage) {
    public static PremiumLook of(Selection selection, int stage) {
        if (!selection.hasPremium()) return null;
        JsonObject p = selection.premiumAppearance();
        if (p == null) return null;
        return new PremiumLook(s(p,"hologramEffect"),p.get("primary").getAsInt(),p.get("secondary").getAsInt(),
                s(p,"trail"),s(p,"footprints"),s(p,"aura"),s(p,"welcome"),s(p,"shieldFx"),s(p,"petName"),
                Selection.nullable(p,"secondPet"),s(p,"petTrick"),p.get("trickAge").getAsInt(),
                s(p,"material"),s(p,"charm"),s(p,"edition"),Math.max(1,Math.min(3,stage)));
    }
    private static String s(JsonObject p,String key) { return p.get(key).getAsString(); }
    public PremiumLook age(int millis) {
        return new PremiumLook(hologramEffect,primary,secondary,trail,footprints,aura,welcome,shieldFx,petName,
                secondPet,petTrick,Math.max(0,Math.min(6000,millis)),material,charm,edition,petStage);
    }
}
