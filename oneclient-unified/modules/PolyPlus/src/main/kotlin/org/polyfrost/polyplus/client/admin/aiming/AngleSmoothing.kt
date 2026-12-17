/* Linear, Sigmoid and Interpolation algorithms from LiquidBounce 0.43.0.
 * Copyright (c) 2015 - 2026 CCBlueX. SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.polyfrost.polyplus.client.admin.aiming

import kotlin.math.abs
import kotlin.math.exp
import kotlin.random.Random

class AngleSmoothing(private val random: Random = Random.Default) {
    class Options {
        var mode = "Interpolation"
        var horizontalPercentMin = 80
        var horizontalPercentMax = 85
        var verticalPercentMin = 20
        var verticalPercentMax = 25
        var directionChangeMin = 95
        var directionChangeMax = 100
        var interpolationMidpoint = 0.35f
        var linearHorizontalMin = 180f
        var linearHorizontalMax = 180f
        var linearVerticalMin = 180f
        var linearVerticalMax = 180f
        var sigmoidHorizontalMin = 180f
        var sigmoidHorizontalMax = 180f
        var sigmoidVerticalMin = 180f
        var sigmoidVerticalMax = 180f
        var sigmoidSteepness = 10f
        var sigmoidMidpoint = 0.3f

        fun validate() {
            require(mode in listOf("Interpolation", "Sigmoid", "Linear"))
            for ((min, max) in listOf(horizontalPercentMin to horizontalPercentMax, verticalPercentMin to verticalPercentMax))
                require(min in 1..100 && max in min..100)
            require(directionChangeMin in 0..100 && directionChangeMax in directionChangeMin..100)
            for ((min, max) in listOf(linearHorizontalMin to linearHorizontalMax, linearVerticalMin to linearVerticalMax,
                sigmoidHorizontalMin to sigmoidHorizontalMax, sigmoidVerticalMin to sigmoidVerticalMax))
                require(min.isFinite() && max.isFinite() && min in 0f..180f && max in min..180f)
            require(interpolationMidpoint.isFinite() && interpolationMidpoint in 0f..1f)
            require(sigmoidSteepness.isFinite() && sigmoidSteepness in 0f..20f)
            require(sigmoidMidpoint.isFinite() && sigmoidMidpoint in 0f..1f)
        }
    }
    private fun int(min: Int, max: Int) = random.nextInt(min, max + 1)
    private fun float(min: Float, max: Float) = min + random.nextFloat() * (max - min)

    fun process(options: Options, current: AimRotation, target: AimRotation,
                previousTarget: AimRotation? = null, activeTarget: Boolean = true): AimRotation {
        options.validate()
        val factors = when (options.mode) {
            "Linear" -> {
                if (activeTarget) float(options.linearHorizontalMin, options.linearHorizontalMax) to
                    float(options.linearVerticalMin, options.linearVerticalMax)
                else options.linearHorizontalMin to options.linearVerticalMin
            }
            "Sigmoid" -> {
                val distance = current.distanceTo(target).coerceAtMost(180f)
                val horizontal = if (activeTarget) float(options.sigmoidHorizontalMin, options.sigmoidHorizontalMax) else options.sigmoidHorizontalMin
                val vertical = if (activeTarget) float(options.sigmoidVerticalMin, options.sigmoidVerticalMax) else options.sigmoidVerticalMin
                fun factor(speed: Float): Float {
                    val difference = distance / 120f
                    val sigmoid = 1 / (1 + exp((-options.sigmoidSteepness * (difference - options.sigmoidMidpoint)).toDouble()))
                    return (sigmoid * speed).toFloat().coerceIn(0f, 180f)
                }
                factor(horizontal) to factor(vertical)
            }
            else -> {
                val (yaw, pitch) = current.deltaTo(target)
                val direction = if (activeTarget && previousTarget != null)
                    (previousTarget.distanceTo(target) / 180f).coerceIn(0f, 1f) * int(options.directionChangeMin, options.directionChangeMax) / 100f
                    else 0f
                val horizontal = (if (activeTarget) int(options.horizontalPercentMin, options.horizontalPercentMax) else options.horizontalPercentMin) / 100f
                val vertical = (if (activeTarget) int(options.verticalPercentMin, options.verticalPercentMax) else options.verticalPercentMin) / 100f
                fun factor(difference: Float, speed: Float): Float {
                    val t = (difference / 180f).coerceIn(0f, 1f)
                    val inverse = 1f - t
                    val bezier = (1f - inverse) * (1f - inverse) * 0.05f + 2f * (1f - inverse) * inverse + inverse * inverse
                    val sigmoid = 1f / (1f + exp(-0.5f * (t - 0.3f)))
                    return if (t > options.interpolationMidpoint) bezier * speed
                           else sigmoid * (speed + direction).coerceIn(0f, 1f)
                }
                factor(abs(yaw), horizontal.coerceIn(0f, 1f)) * abs(yaw) to
                    factor(abs(pitch), vertical.coerceIn(0f, 1f)) * abs(pitch)
            }
        }
        return current.towards(target, factors.first, factors.second)
    }
}
