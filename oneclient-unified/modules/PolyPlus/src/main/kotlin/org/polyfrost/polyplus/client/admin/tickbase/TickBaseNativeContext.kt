/* ModuleTickBase target/advantage adapters, LiquidBounce 0.43.0, CCBlueX, GPL-3.0-or-later. */
package org.polyfrost.polyplus.client.admin.tickbase

import net.minecraft.client.Minecraft
import org.polyfrost.polyplus.client.PolyPlusConfig
import org.polyfrost.polyplus.client.admin.AdminAimbot
import org.polyfrost.polyplus.client.admin.combat.*
import org.polyfrost.polyplus.client.admin.aiming.*
import org.polyfrost.polyplus.client.admin.backtrack.BacktrackPlatform
import org.polyfrost.polyplus.client.admin.timing.TimerLedger
import kotlin.math.min
import kotlin.math.sqrt
//? if > 1.8.9 {
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.player.Player
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.entity.ai.attributes.Attributes
import net.minecraft.core.component.DataComponents
import net.minecraft.world.item.component.ItemAttributeModifiers
import net.minecraft.world.level.ClipContext
import net.minecraft.world.phys.Vec3
import net.minecraft.world.phys.HitResult
//?} else {
/*import net.minecraft.entity.Entity
import net.minecraft.entity.living.LivingEntity
import net.minecraft.entity.living.player.PlayerEntity as Player
import net.minecraft.util.math.Vec3d as Vec3
import net.minecraft.world.HitResult
*///?}

/** Optional KillAura cooperation retains the original requirement instead of substituting another module. */
internal interface TickBaseAura {
    val target: Entity?
    val range: Double
    val wallRange: Double
    val minimumCooldown: Float
    val prefersCritical: Boolean
    fun clicksAt(tick: Int): Boolean
}

internal class TickBaseNativeContext(private val o: TickBaseSettings,private val timer: TimerLedger,
    private val cached: TickBaseForecast?,private val aura: TickBaseAura?,private val cooldowns: RemoteAttackClock): TickBaseContext {
    private val mc=Minecraft.getInstance()
    private val player=mc.player!!
    private val direction=NativeTargetSelector.rotation().direction()
    private val candidates by lazy {NativeTargetSelector.entities().filter {it!==player&&it.isAlive&&AdminTargets.accepts(it)}.toList()}
    private val fresh by lazy {TickBaseForecast.local()!!}
    private val prediction=HashMap<Entity,(Double)->AimVector>()
    override val eyeHeight get()=player.getEyePosition(1f).y-player.y
    override val usingItem get()=player.isUsingItem
    //? if > 1.8.9
    override val riding get()=player.isPassenger
    //? if = 1.8.9
    //override val riding get()=player.vehicle!=null
    override val blink=false
    override val prefersCritical get()=aura?.prefersCritical==true
    override fun snapshots(count: Int,current: Boolean)=if(!current&&cached!=null)cached.take(count,1) else fresh.take(count)
    private fun box(entity: Entity): AimBox {
        val snapshot=BacktrackPlatform.snapshot(entity)
        return snapshot.box.move(snapshot.serverPosition-snapshot.position)
    }
    private fun visible(start: AimVector,end: AimVector): Boolean {
        val from=Vec3(start.x,start.y,start.z);val to=Vec3(end.x,end.y,end.z)
        //? if > 1.8.9
        return mc.level?.clip(ClipContext(from,to,ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,player))?.type==HitResult.Type.MISS
        //? if = 1.8.9
        //return mc.world?.rayTrace(from,to)?.type!=HitResult.Type.BLOCK
    }
    private fun canSee(box: AimBox,eyes: AimVector,range: Double,walls: Double): Boolean {
        if(box.contains(eyes))return true
        return projectAimPoints(eyes,box,256).any {point->
            val distance=eyes.distanceToSqr(point)
            distance<=range*range&&(visible(eyes,point)||distance<=walls*walls)
        }
    }
    private fun point(entity: Entity,eyes: AimVector,range: Double,walls: Double): TickHit? {
        val box=box(entity);val point=box.nearest(eyes)
        return point.takeIf {eyes.distanceToSqr(it)<range*range&&canSee(box,eyes,range,walls)}?.let {TickHit(entity,it)}
    }
    private fun range(): Double {
        if(PolyPlusConfig.localReach)PolyPlusConfig.localReachDistance.toDouble().takeIf {it.isFinite()}?.let {return it.coerceIn(3.0,6.0)}
        //? if > 1.8.9
        return player.entityInteractionRange()
        //? if = 1.8.9
        //return 3.0
    }
    override fun hitAt(eyes: AimVector): TickHit? {
        aura?.target?.let {return point(it,eyes,aura.range,aura.wallRange)}
        (AdminAimbot.selected() as? Entity)?.takeIf {AdminAimbot.active()}?.let {return point(it,eyes,range(),0.0)}
        return underCrosshair(eyes,range())
    }
    private fun underCrosshair(eyes: AimVector,range: Double): TickHit? {
        val end=eyes+direction*range
        return candidates.mapNotNull {entity->
            val box=box(entity).inflate(entity.pickRadius.toDouble())
            (if(box.contains(eyes))eyes else box.clip(eyes,end))?.let {TickHit(entity,it)}
        }.minByOrNull {it.point.distanceToSqr(eyes)}?.takeIf {visible(eyes,it.point)}
    }
    override fun requirements(hit: AimVector)=o.requires.all {when(it) {
        "KillAura"->aura?.target!=null
        "LookingAt"->NativeTargetSelector.eye().let {eye->underCrosshair(eye,sqrt(eye.distanceToSqr(hit))+1)!=null}
        "Click"->CombatRequirements.met(setOf("Click"))
        //? if > 1.8.9
        "OnGround"->player.onGround()
        //? if = 1.8.9
        //"OnGround"->player.onGround
        else->false
    }}
    override fun cooldownReady(delay: Int)=CombatPlatform.cooldownProgress(delay)>=maxOf(o.attackCooldown,aura?.minimumCooldown?:0f)
    override fun auraClicksAt(tick: Int)=aura?.clicksAt(tick)?:true
    override fun enemyWithin(range: Float)=candidates.any {entity->
        val eye=NativeTargetSelector.eye();NativeTargetSelector.box(entity).nearest(eye).distanceToSqr(eye)<=range.toDouble()*range
    }
    override fun paysOff(hit: TickHit,path: List<TickSnapshot>,landing: Int,delay: Int): Boolean {
        val enemy=hit.entity as? LivingEntity?:return true
        val options=o.advantage
        if(!options.enabled)return true
        //? if > 1.8.9 {
        val hurt=enemy.hurtTime-timer.heldWithin(enemy.hurtDuration-enemy.hurtTime)
        val ping=mc.connection?.getPlayerInfo(player.uuid)?.latency?:0
        val modern=true
        //?} else {
        /*val hurt=enemy.damagedTimer-timer.heldWithin(enemy.damagedTime-enemy.damagedTimer)
        val ping=0;val modern=false
        *///?}
        if(options.skipInvulnerable&&hurt>delay+ping/50)return false
        val strength=if(modern)CombatPlatform.cooldownProgress(delay) else 1f
        val critical=modern&&options.criticals&&path[landing].falling&&strength>.9f&&
            CombatPlatform.criticalState()?.allowedIgnoringGround==true&&(!player.isSprinting||prefersCritical)
        val end=delay+ping/100.0+options.knockbackTicks
        val enemyStrength=if(modern&&options.enemyCooldown&&enemy is Player)cooldowns.progress(enemy,end,ping) else null
        val distance=rangeAfter(enemy,path,landing,delay,player.isSprinting&&strength>.9f)
        return distance>options.enemyRange||critical||enemyStrength!=null&&enemyStrength<=.9f
    }
    private fun rangeAfter(enemy: LivingEntity,path: List<TickSnapshot>,landing: Int,delay: Int,sprint: Boolean): Double {
        val options=o.advantage
        val predicted=prediction.getOrPut(enemy) {TickBaseForecast.extrapolate(enemy)}
        val server=BacktrackPlatform.snapshot(enemy)
        val offset=server.serverPosition-server.position
        var feet=predicted(delay.toDouble())+offset
        val before=if(enemy is Player)AimVector.ZERO else predicted(delay+1.0)+offset-feet
        val away=(feet-path[landing].pos).let {AimVector(it.x,0.0,it.z)}.normalized()
        var resistance=0.0
        //? if > 1.8.9 {
        for(slot in EquipmentSlot.entries.filter {it.isArmor}) {
            val modifiers=enemy.getItemBySlot(slot).getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS,ItemAttributeModifiers.EMPTY)
            //? if >= 1.21.11 {
            resistance+=Attributes.KNOCKBACK_RESISTANCE.value().sanitizeValue(modifiers.compute(Attributes.KNOCKBACK_RESISTANCE,0.0,slot))
            //?} else {
            /*val onlyResistance=modifiers.modifiers().filter {it.attribute()==Attributes.KNOCKBACK_RESISTANCE}
            //? if >= 1.21.10 {
            resistance+=Attributes.KNOCKBACK_RESISTANCE.value().sanitizeValue(ItemAttributeModifiers(onlyResistance).compute(0.0,slot))
            //?} else {
            /^resistance+=Attributes.KNOCKBACK_RESISTANCE.value().sanitizeValue(ItemAttributeModifiers(onlyResistance,true).compute(0.0,slot))
            ^///?}
            *///?}
        }
        //?}
        val strength=options.knockbackMultiplier*(1-resistance.coerceIn(0.0,1.0))
        var motion=AimVector(before.x,0.0,before.z)*.5+away*(.4*strength)
        if(sprint)motion=motion*.5+away*(.5*strength)
        repeat(options.knockbackTicks){feet+=motion;motion*=.91}
        val at=path[min(landing+options.knockbackTicks,path.lastIndex)].pos
        val playerBox=NativeTargetSelector.box(player).move(at-NativeTargetSelector.position(player))
        //? if > 1.8.9
        val eyeHeight=enemy.eyeHeight.toDouble()
        //? if = 1.8.9
        //val eyeHeight=enemy.getEyeHeight().toDouble()
        val eyes=feet+AimVector(0.0,eyeHeight,0.0)
        return sqrt(playerBox.nearest(eyes).distanceToSqr(eyes))
    }
}
