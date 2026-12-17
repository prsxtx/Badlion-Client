/* ModuleAimbot target rotation and mouse-preserving interpolation from LiquidBounce 0.43.0.
 * Copyright (c) 2015 - 2026 CCBlueX. SPDX-License-Identifier: GPL-3.0-or-later.
 */
package org.polyfrost.polyplus.client.admin.aiming

import org.polyfrost.polyplus.client.admin.combat.TargetSelectorOptions

class AimbotSettings {
    var range = 4.2f
    var wallRange = 0f
    var target = TargetSelectorOptions()
    var aimPoint = AimPointOptions()
    var lazyRotation = false
    var crystals = false
    var crystalsOnly = false
    var crystalsOnlyWhileUsing = false
    var requires: Set<String> = emptySet()
    var angleSmooth = AngleSmoothing.Options()
    var axis: Set<String> = setOf("Horizontal", "Vertical")
    var ignore: Set<String> = emptySet()
    var targetRendering = TargetRenderingOptions()
    fun validate() {
        require(range.isFinite() && range in 1f..8f && wallRange.isFinite() && wallRange in 0f..range)
        target.validate(); aimPoint.validate(); angleSmooth.validate(); targetRendering.validate()
        require(REQUIRES.containsAll(requires) && setOf("Horizontal", "Vertical").containsAll(axis))
        require(setOf("Screen", "Container").containsAll(ignore))
    }
    companion object { val REQUIRES = setOf("Click", "MouseMovement", "Weapon", "EmptyHand", "VanillaName", "NotBreaking") }
}

/** Native entity enumeration, authority and rendering are supplied by the module adapter. */
class AimbotEngine(private val smoothing: AngleSmoothing = AngleSmoothing(),
                   private val points: AimPointTracker = AimPointTracker()) {
    data class Target(val identity: Any, val box: AimBox, val crystal: Boolean = false)
    private var start: AimRotation? = null
    private var end: AimRotation? = null
    private var previousDesired: AimRotation? = null
    var selected: Target? = null
        private set
    fun reset() { start = null; end = null; previousDesired = null; selected = null; points.reset() }

    fun tick(options: AimbotSettings, playerRotation: AimRotation, eyes: AimVector, candidates: Iterable<Target>,
             requirementsMet: Boolean, visible: (AimVector, AimVector) -> Boolean) {
        options.validate(); start = playerRotation
        selected = null; end = null
        if (!requirementsMet) return
        for (candidate in candidates) {
            var desired: AimRotation? = null
            if (options.lazyRotation) {
                val hit = candidate.box.clip(eyes, eyes + playerRotation.direction() * options.range.toDouble())
                if (hit != null && eyes.distanceToSqr(hit) < if (visible(eyes, hit)) options.range.toDouble() * options.range else options.wallRange.toDouble() * options.wallRange)
                    desired = playerRotation
            }
            if (desired == null) {
                val point = points.find(eyes, candidate.box, options.aimPoint)
                desired = raytraceAimBox(eyes, point.box, options.range.toDouble(), options.wallRange.toDouble(), point.pos, visible)?.rotation
            }
            if (desired == null) continue
            selected = candidate
            end = smoothing.process(options.angleSmooth, playerRotation, desired, previousDesired)
            previousDesired = desired
            return
        }
    }

    fun render(options: AimbotSettings, partialTicks: Float, timerSpeed: Float, screen: Boolean, container: Boolean): AimRotation? {
        if (screen && "Screen" !in options.ignore || container && "Container" !in options.ignore) return null
        val origin = start ?: return null; val target = end ?: return null
        val interpolated = origin.interpolate(target, timerSpeed * partialTicks)
        return AimRotation(if ("Horizontal" in options.axis) interpolated.yaw else origin.yaw,
            if ("Vertical" in options.axis) interpolated.pitch else origin.pitch)
    }

    fun mouseTurn(yawDelta: Double, pitchDelta: Double) {
        // Entity.turn applies these mouse deltas at 0.15 degrees per unit.
        fun move(rotation: AimRotation) = AimRotation(rotation.yaw + (yawDelta * 0.15).toFloat(),
            (rotation.pitch + (pitchDelta * 0.15).toFloat()).coerceIn(-90f, 90f))
        start = start?.let(::move); end = end?.let(::move)
    }
}
