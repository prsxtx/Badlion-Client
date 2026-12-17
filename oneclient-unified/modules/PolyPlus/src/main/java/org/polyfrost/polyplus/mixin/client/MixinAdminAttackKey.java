/* Clicker input handling from LiquidBounce 0.43.0, CCBlueX, GPL-3.0-or-later. */
package org.polyfrost.polyplus.mixin.client;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import org.polyfrost.polyplus.client.admin.AdminTriggerBot;
import org.polyfrost.polyplus.client.admin.combat.AdminAttackInputAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//? if > 1.8.9 {
import net.minecraft.client.KeyMapping;
import com.mojang.blaze3d.platform.InputConstants;
@Mixin(KeyMapping.class)
//?} else {
/*import net.minecraft.client.options.KeyBinding;
@Mixin(KeyBinding.class)
*///?}
public class MixinAdminAttackKey implements AdminAttackInputAccess {
    @Shadow private int clickCount;
    //? if > 1.8.9 {
    @Shadow protected InputConstants.Key key;
    public Object badlion$boundKey() { return key; }
    @Inject(method = "click", at = @At("HEAD"))
    private static void badlion$playerPressed(InputConstants.Key key, CallbackInfo ci) { AdminTriggerBot.playerPressed(key); }
    @ModifyReturnValue(method = "isDown", at = @At("RETURN"))
    //?} else {
    /*@Shadow private int keyCode;
    public Object badlion$boundKey() { return keyCode; }
    @Inject(method = "click", at = @At("HEAD"))
    private static void badlion$playerPressed(int key, CallbackInfo ci) { AdminTriggerBot.playerPressed(key); }
    @ModifyReturnValue(method = "isPressed", at = @At("RETURN"))
    *///?}
    private boolean badlion$simulatedDown(boolean original) { return AdminTriggerBot.attackKeyDown(this, original); }
    public void badlion$queueClick() { clickCount++; }
    public int badlion$pendingClicks() { return clickCount; }
}
