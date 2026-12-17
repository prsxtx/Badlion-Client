package org.polyfrost.polyplus.client.admin.scaffold

import net.ccbluex.agent.math.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*
import org.polyfrost.polyplus.client.admin.aiming.AimRotation
import org.polyfrost.polyplus.client.admin.scaffold.geometry.*
import kotlin.random.Random

class ScaffoldGeometryTest {
    private fun near(a:Vec3,b:Vec3){assertEquals(a.x,b.x,1e-8);assertEquals(a.y,b.y,1e-8);assertEquals(a.z,b.z,1e-8)}
    @Test fun originalFaceTrimGoldens() {
        val face=AlignedFace(Vec3.ZERO,Vec3(2.0,3.0,0.0));val trimmed=trimFace(face)
        near(Vec3(.3,.45,0.0),trimmed.from);near(Vec3(1.7,2.55,0.0),trimmed.to)
        val collapsed=trimFace(face,.6);near(face.center,collapsed.from);near(face.center,collapsed.to)
    }
    @Test fun lineBoxNearestAnalytic() {
        val line=Line(Vec3(2.0,2.0,2.0),Vec3(1.0,1.0,0.0))
        val nearest=line.getNearestPointTo(AABB(0.0,0.0,0.0,1.0,1.0,1.0))
        assertEquals(1.0,nearest.distanceSquared,1e-8);assertEquals(0.0,line.distanceToSqr(nearest.point),1e-8)
    }
    @Test fun raysAndSegmentsRespectDomain() {
        val ray=Ray(Vec3(1.0,2.0,3.0),Vec3(2.0,0.0,0.0));assertNull(ray.pointAtOrNull(-.1))
        near(Vec3(2.0,2.0,3.0),ray.pointAtOrNull(.5)!!)
        val segment=LineSegment(Vec3.ZERO,Vec3(0.0,2.0,0.0))
        near(Vec3(0.0,2.0,0.0),segment.getNearestPointTo(Vec3(2.0,8.0,0.0)))
    }
    @Test fun allEightFactoriesStayOnFace() {
        val face=AlignedFace(Vec3(0.0,0.0,1.0),Vec3(1.0,1.0,1.0))
        val location=PlayerLocationOnPlacement(Vec3(1.5,3.0,4.0),AimRotation(165f,70f),true,1.62f)
        val factories=listOf(CenterTargetPositionFactory,RandomTargetPositionFactory,NearestRotationTargetPositionFactory,
            StabilizedRotationTargetPositionFactory(null),ReverseYawTargetPositionFactory,DiagonalYawTargetPositionFactory,
            AngleYawTargetPositionFactory,EdgePointTargetPositionFactory)
        for(f in factories)repeat(20) {
            val p=f.producePositionOnFace(face,BlockPos(0,0,0),location)!!
            assertTrue(p.isFinite());assertTrue(p.x in 0.0..1.0&&p.y in 0.0..1.0);assertEquals(1.0,p.z,1e-9)
        }
    }
    @Test fun yawFactoriesAreWorldTranslationInvariant() {
        val face=AlignedFace(Vec3(0.0,0.0,1.0),Vec3(1.0,1.0,1.0))
        val pos=Vec3(1.5,3.0,4.0);val offset=Vec3(317.0,80.0,-912.0)
        for(f in listOf(NearestRotationTargetPositionFactory,ReverseYawTargetPositionFactory,DiagonalYawTargetPositionFactory,AngleYawTargetPositionFactory,EdgePointTargetPositionFactory)) {
            val a=f.producePositionOnFace(face,BlockPos(0,0,0),PlayerLocationOnPlacement(pos,AimRotation(165f,70f),true,1.62f))!!
            val b=f.producePositionOnFace(face,BlockPos(317,80,-912),PlayerLocationOnPlacement(pos.add(offset),AimRotation(165f,70f),true,1.62f))!!
            near(a,b)
        }
    }
    @Test fun nearestFacePointBeatsAllEdges() {
        val random=Random(91);val face=AlignedFace(Vec3.ZERO,Vec3(2.0,3.0,0.0))
        repeat(200) {
            val line=Line(Vec3(random.nextDouble(-4.0,4.0),random.nextDouble(-4.0,4.0),-2.0),Vec3(random.nextDouble(-1.0,1.0),random.nextDouble(-1.0,1.0),1.0))
            val point=face.nearestPointTo(line);assertTrue(point.isFinite());assertEquals(0.0,point.z,1e-9)
            assertTrue(point.x in 0.0..2.0&&point.y in 0.0..3.0)
            val distance=line.distanceToSqr(point)
            for(x in 0..10)for(y in 0..10)assertTrue(distance<=line.distanceToSqr(Vec3(x*.2,y*.3,0.0))+1e-7)
        }
    }
    @Test fun invalidDirectionsAreRejected() {
        assertThrows(IllegalArgumentException::class.java){Line(Vec3.ZERO,Vec3.ZERO)}
        assertThrows(IllegalArgumentException::class.java){NormalizedPlane(Vec3.ZERO,Vec3.ZERO)}
    }
    @Test fun optionDefaultsAndBoundaryValidation() {
        ScaffoldSettings().validate()
        assertThrows(IllegalArgumentException::class.java){ScaffoldSettings().apply {timer=Float.NaN}.validate()}
        assertThrows(IllegalArgumentException::class.java){ScaffoldSettings().apply {delayMin=2;delayMax=1}.validate()}
        assertThrows(IllegalArgumentException::class.java){ScaffoldSettings().apply {godModes=emptyList()}.validate()}
        assertThrows(IllegalArgumentException::class.java){ScaffoldSettings().apply {blinkFlushOn=listOf("Unknown")}.validate()}
        ScaffoldSettings().apply {cpsMin=100;cpsMax=100;timer=.01f;edgeMin=.05f;edgeMax=.5f}.validate()
    }
}
