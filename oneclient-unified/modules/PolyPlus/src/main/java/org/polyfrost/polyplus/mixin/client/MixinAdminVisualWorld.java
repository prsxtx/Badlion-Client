package org.polyfrost.polyplus.mixin.client;
import org.polyfrost.polyplus.client.admin.visual.NativeVisualRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//? if > 1.8.9 {
import net.minecraft.client.renderer.GameRenderer;
//?} else {
/*import net.minecraft.client.render.GameRenderer;
*///?}
@Mixin(GameRenderer.class)
public class MixinAdminVisualWorld {
    //? if >= 26.3 {
    @Inject(method="renderLevel",at=@At(value="INVOKE",target="Lnet/minecraft/client/renderer/LevelRenderer;render(Lcom/mojang/blaze3d/resource/GraphicsResourceAllocator;ZLnet/minecraft/client/renderer/state/level/CameraRenderState;Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;Lorg/joml/Vector4f;ZZ)V",shift=At.Shift.AFTER))
    //?} elif > 1.8.9 {
    /*@Inject(method="renderLevel",at=@At(value="INVOKE_STRING",target="Lnet/minecraft/util/profiling/ProfilerFiller;popPush(Ljava/lang/String;)V",args="ldc=hand"))
    *///?} else {
    /*// Legacy rendering is called after AdminTargetRenderer extracts its frame.
    *///?}
    //? if > 1.8.9
    private void badlion$visuals(CallbackInfo ci) { NativeVisualRenderer.render(); }
}
