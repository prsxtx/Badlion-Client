package org.polyfrost.polyplus.client.titans

import net.minecraft.client.Minecraft
import net.minecraft.resources.Identifier
import org.badlion.titans.geometry.MeshBuffer
import org.badlion.titans.geometry.PremiumWorldEffects
import org.badlion.titans.geometry.Vec3
import org.badlion.titans.geometry.WorldBuffer
import org.polyfrost.polyplus.client.bedrock.render.BedrockMesh
import org.polyfrost.polyplus.client.bedrock.render.BedrockMeshVertex
import org.polyfrost.polyplus.client.bedrock.render.BedrockQuad
import org.polyfrost.polyplus.client.render.PoseStack
import kotlin.math.max

//? if >= 26.1 {
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents
import net.minecraft.client.renderer.rendertype.RenderTypes
//? if >= 26.2
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents
//?} elif >= 1.21.10 {
/*import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents
*///?} elif > 1.8.9 {
/*import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents
*///?} else {
/*import org.lwjgl.opengl.GL11
import org.polyfrost.polyplus.client.render.VertexConsumer
*///?}
//? if > 1.8.9 && < 1.21.11
//import net.minecraft.client.renderer.RenderType
//? if = 1.21.11
//import net.minecraft.client.renderer.rendertype.RenderTypes
//? if > 1.8.9
import net.minecraft.client.renderer.texture.OverlayTexture

/** World effects go through the normal depth-tested translucent pass. */
object TitansWorldRenderer {
    private data class DrawFrame(val effects: WorldBuffer = WorldBuffer(), val overlays: WorldBuffer = WorldBuffer(), val light: Int = 0xF000F0)
    private data class RenderMesh(val texture: Identifier, val mesh: BedrockMesh, val light: Int)
    private val effects = PremiumWorldEffects()
    private var world: Any? = null
    @Volatile private var frame = DrawFrame()
    private var cachedPlayers = emptyList<PremiumWorldEffects.Player>()
    private var ambientLight = 0xF000F0

    fun initialize() {
        //? if >= 26.1 {
        //? if >= 26.2 {
        LevelExtractionEvents.END_EXTRACTION.register { frame = collect() }
        //?} else {
        /*LevelRenderEvents.END_EXTRACTION.register { frame = collect() }
        *///?}
        LevelRenderEvents.COLLECT_SUBMITS.register { ctx ->
            val p = ctx.levelState().cameraRenderState.pos
            for ((texture, mesh, light) in meshes(frame, Vec3(p.x,p.y,p.z))) {
                ctx.submitNodeCollector().submitCustomGeometry(ctx.poseStack(), RenderTypes.entityTranslucent(texture)) { pose, consumer ->
                    mesh.render(pose, consumer, light, OverlayTexture.NO_OVERLAY)
                }
            }
        }
        //?} elif >= 1.21.10 {
        /*WorldRenderEvents.END_EXTRACTION.register { frame = collect() }
        WorldRenderEvents.BEFORE_ENTITIES.register { ctx ->
            val p = ctx.worldState().cameraRenderState.pos
            for ((texture, mesh, light) in meshes(frame, Vec3(p.x,p.y,p.z))) {
                //? if >= 1.21.11 {
                val type = RenderTypes.entityTranslucent(texture)
                //?} else {
                /^val type = RenderType.entityTranslucent(texture)
                ^///?}
                ctx.commandQueue().submitCustomGeometry(ctx.matrices(), type) { pose, consumer ->
                    mesh.render(pose, consumer, light, OverlayTexture.NO_OVERLAY)
                }
            }
        }
        *///?} elif > 1.8.9 {
        /*WorldRenderEvents.AFTER_ENTITIES.register { ctx ->
            val p = ctx.camera().position
            val pose = ctx.matrixStack()?.last() ?: return@register
            val consumers = ctx.consumers() ?: return@register
            for ((texture, mesh, light) in meshes(collect(), Vec3(p.x,p.y,p.z))) {
                mesh.render(pose, consumers.getBuffer(RenderType.entityTranslucent(texture)), light, OverlayTexture.NO_OVERLAY)
            }
        }
        *///?}
    }

    fun tick() {
        val mc = Minecraft.getInstance()
        //? if > 1.8.9
        val level = mc.level
        //? if = 1.8.9
        //val level = mc.world
        if (world !== level) { effects.reset(); frame = DrawFrame(); cachedPlayers = emptyList(); world = level }
        cachedPlayers = players()
        val player = mc.player
        if (player != null && level != null) {
            //? if > 1.8.9 {
            val pos = net.minecraft.core.BlockPos.containing(player.x, player.y, player.z)
            val block = level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, pos)
            val sky = level.getBrightness(net.minecraft.world.level.LightLayer.SKY, pos)
            //?} else {
            /*val pos = net.minecraft.util.math.BlockPos(player.x, player.y, player.z)
            val block = level.getBrightness(net.minecraft.world.LightType.BLOCK, pos)
            val sky = level.getBrightness(net.minecraft.world.LightType.SKY, pos)
            *///?}
            ambientLight = (block shl 4) or (sky shl 20)
        }
        effects.tick(cachedPlayers, System.nanoTime())
    }

    private fun players(): List<PremiumWorldEffects.Player> {
        val mc = Minecraft.getInstance()
        val local = mc.player ?: return emptyList()
        val at = Vec3(local.x, local.y, local.z)
        //? if > 1.8.9
        val players = mc.level?.players().orEmpty()
        //? if = 1.8.9
        //val players = mc.world?.players.orEmpty()
        return players.asSequence().filter { !it.isInvisible && !it.isSpectator }
            .map { it to Vec3(it.x, it.y, it.z) }.filter { (_, p) -> p.subtract(at).length() <= 48 }
            .sortedBy { (_, p) -> p.subtract(at).length() }.take(32).mapNotNull { (p, point) ->
                val look = TitansService.profile(p.uuid) ?: return@mapNotNull null
                val appearance = TitansPremium.appearance(p.uuid, look) ?: return@mapNotNull null
                //? if > 1.8.9
                val onGround = p.onGround()
                //? if = 1.8.9
                //val onGround = p.onGround
                PremiumWorldEffects.Player(p.uuid, point, onGround, appearance)
            }.toList()
    }

    private fun collect(): DrawFrame {
        val now = System.nanoTime()
        val effectsBuffer = WorldBuffer()
        effects.render(effectsBuffer, cachedPlayers, now)
        val overlays = WorldBuffer()
        TitansSprays.render(overlays, now)
        org.polyfrost.polyplus.client.features.MlgCobwebHelper.render(overlays)
        return DrawFrame(effectsBuffer, overlays, if (org.badlion.client.ParticleLighting.cloakGlow) 0xF000F0 else ambientLight)
    }

    //? if = 1.8.9 {
    /*@JvmStatic fun renderLegacy(partial: Float) {
        val mc = Minecraft.getInstance()
        val camera = mc.getCamera() ?: return
        if (mc.world == null) return
        val x = camera.prevX + (camera.x - camera.prevX) * partial
        val y = camera.prevY + (camera.y - camera.prevY) * partial
        val z = camera.prevZ + (camera.z - camera.prevZ) * partial
        val meshes = meshes(collect(), Vec3(x,y,z))
        if (meshes.isEmpty()) return
        val pose = PoseStack().last()
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT or GL11.GL_COLOR_BUFFER_BIT or GL11.GL_DEPTH_BUFFER_BIT or GL11.GL_CURRENT_BIT)
        try {
            GL11.glEnable(GL11.GL_DEPTH_TEST)
            GL11.glDepthMask(false)
            GL11.glEnable(GL11.GL_BLEND)
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA)
            GL11.glDisable(GL11.GL_CULL_FACE)
            GL11.glDisable(GL11.GL_LIGHTING)
            for ((texture, mesh, light) in meshes) VertexConsumer.draw(texture, false) { consumer ->
                mesh.render(pose, consumer, light, 0)
            }
        } finally { GL11.glPopAttrib() }
    }
    *///?}

    private fun meshes(frame: DrawFrame, camera: Vec3): List<RenderMesh> =
        meshes(frame.effects, camera, frame.light) + meshes(frame.overlays, camera, 0xF000F0)

    private fun meshes(buffer: WorldBuffer, camera: Vec3, light: Int): List<RenderMesh> {
        val groups = LinkedHashMap<String, MutableList<BedrockQuad>>()
        fun emit(texture: String, a: Vec3, b: Vec3, c: Vec3, d: Vec3, color: Int, uv: FloatArray) {
            val normal = b.subtract(a).cross(c.subtract(a)).normalize()
            if (normal.length() < .5) return
            fun vertex(p: Vec3, index: Int): BedrockMeshVertex = BedrockMeshVertex(
                ((p.x-camera.x)*16).toFloat(), ((p.y-camera.y)*16).toFloat(), ((p.z-camera.z)*16).toFloat(), uv[index], uv[index+1])
            val quads = groups.getOrPut(texture) { ArrayList() }
            val va=vertex(a,0); val vb=vertex(b,2); val vc=vertex(c,4); val vd=vertex(d,6)
            quads += BedrockQuad(va,vb,vc,vd,normal.x.toFloat(),normal.y.toFloat(),normal.z.toFloat(), meshColor = color)
            quads += BedrockQuad(vd,vc,vb,va,-normal.x.toFloat(),-normal.y.toFloat(),-normal.z.toFloat(), meshColor = color)
        }
        val plainUv = floatArrayOf(0f,0f,0f,1f,1f,1f,1f,0f)
        for (face in buffer.textured()) emit(face.texture(),face.a().position(),face.b().position(),face.c().position(),face.d().position(),face.color(),
            floatArrayOf(face.a().u(),face.a().v(),face.b().u(),face.b().v(),face.c().u(),face.c().v(),face.d().u(),face.d().v()))
        for (face in buffer.quads()) emit(MeshBuffer.WHITE,face.a(),face.b(),face.c(),face.d(),face.color(),plainUv)
        for (line in buffer.lines()) {
            val from = line.from(); val to = line.to()
            val view = camera.subtract(from.add(to).scale(.5))
            val side = to.subtract(from).cross(view).normalize().scale(max(.002,view.length()*.00075) * line.width())
            emit(MeshBuffer.WHITE,from.add(side),to.add(side),to.subtract(side),from.subtract(side),line.color(),plainUv)
        }
        return groups.map { (resource, quads) ->
            RenderMesh(Identifier.fromNamespaceAndPath(resource.substringBefore(':'), resource.substringAfter(':')), BedrockMesh.fromQuads(quads), light)
        }
    }
}
