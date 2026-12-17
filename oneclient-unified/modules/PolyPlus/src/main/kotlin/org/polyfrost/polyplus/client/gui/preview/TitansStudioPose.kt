package org.polyfrost.polyplus.client.gui.preview

import net.minecraft.client.Minecraft
import org.polyfrost.polyplus.client.bedrock.geometry.PlayerModelBone
import org.badlion.titans.cosmetics.Selection
import org.polyfrost.polyplus.client.render.PolyPlayerModel
import org.polyfrost.polyplus.client.titans.TitansService
import kotlin.math.cos
import kotlin.math.sin

//? if > 1.8.9 {
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
//?}
//? if >= 1.21.10 {
import net.minecraft.client.renderer.entity.state.AvatarRenderState
import net.minecraft.world.entity.Pose
import net.minecraft.client.model.HumanoidModel
//?}

object TitansStudioPose {
    enum class Motion(val label: String) {
        IDLE("Idle"), RUN("Run"), SNEAK("Sneak"), BLOCK("Block"), DANCE("Dance"),
        SLEEP("Sleeping pet"), SIT("Sit"), SALUTE("Salute"), HERO("Hero"), CELEBRATE("Celebrate")
    }

    data class Scene(val motion: Motion, val armor: Int)
    data class Avatar(val look: Selection, val skin: PreviewSkin? = null, val petStage: Int? = null)
    data class Guest(val name: String, val avatar: Avatar)
    private data class Rendering(val avatar: Avatar?, val scene: Scene?)
    private val rendering = ThreadLocal<Rendering?>()
    val scene: Scene? get() = rendering.get()?.scene
    fun avatar(): Avatar? = rendering.get()?.avatar

    internal fun <T> render(avatar: Avatar?, scene: Scene?, draw: () -> T): T {
        val previous = rendering.get()
        rendering.set(Rendering(avatar, scene))
        return try { draw() } finally { if (previous == null) rendering.remove() else rendering.set(previous) }
    }

    internal fun guests(): List<Guest> {
        val mc = Minecraft.getInstance()
        //? if > 1.8.9
        val players = mc.level?.players().orEmpty()
        //? if = 1.8.9
        //val players = mc.world?.players.orEmpty().filterIsInstance<net.minecraft.client.entity.living.player.ClientPlayerEntity>()
        return players.asSequence().filter { it !== mc.player && !it.isInvisible && !it.isSpectator }.mapNotNull { player ->
            val profile = TitansService.remote.get(player.uuid) ?: return@mapNotNull null
            //? if >= 1.21.10 {
            val skin = player.skin.let { PreviewSkin(it.body().texturePath(), it.model() == net.minecraft.world.entity.player.PlayerModelType.SLIM) }
            //?} elif > 1.8.9 {
            /*val skin = player.skin.let { PreviewSkin(it.texture(), it.model() == net.minecraft.client.resources.PlayerSkin.Model.SLIM) }
            *///?} else {
            /*val skin = PreviewSkin(player.skinTextureLocation, player.modelType == "slim")
            *///?}
            val stage = profile.premium()?.get("petStage")?.asInt ?: 1
            Guest(player.gameProfile.name, Avatar(profile.selection(), skin, stage))
        }.take(16).toList()
    }

    //? if >= 1.21.10 {
    fun apply(state: AvatarRenderState) {
        val current = scene ?: return
        val t = PreviewTimeline.seconds().toFloat()
        state.ageInTicks = t * 20f
        state.walkAnimationSpeed = if (current.motion == Motion.RUN) 1.2f else 0f
        state.walkAnimationPos = t * 15f
        state.isCrouching = current.motion == Motion.SNEAK
        state.pose = if (state.isCrouching) Pose.CROUCHING else Pose.STANDING
        state.isFallFlying = false
        state.isVisuallySwimming = false
        state.swimAmount = 0f
        state.headEquipment = armor(EquipmentSlot.HEAD)
        state.chestEquipment = armor(EquipmentSlot.CHEST)
        state.legsEquipment = armor(EquipmentSlot.LEGS)
        state.feetEquipment = armor(EquipmentSlot.FEET)
        if (current.motion == Motion.BLOCK) state.leftArmPose = HumanoidModel.ArmPose.BLOCK
        state.capeFlap = when (current.motion) {
            Motion.RUN -> 22f + 7f * sin(t * 10f)
            Motion.SNEAK -> 12f + 2f * sin(t * 2f)
            else -> 5f + 3f * sin(t * 1.4f)
        }
        state.capeLean = if (current.motion == Motion.RUN) 10f else 2f + 1.5f * sin(t * .9f)
    }
    //?}

    //? if > 1.8.9 {
    fun armor(slot: EquipmentSlot): ItemStack {
        val mask = scene?.armor ?: return ItemStack.EMPTY
        val (bit, item) = when (slot) {
            EquipmentSlot.HEAD -> 1 to Items.NETHERITE_HELMET
            EquipmentSlot.CHEST -> 2 to Items.NETHERITE_CHESTPLATE
            EquipmentSlot.LEGS -> 4 to Items.NETHERITE_LEGGINGS
            EquipmentSlot.FEET -> 8 to Items.NETHERITE_BOOTS
            else -> return ItemStack.EMPTY
        }
        if (mask and bit == 0) return ItemStack.EMPTY
        //? if >= 26.3 {
        return TitansItemPreview.previewStack(item, slot)
        //?} else {
        /*return ItemStack(item)
        *///?}
    }
    //?}

    @JvmStatic fun applyModel(model: PolyPlayerModel) {
        val motion = scene?.motion ?: return
        if (!PlayerPreviewRenderer.isRenderingPreview()) return
        //? if >= 1.21.10
        if (motion in setOf(Motion.RUN, Motion.SNEAK, Motion.BLOCK)) return
        val t = PreviewTimeline.seconds().toFloat()
        val swing = cos(t * 10f) * 1.15f
        val changes = when (motion) {
            Motion.RUN -> mapOf(PlayerModelBone.LEFT_ARM to (swing to 0f), PlayerModelBone.RIGHT_ARM to (-swing to 0f),
                PlayerModelBone.LEFT_LEG to (-swing to 0f), PlayerModelBone.RIGHT_LEG to (swing to 0f))
            Motion.SNEAK -> mapOf(PlayerModelBone.BODY to (.5f to 0f), PlayerModelBone.LEFT_ARM to (.35f to 0f), PlayerModelBone.RIGHT_ARM to (.35f to 0f))
            Motion.BLOCK -> mapOf(PlayerModelBone.LEFT_ARM to (-.92f to .27f))
            Motion.SIT -> mapOf(PlayerModelBone.LEFT_LEG to (-1.4f to -.11f), PlayerModelBone.RIGHT_LEG to (-1.4f to .11f))
            Motion.SALUTE -> mapOf(PlayerModelBone.RIGHT_ARM to (-2.35f to .36f))
            Motion.HERO -> mapOf(PlayerModelBone.LEFT_ARM to (-.15f to -.55f), PlayerModelBone.RIGHT_ARM to (-.15f to .55f))
            Motion.CELEBRATE -> mapOf(PlayerModelBone.LEFT_ARM to (-2.65f to -.35f), PlayerModelBone.RIGHT_ARM to (-2.65f to .35f))
            else -> emptyMap()
        }
        changes.forEach { (bone, angles) ->
            val part = bone.resolve(model)
            //? if > 1.8.9 {
            part.xRot = angles.first; part.zRot = angles.second
            bone.overlayPart(model)?.let { it.xRot = angles.first; it.zRot = angles.second }
            //?} else {
            /*part.rotationX = angles.first; part.rotationZ = angles.second
            bone.overlayPart(model)?.let { it.rotationX = angles.first; it.rotationZ = angles.second }
            *///?}
        }
    }
}
