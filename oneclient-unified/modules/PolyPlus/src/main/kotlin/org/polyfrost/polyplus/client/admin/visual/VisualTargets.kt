/* ModuleESP targets/colors adapted from LiquidBounce 0.43.0. CCBlueX, GPL-3.0-or-later. */
package org.polyfrost.polyplus.client.admin.visual

import net.minecraft.client.Minecraft
import org.polyfrost.polyplus.client.admin.*
import org.polyfrost.polyplus.client.admin.aiming.*
import org.polyfrost.polyplus.client.admin.combat.*
import org.polyfrost.polyplus.client.admin.inventory.AutoToolPlatform
import org.polyfrost.polyplus.client.social.FriendsRepository
import org.polyfrost.polyplus.client.titans.TitansSocial
import java.awt.Color
import kotlin.math.sqrt
//? if > 1.8.9 {
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.player.Player
import net.minecraft.world.entity.boss.enderdragon.EndCrystal
import net.minecraft.world.entity.projectile.Projectile
import net.minecraft.world.entity.vehicle.VehicleEntity
//?} else {
/*import net.minecraft.entity.Entity
import net.minecraft.entity.living.LivingEntity
import net.minecraft.entity.living.player.PlayerEntity as Player
import net.minecraft.entity.EnderCrystalEntity as EndCrystal
import net.minecraft.entity.projectile.ProjectileEntity as Projectile
import net.minecraft.entity.projectile.ArrowEntity
import net.minecraft.entity.projectile.FireballEntity
import net.minecraft.entity.vehicle.BoatEntity
import net.minecraft.entity.vehicle.MinecartEntity
*///?}

/** Candidates are collected once per game tick; interpolation and camera range remain per frame. */
object VisualTargets {
    private var tick=Int.MIN_VALUE;private var world: Any?=null
    private var candidates: List<Entity> = emptyList()
    fun invalidate(){tick=Int.MIN_VALUE;candidates=emptyList();world=null}
    fun tick() {
        if(!AdminChams.active()&&!AdminESP.active()){invalidate();return}
        val w=AutoToolPlatform.world();val t=AutoToolPlatform.tickNumber()
        if(w===world&&t==tick)return
        world=w;tick=t;candidates=if(w==null)emptyList() else NativeTargetSelector.entities().toList()
    }
    fun entities() : List<Entity> {tick();return candidates}
    fun position(entity: Entity,partial: Float): AimVector {
        //? if > 1.8.9
        return AimVector(entity.xOld+(entity.x-entity.xOld)*partial,entity.yOld+(entity.y-entity.yOld)*partial,entity.zOld+(entity.z-entity.zOld)*partial)
        //? if = 1.8.9
        //return AimVector(entity.prevX+(entity.x-entity.prevX)*partial,entity.prevY+(entity.y-entity.prevY)*partial,entity.prevZ+(entity.z-entity.prevZ)*partial)
    }
    fun id(entity: Entity): Int {
        //? if > 1.8.9
        return entity.id
        //? if = 1.8.9
        //return entity.networkId
    }
    fun health(entity: Entity)=if(entity is LivingEntity)NativeTargetSelector.actualHealth(entity) else 1f
    fun maxHealth(entity: Entity)=if(entity is LivingEntity)entity.maxHealth else 1f
    fun accepts(entity: Entity,settings: VisualTargetsSettings,camera: AimVector): Boolean {
        val player=Minecraft.getInstance().player?:return false
        if(position(entity,1f).distanceToSqr(camera)>=settings.maximumDistance.toDouble()*settings.maximumDistance)return false
        // Own avatar is useful in F5, but never add it to a first-person held-item pass.
        if(entity===player) {
            //? if > 1.8.9
            return "Self" in settings.types && !Minecraft.getInstance().options.cameraType.isFirstPerson
            //? if = 1.8.9
            //return "Self" in settings.types && Minecraft.getInstance().options.perspective!=0
        }
        return AdminTargets.accepts(entity,settings.types)
    }
    fun espObject(entity: Entity,o: EspSettings): Boolean {
        val player=Minecraft.getInstance().player?:return false
        //? if > 1.8.9 {
        if(entity===player.vehicle)return false
        //?} else {
        /*if(entity===player.vehicle)return false
        *///?}
        //? if > 1.8.9
        val vehicle=entity is VehicleEntity
        //? if = 1.8.9
        //val vehicle=entity is BoatEntity||entity is MinecartEntity
        //? if > 1.8.9
        val projectile=entity is Projectile
        //? if = 1.8.9
        //val projectile=entity is Projectile||entity is ArrowEntity||entity is FireballEntity
        return ("EndCrystals" in o.objects&&entity is EndCrystal)||("Projectiles" in o.objects&&projectile)||("Vehicles" in o.objects&&vehicle)
    }
    fun friend(entity: Entity)=entity is Player&&(FriendsRepository.isFriend(entity.uuid)||
        TitansSocial.fresh()&&TitansSocial.state()?.friends()?.any {it.uuid()==entity.uuid}==true)
    fun color(entity: Entity,o: EspSettings,camera: AimVector,now: Long): Int {
        if(entity !is LivingEntity)return TargetRenderingOptions.argb(o.objectColor)
        //? if > 1.8.9
        if(entity.hurtTime>0)return 0xFFFF0000.toInt()
        //? if = 1.8.9
        //if(entity.damagedTimer>0)return 0xFFFF0000.toInt()
        if(entity.isInvisible)return TargetRenderingOptions.argb(o.invisibleColor)
        val friend=TargetRenderingOptions.argb(o.friendColor)
        if(friend ushr 24>0&&friend(entity))return friend
        return when(o.colorMode) {
            "Static"->TargetRenderingOptions.argb(o.color)
            "Health"->{val h=(health(entity)/maxHealth(entity).coerceAtLeast(1f)).coerceIn(0f,1f);(o.healthAlpha shl 24) or ((255*(1-h)).toInt() shl 16) or ((255*h).toInt() shl 8)}
            "Rainbow"->(50 shl 24) or (Color.HSBtoRGB((now%5000)/5000f,1f,1f) and 0xFFFFFF)
            else->((o.distanceAlpha*255).toInt() shl 24) or (Color.HSBtoRGB(o.hue(sqrt(position(entity,1f).distanceToSqr(camera)).toFloat())/360f,o.distanceSaturation,o.distanceBrightness) and 0xFFFFFF)
        }
    }
}
