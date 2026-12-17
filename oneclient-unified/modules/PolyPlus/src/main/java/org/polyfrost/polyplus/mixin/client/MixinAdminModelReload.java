package org.polyfrost.polyplus.mixin.client;
import org.spongepowered.asm.mixin.Mixin;
//? if >= 1.21.10 {
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
@Mixin(EntityRenderDispatcher.class)
public class MixinAdminModelReload {}
//?} elif > 1.8.9 {
/*import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.server.packs.resources.ResourceManager;
import org.polyfrost.polyplus.client.admin.backtrack.ModernModelOutline;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(LevelRenderer.class)
public class MixinAdminModelReload {
    @Inject(method="onResourceManagerReload",at=@At("HEAD"))
    private void badlion$releaseOutline(ResourceManager resources,CallbackInfo ci) { ModernModelOutline.INSTANCE.close(); }
}
*///?} else {
/*import net.minecraft.client.render.world.WorldRenderer;
import net.minecraft.client.resource.manager.ResourceManager;
import org.polyfrost.polyplus.client.admin.backtrack.LegacyModelOutline;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(WorldRenderer.class)
public class MixinAdminModelReload {
    @Inject(method="reload(Lnet/minecraft/client/resource/manager/ResourceManager;)V",at=@At("HEAD"))
    private void badlion$releaseOutline(ResourceManager resources,CallbackInfo ci) { LegacyModelOutline.INSTANCE.close(); }
}
*///?}
