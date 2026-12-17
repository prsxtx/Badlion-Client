package org.polyfrost.polyplus.client.gui.preview

import org.badlion.titans.geometry.AnimationClock

/** One clock for every local preview attachment, texture and emote. */
object PreviewTimeline {
    val clock = AnimationClock()
    @Volatile var active = false
        private set
    private val realtime = AnimationClock()
    fun begin() { clock.reset(); active = true }
    fun end() { active = false }
    fun seconds(): Double = if (active) clock.seconds() else realtime.seconds()
    fun ticks(): Float = (seconds() * 20).toFloat()
}
