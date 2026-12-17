/* FallingPlayer.findCollision from Minecraft Agent, CCBlueX, GPL-3.0-or-later. */
package org.polyfrost.polyplus.client.admin.simulation

import net.minecraft.client.Minecraft

object FallingForecast {
    fun landing(ticks: Int, initialMotionY: Double): Int? {
        val player = Minecraft.getInstance().player ?: return null
        val simulated = NativeSimulatedPlayer.fromPlayer(player, SimulationInput.fromClient(jump = false), false)
        //? if > 1.8.9
        simulated.deltaMovement = simulated.deltaMovement.multiply(1.0, 0.0, 1.0).add(0.0, initialMotionY, 0.0)
        //? if = 1.8.9
        //simulated.velocityY = initialMotionY
        for (tick in 0 until ticks.coerceIn(0, 1200)) {
            simulated.tick()
            //? if > 1.8.9
            if (simulated.onGround()) return tick
            //? if = 1.8.9
            //if (simulated.onGround) return tick
        }
        return null
    }
}
