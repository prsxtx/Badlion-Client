/* TargetRenderer options, heights and AnimatedValueGroup from LiquidBounce 0.43.0.
 * Copyright (c) 2015 - 2026 CCBlueX. SPDX-License-Identifier: GPL-3.0-or-later.
 */
package org.polyfrost.polyplus.client.admin.aiming

import org.joml.Vector2f
import kotlin.math.sin

class TargetRenderingOptions {
    var enabled = true
    var mode = "GlowingCircle"
    var legacy = Legacy(); var circle = Circle(); var image = Image(); var glowingCircle = GlowingCircle()
    var ghost = Ghost(); var hearts = Hearts(); var text = Text(); var arrow = Arrow()
    fun validate() {
        require(mode in MODES); legacy.validate(); circle.validate(); image.validate(); glowingCircle.validate()
        ghost.validate(); hearts.validate(); text.validate(); arrow.validate()
    }
    class Legacy {
        var size = 0.5f; var height = 0.1f; var color = BLUE; var extraYOffset = 0.1f
        fun validate() { bound(size, .1f, 2f); bound(height, .02f, 2f); argb(color); bound(extraYOffset, 0f, 1f) }
    }
    class Circle {
        var radius = .85f; var innerRadius = 0f; var height = Height()
        var outerColor = BLUE; var innerColor = BLUE; var outlineColor = "FF007CFF"
        fun validate() { bound(radius,.1f,2f); bound(innerRadius,0f,radius); height.validate(); listOf(outerColor,innerColor,outlineColor).forEach(::argb) }
    }
    class GlowingCircle {
        var radius = .85f; var height = Height(); var outerColor = BLUE
        var glowColor = "004677FF"; var glowHeight = .3f; var outlineColor = "FF007CFF"
        fun validate() { bound(radius,.1f,2f); bound(glowHeight,-1f,1f); height.validate(); listOf(outerColor,glowColor,outlineColor).forEach(::argb) }
    }
    class Image {
        var source = "Custom"; var file = ""; var preset = "Marker1"
        var scaleX = 1f; var scaleY = 1f; var color = "FFFFFFFF"; var rotate = Animation(); var height = Height()
        fun validate() {
            require(source in listOf("Custom","Builtin") && preset in listOf("Marker1","Marker2") && file.length <= 4096)
            require(scaleX.isFinite() && scaleY.isFinite()); argb(color); rotate.validate(); height.validate()
        }
    }
    class Ghost {
        var color = "FF0000FF"; var size = .5f; var length = 25
        fun validate() { argb(color); bound(size,.4f,.7f); require(length in 15..40) }
    }
    class Hearts {
        var color = "B4FFFFFF"; var dynamicCount = true; var heartCount = 10; var yOffset = .1f; var size = .15f
        var orbitRadius = .5f; var orbitSpeed = 35f; var squeezeStrength = .25f; var squeezeSpeed = 2; var canBeCovered = false
        fun validate() {
            argb(color); require(heartCount in 1..32 && squeezeSpeed in 1..4); bound(yOffset,-1f,3f); bound(size,.05f,1f)
            bound(orbitRadius,.1f,1f); bound(orbitSpeed,-360f,360f); bound(squeezeStrength,0f,1f)
        }
    }
    class Text {
        var scale = 1f; var shadow = true; var color = "FFFF0000"; var lines = listOf("TARGET"); var height = Height()
        fun validate() { bound(scale,.01f,10f); argb(color); require(lines.size <= 256 && lines.all { it.length <= 4096 }); height.validate() }
    }
    class Arrow {
        var color = "FFFF0000"; var outlineColor = "00000000"; var size = 1.5f
        fun validate() { argb(color); argb(outlineColor); bound(size,.5f,20f) }
    }
    class Height {
        var mode = "Feet"; var feetOffset = 0f; var topOffset = 0f; var relative = .5f
        var speed = .18f; var multiplier = .4f; var offset = 1.3f; var glowOffset = -1f
        fun validate() {
            require(mode in HEIGHT_MODES); bound(feetOffset,-1f,1f); bound(topOffset,-1f,1f); bound(relative,-.5f,1.5f)
            bound(speed,.01f,1f); bound(multiplier,.1f,1f); bound(offset,0f,2f); bound(glowOffset,-3.1f,3.1f)
        }
        fun value(height: Double, health: Float, maxHealth: Float, age: Int, partial: Float, glow: Boolean = false): Double = when(mode) {
            "Top" -> height + topOffset
            "Relative" -> height * relative
            "Health" -> if (maxHealth > 0) height * health / maxHealth else 0.0
            "Animated" -> sin(((age + partial) * speed + if (glow) glowOffset else 0f).toDouble()) * multiplier + offset
            else -> feetOffset.toDouble()
        }
    }
    class CurvePoint { var x = 0f; var y = 0f; constructor(); constructor(x: Float,y: Float) { this.x=x; this.y=y } }
    class Animation {
        var period = 1000; var symmetric = true
        var points = listOf(CurvePoint(0f,0f),CurvePoint(1f,0f)); var tension = .4f
        fun validate() {
            require(period in 10..20000 && points.size in 2..256)
            points.forEach { bound(it.x,0f,1f); bound(it.y,-180f,180f) }; bound(tension,0f,1f)
        }
        fun value(elapsedMs: Long): Float {
            val whole = if(symmetric) period.toLong()*2 else period.toLong()
            val step = Math.floorMod(elapsedMs, whole).toFloat()/period
            val progress = if(symmetric && step > 1) 2-step else step
            return CurveUtil.transform(points.map { Vector2f(it.x,it.y) },progress,tension)
        }
    }
    companion object {
        const val BLUE = "644677FF"
        val MODES = listOf("Legacy","Circle","Image","GlowingCircle","Ghost","Hearts","Text2D","Arrow")
        val HEIGHT_MODES = listOf("Feet","Top","Relative","Health","Animated")
        private fun bound(value: Float,min: Float,max: Float) { require(value.isFinite() && value in min..max) }
        fun argb(value: String): Int {
            val text = value.removePrefix("#")
            require(text.length in listOf(6,8) && text.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' })
            return text.toLong(16).toInt() or if(text.length==6) 0xFF000000.toInt() else 0
        }
    }
}
