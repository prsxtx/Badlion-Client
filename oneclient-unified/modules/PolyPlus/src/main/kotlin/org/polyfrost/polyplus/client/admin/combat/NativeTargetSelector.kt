/* TargetSelector / TargetPriority / actual scoreboard health from LiquidBounce 0.43.0.
 * Copyright (c) 2015 - 2026 CCBlueX. SPDX-License-Identifier: GPL-3.0-or-later.
 */
package org.polyfrost.polyplus.client.admin.combat

import net.minecraft.client.Minecraft
import org.badlion.client.AdminFeatures
import org.polyfrost.polyplus.client.admin.aiming.AimBox
import org.polyfrost.polyplus.client.admin.aiming.AimRotation
import org.polyfrost.polyplus.client.admin.aiming.AimVector
import org.polyfrost.polyplus.client.admin.aiming.maxCosToBox
import kotlin.math.cos
//? if > 1.8.9 {
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.player.Player
import net.minecraft.world.entity.monster.Enemy
import net.minecraft.world.scores.DisplaySlot
//?} else {
/*import net.minecraft.entity.Entity
import net.minecraft.entity.living.LivingEntity
import net.minecraft.entity.living.player.PlayerEntity as Player
import net.minecraft.entity.living.mob.monster.Monster as Enemy
*///?}

object NativeTargetSelector {
    fun eye(): AimVector {
        val player = Minecraft.getInstance().player ?: return AimVector.ZERO
        val eye = player.getEyePosition(1f)
        return AimVector(eye.x, eye.y, eye.z)
    }
    fun rotation(): AimRotation {
        val player = Minecraft.getInstance().player ?: return AimRotation(0f, 0f)
        //? if > 1.8.9
        return AimRotation(player.yRot, player.xRot)
        //? if = 1.8.9
        //return AimRotation(player.yaw, player.pitch)
    }
    fun position(entity: Entity): AimVector {
        //? if > 1.8.9
        return AimVector(entity.x, entity.y, entity.z)
        //? if = 1.8.9
        //return AimVector(entity.x, entity.y, entity.z)
    }
    fun box(entity: Entity): AimBox {
        //? if > 1.8.9
        val bounds = entity.boundingBox
        //? if = 1.8.9
        //val bounds = entity.shape
        return AimBox(bounds.minX, bounds.minY, bounds.minZ, bounds.maxX, bounds.maxY, bounds.maxZ)
    }
    fun hitbox(entity: Entity): AimBox {
        //? if > 1.8.9
        return box(entity).inflate(entity.pickRadius.toDouble())
        //? if = 1.8.9
        //return box(entity).inflate(entity.pickRadius.toDouble())
    }
    fun entities(): Iterable<Entity> {
        val mc = Minecraft.getInstance()
        //? if > 1.8.9
        return mc.level?.entitiesForRendering() ?: emptyList()
        //? if = 1.8.9
        //return mc.world?.entities ?: emptyList()
    }
    fun distanceSquared(entity: Entity) = eye().distanceToSqr(box(entity).nearest(eye()))
    fun crosshairCos(entity: Entity) = maxCosToBox(eye(), rotation().direction(), box(entity))
    fun inFov(entity: Entity, fov: Float) = fov >= 180f || cos(Math.toRadians(fov.toDouble())) <= crosshairCos(entity)
    private data class Candidate(val entity: LivingEntity, val distance: Double, val direction: Double,
        val type: Int, val health: Float, val hurt: Int, val age: Int)

    fun targets(minRange: Float, maxRange: Float, settings: TargetSelectorOptions): List<LivingEntity> {
        if (!AdminFeatures.enabled() || Minecraft.getInstance().player == null) return emptyList()
        settings.validate()
        require(minRange.isFinite() && maxRange.isFinite() && minRange >= 0 && maxRange >= minRange)
        val eye = eye(); val view = rotation().direction()
        val min = minRange.toDouble() * minRange; val max = maxRange.toDouble() * maxRange
        val needDirection = settings.fov < 180f || "Direction" in settings.priorities
        val needHealth = "Health" in settings.priorities
        val candidates = mutableListOf<Candidate>()
        for (entity in entities()) {
            if (entity !is LivingEntity || !AdminTargets.accepts(entity)) continue
            //? if > 1.8.9 {
            if (entity.isRemoved || entity.hurtTime > settings.hurtTime) continue
            val hurt = entity.hurtTime; val age = entity.tickCount
            //?} else {
            /*if (entity.removed || entity.damagedTimer > settings.hurtTime) continue
            val hurt = entity.damagedTimer; val age = entity.ticks
            *///?}
            val bounds = box(entity)
            val distance = eye.distanceToSqr(bounds.nearest(eye))
            if (distance < min || distance > max) continue
            val direction = if (needDirection) maxCosToBox(eye, view, bounds) else 0.0
            if (settings.fov < 180f && direction < cos(Math.toRadians(settings.fov.toDouble()))) continue
            candidates += Candidate(entity, distance, direction, when (entity) { is Player -> 0; is Enemy -> 1; else -> Int.MAX_VALUE },
                if (needHealth) actualHealth(entity) else 0f, hurt, age)
        }
        candidates.sortWith(Comparator { first, second ->
            var order = 0
            for (priority in settings.priorities) {
                order = when (priority) {
                    "Type" -> first.type.compareTo(second.type)
                    "Health" -> first.health.compareTo(second.health)
                    "Distance" -> first.distance.compareTo(second.distance)
                    "Direction" -> second.direction.compareTo(first.direction)
                    "HurtTime" -> first.hurt.compareTo(second.hurt)
                    "Age" -> second.age.compareTo(first.age)
                    else -> 0
                }
                if (order != 0) break
            }
            order
        })
        return candidates.map { it.entity }
    }
    fun actualHealth(entity: LivingEntity): Float {
        if (entity === Minecraft.getInstance().player) return entity.health
        //? if > 1.8.9 {
        val scoreboard = entity.level().scoreboard
        val objective = scoreboard.getDisplayObjective(DisplaySlot.BELOW_NAME) ?: return entity.health
        val title = objective.displayName.string
        if (HEALTH_KEYWORDS.none(title::contains)) return entity.health
        return scoreboard.getPlayerScoreInfo(entity, objective)?.value()?.toFloat() ?: entity.health
        //?} else {
        /*val scoreboard = entity.world.scoreboard
        val objective = scoreboard.getDisplayObjective(2) ?: return entity.health
        if (HEALTH_KEYWORDS.none(objective.displayName::contains)) return entity.health
        return scoreboard.getScores(entity.name)?.get(objective)?.get()?.toFloat() ?: entity.health
        *///?}
    }
    private val HEALTH_KEYWORDS = arrayOf("❤", "HP", "Health", "Здоровья", "Здоровье")
}
