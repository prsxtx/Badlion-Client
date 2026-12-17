//? if = 1.8.9 {
/*package org.polyfrost.polysprint.mixins;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.entity.living.player.ClientPlayerEntity;
import org.polyfrost.polysprint.client.LegacyMovement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ClientPlayerEntity.class)
public abstract class Mixin_KeepSprintFov {
    @ModifyReturnValue(method = "getFovModifier", at = @At("RETURN"))
    private float badlion$hitFov(float original) {
        return LegacyMovement.fov(this, original);
    }
}
*///?} else {
package org.polyfrost.polysprint.mixins;

import net.minecraft.SharedConstants;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(SharedConstants.class)
public abstract class Mixin_KeepSprintFov {}
//?}
