package org.polyfrost.polyplus.client.admin.scaffold
import net.ccbluex.agent.math.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*
import org.polyfrost.polyplus.client.admin.aiming.AimRotation
import kotlin.math.abs

class ScaffoldEngineTest {
    private class World:ScaffoldContext {
        var f=ScaffoldFrame(Vec3(.5,1.0,1.1),Vec3.ZERO,1.62f,AimRotation(0f,0f),true,false,ScaffoldKeys(),1,1000)
        val solid=mutableSetOf(BlockPos(0,0,0));var inventory=listOf(ScaffoldStack(2,64,"minecraft:stone",true,true,true,true,1.5f))
        val placed=ArrayList<BlockPos>();var selected=-1;var timer=1f;var timerPriority=0;var y:Double?=null;var clientSprint=false
        override fun frame()=f
        override fun block(pos:BlockPos)=if(pos in solid)ScaffoldBlock(listOf(AABB(0.0,0.0,0.0,1.0,1.0,1.0)),listOf(AABB(0.0,0.0,0.0,1.0,1.0,1.0)),false) else ScaffoldBlock(emptyList(),emptyList(),true)
        override fun stacks(options:ScaffoldSettings)=inventory
        override fun placementAllowed(stack:ScaffoldStack,target:ScaffoldTarget)=target.placed !in solid&&target.clicked in solid
        override fun ray(rotation:AimRotation):ScaffoldTarget? {
            val eye=f.pos.add(0.0,f.eyeHeight.toDouble(),0.0);val dir=rotation.direction();val end=eye.add(dir.x*4.5,dir.y*4.5,dir.z*4.5)
            return solid.mapNotNull {p->
                val hit=AABB(p.x.toDouble(),p.y.toDouble(),p.z.toDouble(),p.x+1.0,p.y+1.0,p.z+1.0).clip(eye,end)?:return@mapNotNull null
                val face=when {abs(hit.y-p.y)<1e-6->Direction.DOWN;abs(hit.y-p.y-1)<1e-6->Direction.UP;abs(hit.z-p.z)<1e-6->Direction.NORTH;abs(hit.z-p.z-1)<1e-6->Direction.SOUTH;abs(hit.x-p.x)<1e-6->Direction.WEST;else->Direction.EAST}
                ScaffoldTarget(BlockPos(p.x+face.stepX,p.y+face.stepY,p.z+face.stepZ),p,face,hit,rotation)
            }.minByOrNull {it.point.distanceToSqr(eye)}
        }
        override fun select(slot:Int,resetDelay:Int):Boolean {selected=slot;return true}
        override fun place(stack:ScaffoldStack,target:ScaffoldTarget,rotation:AimRotation,snap:Boolean,swing:Boolean):Boolean {if(!placementAllowed(stack,target))return false;solid+=target.placed;return true}
        override fun motion(value:Vec3){f=f.copy(velocity=value)}
        override fun positionY(y:Double){this.y=y}
        override fun timer(speed:Float,priority:Int){timer=speed;timerPriority=priority}
        override fun sprint(value:Boolean){clientSprint=value}
        override fun serverSprint(value:Boolean)=Unit
        override fun placed(pos:BlockPos,now:Long){placed+=pos}
    }
    @Test fun nativeStyleRayPlacesAdjacentBlockWithSilentSelection() {
        val w=World();val e=ScaffoldEngine();val o=ScaffoldSettings().apply {prediction=false;normalRotation="Center";rotationTiming="OnTick"}
        e.enable(w.f,o);e.tick(w,o);assertNotNull(e.target);e.end(w,o)
        assertEquals(listOf(BlockPos(0,0,1)),w.placed);assertEquals(2,w.selected)
        assertEquals(1.0,w.f.pos.y);assertEquals(1.1,w.f.pos.z)
    }
    @Test fun screenIndependentCoreNeverPlacesWithoutBlocksOrSupport() {
        val w=World();val e=ScaffoldEngine();val o=ScaffoldSettings();w.inventory=emptyList()
        e.enable(w.f,o);e.tick(w,o);e.end(w,o);assertTrue(w.placed.isEmpty());assertEquals(0,e.blockCount)
        w.inventory=listOf(ScaffoldStack(1,64,"minecraft:stone",true,true,true,true,1f));w.solid.clear()
        e.tick(w,o);e.end(w,o);assertNull(e.target);assertTrue(w.placed.isEmpty())
    }
    @Test fun everyTechniqueAndTimingHasFiniteGeometry() {
        for(mode in listOf("Normal","Expand","GodBridge","Breezily"))for(timing in listOf("Normal","OnTick","OnTickSnap")) {
            val w=World();val e=ScaffoldEngine();val o=ScaffoldSettings().apply {technique=mode;rotationTiming=timing;prediction=false}
            e.enable(w.f,o);e.tick(w,o);assertNotNull(e.target,"$mode $timing")
            e.desired?.let {assertTrue(it.yaw.isFinite()&&it.pitch.isFinite())};e.end(w,o)
        }
    }
    @Test fun placementDelayIsTickBoundedAndResetCancelsTarget() {
        val w=World();val e=ScaffoldEngine();val o=ScaffoldSettings().apply {delayMin=4;delayMax=4;prediction=false;normalRotation="Center";rotationTiming="OnTick"}
        e.enable(w.f,o);e.tick(w,o);e.end(w,o);assertEquals(1,w.placed.size)
        w.solid.remove(BlockPos(0,0,1));repeat(3){e.tick(w,o);e.end(w,o)};assertEquals(1,w.placed.size)
        e.tick(w,o);e.end(w,o);assertEquals(2,w.placed.size)
        e.reset();assertNull(e.target);assertNull(e.desired);assertEquals(0,e.blockCount)
    }
    @Test fun timerAndKarhuRequestsHaveIndependentPriorities() {
        val w=World();val e=ScaffoldEngine();val o=ScaffoldSettings().apply {timer=1.2f;tower="Karhu-2024-05-10";karhuTimer=5f;karhuPulldown=false}
        w.f=w.f.copy(ground=false,keys=ScaffoldKeys(jump=true),velocity=Vec3(0.0,.2,0.0))
        e.enable(w.f,o);e.tick(w,o);assertEquals(5f,w.timer);assertEquals(20,w.timerPriority)
        o.tower="None";e.tick(w,o);assertEquals(1.2f,w.timer);assertEquals(10,w.timerPriority)
    }
    @Test fun speedLimiterAndAccelerationDoNotChangeVerticalVelocity() {
        val w=World();val e=ScaffoldEngine();val o=ScaffoldSettings().apply {acceleration=true;speedMultiplier=2f;speedLimiter=true;speedLimit=.1f}
        w.f=w.f.copy(velocity=Vec3(.5,-.2,.4));e.enable(w.f,o);e.tick(w,o)
        assertEquals(.1,w.f.velocity.horizontalDistance(),1e-6);assertEquals(-.2,w.f.velocity.y)
    }
    @Test fun downReleasesSneakAndSafeWalkOnlyWithLowerSupport() {
        val w=World();val e=ScaffoldEngine();val o=ScaffoldSettings().apply {down=true;eagle=true}
        w.f=w.f.copy(pos=Vec3(.5,2.0,.5),keys=ScaffoldKeys(sneak=true))
        e.enable(w.f,o);e.tick(w,o);assertFalse(e.input(w,o,w.f.keys).sneak);assertFalse(e.safeWalk(o,w.f,w))
        w.solid.clear();assertTrue(e.safeWalk(o,w.f,w))
    }
    @Test fun lowInventoryStillSelectsFallbackAsOriginal() {
        val w=World();w.inventory=listOf(ScaffoldStack(3,1,"minecraft:stone",true,true,true,true,1.5f))
        val e=ScaffoldEngine();val o=ScaffoldSettings().apply {doNotUseBelowCount=64}
        e.enable(w.f,o);e.tick(w,o);assertNotNull(e.target)
    }
}
