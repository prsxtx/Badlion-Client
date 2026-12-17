@file:JvmName("ParticleSpawner")

package org.polyfrost.overflowparticles.client.utils

//? if >1.8.9 {
import net.minecraft.core.particles.ParticleOptions
import net.minecraft.world.level.Level
//?} else {
/*import net.minecraft.entity.particle.ParticleType
import net.minecraft.world.World
*///?}
import org.polyfrost.overflowparticles.client.config.ParticleConfig
import org.polyfrost.overflowparticles.client.config.OverflowParticlesConfig
import java.util.concurrent.ThreadLocalRandom
import org.badlion.client.ParticleBudget

private val multiplied = ThreadLocal.withInitial { false }
var isMultiplied: Boolean
    get() = multiplied.get()
    set(value) { multiplied.set(value) }

fun color(color: Int, targetColor: Float, config: ParticleConfig): Float {
    if (config.customColor) {
        val scalar = if (config.colorMode == 1 || OverflowParticlesConfig.removeColorFilter) 1f else targetColor
        return color / 255f * scalar
    }

    return if (OverflowParticlesConfig.removeColorFilter) 1f else targetColor
}

fun count(config: ParticleConfig, base: Int): Int {
    val multiplier = config.effectiveMultiplier().takeIf { it.isFinite() }?.coerceIn(0f, 10f) ?: 1f
    val scaled = multiplier * base
    val whole = scaled.toInt()
    return whole + if (ThreadLocalRandom.current().nextFloat() < scaled - whole) 1 else 0
}

fun limitedCount(config: ParticleConfig, base: Int): Int {
    val requested = count(config, base)
    return if (requested <= base) requested else base + ParticleBudget.extra(requested - base)
}

fun colorInt(color: Int, targetColor: Float, cfg: ParticleConfig): Int {
    return (color(color, targetColor, cfg) * 255f).toInt()
}

//? if >1.8.9 {
fun spawn(
    options: ParticleOptions,
    config: ParticleConfig,
    level: Level,
    ignoreRange: Boolean,
    x: Double, y: Double, z: Double,
    xOffset: Double, yOffset: Double, zOffset: Double,
) {
    repeat(limitedCount(config, 1)) {
        isMultiplied = true
        val modX = x - 0.5 + Math.random()
        val modY = y - 0.5 + Math.random()
        val modZ = z - 0.5 + Math.random()
        try { level.addParticle(
            options,
            ignoreRange,
            //? if >=1.21.4 {
            true,
            //?}
            modX, modY, modZ,
            xOffset, yOffset, zOffset,
        ) } finally { isMultiplied = false }
    }
}
//?} else {
/*fun spawn(
    type: ParticleType,
    config: ParticleConfig,
    level: World,
    ignoreRange: Boolean,
    x: Double, y: Double, z: Double,
    xOffset: Double, yOffset: Double, zOffset: Double,
    vararg parameters: Int,
) {
    repeat(limitedCount(config, 1)) {
        isMultiplied = true
        val modX = x - 0.5 + Math.random()
        val modY = y - 0.5 + Math.random()
        val modZ = z - 0.5 + Math.random()
        try { level.addParticle(
            type,
            ignoreRange,
            modX, modY, modZ,
            xOffset, yOffset, zOffset,
            *parameters,
        ) } finally { isMultiplied = false }
    }
}
*///?}
