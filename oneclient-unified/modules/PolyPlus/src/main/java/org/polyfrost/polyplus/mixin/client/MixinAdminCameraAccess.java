package org.polyfrost.polyplus.mixin.client;
import org.polyfrost.polyplus.client.admin.aiming.AdminCameraAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;
//? if > 1.8.9 {
import net.minecraft.client.renderer.GameRenderer;
//?} else {
/*import net.minecraft.client.render.GameRenderer;
*///?}
//? if > 1.8.9 && < 26.1 {
/*import net.minecraft.client.Camera;
*///?}
@Mixin(GameRenderer.class)
public interface MixinAdminCameraAccess extends AdminCameraAccess {
    //? if > 1.8.9 && < 26.1 {
    /*@Invoker("getFov")
    //? if >= 1.21.10 {
    float badlion$fov(Camera camera, float delta, boolean changing);
    //?} else {
    /^double badlion$fov(Camera camera, float delta, boolean changing);
    ^///?}
    *///?}
}
