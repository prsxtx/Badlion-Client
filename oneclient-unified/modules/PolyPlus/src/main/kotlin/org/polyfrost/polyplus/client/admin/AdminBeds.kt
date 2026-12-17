package org.polyfrost.polyplus.client.admin

import net.minecraft.client.Minecraft
import org.polyfrost.polyplus.client.admin.inventory.AutoToolPlatform
import kotlin.math.floor
//? if > 1.8.9 {
import net.minecraft.core.BlockPos
import net.minecraft.world.level.block.BedBlock
import net.minecraft.world.level.block.state.properties.BedPart
//?} else {
/*import net.minecraft.util.math.BlockPos
import net.minecraft.block.BedBlock
*///?}

/** Loaded chunks only. One initial chunk scan per tick; block changes invalidate a cached scan. */
object AdminBeds {
    private data class Entry(val chunk: Any, val heads: List<BlockPos>)
    private val chunks = mutableMapOf<Long, Entry>()
    private var level: Any? = null
    private fun key(x: Int, z: Int) = (x.toLong() shl 32) xor (z.toLong() and 0xffffffffL)
    fun clear() { chunks.clear(); level = null }
    @JvmStatic fun invalidate(world: Any, x: Int, z: Int) {
        if (world === level) chunks.remove(key(x, z))
    }
    fun tick(distance: Float) {
        if (!AdminAutoTool.active()) { clear(); return }
        val mc = Minecraft.getInstance()
        val player = mc.player ?: return
        //? if > 1.8.9 {
        val world = mc.level ?: return
        val eye = player.eyePosition
        //?} else {
        /*val world = mc.world ?: return
        val eye = player.getEyePosition(1f)
        *///?}
        if (level !== world) { clear(); level = world }
        val range = distance.toDouble()
        val minX = floor((eye.x - range) / 16).toInt(); val maxX = floor((eye.x + range) / 16).toInt()
        val minZ = floor((eye.z - range) / 16).toInt(); val maxZ = floor((eye.z + range) / 16).toInt()
        val candidates = (minX..maxX).flatMap { x -> (minZ..maxZ).map { z -> x to z } }
            .sortedBy { (x, z) -> val dx = x * 16 + 8 - eye.x; val dz = z * 16 + 8 - eye.z; dx * dx + dz * dz }
        val wanted = candidates.mapTo(hashSetOf()) { (x, z) -> key(x, z) }
        chunks.keys.retainAll(wanted)
        for ((x, z) in candidates) {
            val probe = BlockPos(x * 16, floor(eye.y).toInt(), z * 16)
            //? if > 1.8.9 {
            if (!world.isLoaded(probe)) { chunks.remove(key(x, z)); continue }
            val chunk = world.getChunk(x, z)
            //?} else {
            /*if (!world.isChunkLoaded(probe)) { chunks.remove(key(x, z)); continue }
            val chunk = world.getChunkAt(x, z)
            *///?}
            if (chunks[key(x, z)]?.chunk === chunk) continue
            val heads = mutableListOf<BlockPos>()
            //? if > 1.8.9 {
            chunk.findBlocks({ it.block is BedBlock && it.getValue(BedBlock.PART) == BedPart.HEAD }) { pos, _ -> heads += pos.immutable() }
            //?} else {
            /*for ((index, section) in chunk.sections.withIndex()) {
                if (section == null || section.isEmpty) continue
                for (by in 0..15) for (bz in 0..15) for (bx in 0..15) {
                    val state = section.getBlockState(bx, by, bz)
                    if (state.block is BedBlock && state.get(BedBlock.PART) == BedBlock.Part.HEAD)
                        heads += BlockPos(x * 16 + bx, index * 16 + by, z * 16 + bz)
                }
            }
            *///?}
            chunks[key(x, z)] = Entry(chunk, heads)
            break
        }
    }
    fun matches(distance: Float): Boolean {
        if (level !== AutoToolPlatform.world()) return false
        val player = Minecraft.getInstance().player ?: return false
        val eye = player.getEyePosition(1f)
        val squared = distance.toDouble() * distance
        return chunks.values.any { entry -> entry.heads.any { pos ->
            val dx = pos.x + 0.5 - eye.x; val dy = pos.y + 0.5 - eye.y; val dz = pos.z + 0.5 - eye.z
            dx * dx + dy * dy + dz * dz <= squared
        } }
    }
}
