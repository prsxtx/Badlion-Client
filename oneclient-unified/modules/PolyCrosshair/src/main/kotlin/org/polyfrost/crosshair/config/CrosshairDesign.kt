package org.polyfrost.crosshair.config

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** Rasterized only when editing. The gameplay renderer reuses its existing texture cache. */
object CrosshairDesign {
    val TYPES = arrayOf("Cross", "Circle", "Arrow", "Triangle", "Square", "Dot", "Circle Dot", "X", "None")

    fun pixels(
        cells: Int, type: Int, width: Float, height: Float, gap: Float, thickness: Float,
        color: Int, dot: Boolean, dotSize: Float, dotType: Int, dotColor: Int,
        dotOutline: Boolean, outlineSize: Float, outlineColor: Int,
        rounding: Float = 0f, top: Boolean = true, bottom: Boolean = true,
        left: Boolean = true, right: Boolean = true,
    ): CrosshairPixels {
        val result = CrosshairPixels(cells)
        val cx = (cells - 1) / 2f
        val rx = width.coerceIn(1f, 24f)
        val ry = height.coerceIn(1f, 24f)
        val half = thickness.coerceIn(.5f, 6f) / 2f
        val space = gap.coerceIn(0f, 16f)
        fun arm(along: Float, across: Float, start: Float, finish: Float): Boolean {
            val reach = (finish - start) / 2f
            val radius = rounding.coerceIn(0f, min(reach, half))
            val x = abs(along - (start + finish) / 2f) - reach + radius
            val y = abs(across) - half + radius
            return x <= radius && y <= radius && hypot(max(x, 0f), max(y, 0f)) <= radius
        }
        fun insideDot(x: Float, y: Float, radius: Float): Boolean =
            if (dotType == 0) hypot(x, y) <= radius else max(abs(x), abs(y)) <= radius

        fun shape(x: Float, y: Float): Boolean =
            when (type) {
                0 -> (left && arm(-x, y, space, rx + space)) ||
                    (right && arm(x, y, space, rx + space)) ||
                    (top && arm(-y, x, space, ry + space)) ||
                    (bottom && arm(y, x, space, ry + space))
                1, 6 -> abs(hypot(x / rx, y / ry) - 1f) * min(rx, ry) <= half
                2 -> distance(x, y, -rx, ry, 0f, -ry) <= half || distance(x, y, 0f, -ry, rx, ry) <= half
                3 -> distance(x, y, -rx, ry, 0f, -ry) <= half ||
                    distance(x, y, 0f, -ry, rx, ry) <= half || distance(x, y, rx, ry, -rx, ry) <= half
                4 -> (left && arm(y, x + rx, -ry - half, ry + half)) ||
                    (right && arm(y, x - rx, -ry - half, ry + half)) ||
                    (top && arm(x, y + ry, -rx - half, rx + half)) ||
                    (bottom && arm(x, y - ry, -rx - half, rx + half))
                7 -> distance(x, y, -rx, -ry, rx, ry) <= half || distance(x, y, -rx, ry, rx, -ry) <= half
                else -> false
            }
        for (y in 0 until cells) for (x in 0 until cells) {
            val px = x - cx
            val py = y - cx
            var argb = if (shape(px, py)) color else 0
            if (dot || type == 5 || type == 6) {
                val radius = dotSize.coerceIn(.5f, 8f) / 2f
                if (dotOutline && insideDot(px, py, radius + outlineSize.coerceIn(0f, 3f))) argb = outlineColor
                if (insideDot(px, py, radius)) argb = dotColor
            }
            result[x, y] = argb
        }
        return result
    }

    private fun distance(x: Float, y: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
        val dx = bx - ax
        val dy = by - ay
        val t = ((x - ax) * dx + (y - ay) * dy) / (dx * dx + dy * dy)
        return hypot(x - ax - t.coerceIn(0f, 1f) * dx, y - ay - t.coerceIn(0f, 1f) * dy)
    }
}
