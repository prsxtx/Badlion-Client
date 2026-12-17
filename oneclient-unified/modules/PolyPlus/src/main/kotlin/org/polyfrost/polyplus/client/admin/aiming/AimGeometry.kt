/* PointFinding, PlaneSection and BoxExtensions adapted from LiquidBounce 0.43.0.
 * Copyright (c) 2015 - 2026 CCBlueX. SPDX-License-Identifier: GPL-3.0-or-later.
 */
package org.polyfrost.polyplus.client.admin.aiming

import org.joml.Matrix3f
import org.joml.Vector3f
import kotlin.math.*

data class AimVector(val x: Double, val y: Double, val z: Double) {
    operator fun plus(other: AimVector) = AimVector(x + other.x, y + other.y, z + other.z)
    operator fun minus(other: AimVector) = AimVector(x - other.x, y - other.y, z - other.z)
    operator fun times(factor: Double) = AimVector(x * factor, y * factor, z * factor)
    fun dot(other: AimVector) = x * other.x + y * other.y + z * other.z
    fun lengthSquared() = dot(this)
    fun length() = sqrt(lengthSquared())
    fun normalized() = if (length() < 1.0E-12) ZERO else this * (1.0 / length())
    fun distanceToSqr(other: AimVector) = (this - other).lengthSquared()
    fun lerp(other: AimVector, delta: Double) = this + (other - this) * delta
    fun toFloat() = Vector3f(x.toFloat(), y.toFloat(), z.toFloat())
    companion object { val ZERO = AimVector(0.0, 0.0, 0.0) }
}

data class AimBox(val minX: Double, val minY: Double, val minZ: Double,
                  val maxX: Double, val maxY: Double, val maxZ: Double) {
    val center get() = AimVector((minX + maxX) / 2, (minY + maxY) / 2, (minZ + maxZ) / 2)
    val height get() = maxY - minY
    fun nearest(point: AimVector) = AimVector(point.x.coerceIn(minX, maxX), point.y.coerceIn(minY, maxY), point.z.coerceIn(minZ, maxZ))
    fun contains(point: AimVector) = point.x >= minX && point.x < maxX && point.y >= minY && point.y < maxY && point.z >= minZ && point.z < maxZ
    fun vertices() = (0..1).flatMap { x -> (0..1).flatMap { y -> (0..1).map { z ->
        AimVector(if (x == 0) minX else maxX, if (y == 0) minY else maxY, if (z == 0) minZ else maxZ)
    } } }
    fun move(offset: AimVector) = AimBox(minX + offset.x, minY + offset.y, minZ + offset.z, maxX + offset.x, maxY + offset.y, maxZ + offset.z)
    fun inflate(radius: Double) = AimBox(minX - radius, minY - radius, minZ - radius, maxX + radius, maxY + radius, maxZ + radius)
    fun clip(start: AimVector, end: AimVector): AimVector? {
        var entry = 0.0; var exit = 1.0
        val direction = end - start
        for ((origin, delta, low, high) in listOf(doubleArrayOf(start.x, direction.x, minX, maxX),
            doubleArrayOf(start.y, direction.y, minY, maxY), doubleArrayOf(start.z, direction.z, minZ, maxZ))) {
            if (delta == 0.0) { if (origin < low || origin > high) return null; continue }
            val first = (low - origin) / delta; val second = (high - origin) / delta
            entry = max(entry, min(first, second)); exit = min(exit, max(first, second))
            if (entry > exit) return null
        }
        return start + direction * entry
    }
}

/** The same perspective frame and cell-centred grid used by upstream PointTracker. */
fun projectAimPoints(eye: AimVector, box: AimBox, maxPoints: Int = 128): List<AimVector> {
    require(maxPoints > 0)
    if (box.contains(eye)) return emptyList()
    val direction = box.center - eye
    val lengthSquared = direction.lengthSquared()
    if (lengthSquared < 1.0E-20) return emptyList()
    val vertices = box.vertices()
    val origin = vertices.map { eye + direction * ((it - eye).dot(direction) / lengthSquared) }
        .minBy { it.distanceToSqr(eye) }.lerp(eye, 0.1)
    val normal = direction.normalized()
    val yaw = atan2(normal.z, normal.x).toFloat()
    val pitch = atan2(normal.y, sqrt(normal.x * normal.x + normal.z * normal.z)).toFloat()
    val toMatrix = Matrix3f().rotateY(-yaw).mul(Matrix3f().rotateZ(pitch))
    val backMatrix = Matrix3f().rotateZ(-pitch).mul(Matrix3f().rotateY(yaw))
    var minZ = 0f; var maxZ = 0f; var minY = 0f; var maxY = 0f
    for (vertex in vertices) {
        val ray = vertex - eye
        val projected = eye + ray * ((origin - eye).dot(normal) / ray.dot(normal))
        val rotated = (projected - origin).toFloat().mul(backMatrix)
        minZ = min(minZ, rotated.z); maxZ = max(maxZ, rotated.z)
        minY = min(minY, rotated.y); maxY = max(maxY, rotated.y)
    }
    fun Vector3f.toAim() = AimVector(x.toDouble(), y.toDouble(), z.toDouble())
    val start = Vector3f(0f, minY, minZ).mul(toMatrix).toAim() + origin
    val y = Vector3f(0f, maxY - minY, 0f).mul(toMatrix).toAim()
    val z = Vector3f(0f, 0f, maxZ - minZ).mul(toMatrix).toAim()
    val (countY, countZ) = fairAimPointCounts(y.length(), z.length(), maxPoints)
    val points = ArrayList<AimVector>(countY * countZ)
    for (iy in 0 until countY) for (iz in 0 until countZ) {
        val point = start + y * ((iy + 0.5) / countY) + z * ((iz + 0.5) / countZ)
        box.clip(eye, point.lerp(eye, -100.0))?.let(points::add)
    }
    return points
}

fun fairAimPointCounts(firstLength: Double, secondLength: Double, budget: Int): Pair<Int, Int> {
    require(budget > 0)
    val firstZero = firstLength * firstLength < 9.999999747378752E-6
    val secondZero = secondLength * secondLength < 9.999999747378752E-6
    return when {
        firstZero && secondZero -> 1 to 1
        firstZero -> 1 to budget
        secondZero -> budget to 1
        else -> { val first = min(budget, max(1, floor(sqrt(budget / (secondLength / firstLength))).toInt())); first to max(1, budget / first) }
    }
}

internal fun maxCosToBox(eye: AimVector, view: AimVector, box: AimBox): Double {
    if (rayHitsBox(eye, view, box)) {
        return 1.0
    }

    val xLoFront = eye.x < box.minX
    val xHiFront = eye.x > box.maxX
    val yLoFront = eye.y < box.minY
    val yHiFront = eye.y > box.maxY
    val zLoFront = eye.z < box.minZ
    val zHiFront = eye.z > box.maxZ

    var best = -1.0

    for (yi in 0..1) {
        val y = if (yi == 0) box.minY else box.maxY
        val yFront = if (yi == 0) yLoFront else yHiFront

        for (zi in 0..1) {
            val zFront = if (zi == 0) zLoFront else zHiFront
            if (yFront == zFront) continue

            val z = if (zi == 0) box.minZ else box.maxZ
            best = max(best, edgeMaxCos(eye, view, box.minX, y, z, box.maxX - box.minX, 0.0, 0.0))
        }
    }

    for (xi in 0..1) {
        val x = if (xi == 0) box.minX else box.maxX
        val xFront = if (xi == 0) xLoFront else xHiFront

        for (zi in 0..1) {
            val zFront = if (zi == 0) zLoFront else zHiFront
            if (xFront == zFront) continue

            val z = if (zi == 0) box.minZ else box.maxZ
            best = max(best, edgeMaxCos(eye, view, x, box.minY, z, 0.0, box.maxY - box.minY, 0.0))
        }
    }

    for (xi in 0..1) {
        val x = if (xi == 0) box.minX else box.maxX
        val xFront = if (xi == 0) xLoFront else xHiFront

        for (yi in 0..1) {
            val yFront = if (yi == 0) yLoFront else yHiFront
            if (xFront == yFront) continue

            val y = if (yi == 0) box.minY else box.maxY
            best = max(best, edgeMaxCos(eye, view, x, y, box.minZ, 0.0, 0.0, box.maxZ - box.minZ))
        }
    }

    return best
}

/**
 * Whether the ray `eye + t * view` with `t >= 0` meets [box]. An eye inside the box always hits.
 *
 * `box.clip(eye, eye.fma(t, view)).isPresent`
 *
 * @see AimBox.clip
 */
@Suppress("ReturnCount")
private fun rayHitsBox(eye: AimVector, view: AimVector, box: AimBox): Boolean {
    var tMin = 0.0
    var tMax = Double.POSITIVE_INFINITY

    if (view.x != 0.0) {
        val t1 = (box.minX - eye.x) / view.x
        val t2 = (box.maxX - eye.x) / view.x
        tMin = max(tMin, min(t1, t2))
        tMax = min(tMax, max(t1, t2))
        if (tMin > tMax) return false
    } else if (eye.x < box.minX || eye.x > box.maxX) {
        return false
    }

    if (view.y != 0.0) {
        val t1 = (box.minY - eye.y) / view.y
        val t2 = (box.maxY - eye.y) / view.y
        tMin = max(tMin, min(t1, t2))
        tMax = min(tMax, max(t1, t2))
        if (tMin > tMax) return false
    } else if (eye.y < box.minY || eye.y > box.maxY) {
        return false
    }

    if (view.z != 0.0) {
        val t1 = (box.minZ - eye.z) / view.z
        val t2 = (box.maxZ - eye.z) / view.z
        tMin = max(tMin, min(t1, t2))
        tMax = min(tMax, max(t1, t2))
        if (tMin > tMax) return false
    } else if (eye.z < box.minZ || eye.z > box.maxZ) {
        return false
    }

    return true
}

/**
 * Largest cosine between [view] and the direction from [eye] towards a point of the edge
 * `(ax, ay, az) + t * (wx, wy, wz)`, `t` in `[0, 1]`. The quadratic term cancels in the
 * derivative, so the endpoints and that single stationary point cover the maximum.
 */
private fun edgeMaxCos(
    eye: AimVector,
    view: AimVector,
    ax: Double,
    ay: Double,
    az: Double,
    wx: Double,
    wy: Double,
    wz: Double,
): Double {
    val px = ax - eye.x
    val py = ay - eye.y
    val pz = az - eye.z

    val a = px * view.x + py * view.y + pz * view.z
    val b = wx * view.x + wy * view.y + wz * view.z
    val c = px * px + py * py + pz * pz
    val d = px * wx + py * wy + pz * wz
    val e = wx * wx + wy * wy + wz * wz

    var best = max(cosAt(a, c), cosAt(a + b, c + 2.0 * d + e))

    // A zero denominator yields NaN or an infinity, which the range check rejects
    val t = (a * d - b * c) / (b * d - a * e)
    if (t > 0.0 && t < 1.0) {
        best = max(best, cosAt(a + b * t, c + 2.0 * d * t + e * t * t))
    }

    return best
}

/**
 * @param along projection of the offset on the view direction
 * @param lengthSquared squared length of that offset
 */
private fun cosAt(along: Double, lengthSquared: Double): Double =
    if (lengthSquared <= 0.0) 1.0 else along / sqrt(lengthSquared)

