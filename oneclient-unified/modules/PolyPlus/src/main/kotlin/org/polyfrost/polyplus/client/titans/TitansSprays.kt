package org.polyfrost.polyplus.client.titans

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import net.minecraft.client.Minecraft
import org.badlion.titans.cosmetics.CosmeticCatalog
import org.badlion.titans.geometry.ArtCatalog
import org.badlion.titans.geometry.SprayArt
import org.badlion.titans.geometry.SpraySurface
import org.badlion.titans.geometry.Vec3
import org.badlion.titans.geometry.WorldBuffer
import org.polyfrost.oneconfig.api.event.v1.eventHandler
import org.polyfrost.oneconfig.api.event.v1.events.MouseInputEvent
import org.polyfrost.polyplus.client.PolyPlusCosmeticsConfig as Options
import org.polyfrost.polyplus.client.cosmetics.CachedCape
import org.polyfrost.polyplus.client.gui.wardrobe.TitansSprayWheel
import org.polyfrost.polyplus.client.utils.ClientPlatform
import org.polyfrost.polyplus.privacy.PrivacyConsent
import java.net.InetSocketAddress
import java.security.MessageDigest
import java.util.HexFormat
import java.util.Locale
import java.util.UUID

//? if > 1.8.9 {
import net.minecraft.core.BlockPos
import net.minecraft.network.chat.Component
import net.minecraft.world.phys.BlockHitResult
import net.minecraft.world.phys.HitResult
//?} else {
/*import net.minecraft.util.math.BlockPos
import net.minecraft.world.HitResult
*///?}

/** Adin's world preview, 30 second decals and bounded authenticated exchange. */
object TitansSprays {
    private data class Decal(val owner: UUID, val design: ArtCatalog.Design, val surface: SpraySurface, val deadline: Long)
    private data class Frame(val texture: CachedCape, var step: Long)
    private var decals = emptyList<Decal>()
    private var world: Any? = null
    private var generation = 0L
    private var nextPoll = 0L
    private var cooldown = 0L
    private var pending: JsonObject? = null
    private var busy = false
    private var failures = 0
    private var preview: ArtCatalog.Design? = null
    private var left = false
    private var right = false
    private var leftDown = false
    private var rightDown = false
    private var textureId = -2_000_000
    private val textures = LinkedHashMap<String, Frame>(16, .75f, true)

    fun initialize() {
        eventHandler<MouseInputEvent> { event ->
            if (event.button == 0) leftDown = event.state == MouseInputEvent.PRESSED
            if (event.button == 1) rightDown = event.state == MouseInputEvent.PRESSED
            if (event.state == MouseInputEvent.RELEASED) {
                if (event.button == 0) left = false
                if (event.button == 1) right = false
            }
        }
    }

    fun openWheel() {
        if (Minecraft.getInstance().player == null || ClientPlatform.currentScreen() != null) return
        preview = null
        ClientPlatform.setScreen(TitansSprayWheel())
    }

    fun allowed(id: String): Boolean = org.polyfrost.polyplus.client.features.ClientPolicies.allowed("sprays") && CosmeticCatalog.seasonalTheme(id)?.let(TitansService.unlocked::contains) != false

    fun begin(id: String): Boolean {
        if (Minecraft.getInstance().player == null || !allowed(id)) return false
        preview = ArtCatalog.spray(id) ?: return false
        Options.titansSpray = id
        Options.save()
        ClientPlatform.setScreen(null)
        message("${preview?.label()} · Left click to spray · Right click to cancel")
        return true
    }

    @JvmStatic fun attack(): Boolean {
        val design = preview ?: return left
        left = leftDown
        if (place(design)) preview = null
        return true
    }

    @JvmStatic fun blockAttack(): Boolean = preview != null || left

    @JvmStatic fun use(): Boolean {
        if (preview == null) return right
        preview = null
        right = rightDown
        message("Spray preview cancelled")
        return true
    }

    private fun message(text: String) {
        val mc = Minecraft.getInstance()
        //? if > 1.8.9 {
        //? if >= 26.2 {
        mc.gui.hud.setOverlayMessage(Component.literal(text), false)
        //?} else {
        /*mc.gui.setOverlayMessage(Component.literal(text), false)
        *///?}
        //?} else {
        /*mc.gui.setOverlayMessage(text, false)
        *///?}
    }

    private fun target(): SpraySurface? {
        val mc = Minecraft.getInstance()
        val player = mc.player ?: return null
        //? if > 1.8.9 {
        val level = mc.level ?: return null
        val hit = mc.hitResult as? BlockHitResult ?: return null
        if (hit.type != HitResult.Type.BLOCK || player.eyePosition.distanceToSqr(hit.location) > 36) return null
        val pos = hit.blockPos
        val state = level.getBlockState(pos)
        if (state.isAir) return null
        val boxes = state.getShape(level, pos).toAabbs().map { SpraySurface.Box(it.minX,it.minY,it.minZ,it.maxX,it.maxY,it.maxZ) }
        return SpraySurface.fit(pos.x, pos.y, pos.z, hit.direction.ordinal, Vec3(hit.location.x, hit.location.y, hit.location.z), boxes)
        //?} else {
        /*val level = mc.world ?: return null
        val hit = mc.crosshairTarget ?: return null
        if (hit.type != HitResult.Type.BLOCK) return null
        val pos = hit.pos
        val point = hit.facePos
        val eye = player.getEyePosition(1f)
        if (Vec3(eye.x,eye.y,eye.z).subtract(Vec3(point.x,point.y,point.z)).length() > 6) return null
        val block = level.getBlockState(pos).block
        block.updateShape(level,pos)
        val collisions = ArrayList<net.minecraft.util.math.Box>()
        block.addCollisions(level, pos, level.getBlockState(pos),
            net.minecraft.util.math.Box(pos.x.toDouble(),pos.y.toDouble(),pos.z.toDouble(),pos.x+1.0,pos.y+1.0,pos.z+1.0), collisions, player)
        if (collisions.isEmpty()) block.getOutlineShape(level,pos)?.let(collisions::add)
        val boxes = collisions.map { b -> SpraySurface.Box(b.minX-pos.x,b.minY-pos.y,b.minZ-pos.z,b.maxX-pos.x,b.maxY-pos.y,b.maxZ-pos.z) }
        return SpraySurface.fit(pos.x,pos.y,pos.z,hit.face.ordinal,Vec3(point.x,point.y,point.z),boxes)
        *///?}
    }

    private fun place(design: ArtCatalog.Design): Boolean {
        val mc = Minecraft.getInstance()
        val player = mc.player ?: return false
        val now = System.nanoTime()
        if (now < cooldown || pending != null) { message("Wait five seconds between sprays"); return false }
        val surface = target() ?: run { message("Aim at a block face within reach"); return false }
        if (!allowed(design.id())) return false
        if (singlePlayer(mc)) {
            decals = listOf(Decal(player.uuid, design, surface, now + 30_000_000_000L))
            cooldown = now + 5_000_000_000L
            message("Spray placed")
        } else {
            if (!PrivacyConsent.allowsOnlineServices()) { message("Online sprays require the online services setting"); return false }
            pending = surface.json(design.id(), UUID.randomUUID().toString())
            nextPoll = 0
        }
        return true
    }

    fun reset() {
        generation++
        decals = emptyList(); pending = null; busy = false; preview = null
        nextPoll = 0; cooldown = 0; failures = 0; left = false; right = false; leftDown = false; rightDown = false
    }

    private fun singlePlayer(mc: Minecraft): Boolean {
        //? if > 1.8.9
        return mc.hasSingleplayerServer()
        //? if = 1.8.9
        //return mc.isIntegratedServerRunning
    }

    fun tick() {
        val mc = Minecraft.getInstance()
        //? if > 1.8.9
        val level = mc.level
        //? if = 1.8.9
        //val level = mc.world
        if (world !== level) { reset(); world = level }
        val player = mc.player ?: return
        if (level == null) return
        if (ClientPlatform.currentScreen() != null) preview = null
        val now = System.nanoTime()
        decals = decals.filter { it.deadline > now }
        if (singlePlayer(mc) || busy || now < nextPoll || !PrivacyConsent.allowsOnlineServices() || !Options.titansShowSprays && pending == null) return
        //? if > 1.8.9 {
        val socket = mc.connection?.connection?.remoteAddress
        val address = mc.currentServer?.ip
        val eye = player.eyePosition
        val players = level.players()
        //? if >= 1.21.11
        val dimension = level.dimension().identifier().toString()
        //? if < 1.21.11
        //val dimension = level.dimension().location().toString()
        //?} else {
        /*val socket = mc.networkHandler?.connection?.address
        val address = mc.currentServerEntry?.ip
        val eye = player.getEyePosition(1f)
        val players = level.players
        val dimension = when (player.dimension) { -1 -> "minecraft:the_nether"; 0 -> "minecraft:overworld"; 1 -> "minecraft:the_end"; else -> "minecraft:dimension_${player.dimension}" }
        *///?}
        val resolved = if (socket is InetSocketAddress) {
            val host = socket.address?.hostAddress ?: socket.hostString
            "${if (host.contains(':')) "[$host]" else host}:${socket.port}"
        } else address ?: return
        val normalized = resolved.trim().lowercase(Locale.ROOT).removeSuffix(":25565")
        val scope = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest("titans-sprays:v1:$normalized".toByteArray(Charsets.UTF_8)))
        val body = JsonObject()
        body.addProperty("scope", scope); body.addProperty("dimension", dimension)
        body.addProperty("x", eye.x); body.addProperty("y", eye.y); body.addProperty("z", eye.z)
        body.add("visible", JsonArray().also { list -> players.take(128).forEach { list.add(com.google.gson.JsonPrimitive(it.uuid.toString())) } })
        val placement = pending
        if (placement != null) body.add("place", placement)
        val epoch = generation
        busy = true
        TitansService.submit({ api -> api.sprays(body) }) { result ->
            if (epoch != generation) return@submit
            busy = false; pending = null
            val received = System.nanoTime()
            result.mapCatching { parse(it, received, received - now) }.onSuccess {
                decals = it; failures = 0; nextPoll = received + 1_000_000_000L
                if (placement != null) { cooldown = received + 5_000_000_000L; message("Spray placed") }
            }.onFailure {
                nextPoll = received + minOf(60, 5L shl minOf(failures++, 4)) * 1_000_000_000L
                if (placement != null) message("The spray service is unavailable")
            }
        }
    }

    private fun parse(body: JsonObject, now: Long, roundTrip: Long): List<Decal> {
        val serverNow = body.get("serverNow").asLong
        val values = body.getAsJsonArray("sprays")
        require(body.get("ttlSeconds").asInt == 30 && values.size() <= 128)
        return values.mapNotNull { value ->
            val d = value.asJsonObject
            val design = ArtCatalog.spray(d.get("design").asString) ?: return@mapNotNull null
            val remaining = (d.get("expiresAt").asLong - serverNow).coerceIn(0, 30_000) * 1_000_000L - roundTrip
            if (remaining <= 0) return@mapNotNull null
            Decal(UUID.fromString(d.get("owner").asString), design, SpraySurface.parse(d), now + remaining)
        }.distinctBy { it.owner }
    }

    private fun texture(design: ArtCatalog.Design, now: Long): String {
        if (design.type() !in setOf("seasonal", "premium")) return design.thumbnail()
        val step = now / 100_000_000L
        val old = textures[design.id()]
        if (old == null || old.step != step) {
            val image = SprayArt.frame(design, step / 10.0) ?: return design.thumbnail()
            if (old == null) {
                if (textures.size >= 24) textures.entries.first().let { textures.remove(it.key)?.texture?.release() }
                textures[design.id()] = Frame(CachedCape(textureId--, image, 1), step)
            } else { old.texture.replaceFrame(image); old.step = step }
        }
        return textures[design.id()]?.texture?.asTexture()?.toString() ?: design.thumbnail()
    }

    fun render(buffer: WorldBuffer, now: Long) {
        val mc = Minecraft.getInstance()
        val player = mc.player ?: return
        //? if > 1.8.9 {
        val level = mc.level ?: return
        val nearby = level.players().mapTo(HashSet()) { it.uuid }
        //?} else {
        /*val level = mc.world ?: return
        val nearby = level.players.mapTo(HashSet()) { it.uuid }
        *///?}
        val at = Vec3(player.x, player.y, player.z)
        preview?.takeIf { ClientPlatform.currentScreen() == null && allowed(it.id()) }?.let { design ->
            target()?.render(buffer, design, texture(design, now), 0x99FFFFFF.toInt())
        }
        for (decal in decals) {
            if (!allowed(decal.design.id()) || decal.deadline <= now || decal.owner != player.uuid && !Options.titansShowSprays ||
                !singlePlayer(mc) && decal.owner !in nearby || decal.surface.center().subtract(at).length() > 64) continue
            val pos = BlockPos(decal.surface.bx(), decal.surface.by(), decal.surface.bz())
            //? if > 1.8.9
            if (level.getBlockState(pos).isAir) continue
            //? if = 1.8.9
            //if (level.isAir(pos)) continue
            val alpha = (255 * minOf(1.0, (decal.deadline - now) / 1e9)).toInt()
            decal.surface.render(buffer, decal.design, texture(decal.design, now), (alpha shl 24) or 0xFFFFFF)
        }
    }
}
