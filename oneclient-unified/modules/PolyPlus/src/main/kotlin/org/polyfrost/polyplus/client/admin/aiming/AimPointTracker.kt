/* PointTracker and its Delay/Lazy/Gaussian processors from LiquidBounce 0.43.0.
 * Copyright (c) 2015 - 2026 CCBlueX. SPDX-License-Identifier: GPL-3.0-or-later.
 */
package org.polyfrost.polyplus.client.admin.aiming

import java.security.SecureRandom
import java.util.Random
import kotlin.math.abs

class AimPointOptions {
    var exemptBoxParts: Set<String> = emptySet()
    var exemptBestHitVector = false
    var exemptVertical = 0.2f
    var exemptHorizontal = 0.1f
    var gaussian = false
    var yawOffsetMin = 0f
    var yawOffsetMax = 0f
    var pitchOffsetMin = 0f
    var pitchOffsetMax = 0f
    var chance = 100f
    var speedMin = 0.1f
    var speedMax = 0.2f
    var tolerance = 0.05f
    var dynamic = false
    var dynamicHurtTime = 10
    var dynamicYawFactor = 0f
    var dynamicPitchFactor = 0f
    var dynamicSpeedMin = 0.5f
    var dynamicSpeedMax = 0.75f
    var dynamicTolerance = 0.1f
    var lazy = false
    var thresholdMin = 0.1f
    var thresholdMax = 0.2f
    var delay = false
    var delayMin = 2
    var delayMax = 4
    fun validate() {
        require(setOf("Head", "Body", "Feet").containsAll(exemptBoxParts))
        for (value in listOf(exemptVertical, exemptHorizontal)) require(value.isFinite() && value in 0f..1f)
        fun range(low: Float, high: Float, min: Float, max: Float) {
            require(low.isFinite() && high.isFinite() && low in min..max && high in low..max)
        }
        range(yawOffsetMin, yawOffsetMax, 0f, 1f); range(pitchOffsetMin, pitchOffsetMax, 0f, 1f)
        range(speedMin, speedMax, 0.01f, 1f); range(dynamicSpeedMin, dynamicSpeedMax, 0.01f, 1f)
        range(thresholdMin, thresholdMax, 0.01f, 0.4f)
        require(chance.isFinite() && chance in 0f..100f && dynamicHurtTime in 0..10)
        for (value in listOf(tolerance, dynamicTolerance)) require(value.isFinite() && value in 0.01f..0.1f)
        for (value in listOf(dynamicYawFactor, dynamicPitchFactor)) require(value.isFinite() && value in 0f..10f)
        require(delayMin in 0..5 && delayMax in delayMin..5)
    }
}

@ConsistentCopyVisibility
data class AimPoint private constructor(val pos: AimVector, val box: AimBox) {
    operator fun plus(offset: AimVector) = of(pos + offset, box.move(offset))
    companion object { fun of(point: AimVector, box: AimBox) = AimPoint(box.nearest(point), box) }
}

class AimPointTracker(private val random: Random = SecureRandom()) {
    private var delayed: AimPoint? = null
    private var lazyPoint: AimPoint? = null
    private var currentDelay = 0
    private var currentThreshold = 0f
    private var delayRange: Pair<Int, Int>? = null
    private var thresholdRange: Pair<Float, Float>? = null
    private var offset = AimVector.ZERO
    private var targetOffset = AimVector.ZERO
    private fun float(low: Float, high: Float) = low + random.nextFloat() * (high - low)
    private fun delay(options: AimPointOptions) = options.delayMin + random.nextInt(options.delayMax - options.delayMin + 1)
    fun reset() {
        delayed = null; lazyPoint = null; currentDelay = 0; currentThreshold = 0f
        delayRange = null; thresholdRange = null; offset = AimVector.ZERO; targetOffset = AimVector.ZERO
    }
    fun find(eyes: AimVector, box: AimBox, options: AimPointOptions): AimPoint {
        options.validate()
        val points = projectAimPoints(eyes, box)
        val best = points.minByOrNull { it.distanceToSqr(eyes) } ?: box.nearest(eyes)
        val length = box.height / 3
        val filtered = points.filter { point ->
            val part = when {
                point.y > box.maxY - length && point.y <= box.maxY -> "Head"
                point.y >= box.minY + length && point.y <= box.maxY - length -> "Body"
                else -> "Feet"
            }
            val delta = point - best
            part !in options.exemptBoxParts && !(options.exemptBestHitVector &&
                delta.x * delta.x + delta.z * delta.z < options.exemptHorizontal * options.exemptHorizontal &&
                abs(delta.y) < options.exemptVertical)
        }
        var point = AimPoint.of(filtered.minByOrNull { it.distanceToSqr(eyes) } ?: best, box)
        if (options.delay) point = delayed(point, options)
        if (options.lazy) point = lazy(point, options)
        if (options.gaussian) point = gaussian(point, options)
        return point
    }
    private fun delayed(point: AimPoint, options: AimPointOptions): AimPoint {
        val range = options.delayMin to options.delayMax
        if (delayRange != range) { currentDelay = delay(options); delayRange = range }
        if (point == delayed) return point
        val previous = delayed ?: return point.also { delayed = it }
        currentDelay--
        if (currentDelay > 0) return previous
        delayed = point; currentDelay = delay(options)
        // Upstream intentionally returns the old point on the tick the delay expires.
        return previous
    }
    private fun lazy(point: AimPoint, options: AimPointOptions): AimPoint {
        val range = options.thresholdMin to options.thresholdMax
        if (thresholdRange != range) { currentThreshold = float(range.first, range.second); thresholdRange = range }
        val previous = lazyPoint ?: return point.also { lazyPoint = it }
        if (point.pos.distanceToSqr(previous.pos) < currentThreshold * currentThreshold) return previous
        lazyPoint = point; currentThreshold = float(range.first, range.second)
        return point
    }
    private fun gaussian(point: AimPoint, options: AimPointOptions): AimPoint {
        if (float(options.yawOffsetMin, options.yawOffsetMax) > 0 &&
            float(options.pitchOffsetMin, options.pitchOffsetMax) > 0 && options.chance > 0) {
            // The upstream processor passes PointInsideBox, so its `entity is LivingEntity`
            // Dynamic branch is not reached through PointTracker. Retain that exact behavior.
            val yaw = float(options.yawOffsetMin, options.yawOffsetMax).toDouble()
            val pitch = float(options.pitchOffsetMin, options.pitchOffsetMax).toDouble()
            if (abs(offset.x - targetOffset.x) < options.tolerance && abs(offset.y - targetOffset.y) < options.tolerance &&
                abs(offset.z - targetOffset.z) < options.tolerance) {
                if (random.nextFloat() * 100 < options.chance) targetOffset = AimVector(
                    (0.00942273861037109 + random.nextGaussian() * 0.23319837528201348) * yaw,
                    (-0.30075078007595923 + random.nextGaussian() * 0.3492437109081718) * pitch,
                    (0.013282929419023442 + random.nextGaussian() * 0.24453708645460387) * yaw)
            } else {
                fun step(current: Double, target: Double) = current + float(options.speedMin, options.speedMax) * (target - current)
                offset = AimVector(step(offset.x, targetOffset.x), step(offset.y, targetOffset.y), step(offset.z, targetOffset.z))
            }
        }
        return point + offset
    }
}
