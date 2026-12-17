/* GlobalSettingsTarget / CombatExtensions from LiquidBounce 0.43.0.
 * Copyright (c) 2015 - 2026 CCBlueX. SPDX-License-Identifier: GPL-3.0-or-later.
 */
package org.polyfrost.polyplus.client.admin.combat

import net.minecraft.client.Minecraft
import org.badlion.client.AdminFeatures
import org.polyfrost.polyplus.client.PolyPlusConfig
import org.polyfrost.polyplus.client.admin.AdminJsonOptions
import org.polyfrost.polyplus.client.social.FriendsRepository
import org.polyfrost.polyplus.client.titans.TitansSocial
//? if > 1.8.9 {
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.player.Player
import net.minecraft.world.entity.AgeableMob
import net.minecraft.world.entity.NeutralMob
import net.minecraft.world.entity.ambient.Bat
import net.minecraft.world.entity.animal.allay.Allay
//? if >= 1.21.11
import net.minecraft.world.entity.animal.fish.WaterAnimal
//? if < 1.21.11
//import net.minecraft.world.entity.animal.WaterAnimal
import net.minecraft.world.entity.decoration.ArmorStand
import net.minecraft.world.entity.monster.Monster
import net.minecraft.world.entity.monster.Enemy
//?} else {
/*import net.minecraft.entity.Entity
import net.minecraft.entity.living.LivingEntity
import net.minecraft.entity.living.player.PlayerEntity as Player
import net.minecraft.entity.living.ArmorStandEntity as ArmorStand
import net.minecraft.entity.living.mob.passive.PassiveEntity
import net.minecraft.entity.living.mob.ambient.BatEntity as Bat
import net.minecraft.entity.living.mob.water.WaterMobEntity as WaterAnimal
import net.minecraft.entity.living.mob.monster.Monster
import net.minecraft.entity.living.mob.IronGolemEntity
*///?}

class TargetSettings {
    var combat: Set<String> = setOf("Players", "Hostile", "Angerable", "WaterCreature", "Invisible")
    fun validate() { require(CHOICES.containsAll(combat)) }
    companion object {
        val CHOICES = listOf("Players", "Hostile", "Angerable", "WaterCreature", "Passive", "ArmorStand", "Invisible", "Dead", "Sleeping", "Friends")
    }
}

object AdminTargets {
    val options = AdminJsonOptions(TargetSettings::class.java, ::TargetSettings, TargetSettings::validate,
        { PolyPlusConfig.adminTargetsJson }, { PolyPlusConfig.adminTargetsJson = it })

    @JvmStatic fun accepts(candidate: Any?): Boolean = accepts(candidate, options.snapshot().combat)
    fun accepts(candidate: Any?, selected: Set<String>): Boolean {
        if (!AdminFeatures.enabled() || candidate !is LivingEntity) return false
        val player = Minecraft.getInstance().player ?: return false
        if (candidate === player) return false
        if (!candidate.isAlive && "Dead" !in selected || candidate.isInvisible && "Invisible" !in selected) return false
        //? if > 1.8.9 {
        if (candidate.hasPassenger(player) || candidate.isRemoved || !candidate.level().worldBorder.isWithinBounds(candidate.blockPosition())) return false
        //?} else {
        /*if (candidate.rider === player || !candidate.world.worldBorder.contains(candidate.shape)) return false
        *///?}
        val friend = candidate is Player && (FriendsRepository.isFriend(candidate.uuid) ||
            TitansSocial.fresh() && TitansSocial.state()?.friends()?.any { it.uuid() == candidate.uuid } == true)
        if (friend && "Friends" !in selected) return false
        return when (candidate) {
            is Player -> (!candidate.isSleeping || "Sleeping" in selected) && ("Players" in selected || friend && "Friends" in selected)
            is WaterAnimal -> "WaterCreature" in selected
            //? if > 1.8.9 {
            is AgeableMob, is Bat, is Allay -> "Passive" in selected
            //?} else {
            /*is PassiveEntity, is Bat -> "Passive" in selected
            *///?}
            is ArmorStand -> "ArmorStand" in selected
            //? if > 1.8.9 {
            is Monster, is Enemy -> "Hostile" in selected
            is NeutralMob -> "Angerable" in selected
            //?} else {
            /*is Monster -> "Hostile" in selected
            is IronGolemEntity -> "Angerable" in selected
            *///?}
            else -> false
        }
    }
}
