package org.polyfrost.polyplus.client.titans

//? if >= 1.21.10 {
import com.mojang.blaze3d.vertex.PoseStack
import net.minecraft.client.renderer.SubmitNodeCollector
import net.minecraft.client.renderer.special.SpecialModelRenderer
import net.minecraft.client.renderer.item.ItemStackRenderState
import net.minecraft.world.entity.ItemOwner
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.ItemDisplayContext
import org.joml.Matrix4f
import org.joml.Vector3f
import org.joml.Vector3fc
import java.util.function.Consumer
import org.polyfrost.polyplus.mixin.client.access.TitansItemStateAccessor
//? if >= 1.21.11
import net.minecraft.client.renderer.rendertype.RenderTypes
//? if < 1.21.11
//import net.minecraft.client.renderer.RenderType as RenderTypes

object TitansItemRenderer : SpecialModelRenderer<TitansItems.Appearance> {
    @JvmStatic fun apply(output: ItemStackRenderState, stack: ItemStack, context: ItemDisplayContext, owner: ItemOwner?) {
        val display = context == ItemDisplayContext.GUI || context == ItemDisplayContext.GROUND || context == ItemDisplayContext.FIXED || context == ItemDisplayContext.HEAD
        val appearance = TitansItems.forEntity(stack, owner?.asLivingEntity(), display) ?: return
        val access = output as TitansItemStateAccessor
        if (access.`badlion$activeLayers`() < 1) return
        val layer = access.`badlion$layers`()[0]
        layer.setupSpecialModel(this, appearance)
        // Geometry already has the canonical grip/display transform; retain the native hand transform.
        //? if >= 26
        if (!appearance.shield) layer.setLocalTransform(Matrix4f())
        layer.setUsesBlockLight(false)
        //? if >= 1.21.11
        layer.setExtents { appearance.bounds.map { it as Vector3fc }.toTypedArray() }
        //? if < 1.21.11
        //layer.setExtents { appearance.bounds }
        output.setOversizedInGui(false)
        access.`badlion$activeLayers`(1)
        output.appendModelIdentityElement(appearance)
        if (appearance.animated) output.setAnimated()
    }

    override fun submit(appearance: TitansItems.Appearance?,
        //? if < 26
        //context: ItemDisplayContext,
        pose: PoseStack, collector: SubmitNodeCollector, light: Int, overlay: Int, foil: Boolean, outline: Int) {
        if (appearance == null) return
        for ((index, surface) in appearance.surfaces.withIndex()) {
            //? if >= 26.3 {
            // 26.3 folds the entity foil pass into the texture's render type (as vanilla tridents do).
            val type = if (foil) RenderTypes.entitySolidGlint(surface.texture) else RenderTypes.entityCutout(surface.texture)
            //?} elif >= 26 {
            /*val type = RenderTypes.entityCutout(surface.texture)
            *///?}
            //? if < 26
            //val type = RenderTypes.entityCutoutNoCull(surface.texture)
            collector.submitCustomGeometry(pose, type) { entry, buffer -> surface.mesh.render(entry, buffer, light, overlay) }
            //? if < 26.3 {
            /*if (foil) collector.order(1).submitCustomGeometry(pose, RenderTypes.entityGlint()) { entry, buffer ->
                appearance.glint[index].render(entry, buffer, light, overlay)
            }
            *///?}
        }
    }
    //? if >= 1.21.11 {
    override fun getExtents(output: Consumer<Vector3fc>) { output.accept(Vector3f(-.8f)); output.accept(Vector3f(.8f)) }
    //?} else {
    /*override fun getExtents(output: MutableSet<Vector3f>) { output.add(Vector3f(-.8f)); output.add(Vector3f(.8f)) }
    *///?}
    override fun extractArgument(stack: ItemStack): TitansItems.Appearance? = null
}
//?}
