/* Shared math used by the LiquidBounce scaffold geometry port. CCBlueX, GPL-3.0-or-later. */
package org.polyfrost.polyplus.client.admin.scaffold.geometry
import net.ccbluex.agent.math.*
import net.ccbluex.agent.world.block.VoxelShape
import org.polyfrost.polyplus.client.admin.aiming.AimRotation
import it.unimi.dsi.fastutil.doubles.DoubleDoubleImmutablePair
import kotlin.math.abs
import kotlin.math.atan2

operator fun Vec3.plus(o:Vec3)=add(o)
operator fun Vec3.minus(o:Vec3)=subtract(o)
operator fun Vec3.plus(o:Vec3i)=add(o.x.toDouble(),o.y.toDouble(),o.z.toDouble())
operator fun Vec3.minus(o:Vec3i)=subtract(o.x.toDouble(),o.y.toDouble(),o.z.toDouble())
operator fun BlockPos.unaryMinus()=BlockPos(-x,-y,-z)
fun Vec3.fma(scale:Double,other:Vec3)=Vec3(Math.fma(scale,other.x,x),Math.fma(scale,other.y,y),Math.fma(scale,other.z,z))
fun Double.fma(a:Double,b:Double)=Math.fma(a,b,this)
fun Vec3.dot(x:Double,y:Double,z:Double)=this.x*x+this.y*y+this.z*z
fun Vec3.normalizeIfNeeded(tolerance:Double=1e-4)=if(abs(lengthSqr()-1.0)<tolerance)this else normalize()
val Vec3.isLikelyZero get()=Mth.equal(lengthSqr(),0.0)
fun AABB.getNearestPoint(p:Vec3)=Vec3(p.x.coerceIn(minX,maxX),p.y.coerceIn(minY,maxY),p.z.coerceIn(minZ,maxZ))
fun AABB.distanceToSqr(x:Double,y:Double,z:Double)=distanceToSqr(Vec3(x,y,z))
val AABB.vertices get()=(0..1).flatMap {x->(0..1).flatMap {y->(0..1).map {z->Vec3(if(x==0)minX else maxX,if(y==0)minY else maxY,if(z==0)minZ else maxZ)}}}
inline fun VoxelShape.forAllBoxes(consumer:(Double,Double,Double,Double,Double,Double)->Unit) {for(b in toAabbs())consumer(b.minX,b.minY,b.minZ,b.maxX,b.maxY,b.maxZ)}
operator fun DoubleDoubleImmutablePair.component1()=leftDouble()
operator fun DoubleDoubleImmutablePair.component2()=rightDouble()
val AimRotation.directionVector get()=direction().let {Vec3(it.x,it.y,it.z)}
val Vec3.yaw get()=(Math.toDegrees(atan2(z,x))-90).toFloat()
fun Float.toRadians()=Math.toRadians(toDouble()).toFloat()
val Vec3.Companion.Y_AXIS get()=Vec3(0.0,1.0,0.0)
val Vec3.Companion.Z_AXIS get()=Vec3(0.0,0.0,1.0)
