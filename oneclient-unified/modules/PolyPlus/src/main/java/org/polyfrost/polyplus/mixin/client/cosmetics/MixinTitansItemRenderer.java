package org.polyfrost.polyplus.mixin.client.cosmetics;

//? if = 1.21.1 {
/*import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.polyfrost.polyplus.client.titans.TitansItems;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ItemRenderer.class)
public class MixinTitansItemRenderer {
    private static boolean badlion$display(ItemDisplayContext context) {
        return context == ItemDisplayContext.GUI || context == ItemDisplayContext.GROUND || context == ItemDisplayContext.FIXED || context == ItemDisplayContext.HEAD;
    }
    @WrapMethod(method = "renderStatic(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/level/Level;III)V")
    private void badlion$owner(LivingEntity owner, ItemStack stack, ItemDisplayContext context, boolean leftHand, PoseStack pose, MultiBufferSource buffers, Level level, int light, int overlay, int seed, Operation<Void> original) {
        TitansItems.push(owner, stack, badlion$display(context));
        try { original.call(owner, stack, context, leftHand, pose, buffers, level, light, overlay, seed); }
        finally { TitansItems.pop(); }
    }
    @WrapMethod(method = "render")
    private void badlion$begin(ItemStack stack, ItemDisplayContext context, boolean leftHand, PoseStack pose, MultiBufferSource buffers, int light, int overlay, BakedModel model, Operation<Void> original) {
        TitansItems.begin(stack, badlion$display(context));
        try { original.call(stack, context, leftHand, pose, buffers, light, overlay, model); }
        finally { TitansItems.end(); }
    }
    @WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/ItemRenderer;renderModelLists(Lnet/minecraft/client/resources/model/BakedModel;Lnet/minecraft/world/item/ItemStack;IILcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;)V"))
    private void badlion$mesh(ItemRenderer renderer, BakedModel model, ItemStack stack, int light, int overlay, PoseStack pose, VertexConsumer buffer, Operation<Void> original, @Local(argsOnly = true) MultiBufferSource buffers) {
        if (!TitansItems.renderModern(pose, buffers, light, overlay, stack.hasFoil())) original.call(renderer, model, stack, light, overlay, pose, buffer);
    }
    @WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/BlockEntityWithoutLevelRenderer;renderByItem(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V"))
    private void badlion$heldShield(BlockEntityWithoutLevelRenderer renderer, ItemStack stack, ItemDisplayContext context, PoseStack pose, MultiBufferSource buffers, int light, int overlay, Operation<Void> original) {
        if (!TitansItems.renderModern(pose, buffers, light, overlay, stack.hasFoil())) original.call(renderer, stack, context, pose, buffers, light, overlay);
    }
}
*///?} elif = 1.8.9 {
/*import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.render.entity.ItemRenderer;
import net.minecraft.client.render.model.block.BakedModel;
import net.minecraft.client.resource.model.ModelTransformations.Type;
import net.minecraft.entity.living.LivingEntity;
import net.minecraft.item.ItemStack;
import org.polyfrost.polyplus.client.titans.TitansItems;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemRenderer.class)
public class MixinTitansItemRenderer {
    private static boolean badlion$display(Type type) { return type == Type.GUI || type == Type.GROUND || type == Type.FIXED || type == Type.HEAD; }
    @WrapMethod(method = "renderItemInHand(Lnet/minecraft/item/ItemStack;Lnet/minecraft/entity/living/LivingEntity;Lnet/minecraft/client/resource/model/ModelTransformations$Type;)V")
    private void badlion$owner(ItemStack stack, LivingEntity owner, Type type, Operation<Void> original) {
        TitansItems.push(owner, stack, badlion$display(type));
        try { original.call(stack, owner, type); } finally { TitansItems.pop(); }
    }
    @WrapMethod(method = "renderItemInHand(Lnet/minecraft/item/ItemStack;Lnet/minecraft/client/resource/model/ModelTransformations$Type;)V")
    private void badlion$localOwner(ItemStack stack, Type type, Operation<Void> original) {
        TitansItems.push(Minecraft.getInstance().player, stack, badlion$display(type));
        try { original.call(stack, type); } finally { TitansItems.pop(); }
    }
    @WrapMethod(method = "renderGuiItemModel")
    private void badlion$gui(ItemStack stack, int x, int y, Operation<Void> original) {
        TitansItems.push(Minecraft.getInstance().player, stack, true);
        try { original.call(stack, x, y); } finally { TitansItems.pop(); }
    }
    @WrapMethod(method = "renderItem")
    private void badlion$begin(ItemStack stack, BakedModel model, Operation<Void> original) {
        TitansItems.begin(stack, false);
        try { original.call(stack, model); } finally { TitansItems.end(); }
    }
    @Inject(method = "render(Lnet/minecraft/client/render/model/block/BakedModel;ILnet/minecraft/item/ItemStack;)V", at = @At("HEAD"), cancellable = true)
    private void badlion$mesh(BakedModel model, int color, ItemStack stack, CallbackInfo ci) {
        if (TitansItems.renderLegacy(stack == null, color)) ci.cancel();
    }
}
*///?}
