/* TargetSelector / TargetPriority from LiquidBounce 0.43.0, CCBlueX, GPL-3.0-or-later. */
package org.polyfrost.polyplus.client.admin.combat

class TargetSelectorOptions {
    var fov = 180f
    var hurtTime = 10
    var priorities: List<String> = listOf("Type", "Direction")
    fun validate() {
        require(fov.isFinite() && fov in 0f..180f && hurtTime in 0..10)
        require(priorities.isNotEmpty() && priorities.distinct().size == priorities.size && PRIORITIES.containsAll(priorities))
    }
    companion object { val PRIORITIES = listOf("Type", "Health", "Distance", "Direction", "HurtTime", "Age") }
}
