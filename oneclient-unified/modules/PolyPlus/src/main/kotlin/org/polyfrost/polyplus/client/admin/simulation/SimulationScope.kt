package org.polyfrost.polyplus.client.admin.simulation

/** A prediction never changes the live world or emits audiovisual effects. */
object SimulationScope {
    private val depth = ThreadLocal.withInitial { 0 }
    @JvmStatic fun active() = depth.get() > 0
    fun <T> run(block: () -> T): T {
        depth.set(depth.get() + 1)
        try { return block() } finally { depth.set(depth.get() - 1) }
    }
}
