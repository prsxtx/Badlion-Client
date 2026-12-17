/* SilentHotbar hook adapted from LiquidBounce 0.43.0, CCBlueX, GPL-3.0-or-later. */
package org.polyfrost.polyplus.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.objectweb.asm.Opcodes;
import org.polyfrost.polyplus.client.admin.inventory.AdminHotbar;
import org.polyfrost.polyplus.client.admin.inventory.NativeInventoryAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
//? if > 1.8.9 {
import net.minecraft.world.entity.player.Inventory;
@Mixin(Inventory.class)
//?} else {
/*import net.minecraft.entity.living.player.PlayerInventory;
@Mixin(PlayerInventory.class)
*///?}
public abstract class MixinAdminInventory implements NativeInventoryAccess {
    //? if > 1.8.9 {
    @Shadow private int selected;
    @Override public int badlion$realSelectedSlot() { return selected; }
    //? if >= 1.21.10 {
    @ModifyExpressionValue(method = {"removeFromSelected", "tick", "getSelectedItem", "setSelectedItem"},
        at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/player/Inventory;selected:I", opcode = Opcodes.GETFIELD))
    //?} else {
    /*@ModifyExpressionValue(method = {"removeFromSelected", "tick", "getSelected"},
        at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/player/Inventory;selected:I", opcode = Opcodes.GETFIELD))
    *///?}
    private int badlion$serverSelection(int original) {
        return AdminHotbar.inventorySlot((Inventory)(Object)this, original);
    }
    //?} else {
    /*@Shadow public int selectedSlot;
    @Override public int badlion$realSelectedSlot() { return selectedSlot; }
    @ModifyExpressionValue(method = {"getSelectedItem", "getMiningSpeed", "canMineBlock", "tick"},
        at = @At(value = "FIELD", target = "Lnet/minecraft/entity/living/player/PlayerInventory;selectedSlot:I", opcode = Opcodes.GETFIELD))
    private int badlion$serverSelection(int original) {
        return AdminHotbar.inventorySlot((PlayerInventory)(Object)this, original);
    }
    *///?}
}
