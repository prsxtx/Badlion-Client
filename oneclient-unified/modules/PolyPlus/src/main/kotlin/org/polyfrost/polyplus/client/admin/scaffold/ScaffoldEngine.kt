/* Scaffold, its movement features and towers adapted from LiquidBounce 0.43.0.
 * Copyright (c) 2015-2026 CCBlueX. SPDX-License-Identifier: GPL-3.0-or-later. */
package org.polyfrost.polyplus.client.admin.scaffold

import net.ccbluex.agent.math.*
import org.polyfrost.polyplus.client.admin.aiming.*
import org.polyfrost.polyplus.client.admin.scaffold.geometry.*
import org.polyfrost.polyplus.client.admin.clicking.*
import kotlin.math.*
import kotlin.random.Random

data class ScaffoldKeys(val forward:Boolean=false,val back:Boolean=false,val left:Boolean=false,val right:Boolean=false,
    val jump:Boolean=false,val sneak:Boolean=false,val sprint:Boolean=false) {
    val strafe get()=(if(left)1 else 0)-(if(right)1 else 0)
    val ahead get()=(if(forward)1 else 0)-(if(back)1 else 0)
    val moving get()=strafe!=0||ahead!=0
}
data class ScaffoldFrame(val pos:Vec3,val velocity:Vec3,val eyeHeight:Float,val rotation:AimRotation,
    val ground:Boolean,val flying:Boolean,val keys:ScaffoldKeys,val tick:Int,val now:Long,val speedEffect:Boolean=false)
data class ScaffoldBlock(val collision:List<AABB>,val outline:List<AABB>,val replaceable:Boolean)
data class ScaffoldStack(val slot:Int,val count:Int,val id:String,val favorable:Boolean,val solid:Boolean,
    val full:Boolean,val walkable:Boolean,val hardness:Float,val offhand:Boolean=false)
data class ScaffoldTarget(val placed:BlockPos,val clicked:BlockPos,val face:Direction,val point:Vec3,val rotation:AimRotation)
interface ScaffoldContext {
    fun frame():ScaffoldFrame
    fun block(pos:BlockPos):ScaffoldBlock?
    fun stacks(options:ScaffoldSettings):List<ScaffoldStack>
    fun placementAllowed(stack:ScaffoldStack,target:ScaffoldTarget):Boolean
    fun ray(rotation:AimRotation):ScaffoldTarget?
    fun select(slot:Int,resetDelay:Int):Boolean
    fun place(stack:ScaffoldStack,target:ScaffoldTarget,rotation:AimRotation,snap:Boolean,swing:Boolean):Boolean
    fun motion(value:Vec3)
    fun positionY(y:Double)
    fun timer(speed:Float,priority:Int)
    fun sprint(value:Boolean)
    fun serverSprint(value:Boolean)
    fun placed(pos:BlockPos,now:Long)
}

/** Immutable geometry per tick, native side effects confined to ScaffoldContext. */
class ScaffoldEngine(private val random:Random=Random.Default) {
    var target:ScaffoldTarget?=null;private set
    var desired:AimRotation?=null;private set
    var output=ScaffoldKeys();private set
    var towering=false;private set
    var blockCount=0;private set
    private val smoother=PrivateRotations(random)
    private var placementY=0;private var startY=0;private var jumps=2;private var wait=0
    private var forceSneak=0;private var eaglePlaced=0;private var eagleBlocks=0;private var eagleEdge=.01
    private var headCooldown=0;private var groundTicks=0;private var airTicks=0;private var moveTicks=0
    private var jumpDelay=0;private var jumpOrigin=Double.NaN;private var wasGround=true
    private var onRight=false;private var lastSideways=0;private var lastAir=0L;private var breezeEdge=.45
    private var edgeKeep=0;private var edgeSneak=0;private var edgeDistance=.1;private var center:Vec3?=null
    private var lastDirection=Float.NaN;private var support:BlockPos?=null;private var line:Line?=null
    private val placed=ArrayDeque<BlockPos>();private val offsets=ArrayDeque<Vec3>()
    private var fallOff:Vec3?=null;private var stack:ScaffoldStack?=null;private var placedLast=false
    private var resetTicks=0
    private val human=HumanClickTiming();private var clickMode="Human"
    private val clickPlan=ClickPlan(ClickTiming {recent,combo,cps,rng->
        if(clickMode=="Human")human.nextInterval(recent,combo,cps,rng) else ConstantClickTiming.nextInterval(recent,combo,cps,rng)
    })
    fun enable(f:ScaffoldFrame,o:ScaffoldSettings) {reset();placementY=floor(f.pos.y).toInt()-1;startY=placementY+1;jumps=2
        refreshEagle(o);jumpDelay=int(o.jumpMin,o.jumpMax);clickPlan.reset(f.now);wasGround=f.ground}
    fun reset() {target=null;desired=null;output=ScaffoldKeys();towering=false;blockCount=0;wait=0;forceSneak=0
        eaglePlaced=0;headCooldown=0;groundTicks=0;airTicks=0;moveTicks=0;jumpOrigin=Double.NaN
        lastSideways=0;lastAir=0;edgeKeep=0;edgeSneak=0;center=null;lastDirection=Float.NaN;support=null;line=null
        placed.clear();offsets.clear();fallOff=null;stack=null;placedLast=false;resetTicks=0;smoother.reset()}
    private fun int(a:Int,b:Int)=random.nextInt(a,b+1)
    private fun number(a:Float,b:Float)=a+random.nextFloat()*(b-a)
    private fun pos(v:Vec3)=BlockPos(floor(v.x).toInt(),floor(v.y).toInt(),floor(v.z).toInt())
    private fun below(p:BlockPos,n:Int=1)=BlockPos(p.x,p.y-n,p.z)
    private fun at(p:BlockPos)=Vec3(p.x+.5,p.y.toDouble(),p.z+.5)
    private fun direction(f:ScaffoldFrame,k:ScaffoldKeys=f.keys):Vec3 {
        if(!k.moving)return Vec3.ZERO
        val yaw=Math.toRadians(f.rotation.yaw.toDouble());val x=k.strafe.toDouble();val z=k.ahead.toDouble()
        return Vec3(x*cos(yaw)-z*sin(yaw),0.0,z*cos(yaw)+x*sin(yaw)).normalize()
    }
    private fun movementYaw(f:ScaffoldFrame)=direction(f).let {(Math.toDegrees(atan2(it.z,it.x))-90).toFloat()}
    private fun supported(c:ScaffoldContext,p:Vec3,radius:Double=.3):Boolean {
        val y=floor(p.y-.01).toInt()
        for(x in floor(p.x-radius).toInt()..floor(p.x+radius).toInt())for(z in floor(p.z-radius).toInt()..floor(p.z+radius).toInt()) {
            val block=BlockPos(x,y,z);val shape=c.block(block)?:continue
            if(shape.collision.any {b->b.maxY+y>p.y-.6&&b.minX+x<p.x+radius&&b.maxX+x>p.x-radius&&b.minZ+z<p.z+radius&&b.maxZ+z>p.z-radius})return true
        }
        return false
    }
    private fun closeToEdge(c:ScaffoldContext,f:ScaffoldFrame,k:ScaffoldKeys,distance:Double):Boolean =
        !supported(c,f.pos.add(direction(f,k).scale(distance)),.05)
    private fun rawUnder(c:ScaffoldContext,f:ScaffoldFrame)=c.block(below(pos(f.pos)))?.collision?.isNotEmpty()==true
    private fun blockBelow(c:ScaffoldContext,f:ScaffoldFrame):Boolean {
        for(y in floor(f.pos.y-1.05).toInt()..floor(f.pos.y+.75).toInt())
            for(x in floor(f.pos.x-.8).toInt()..floor(f.pos.x+.8).toInt())for(z in floor(f.pos.z-.8).toInt()..floor(f.pos.z+.8).toInt())
                if(c.block(BlockPos(x,y,z))?.collision?.any {b->b.maxY+y>f.pos.y-1.05&&b.minY+y<f.pos.y+.75&&b.maxX+x>f.pos.x-.8&&b.minX+x<f.pos.x+.8&&b.maxZ+z>f.pos.z-.8&&b.minZ+z<f.pos.z+.8}==true)return true
        return false
    }
    private fun lineFor(c:ScaffoldContext,f:ScaffoldFrame):Line? {
        if(!f.keys.moving)return null
        val yaw=movementYaw(f)
        val rounded=round(yaw/45)*45
        if(lastDirection.isNaN()||abs(AimRotation.wrap(yaw-lastDirection))>30)lastDirection=rounded
        val dir=Vec3.directionFromRotation(0f,lastDirection)
        val y=floor(f.pos.y).toInt()-1
        val candidates=ArrayList<Triple<BlockPos,Double,Double>>()
        for(x in floor(f.pos.x-.3).toInt()..floor(f.pos.x+.3).toInt())for(z in floor(f.pos.z-.3).toInt()..floor(f.pos.z+.3).toInt()) {
            val p=BlockPos(x,y,z);val boxes=c.block(p)?.collision?:continue
            var delta=Double.POSITIVE_INFINITY;var overlap=0.0
            for(b in boxes) {
                val area=max(0.0,min(f.pos.x+.3,x+b.maxX)-max(f.pos.x-.3,x+b.minX))*max(0.0,min(f.pos.z+.3,z+b.maxZ)-max(f.pos.z-.3,z+b.minZ))
                val d=abs(f.pos.y-(y+b.maxY));if(area>0&&(d<delta-.001||abs(d-delta)<.001&&area>overlap)){delta=d;overlap=area}
            }
            if(delta.isFinite())candidates+=Triple(p,delta,overlap)
        }
        val best=candidates.minWithOrNull(compareBy<Triple<BlockPos,Double,Double>> {it.second}.thenByDescending {it.third}.thenBy {at(it.first).distanceToSqr(f.pos)})?:return null
        val preferred=candidates.find {it.first==placed.lastOrNull()}?:candidates.find {it.first==support}
        support=(preferred?.takeIf {it.second<=best.second+.001&&it.third+.02>=best.third}?:best).first
        val history=if(placed.size>=2)Line.fromPoints(at(placed[placed.size-2]),at(placed.last())) else null
        val anchor=if(history!=null&&history.direction.normalize().dot(dir)>=.5)history.getNearestPointTo(f.pos) else f.pos
        return Line(Vec3(anchor.x,f.pos.y,anchor.z),dir)
    }
    private fun edgeOnLine(c:ScaffoldContext,f:ScaffoldFrame,l:Line):Vec3? {
        val start=l.getNearestPointTo(f.pos)
        var previous=0.0
        for(i in 1..60) {
            val d=i*.05
            if(!supported(c,start.add(l.direction.scale(d)),.001)) {
                var low=previous;var high=d
                repeat(12){val mid=(low+high)/2;if(supported(c,start.add(l.direction.scale(mid)),.001))low=mid else high=mid}
                return start.add(l.direction.scale(low))
            };previous=d
        }
        return null
    }
    private fun predicted(c:ScaffoldContext,f:ScaffoldFrame,o:ScaffoldSettings):Vec3 {
        val l=line?:return f.pos
        if(!o.prediction||closeToEdge(c,f,f.keys,o.predictionCutoffDistance.toDouble()))return f.pos
        val edge=edgeOnLine(c,f,l)?:return f.pos;fallOff=edge
        val bootstrap=edge.subtract(edge.subtract(f.pos).normalize().scale(o.bootstrapBackoff.toDouble()))
        if(offsets.isEmpty())return bootstrap
        val avg=offsets.reduce {a,b->a.add(b)}.scale(1.0/offsets.size)
        val angle=atan2(l.direction.z,l.direction.x).toFloat()
        val forecast=edge.add(avg.yRot(-angle))
        return bootstrap.lerp(forecast,if(o.warmupPlacements==0)1.0 else min(1.0,offsets.size.toDouble()/o.warmupPlacements))
    }
    private fun chooseStack(c:ScaffoldContext,o:ScaffoldSettings):ScaffoldStack? {
        val stacks=c.stacks(o);blockCount=stacks.sumOf {it.count}
        val preferred=stacks.filter {it.count>o.doNotUseBelowCount}.ifEmpty {stacks}
        return preferred.maxWithOrNull(compareBy<ScaffoldStack> {it.favorable}.thenBy {it.solid}.thenBy {it.full}.thenBy {it.walkable}
            .thenBy {-abs(it.hardness-1.5f).coerceAtMost(1f)}.thenBy {it.count}.thenBy {-abs(it.hardness-1.5f)})
    }
    private fun factory(o:ScaffoldSettings):FaceTargetPositionFactory=when(o.normalRotation) {
        "Center"->CenterTargetPositionFactory;"Random"->RandomTargetPositionFactory;"NearestRotation"->NearestRotationTargetPositionFactory
        "ReverseYaw"->ReverseYawTargetPositionFactory;"DiagonalYaw"->DiagonalYawTargetPositionFactory;"AngleYaw"->AngleYawTargetPositionFactory
        "EdgePoint"->EdgePointTargetPositionFactory;else->StabilizedRotationTargetPositionFactory(line)
    }
    private fun find(c:ScaffoldContext,f:ScaffoldFrame,o:ScaffoldSettings,s:ScaffoldStack):ScaffoldTarget? {
        val prediction=predicted(c,f,o);val base=pos(prediction)
        val down=o.down&&f.keys.sneak&&o.technique=="Normal"&&!towering
        val y=when {
            towering->base.y-1
            down->base.y-2
            o.ceiling&&o.technique=="Normal"&&rawUnder(c,f)->base.y+3
            f.keys.jump&&!f.keys.moving->base.y-1
            else->when(o.sameY) {
            "On"->placementY;"JumpKey"->if(f.keys.jump)base.y-1 else placementY
            "Falling"->if(f.velocity.y<.2)placementY else base.y-1
            "Hypixel"->if(f.velocity.y==-.15233518685055708&&jumps>=2){jumps=0;startY}else startY-1
            else->base.y-1
        }}
        val origins=if(o.technique=="Expand"&&!towering) {
            val rad=Math.toRadians(f.rotation.yaw.toDouble());(0..o.expandLength).map {BlockPos(base.x+(-sin(rad)*it).toInt(),y,base.z+(cos(rad)*it).toInt())}
        } else listOf(BlockPos(base.x,y,base.z))
        val location=PlayerLocationOnPlacement(prediction,desired?:f.rotation,f.keys.moving,if(o.eagle&&output.sneak)1.27f else f.eyeHeight)
        val faceFactory=if(o.technique=="Normal"||towering)factory(o) else CenterTargetPositionFactory
        val radius=if(down)2 else 1
        for(origin in origins) {
            val candidates=if(o.technique=="Expand"&&!towering)listOf(origin) else (-radius..radius).flatMap {x->(-radius..radius).flatMap {z->listOf(BlockPos(origin.x+x,origin.y,origin.z+z),BlockPos(origin.x+x,origin.y-1,origin.z+z))}}
                .sortedWith(compareBy<BlockPos> {at(it).distanceToSqr(prediction)}.thenBy {it.y}.thenBy {it.x}.thenBy {it.z})
            for(place in candidates) {
                if(c.block(place)?.replaceable!=true)continue
                var best:ScaffoldTarget?=null;var facing=Double.NEGATIVE_INFINITY
                for(face in Direction.entries) {
                    val click=BlockPos(place.x-face.stepX,place.y-face.stepY,place.z-face.stepZ)
                    for(box in c.block(click)?.outline?:continue) {
                        val point=faceFactory.producePositionOnFace(AlignedFace.get(face,box),click,location)?:continue
                        val worldPoint=point.add(click.x.toDouble(),click.y.toDouble(),click.z.toDouble())
                        val diff=location.eyePos.subtract(worldPoint);val length=diff.length()
                        if(length<1e-5)continue
                        val score=diff.dot(Vec3(face.stepX.toDouble(),face.stepY.toDouble(),face.stepZ.toDouble()))/length
                        if(score<0&&!down&&o.technique!="Expand")continue
                        val candidate=ScaffoldTarget(place,click,face,worldPoint,AimRotation.lookingAt(worldPoint.aim(),location.eyePos.aim()))
                        if(score>facing&&c.placementAllowed(s,candidate)){best=candidate;facing=score}
                    }
                }
                if(best!=null)return best
            }
        }
        return null
    }
    private fun Vec3.aim()=AimVector(x,y,z)
    private fun rotation(c:ScaffoldContext,f:ScaffoldFrame,o:ScaffoldSettings,t:ScaffoldTarget?):AimRotation? {
        val technique=if(towering)"Normal" else o.technique
        if(technique=="Normal") {
            if(o.telly&&airTicks<=o.straightTicks&&groundTicks>=jumpDelay&&!(towering&&o.aimOnTower))return if(o.tellyReset=="Reverse")AimRotation(round(f.rotation.yaw/45)*45,max(45f,f.rotation.pitch)) else null
            return t?.rotation
        }
        if(technique=="Expand")return t?.let {AimRotation.lookingAt(at(it.placed).add(0.0,.5,0.0).aim(),f.pos.add(0.0,f.eyeHeight.toDouble(),0.0).aim())}
        if(!f.keys.moving)return t?.let {AimRotation(floor(it.rotation.yaw/90)*90+45,75f)}
        val moving=round((movementYaw(f)+180)/45)*45;val straight=moving%90==0f
        if(technique=="Breezily")return AimRotation(moving,if(straight)80f else 75.6f)
        if(!straight)return AimRotation(moving,75.6f)
        if(f.ground) {
            val r=Math.toRadians(moving.toDouble());onRight=floor(f.pos.x+cos(r)*.5)!=floor(f.pos.x)||floor(f.pos.z+sin(r)*.5)!=floor(f.pos.z)
            val next=f.pos.add(-sin(r)*.6,0.0,cos(r)*.6)
            if(!rawUnder(c,f)&&!supported(c,next,.001))onRight=!onRight
        }
        return AimRotation(moving+if(onRight)45 else -45,75.7f)
    }
    private fun sprintMode(mode:String,f:ScaffoldFrame,current:Boolean)=when(mode) {
        "ForceSprint"->if(f.keys.moving)true else current;"ForceNoSprint"->false;"NoSprintOnPlace"->if(placedLast)false else current
        "NoSprintOnGround"->!f.ground;else->current
    }
    fun tick(c:ScaffoldContext,o:ScaffoldSettings) {
        val f=c.frame();if(f.ground){placementY=floor(f.pos.y).toInt()-1;jumps++;groundTicks++;airTicks=0}else airTicks++
        if(f.keys.jump){startY=floor(f.pos.y).toInt();jumps=2}
        if(!f.ground&&wasGround){jumpOrigin=f.pos.y;groundTicks=0;jumpDelay=int(o.jumpMin,o.jumpMax)}
        wasGround=f.ground;moveTicks=if(f.keys.moving)moveTicks+1 else 0
        towering=o.tower!="None"&&f.keys.jump
        if(wait>0)wait--;if(headCooldown>0)headCooldown--
        line=lineFor(c,f);stack=chooseStack(c,o)
        if(o.timer!=1f)c.timer(o.timer,10)
        val velocity=movement(c,f,o);if(velocity!=f.velocity)c.motion(velocity)
        if(o.sprintControl){c.sprint(sprintMode(o.clientSprint,f,f.keys.sprint));c.serverSprint(sprintMode(o.serverSprint,f,f.keys.sprint))}
        placedLast=false
        target=stack?.let {find(c,f,o,it)}
        val goal=rotation(c,f,o,target)
        if(o.rotationTiming=="Normal"&&goal!=null){desired=smoother.process(o.rotations,desired?:f.rotation,goal,0.0,false);resetTicks=o.rotations.ticksUntilReset}
        else if(desired!=null&&--resetTicks<=0){desired=null;smoother.reset()}
        clickMode=o.clickTechnique;clickPlan.cps=o.cpsMin..o.cpsMax;clickPlan.maxPerTick=o.maxPerTick;clickPlan.tick(f.now)
        if(o.autoBlock&&o.alwaysHold)stack?.takeUnless {it.offhand}?.let {c.select(it.slot,o.slotResetDelay)}
    }
    private fun movement(c:ScaffoldContext,f:ScaffoldFrame,o:ScaffoldSettings):Vec3 {
        var v=f.velocity
        fun strafe(speed:Double){if(f.keys.moving){val d=direction(f);v=Vec3(d.x*speed,v.y,d.z*speed)}}
        if(o.acceleration&&(!o.accelerationGround||f.ground))v=v.multiply(o.speedMultiplier.toDouble(),1.0,o.speedMultiplier.toDouble())
        if(o.autoSpeed&&f.ground&&f.keys.moving)strafe(max(v.horizontalDistance(),.2873))
        if(o.strafe&&(!o.strafeGround||f.ground))strafe(if(o.strafeHypixel)if(f.tick%20==0||moveTicks<=7).09800000190734863 else if(f.speedEffect).295 else .207 else o.strafeSpeed.toDouble())
        if(o.strafeOnJump&&!f.ground&&airTicks==1)strafe(if(round((movementYaw(f)+180)/45)*45%90==0f)number(o.straightSpeedMin,o.straightSpeedMax).toDouble() else number(o.diagonalSpeedMin,o.diagonalSpeedMax).toDouble())
        if(o.speedLimiter&&v.horizontalDistance()>o.speedLimit){val scale=o.speedLimit/v.horizontalDistance();v=v.multiply(scale,1.0,scale)}
        if(towering&&blockCount>0)when(o.tower) {
            "Motion"->if(blockBelow(c,f)) {
                if(f.ground)jumpOrigin=f.pos.y
                if(!jumpOrigin.isNaN()&&f.pos.y>jumpOrigin+o.towerTrigger){val y=f.pos.y.toInt().toDouble();c.positionY(y);v=Vec3(v.x*o.towerSlow,o.towerMotion.toDouble(),v.z*o.towerSlow);jumpOrigin=y}
            }
            "Pulldown"->if(!f.ground&&v.y<o.pulldownTrigger&&blockBelow(c,f))v=Vec3(v.x,-1.0,v.z)
            "Karhu-2024-05-10"->if(!f.ground){c.timer(o.karhuTimer,20);if(o.karhuPulldown&&v.y<o.karhuTrigger&&blockBelow(c,f))v=Vec3(v.x,v.y-1,v.z)}
            "Vulcan-2.8.8"->if(blockBelow(c,f))v=Vec3(v.x,if(f.tick%2==0).7 else if(f.keys.moving).42 else .6,v.z)
            "Hypixel-2026-07-12"->if(v.horizontalDistance()<=.01)v=Vec3(v.x,if(f.ground).42 else if(v.y<=0&&v.y>=-.09)-.38 else v.y,v.z)
        } else jumpOrigin=Double.NaN
        return v
    }
    fun input(c:ScaffoldContext,o:ScaffoldSettings,keys:ScaffoldKeys):ScaffoldKeys {
        val f=c.frame().copy(keys=keys);var k=keys
        if(forceSneak>0){k=k.copy(sneak=true);forceSneak--}
        val down=o.down&&o.technique=="Normal"&&keys.sneak&&c.block(below(pos(f.pos),2))?.collision?.isNotEmpty()==true
        if(o.technique=="Breezily"&&!towering&&keys.forward&&!keys.sneak) {
            if(!rawUnder(c,f))lastAir=f.now
            if(f.now-lastAir<=500) {
                val x=f.pos.x-floor(f.pos.x);val z=f.pos.z-floor(f.pos.z);val max=1-breezeEdge
                var sideways=0;val facing=floor(f.rotation.yaw/90+.5).toInt().mod(4)
                when(facing){0->{if(x>max)sideways=1;if(x<breezeEdge)sideways=-1};2->{if(x>max)sideways=-1;if(x<breezeEdge)sideways=1};3->{if(z>max)sideways=-1;if(z<breezeEdge)sideways=1};1->{if(z>max)sideways=1;if(z<breezeEdge)sideways=-1}}
                if(sideways!=0&&sideways!=lastSideways){lastSideways=sideways;breezeEdge=number(o.breezilyEdgeMin,o.breezilyEdgeMax).toDouble()}
                k=k.copy(left=lastSideways==-1,right=lastSideways==1)
            }
        }
        if(o.stabilizeMovement&&o.technique=="Normal"&&!(k.jump&&f.ground))line?.let {l->
            val diff=l.getNearestPointTo(f.pos).subtract(f.pos);val limit=if(diff.dot(f.velocity.horizontal())>0).075 else .2
            if(diff.horizontalDistance()>limit){val corrective=keysToward(f,diff,0.0);k=k.copy(forward=if(k.ahead!=0)k.forward else corrective.forward,back=if(k.ahead!=0)k.back else corrective.back,left=if(k.strafe!=0)k.left else corrective.left,right=if(k.strafe!=0)k.right else corrective.right)}
        }
        if(o.telly&&f.ground&&keys.moving&&blockCount>0&&(o.tellyReset=="Reverse"||((desired==null||o.straightTicks==0)&&groundTicks>=jumpDelay)))k=k.copy(jump=true)
        if(o.headHitter&&o.technique=="Normal"&&headCooldown==0&&f.ground&&keys.moving&&c.block(BlockPos(floor(f.pos.x).toInt(),floor(f.pos.y).toInt()+2,floor(f.pos.z).toInt()))?.collision?.isNotEmpty()==true){k=k.copy(jump=true);headCooldown=int(o.headJumpMin,o.headJumpMax)}
        if(o.eagle&&o.technique=="Normal"&&!down&&!f.flying&&(!o.eagleGround||f.ground)&&eaglePlaced==0&&closeToEdge(c,f,k,eagleEdge))k=k.copy(sneak=true)
        val edge=closeToEdge(c,f,k,min(f.velocity.horizontalDistance(),edgeDistance))
        if(o.safeWalk=="OnEdge"&&!down) {
            if(f.ground&&!keys.sneak&&edge) {if(edgeKeep==0){edgeKeep=int(o.edgeKeepMin,o.edgeKeepMax);edgeDistance=number(o.edgeMin,o.edgeMax).toDouble()};if(edgeSneak==0)edgeSneak=int(o.edgeSneakMin,o.edgeSneakMax)}
            if(edgeKeep>0){edgeKeep--;k=when {o.edgeMode=="Invert"->k.copy(forward=k.back,back=k.forward,left=k.right,right=k.left,jump=false)
                o.edgeMode=="Center"||f.velocity.horizontalDistance()>.05->keysToward(f,(center?:at(pos(f.pos))).subtract(f.pos),20.0).copy(jump=k.jump)
                else->k.copy(forward=false,back=false,left=false,right=false,jump=false)};if(o.edgeJump)k=k.copy(jump=true)}
            if(edgeSneak>0){edgeSneak--;k=k.copy(sneak=true)}
            if(supported(c,at(pos(f.pos)),.3))center=at(pos(f.pos))
        }
        if(o.ledge&&closeToEdge(c,f,k,.05)&&!down) {
            val goal=target?.rotation;val ticks=if(goal==null)1 else ceil((desired?:f.rotation).distanceTo(goal)/max(1f,min(o.rotations.smoothing.linearHorizontalMin,o.rotations.smoothing.linearVerticalMin))).toInt()
            if(blockCount<=0||ticks>=1){forceSneak=max(1,ticks);k=k.copy(sneak=true)}
            else if(o.technique=="GodBridge"&&target?.let {matches(c.ray(desired?:f.rotation),it)}!=true) {
                val mode=if(blockCount<o.forceSneakBelowCount)"Sneak" else o.godModes.random(random)
                when(mode){"Jump"->k=k.copy(jump=true);"Sneak"->{forceSneak=int(o.godSneakMin,o.godSneakMax);k=k.copy(sneak=true)};"StopInput"->k=k.copy(forward=false,back=false,left=false,right=false);"Backwards"->k=k.copy(forward=false,back=true)}
            }
        }
        if(down)k=k.copy(sneak=false)
        if(o.sprintControl)k=k.copy(sprint=sprintMode(o.serverSprint,f,sprintMode(o.clientSprint,f,k.sprint)))
        output=k;return k
    }
    private fun keysToward(f:ScaffoldFrame,dir:Vec3,dead:Double):ScaffoldKeys {
        val yaw=Math.toRadians(f.rotation.yaw.toDouble());val x=dir.x*cos(yaw)+dir.z*sin(yaw);val z=dir.z*cos(yaw)-dir.x*sin(yaw)
        val a=Math.toDegrees(atan2(x,z));return ScaffoldKeys(abs(a)<90-dead,abs(a)>90+dead,a>dead&&a<180-dead,a< -dead&&a> -180+dead)
    }
    fun safeWalk(o:ScaffoldSettings,f:ScaffoldFrame,c:ScaffoldContext):Boolean =o.safeWalk=="Safe"&&!(o.down&&f.keys.sneak&&c.block(below(pos(f.pos),2))?.collision?.isNotEmpty()==true)
    private fun matches(hit:ScaffoldTarget?,t:ScaffoldTarget)=hit?.clicked==t.clicked&&hit.face==t.face
    fun end(c:ScaffoldContext,o:ScaffoldSettings) {
        val f=c.frame();val s=stack?:return;val t=target
        val rotation=if(o.rotationTiming=="Normal")desired?:f.rotation else rotation(c,f,o,t)?:desired?:f.rotation
        val ray=c.ray(rotation)
        val plannedAllowed=o.technique=="Expand"||o.down&&f.keys.sneak
        val hit=if(t!=null&&plannedAllowed)t else ray
        val valid=t!=null&&matches(hit,t)&&f.pos.add(0.0,f.eyeHeight.toDouble(),0.0).distanceToSqr(hit!!.point)<=20.25
        if(o.simulateAttempts&&f.keys.moving&&(!o.failedAttemptsOnly||!valid)&&hit!=null)clickPlan.consume({true}) {c.place(s,hit,rotation,o.rotationTiming!="Normal",o.swing=="DoNotHide");true}
        if(!valid||wait>0)return
        val diff=hit!!.point.subtract(f.pos.add(0.0,f.eyeHeight.toDouble(),0.0))
        if(hit.face.axis!=Direction.Axis.Y&&abs(if(hit.face.axis==Direction.Axis.Z)diff.z else diff.x)<o.minDist)return
        if(!s.offhand&&o.autoBlock&&!c.select(s.slot,o.slotResetDelay))return
        if(c.place(s,hit,rotation,o.rotationTiming!="Normal",o.swing=="DoNotHide")) {
            placedLast=true;wait=int(o.delayMin,o.delayMax);c.placed(t!!.placed,f.now)
            if(placed.lastOrNull()!=t.placed){placed+=t.placed;if(placed.size>4)placed.removeFirst()}
            if(o.prediction)fallOff?.let {edge->line?.let {l->offsets+=f.pos.subtract(edge).yRot(atan2(l.direction.z,l.direction.x).toFloat());if(offsets.size>4)offsets.removeFirst()}}
            if(o.eagle&&++eaglePlaced>eagleBlocks){eaglePlaced=0;refreshEagle(o)}
            if(o.rotationTiming=="OnTickSnap"){desired=rotation;resetTicks=o.rotations.ticksUntilReset}
        }
    }
    private fun refreshEagle(o:ScaffoldSettings){eagleBlocks=int(o.eagleBlocksMin,o.eagleBlocksMax);eagleEdge=number(o.eagleEdgeMin,o.eagleEdgeMax).toDouble()}
}
