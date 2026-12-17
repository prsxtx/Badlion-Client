/* ModuleTickBase settings from LiquidBounce 0.43.0, CCBlueX, GPL-3.0-or-later. */
package org.polyfrost.polyplus.client.admin.tickbase

import org.polyfrost.polyplus.client.admin.aiming.TargetRenderingOptions

class TickBaseSettings {
    var mode="Timer"
    var requires: Set<String> = setOf("KillAura")
    var chance=100f;var cooldownMin=0;var cooldownMax=0;var attackCooldown=1f
    var maxBalance=3;var chargeRange=50f;var chargeSpeed=.9f;var chargeWhileUsingItem=false
    var resetBalanceOnFlag=true;var boostSpeed=5f
    class Burst {var maxTicks=4;var delayMin=0;var delayMax=0}
    var holdFirst=Burst();var burstFirst=Burst()
    class Advantage {
        var enabled=true;var enemyRange=3f;var knockbackTicks=2;var knockbackMultiplier=1f
        var skipInvulnerable=true;var enemyCooldown=true;var criticals=true
    }
    var advantage=Advantage()
    class Visuals {var enabled=true;var color="FF4677FF";var balanceRing=true}
    var visuals=Visuals()
    fun validate() {
        require(mode in listOf("Timer","HoldFirst","BurstFirst"))
        require(setOf("KillAura","LookingAt","Click","OnGround").containsAll(requires))
        fun bound(n: Float,min: Float,max: Float){require(n.isFinite()&&n in min..max)}
        bound(chance,0f,100f);require(cooldownMin in 0..100&&cooldownMax in cooldownMin..100)
        bound(attackCooldown,0f,1f);require(maxBalance in 0..40)
        bound(chargeRange,0f,500f);bound(chargeSpeed,.1f,1f);bound(boostSpeed,1f,10f)
        for(burst in listOf(holdFirst,burstFirst))require(burst.maxTicks in 1..20&&burst.delayMin in 0..20&&burst.delayMax in burst.delayMin..20)
        bound(advantage.enemyRange,0f,8f);require(advantage.knockbackTicks in 0..10);bound(advantage.knockbackMultiplier,0f,3f)
        TargetRenderingOptions.argb(visuals.color)
    }
}
