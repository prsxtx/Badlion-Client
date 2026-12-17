package org.polyfrost.polyplus.client.admin.tickbase

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.polyfrost.polyplus.client.admin.aiming.AimVector
import org.polyfrost.polyplus.client.admin.timing.TimerLedger
import java.util.Random

class TickBaseEngineTest {
    private class Context: TickBaseContext {
        override val eyeHeight=1.62
        override var usingItem=false;override var riding=false;override var blink=false;override var prefersCritical=false
        var position=0;var target: Int?=4;var allowed=true;var cooldown=true;var pays=true;var enemy=true
        var criticalAt=-1;var maxRequested=0
        override fun snapshots(count: Int,current: Boolean): List<TickSnapshot> {
            maxRequested=maxOf(maxRequested,count)
            return (0 until count).map {TickSnapshot(AimVector(0.0,0.0,(position+it).toDouble()),it!=criticalAt,if(it==criticalAt)1.0 else 0.0)}
        }
        override fun hitAt(eyes: AimVector)=target?.takeIf {eyes.z>=it}?.let {TickHit(this,AimVector(0.0,eyeHeight,it.toDouble()))}
        override fun requirements(hit: AimVector)=allowed
        override fun cooldownReady(delay: Int)=cooldown
        override fun paysOff(hit: TickHit,path: List<TickSnapshot>,landing: Int,delay: Int)=pays
        override fun enemyWithin(range: Float)=enemy
    }
    private class Fixture(mode: String) {
        val timer=TimerLedger();val c=Context();var live=true
        val engine=TickBaseEngine(timer,{live},Random(1));val o=TickBaseSettings().apply {this.mode=mode;requires=emptySet()}
        fun frame(ticks: Int=1): Int {
            timer.scaleFrame(ticks.toFloat());engine.packetPhase(o,c)
            var i=0
            while(i<timer.frameTicks(ticks,i)) {
                engine.resume(o,c);timer.tickRequests();engine.tick(o,c);timer.playerTick();c.position++;i++
                check(i<50)
            }
            return i
        }
        fun charge(ticks: Int) {
            timer.hold(TimerLedger.Provider {true},ticks)
            var i=0;while(i<timer.frameTicks(ticks,i)){timer.playerTick();i++}
            assertEquals(0,i)
        }
    }
    @Test fun `timer boosts to the first future hit and ends normally when already in reach`() {
        val f=Fixture("Timer");f.c.target=2;f.charge(3)
        f.engine.tick(f.o,f.c);assertEquals(5f,f.timer.speed);assertEquals(2,f.engine.plan.landing)
        assertEquals(0,f.engine.plan.path.first().pos.z.toInt())
        f.c.position=2;f.engine.tick(f.o,f.c);assertEquals(1f,f.timer.speed);assertEquals(0,f.engine.plan.landing)
        assertTrue(f.c.maxRequested<=111)
    }
    @Test fun `charging is separate from boost requirements and stops for item use or absent enemies`() {
        val f=Fixture("Timer");f.c.target=null;f.c.allowed=false;f.engine.tick(f.o,f.c);assertEquals(.9f,f.timer.speed)
        f.engine.reset();f.c.usingItem=true;f.engine.tick(f.o,f.c);assertEquals(1f,f.timer.speed)
        f.o.chargeWhileUsingItem=true;f.engine.tick(f.o,f.c);assertEquals(.9f,f.timer.speed)
        f.engine.reset();f.c.enemy=false;f.engine.tick(f.o,f.c);assertEquals(1f,f.timer.speed)
    }
    @Test fun `hold first replans while held releases once paid and then runs the planned burst`() {
        val f=Fixture("HoldFirst");assertEquals(1,f.frame());assertTrue(f.engine.busy)
        assertEquals(0,f.frame());assertEquals(0,f.frame())
        // The moving player is already one tick along the path; two held ticks now pay for the burst.
        assertEquals(3,f.frame());assertEquals(4,f.c.position);assertEquals(0f,f.timer.balance)
        assertFalse(f.engine.busy);assertEquals(4.0,f.timer.realTicks)
    }
    @Test fun `burst first borrows only its limit then holds back exactly the unpaid ticks`() {
        val f=Fixture("BurstFirst");assertEquals(4,f.frame());assertEquals(-3f,f.timer.balance);assertTrue(f.engine.busy)
        repeat(3){assertEquals(0,f.frame())};assertEquals(0f,f.timer.balance);assertEquals(4.0,f.timer.realTicks)
        assertEquals(1,f.frame());assertFalse(f.engine.busy);assertEquals(5,f.c.position)
    }
    @Test fun `lost targets end a hold and revocation or mode changes cancel the old provider`() {
        val f=Fixture("HoldFirst");f.frame();f.frame();f.c.target=null
        assertEquals(1,f.frame());assertFalse(f.engine.busy)
        f.c.target=8;f.frame();assertTrue(f.engine.busy)
        f.o.mode="Timer";f.engine.packetPhase(f.o,f.c);assertFalse(f.engine.busy)
        assertEquals(1,f.frame());f.live=false;f.engine.reset();assertEquals(1f,f.timer.speed)
    }
    @Test fun `requirements cooldown advantage and vehicle blink gates cannot start a burst`() {
        for(block in listOf<(Context)->Unit>({it.allowed=false},{it.cooldown=false},{it.pays=false},{it.riding=true},{it.blink=true})) {
            val f=Fixture("BurstFirst");block(f.c);assertEquals(1,f.frame());assertFalse(f.engine.busy)
        }
        val f=Fixture("BurstFirst");f.o.chance=0f;assertEquals(1,f.frame());assertFalse(f.engine.busy)
    }
    @Test fun `critical preference may wait inside reach and each burst mode retains independent timing`() {
        val f=Fixture("BurstFirst");f.c.target=0;f.c.prefersCritical=true;f.c.criticalAt=5
        f.o.holdFirst.maxTicks=1;f.o.burstFirst.maxTicks=4
        f.engine.tick(f.o,f.c);assertTrue(f.engine.busy)
        assertEquals(2,f.timer.frameTicks(1,0)) // The first queued burst extends the bound once, before the next tick.
    }
}
