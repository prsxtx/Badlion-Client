/* Native input / weapon / critical conditions for the LiquidBounce ports, GPL-3.0-or-later. */
package org.polyfrost.polyplus.client.admin.combat

import net.minecraft.client.Minecraft
import org.badlion.client.AdminFeatures
import org.polyfrost.polyplus.client.admin.clicking.CriticalDecision
import org.polyfrost.polyplus.client.admin.inventory.AutoToolPlatform
//? if > 1.8.9 {
import net.minecraft.core.BlockPos
import net.minecraft.core.registries.Registries
import net.minecraft.tags.ItemTags
import net.minecraft.world.effect.MobEffects
import net.minecraft.world.item.MaceItem
import net.minecraft.world.item.enchantment.Enchantments
import net.minecraft.world.item.enchantment.EnchantmentHelper
import net.minecraft.world.level.block.WebBlock
import net.minecraft.world.phys.EntityHitResult
//?} else {
/*import net.minecraft.util.math.BlockPos
import net.minecraft.entity.living.effect.StatusEffect
import net.minecraft.item.SwordItem
import net.minecraft.item.AxeItem
import net.minecraft.item.PickaxeItem
import net.minecraft.item.ShovelItem
import net.minecraft.item.HoeItem
import net.minecraft.enchantment.Enchantment
import net.minecraft.enchantment.EnchantmentHelper
import net.minecraft.block.CobwebBlock as WebBlock
import net.minecraft.world.HitResult
*///?}
import kotlin.math.floor

object CombatPlatform {
    fun attackKey(): Any {
        //? if > 1.8.9
        return Minecraft.getInstance().options.keyAttack
        //? if = 1.8.9
        //return Minecraft.getInstance().options.attackKey
    }
    fun crosshair(): Any? {
        //? if > 1.8.9
        return (Minecraft.getInstance().hitResult as? EntityHitResult)?.entity
        //? if = 1.8.9
        //return Minecraft.getInstance().crosshairTarget?.takeIf { it.type == HitResult.Type.ENTITY }?.entity
    }
    fun queueAttack(): Boolean {
        if (!AdminFeatures.enabled()) return false
        (attackKey() as AdminAttackInputAccess).`badlion$queueClick`()
        return true
    }
    fun missTime() = (Minecraft.getInstance() as AdminMissTimeAccess).`badlion$missTime`()
    fun stopUsing() {
        if (!AdminFeatures.enabled()) return
        val mc = Minecraft.getInstance(); val player = mc.player ?: return
        //? if > 1.8.9
        mc.gameMode?.releaseUsingItem(player)
        //? if = 1.8.9
        //mc.interactionManager?.stopUsingHand(player)
    }
    fun weapon(choices: Set<String>): Boolean {
        if ("Any" in choices) return true
        val player = Minecraft.getInstance().player ?: return false
        //? if > 1.8.9 {
        val held = player.mainHandItem
        val registry = player.level().registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
        fun enchanted(fire: Boolean) = EnchantmentHelper.getItemEnchantmentLevel(registry.getOrThrow(
            if (fire) Enchantments.FIRE_ASPECT else Enchantments.KNOCKBACK), held) > 0
        return choices.any { when (it) {
            "Sword" -> held.`is`(ItemTags.SWORDS)
            "Axe" -> held.`is`(ItemTags.AXES)
            "Pickaxe" -> held.`is`(ItemTags.PICKAXES)
            "Shovel" -> held.`is`(ItemTags.SHOVELS)
            "Hoe" -> held.`is`(ItemTags.HOES)
            "Mace" -> held.item is MaceItem
            //? if >= 1.21.11
            "Spear" -> held.`is`(ItemTags.SPEARS)
            "Knockback" -> enchanted(false)
            "FireAspect" -> enchanted(true)
            else -> false
        } }
        //?} else {
        /*val held = player.itemInHand ?: return false
        return choices.any { when (it) {
            "Sword" -> held.item is SwordItem
            "Axe" -> held.item is AxeItem
            "Pickaxe" -> held.item is PickaxeItem
            "Shovel" -> held.item is ShovelItem
            "Hoe" -> held.item is HoeItem
            "Knockback" -> EnchantmentHelper.getLevel(Enchantment.KNOCKBACK.id, held) > 0
            "FireAspect" -> EnchantmentHelper.getLevel(Enchantment.FIRE_ASPECT.id, held) > 0
            else -> false
        } }
        *///?}
    }
    fun tickRate(): Float {
        //? if > 1.8.9
        return Minecraft.getInstance().level?.tickRateManager()?.tickrate() ?: 20f
        //? if = 1.8.9
        //return 20f
    }
    fun cooldownDelay(): Float {
        //? if > 1.8.9
        return Minecraft.getInstance().player?.currentItemAttackStrengthDelay ?: 1f
        //? if = 1.8.9
        //return 0f
    }
    fun cooldownProgress(ahead: Int): Float {
        //? if > 1.8.9
        return AdminCombatClock.clock.progress(cooldownDelay(), ahead, tickRate())
        //? if = 1.8.9
        //return Float.POSITIVE_INFINITY
    }
    fun criticalState(): CriticalDecision.State? {
        val mc = Minecraft.getInstance(); val player = mc.player ?: return null
        //? if > 1.8.9 {
        val allowed = !player.isInWater && !player.isInLava && !player.isPassenger && !player.onClimbable() &&
            !player.isNoGravity && !player.isHandsBusy && !player.abilities.flying &&
            !player.hasEffect(MobEffects.LEVITATION) && !player.hasEffect(MobEffects.BLINDNESS) && !player.hasEffect(MobEffects.SLOW_FALLING)
        val motion = player.deltaMovement.y
        val ground = player.onGround()
        val jumping = mc.options.keyJump.isDown
        val gliding = player.isFallFlying
        val box = player.boundingBox
        val world = mc.level ?: return null
        //?} else {
        /*val allowed = !player.isInWater && !player.isInLava && player.vehicle == null && !player.isClimbing &&
            !player.abilities.flying && !player.hasStatusEffect(StatusEffect.BLINDNESS)
        val motion = player.velocityY; val ground = player.onGround
        val jumping = mc.options.jumpKey.isPressed; val gliding = false
        val box = player.shape; val world = mc.world ?: return null
        *///?}
        var web = false
        for (x in floor(box.minX).toInt()..floor(box.maxX).toInt())
            for (y in floor(box.minY).toInt()..floor(box.maxY).toInt())
                for (z in floor(box.minZ).toInt()..floor(box.maxZ).toInt())
                    if (world.getBlockState(BlockPos(x, y, z)).block is WebBlock) web = true
        return CriticalDecision.State(allowed && !web, ground, jumping, gliding, motion, 0.42,
            player.fallDistance.toDouble(), cooldownProgress(0), cooldownDelay(),
            AdminCombatClock.clock.ticks(0, tickRate()).toFloat(), AdminCombatClock.clock.tickSpeed(tickRate()),
            player.isSprinting,
            //? if > 1.8.9
            false,
            //? if = 1.8.9
            //true,
        )
    }
}
