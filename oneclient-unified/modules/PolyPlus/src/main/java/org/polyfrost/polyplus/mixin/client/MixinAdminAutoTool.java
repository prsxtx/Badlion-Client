/* AutoTool/SilentHotbar event hooks adapted from LiquidBounce 0.43.0, CCBlueX, GPL-3.0-or-later. */
package org.polyfrost.polyplus.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.polyfrost.polyplus.client.admin.AdminAutoTool;
import org.polyfrost.polyplus.client.admin.AdminBacktrack;
import org.polyfrost.polyplus.client.admin.inventory.AdminHotbar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//? if > 1.8.9 {
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
@Mixin(MultiPlayerGameMode.class)
//?} else {
/*import net.minecraft.client.ClientPlayerInteractionManager;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.entity.Entity;
import net.minecraft.entity.living.player.PlayerEntity;
@Mixin(ClientPlayerInteractionManager.class)
*///?}
public class MixinAdminAutoTool {
    //? if > 1.8.9 {
    @Inject(method = "continueDestroyBlock", at = @At("HEAD"))
    private void badlion$tool(BlockPos pos, Direction face, CallbackInfoReturnable<Boolean> ci) { AdminAutoTool.switchToBreakBlock(pos); }
    @Inject(method = "stopDestroyBlock", at = @At("HEAD"))
    private void badlion$cancel(CallbackInfo ci) { AdminAutoTool.cancelBreaking(); }
    @Inject(method = "attack", at = @At("HEAD"))
    private void badlion$combat(Player player, Entity target, CallbackInfo ci) { AdminAutoTool.attacked(); AdminBacktrack.attacked(target); }
    //? if >= 1.21.10 {
    @ModifyExpressionValue(method = "ensureHasSentCarriedItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Inventory;getSelectedSlot()I"))
    //?} else {
    /*@ModifyExpressionValue(method = "ensureHasSentCarriedItem", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/player/Inventory;selected:I"))
    *///?}
    private int badlion$serverSlot(int original) { return AdminHotbar.serverSlot(original); }
    //?} else {
    /*@Inject(method = "tickBlockMining", at = @At("HEAD"))
    private void badlion$tool(BlockPos pos, Direction face, CallbackInfoReturnable<Boolean> ci) { AdminAutoTool.switchToBreakBlock(pos); }
    @Inject(method = "stopMiningBlock", at = @At("HEAD"))
    private void badlion$cancel(CallbackInfo ci) { AdminAutoTool.cancelBreaking(); }
    @Inject(method = "attackEntity", at = @At("HEAD"))
    private void badlion$combat(PlayerEntity player, Entity target, CallbackInfo ci) { AdminAutoTool.attacked(); AdminBacktrack.attacked(target); }
    @ModifyExpressionValue(method = "updateSelectedHotbarSlot", at = @At(value = "FIELD", target = "Lnet/minecraft/entity/living/player/PlayerInventory;selectedSlot:I"))
    private int badlion$serverSlot(int original) { return AdminHotbar.serverSlot(original); }
    *///?}
}
