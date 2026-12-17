/* Minecraft Agent Terrain/StateView adaptation. Copyright (c) 2026 CCBlueX.
 * SPDX-License-Identifier: GPL-3.0-or-later.
 * Navigation-only block view. All native collision queries run on the client thread.
 */
@file:OptIn(net.ccbluex.agent.InternalAgentApi::class)
package org.polyfrost.polyplus.client.admin.tpaura

import net.ccbluex.agent.math.BlockPos as AgentPos
import net.ccbluex.agent.world.BlockGetter
import net.ccbluex.agent.world.LevelBlocks
import net.ccbluex.agent.world.Mechanics
import net.ccbluex.agent.world.block.*
import net.ccbluex.agent.world.item.Item
import net.minecraft.client.Minecraft
import org.polyfrost.polyplus.client.admin.inventory.AutoToolPlatform
import java.util.IdentityHashMap
//? if > 1.8.9 {
import net.minecraft.core.BlockPos
import net.minecraft.world.level.block.state.BlockState as NativeState
import net.minecraft.world.level.material.Fluids as NativeFluids
//?} else {
/*import net.minecraft.util.math.BlockPos
import net.minecraft.block.state.BlockState as NativeState
import net.minecraft.util.math.Box
*///?}

/** Live views are world-scoped, and never exposed to a worker thread. */
internal class NativeRouteWorld: LevelBlocks {
    val identity=AutoToolPlatform.world()?:error("No navigation world")
    private val clientThread=Thread.currentThread()
    private val states=IdentityHashMap<NativeState,RouteState>()
    init { bootstrap() }
    private fun valid()=AutoToolPlatform.world()===identity
    override val mechanics: Mechanics
        //? if > 1.8.9
        get()=Mechanics.MODERN
        //? if = 1.8.9
        //get()=Mechanics.V1_8
    override val minY: Int
        get() {
            //? if >= 1.21.10
            return Minecraft.getInstance().level?.minY?:0
            //? if > 1.8.9 && < 1.21.10
            //return Minecraft.getInstance().level?.minBuildHeight?:0
            //? if = 1.8.9
            //return 0
        }
    override val height: Int
        get() {
            //? if > 1.8.9
            return Minecraft.getInstance().level?.height?:0
            //? if = 1.8.9
            //return 256
        }
    override fun isKnown(x: Int,y: Int,z: Int)=valid()&&y>=minY&&y<minY+height&&AutoToolPlatform.state(BlockPos(x,y,z))!=null
    override fun isInsideBorder(x: Double,z: Double): Boolean {
        if(!valid())return false
        //? if > 1.8.9 {
        val border=Minecraft.getInstance().level?.worldBorder?:return false
        return x>=border.minX&&x<border.maxX&&z>=border.minZ&&z<border.maxZ
        //?} else {
        /*val border=Minecraft.getInstance().world?.worldBorder?:return false
        return x>=border.minX&&x<border.maxX&&z>=border.minZ&&z<border.maxZ
        *///?}
    }
    override fun getBlockState(pos: AgentPos): BlockState {
        check(Thread.currentThread()===clientThread){"Native navigation blocks must be read on the client thread"}
        if(!valid())return Blocks.VOID_AIR.defaultBlockState()
        val native=AutoToolPlatform.state(BlockPos(pos.x,pos.y,pos.z))?:return Blocks.VOID_AIR.defaultBlockState()
        return states.getOrPut(native){RouteState(native)}
    }
    private class RouteState(val native: NativeState): BlockState(Block.of(id(native))) {
        override val isAir: Boolean
            //? if > 1.8.9
            get()=native.isAir
            //? if = 1.8.9
            //get()=id(native)=="minecraft:air"
        override val fluidState: FluidState
            get() {
                //? if > 1.8.9 {
                val state=native.fluidState;val type=state.type
                return FluidState(when(type){NativeFluids.LAVA,NativeFluids.FLOWING_LAVA->Fluid.LAVA;NativeFluids.WATER,NativeFluids.FLOWING_WATER->Fluid.WATER;else->Fluid.EMPTY},state.isSource,state.amount)
                //?} else {
                /*val id=id(native);val lava=id.endsWith(":lava")||id.endsWith(":flowing_lava");val water=id.endsWith(":water")||id.endsWith(":flowing_water")
                return FluidState(if(lava)Fluid.LAVA else if(water)Fluid.WATER else Fluid.EMPTY,!id.contains("flowing"),if(lava||water)8 else 0)
                *///?}
            }
        override fun getCollisionShape(level: BlockGetter,pos: AgentPos): VoxelShape {
            val p=BlockPos(pos.x,pos.y,pos.z)
            //? if > 1.8.9 {
            val world=Minecraft.getInstance().level?:return Shapes.block()
            val boxes=native.getCollisionShape(world,p).toAabbs()
            return VoxelShape(boxes.flatMap {listOf(it.minX,it.minY,it.minZ,it.maxX,it.maxY,it.maxZ)}.toDoubleArray())
            //?} else {
            /*val world=Minecraft.getInstance().world?:return Shapes.block()
            val boxes=ArrayList<Box>()
            native.block.addCollisions(world,p,native,Box(p.x-2.0,p.y-2.0,p.z-2.0,p.x+3.0,p.y+3.0,p.z+3.0),boxes,Minecraft.getInstance().player)
            return VoxelShape(boxes.flatMap {listOf(it.minX-p.x,it.minY-p.y,it.minZ-p.z,it.maxX-p.x,it.maxY-p.y,it.maxZ-p.z)}.toDoubleArray())
            *///?}
        }
        override fun getShape(level: BlockGetter,pos: AgentPos): VoxelShape {
            if(isAir)return Shapes.empty()
            val p=BlockPos(pos.x,pos.y,pos.z)
            //? if > 1.8.9 {
            val world=Minecraft.getInstance().level?:return Shapes.block()
            return VoxelShape(native.getShape(world,p).toAabbs().flatMap {listOf(it.minX,it.minY,it.minZ,it.maxX,it.maxY,it.maxZ)}.toDoubleArray())
            //?} else {
            /*val world=Minecraft.getInstance().world?:return Shapes.block()
            val box=native.block.getOutlineShape(world,p)?:return Shapes.empty()
            return VoxelShape(doubleArrayOf(box.minX-p.x,box.minY-p.y,box.minZ-p.z,box.maxX-p.x,box.maxY-p.y,box.maxZ-p.z))
            *///?}
        }
        override fun getDestroySpeed(level: BlockGetter,pos: AgentPos)=error("Mining is outside the navigation block adapter")
        override fun canBeReplaced()=isAir
        override fun requiresCorrectToolForDrops()=false
        override fun hasBlockEntity()=false
        override fun isCollisionShapeFullBlock(level: BlockGetter,pos: AgentPos)=getCollisionShape(level,pos)==Shapes.block()
        override fun <T:Any> getOptionalValue(property: Property<T>): T?=null
        override fun <T:Any> setValue(property: Property<T>,value: T): BlockState=this
    }
    companion object {
        private var initialized=false
        private fun id(state: NativeState): String=when(val name=AutoToolPlatform.id(state)) {
            "minecraft:web"->"minecraft:cobweb"
            "minecraft:slime"->"minecraft:slime_block"
            else->name
        }
        private fun bootstrap() {
            if(initialized)return
            // Terrain's unknown-cell state must exist even on versions without a native VOID_AIR.
            for(block in listOf(Blocks.AIR,Blocks.VOID_AIR)) {
                val empty=object:BlockState(block) {
                    override val isAir=true;override val fluidState=FluidState.EMPTY
                    override fun getCollisionShape(level: BlockGetter,pos: AgentPos)=Shapes.empty()
                    override fun getShape(level: BlockGetter,pos: AgentPos)=Shapes.empty()
                    override fun getDestroySpeed(level: BlockGetter,pos: AgentPos)=0f
                    override fun canBeReplaced()=true
                    override fun requiresCorrectToolForDrops()=false
                    override fun hasBlockEntity()=false
                    override fun isCollisionShapeFullBlock(level: BlockGetter,pos: AgentPos)=false
                    override fun <T:Any> getOptionalValue(property: Property<T>): T?=null
                    override fun <T:Any> setValue(property: Property<T>,value: T): BlockState=this
                }
                block.define(empty,Item.of("minecraft:air"),emptySet(),{false},.6f,1f,1f,0f,1f)
            }
            // Fire is a hazard even though it has no collision box.
            for(name in listOf("fire","soul_fire")) {
                val block=Block.of("minecraft:$name")
                block.define(Blocks.AIR.defaultBlockState(),Item.of("minecraft:air"),setOf(BlockKind.FIRE),{false},.6f,1f,1f,0f,1f)
            }
            initialized=true
        }
    }
}
