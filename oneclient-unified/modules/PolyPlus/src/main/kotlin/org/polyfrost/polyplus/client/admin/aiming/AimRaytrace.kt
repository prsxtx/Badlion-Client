/* RotationFinding.raytraceBox and its sampling policy, LiquidBounce 0.43.0.
 * Copyright (c) 2015 - 2026 CCBlueX. SPDX-License-Identifier: GPL-3.0-or-later.
 */
package org.polyfrost.polyplus.client.admin.aiming

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.sqrt

data class AimHit(val rotation: AimRotation, val point: AimVector)

private fun AimBox.firstHit(eyes: AimVector, end: AimVector): AimVector? =
    if (contains(eyes)) { if (contains(end)) null else clip(end, eyes) } else clip(eyes, end)

fun raytraceAimBox(eyes: AimVector, box: AimBox, range: Double, wallRange: Double,
                  preferred: AimVector, visible: (AimVector, AimVector) -> Boolean): AimHit? {
    require(range.isFinite() && wallRange.isFinite() && range >= 0 && wallRange >= 0)
    val rangeSquared = range * range; val wallSquared = wallRange * wallRange
    box.firstHit(eyes, preferred)?.let { point ->
        if (eyes.distanceToSqr(point) < if (visible(eyes, point)) rangeSquared else wallSquared)
            return AimHit(AimRotation.lookingAt(point, eyes), point)
    }
    val preference = AimRotation.lookingAt(preferred, eyes)
    var bestVisible: AimHit? = null; var bestHidden: AimHit? = null
    fun consider(point: AimVector) {
        val hit = box.firstHit(eyes, eyes + (point - eyes) * 2.0) ?: return
        val distance = eyes.distanceToSqr(hit)
        val seen = visible(eyes, hit)
        if (distance >= if (seen) rangeSquared else wallSquared) return
        val candidate = AimHit(AimRotation.lookingAt(point, eyes), point)
        val current = if (seen) bestVisible else bestHidden
        if (current == null || preference.distanceTo(candidate.rotation) < preference.distanceTo(current.rotation)) {
            if (seen) bestVisible = candidate else bestHidden = candidate
        }
    }
    consider(preferred); consider(box.nearest(eyes))
    val points = projectAimPoints(eyes, box, 256)
    if (points.isNotEmpty()) points.forEach(::consider)
    else sampleAimSurface(box).forEach(::consider)
    return bestVisible ?: bestHidden
}

private fun sampleAimSurface(box: AimBox): List<AimVector> {
    val points = ArrayList<AimVector>()
    val lengths = doubleArrayOf(box.maxX - box.minX, box.maxY - box.minY, box.maxZ - box.minZ)
    for (fixed in 0..2) {
        val first = (0..2).first { it != fixed }; val second = (0..2).last { it != fixed }
        val spacing = max(0.1, sqrt(lengths[first] * lengths[second] / 100))
        val firstCount = max(1, ceil(lengths[first] / spacing).toInt())
        val secondCount = max(1, ceil(lengths[second] / spacing).toInt())
        for (side in 0..1) for (a in 0 until firstCount) for (b in 0 until secondCount) {
            val coords = doubleArrayOf(box.minX, box.minY, box.minZ)
            coords[fixed] += side * lengths[fixed]
            coords[first] += (a + 0.5) / firstCount * lengths[first]
            coords[second] += (b + 0.5) / secondCount * lengths[second]
            points += AimVector(coords[0], coords[1], coords[2])
        }
    }
    return points
}
