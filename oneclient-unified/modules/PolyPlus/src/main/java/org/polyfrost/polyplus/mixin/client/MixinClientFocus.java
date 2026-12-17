package org.polyfrost.polyplus.mixin.client;

import java.util.List;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import org.polyfrost.oneconfig.api.notifications.v1.Notification;
import org.polyfrost.oneconfig.api.notifications.v1.NotificationsManager;
import org.polyfrost.polyplus.client.features.ClientFocus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = NotificationsManager.class, remap = false)
public abstract class MixinClientFocus {
    @ModifyReturnValue(method = "getActive", at = @At("RETURN"), remap = false)
    private List<Notification> badlion$quietInformationalToasts(List<Notification> active) {
        return ClientFocus.visible(active);
    }
}
