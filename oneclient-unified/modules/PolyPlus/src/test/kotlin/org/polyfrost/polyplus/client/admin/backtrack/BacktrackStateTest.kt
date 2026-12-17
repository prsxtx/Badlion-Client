package org.polyfrost.polyplus.client.admin.backtrack

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.polyfrost.polyplus.client.admin.aiming.AimBox
import org.polyfrost.polyplus.client.admin.aiming.AimVector
import java.util.Random

class BacktrackStateTest {
    private fun options()=BacktrackSettings().apply {chance=100f}
    private val ctx=BacktrackState.Context(AimVector(0.0,1.6,0.0),100,true)
    private fun target(id: Int=1,z: Double=2.0,hurt: Int=0)=BacktrackState.Target(id,AimVector(0.0,0.0,z),AimVector(0.0,0.0,z),
        AimBox(-.3,0.0,z-.3,.3,1.8,z+.3),true,true,hurt)
    @Test fun `attack selects only an eligible target and disabled requirements cannot start a queue`() {
        val s=BacktrackState(Random(1));val o=options();val t=target()
        assertEquals(BacktrackState.Action.PASS,s.attacked(o,ctx.copy(requirements=false),t,10_000))
        assertNull(s.target);assertEquals(BacktrackState.Action.FLUSH,s.attacked(o,ctx,t,10_010))
        assertEquals(t,s.target);assertTrue(s.shouldQueue(o,ctx,10_011))
        assertFalse(s.shouldQueue(o,ctx.copy(playerAge=10),10_011));assertFalse(s.shouldQueue(o,ctx.copy(blocked=true),10_011))
    }
    @Test fun `attack window and tracking buffer retain inclusive upstream boundaries`() {
        val s=BacktrackState(Random(1));val o=options();s.attacked(o,ctx,target(),10_000)
        assertTrue(s.shouldQueue(o,ctx,11_000));assertFalse(s.shouldQueue(o,ctx,11_001))
        s.attacked(o,ctx,target(),20_000);s.contextTarget(target(z=5.0))
        assertTrue(s.shouldQueue(o,ctx,20_500));assertFalse(s.shouldQueue(o,ctx,20_501))
    }
    @Test fun `next backtrack delay is applied on clearing but not on target replacement`() {
        val s=BacktrackState(Random(1));val o=options().apply {nextDelayMin=10;nextDelayMax=10}
        s.attacked(o,ctx,target(),10_000);assertEquals(BacktrackState.Action.FLUSH,s.attacked(o,ctx,target(2),10_001))
        s.reset(o,10_100);s.attacked(o,ctx,target(),10_110);assertNull(s.target)
        s.attacked(o,ctx,target(),10_111);assertNotNull(s.target)
    }
    @Test fun `nearer server positions flush while farther positions stay queued and update the display position`() {
        val s=BacktrackState(Random(1));val o=options();s.attacked(o,ctx,target(),10_000)
        assertEquals(BacktrackState.Action.QUEUE,s.packet(o,ctx,10_001,false,newPosition=AimVector(0.0,0.0,3.0)))
        assertEquals(AimVector(0.0,0.0,3.0),s.position)
        assertEquals(BacktrackState.Action.FLUSH,s.packet(o,ctx,10_002,true,newPosition=AimVector(0.0,0.0,1.0)))
        assertNotNull(s.target)
    }
    @Test fun `packet exceptions pass and teleport or death clears the tracked target`() {
        val s=BacktrackState(Random(1));val o=options();s.attacked(o,ctx,target(),10_000)
        assertEquals(BacktrackState.Action.PASS,s.packet(o,ctx,10_001,true,pass=true))
        assertNotNull(s.target);assertEquals(BacktrackState.Action.FLUSH,s.packet(o,ctx,10_002,true,flush=true));assertNull(s.target)
        assertEquals(BacktrackState.Action.PASS,s.packet(o,ctx,10_003,false))
    }
    @Test fun `hurt pause and chance are sampled on attacks while range selection still requires a recent attack`() {
        val s=BacktrackState(Random(1));val o=options().apply {pauseOnHurtTime=true}
        s.attacked(o,ctx,target(hurt=3),10_000);assertNull(s.target)
        s.attacked(o,ctx,target(hurt=2),10_001);assertNotNull(s.target)
        val ranged=BacktrackState(Random(1));o.targetMode="Range";o.pauseOnHurtTime=false
        ranged.rangeTick(o,ctx,target(),10_000);assertNull(ranged.target)
        ranged.attacked(o,ctx,target(),10_001);ranged.rangeTick(o,ctx,target(),10_002);assertNotNull(ranged.target)
        o.chance=0f;ranged.attacked(o,ctx,target(),10_003);assertFalse(ranged.shouldQueue(o,ctx,10_004))
    }
    @Test fun `settings reject inverted ranges nonfinite chances and unknown rendering or requirement choices`() {
        BacktrackSettings().validate()
        for(o in listOf(options().apply {rangeMin=4f},options().apply {delayMax=0},options().apply {chance=Float.NaN},
            options().apply {esp="Ring"},options().apply {requires=setOf("Unknown")},options().apply {modelLightPercent=101}))
            assertThrows(IllegalArgumentException::class.java){o.validate()}
    }
    @Test fun `queue is FIFO and late old connections cannot consume or erase a new listener's packets`() {
        val q=IncomingPacketBuffer<String>(2);val connection=Any();val listener=Any();val world=Any()
        q.context(connection,listener,world)
        assertTrue(q.add(connection,listener,world,"first",100));assertTrue(q.add(connection,listener,world,"second",200))
        assertFalse(q.add(connection,listener,world,"overflow",300))
        assertEquals(listOf("first"),q.drain(connection,listener,world,100));assertEquals(1,q.size())
        val next=Any();q.context(next,listener,world);assertEquals(0,q.size());q.add(next,listener,world,"new",300)
        assertTrue(q.drain(connection,listener,world).isEmpty());assertEquals(1,q.size())
        assertEquals(listOf("new"),q.drain(next,listener,world))
    }
}
