/* Rotation control math adapted from LiquidBounce 0.43.0, CCBlueX, GPL-3.0-or-later. */
package org.polyfrost.polyplus.client.admin.aiming

import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.math.sin
import kotlin.math.cos
import kotlin.math.atan2

data class AimRotation(val yaw: Float, val pitch: Float) {
    fun direction(): AimVector {
        val y = Math.toRadians(yaw.toDouble()); val p = Math.toRadians(pitch.toDouble())
        return AimVector(-sin(y) * cos(p), -sin(p), cos(y) * cos(p))
    }
    fun deltaTo(target: AimRotation): Pair<Float, Float> = wrap(target.yaw - yaw) to (target.pitch - pitch)
    fun distanceTo(target: AimRotation): Float {
        val (y, p) = deltaTo(target)
        return sqrt(y * y + p * p)
    }
    fun towards(target: AimRotation, horizontal: Float, vertical: Float): AimRotation {
        val (y, p) = deltaTo(target)
        val distance = sqrt(y * y + p * p)
        if (distance == 0f) return this
        val maxYaw = abs(y / distance) * horizontal
        val maxPitch = abs(p / distance) * vertical
        return AimRotation(yaw + y.coerceIn(-maxYaw, maxYaw), pitch + p.coerceIn(-maxPitch, maxPitch))
    }
    fun interpolate(target: AimRotation, factor: Float) =
        AimRotation(Math.fma(factor, target.yaw - yaw, yaw), Math.fma(factor, target.pitch - pitch, pitch))

    companion object {
        fun lookingAt(point: AimVector, eyes: AimVector): AimRotation {
            val delta = point - eyes
            return AimRotation((Math.toDegrees(atan2(delta.z, delta.x)) - 90).toFloat(),
                -Math.toDegrees(atan2(delta.y, sqrt(delta.x * delta.x + delta.z * delta.z))).toFloat())
        }
        fun wrap(value: Float): Float {
            var angle = value % 360f
            if (angle >= 180f) angle -= 360f
            if (angle < -180f) angle += 360f
            return angle
        }
    }
}
