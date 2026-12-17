/* SilentHotbar main-hand hook adapted from LiquidBounce 0.43.0, CCBlueX, GPL-3.0-or-later. */
package org.polyfrost.polyplus.mixin.client;

//? if > 1.8.9 {
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import org.polyfrost.polyplus.client.admin.inventory.AdminHotbar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntity.class)
public class MixinAdminMainHand {
    @ModifyReturnValue(method = "getMainHandItem", at = @At("RETURN"))
    private ItemStack badlion$toolInMainHand(ItemStack original) {
        var player = Minecraft.getInstance().player;
        if ((Object)this == player && AdminHotbar.hasSelection())
            return player.getInventory().getItem(AdminHotbar.serverSlot(0));
        return original;
    }
}
//?} else {
/*// 1.8.9 reads PlayerInventory.getSelectedItem directly, covered by MixinAdminInventory.
*///?}
