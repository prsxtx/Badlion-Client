@file:OptIn(org.polyfrost.oneconfig.api.ui.v1.ExperimentalOneConfigUiApi::class)

package org.polyfrost.polyplus.client.gui.wardrobe

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.oneclient.unified.runtime.UnifiedPlatform
import org.badlion.titans.cosmetics.Selection
import org.polyfrost.oneconfig.api.ui.v1.theme.OneConfigTheme
import org.polyfrost.polyplus.client.PolyPlusCosmeticsConfig as Options
import org.polyfrost.polyplus.client.gui.SocialText
import org.polyfrost.polyplus.client.gui.preview.*
import org.polyfrost.polyplus.client.titans.TitansService
import org.polyfrost.polyplus.client.utils.ClientPlatform
import java.awt.image.BufferedImage
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.math.floor

private data class CameraFrame(val yaw: Float, val pitch: Float, val zoom: Float)
private data class PhotoRequest(val yaw: Float, val pitch: Float, val zoom: Float, val anchor: Float, val frame: Int,
    val transparent: Boolean, val avatar: TitansStudioPose.Avatar, val guest: TitansStudioPose.Avatar?, val scene: TitansStudioPose.Scene)

private fun loadPaths(): List<List<CameraFrame>> = runCatching {
    val saved = Gson().fromJson(Options.titansCameraPaths, Array<Array<CameraFrame>>::class.java)
    List(3) { i -> saved.getOrNull(i).orEmpty().take(30).filter {
        it.yaw.isFinite() && it.pitch.isFinite() && it.zoom in .5f..2.4f
    } }
}.getOrElse { List(3) { emptyList() } }

@Composable
internal fun TitansPhotoStudio(look: Selection, onBack: () -> Unit) {
    val rotation = remember { PreviewRotation(FRONT_YAW_DEG) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var motion by remember { mutableStateOf(TitansStudioPose.Motion.IDLE) }
    var armor by remember { mutableIntStateOf(0) }
    var frame by remember { mutableIntStateOf(0) }
    var playing by remember { mutableStateOf(true) }
    var paths by remember { mutableStateOf(loadPaths()) }
    var slot by remember { mutableIntStateOf(0) }
    var pathPlaying by remember { mutableStateOf(false) }
    var request by remember { mutableStateOf<PhotoRequest?>(null) }
    var status by remember { mutableStateOf("") }
    val guests = remember { ClientPlatform.runOnMainSync { TitansStudioPose.guests() } }
    var guestIndex by remember { mutableIntStateOf(-1) }
    val guest = guests.getOrNull(guestIndex)
    val anchor = if (org.badlion.titans.cosmetics.CosmeticCatalog.get("hat", look.wardrobeId("hat"))?.anchor() == "head") .62f else .5f
    val scene = remember(motion, armor) { TitansStudioPose.Scene(motion, armor) }
    var avatar by remember(look) { mutableStateOf(TitansStudioPose.Avatar(look)) }
    LaunchedEffect(motion, look) {
        do {
            val time = PreviewTimeline.seconds()
            val emote = when (motion) {
                TitansStudioPose.Motion.DANCE -> look.wardrobeId("emote") ?: "dance"
                TitansStudioPose.Motion.SIT -> "sit"
                TitansStudioPose.Motion.SALUTE -> "salute"
                TitansStudioPose.Motion.HERO -> "hero"
                TitansStudioPose.Motion.CELEBRATE -> "cheer"
                else -> null
            }
            val age = if (motion.ordinal >= TitansStudioPose.Motion.SIT.ordinal) 2000 else (time * 1000).toInt() % 6000
            avatar = TitansStudioPose.Avatar(look.withId("emote", emote).withWardrobeNumber("emoteAge", age))
            delay(33)
        } while (true)
    }
    LaunchedEffect(pathPlaying, slot, paths) {
        val keyframes = paths[slot]
        if (!pathPlaying || keyframes.size < 2) return@LaunchedEffect
        val start = System.nanoTime()
        while (true) {
            val position = (System.nanoTime() - start) / 3e9
            val i = floor(position).toInt() % keyframes.size
            val a = keyframes[i]; val b = keyframes[(i + 1) % keyframes.size]
            val mix = (position - floor(position)).toFloat()
            val distance = ((b.yaw - a.yaw + 180f) % 360f + 360f) % 360f - 180f
            rotation.yaw = a.yaw + distance * mix
            rotation.pitch = a.pitch + (b.pitch - a.pitch) * mix
            zoom = a.zoom + (b.zoom - a.zoom) * mix
            delay(16)
        }
    }
    LaunchedEffect(request) {
        val photo = request ?: return@LaunchedEffect
        try {
            val photos = listOfNotNull(capturePhoto(photo, photo.avatar, photo.anchor), photo.guest?.let { capturePhoto(photo, it, .62f) })
            if (photos.size != if (photo.guest == null) 1 else 2) { status = "The photo preview was unavailable"; return@LaunchedEffect }
            val folder = UnifiedPlatform.loader().gameDir.resolve("screenshots")
            val filename = withContext(Dispatchers.IO) { savePhoto(photos, folder, photo) }
            status = "Saved $filename"
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: Exception) { status = "Could not save the photo" }
        finally {
            request = null
        }
    }

    fun savePath(frames: List<CameraFrame>) {
        paths = paths.mapIndexed { index, list -> if (index == slot) frames else list }
        Options.titansCameraPaths = Gson().toJson(paths)
        Options.save()
    }
    fun photo(transparent: Boolean) {
        if (request != null) return
        PreviewTimeline.clock.pause(); playing = false; pathPlaying = false
        request = PhotoRequest(rotation.yaw, rotation.pitch, zoom, anchor, frame, transparent, avatar, guest?.avatar, scene)
        status = "Saving photo…"
    }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
            TitansButton("Back", onClick = onBack)
            SocialText("Cosmetic Studio", fontSize = 15.sp)
            TitansButton("Front") { pathPlaying = false; rotation.yaw = FRONT_YAW_DEG; rotation.pitch = 0f }
            TitansButton("Back view") { pathPlaying = false; rotation.yaw = BACK_YAW_DEG; rotation.pitch = 0f }
            TitansButton(motion.label) { motion = TitansStudioPose.Motion.entries[(motion.ordinal + 1) % TitansStudioPose.Motion.entries.size] }
            TitansButton(if (playing) "Pause" else "Play") {
                playing = !playing
                if (playing) PreviewTimeline.clock.resume() else PreviewTimeline.clock.pause()
            }
            TitansButton("+1 frame") { PreviewTimeline.clock.step(.1); playing = false }
            TitansButton("Frame ${frame + 1}") { frame = (frame + 1) % 3 }
        }
        Row(Modifier.fillMaxWidth().weight(1f).background(Color(0xFF101923))
            .border(if (frame == 0) 0.dp else 2.dp, if (frame == 1) Color(0xFFFFD369) else Color(0xFF80D9E8)),
            verticalAlignment = Alignment.CenterVertically) {
            PlayerPreview(Modifier.weight(1f).fillMaxHeight(), modelScale = zoom * .42f, verticalAnchor = anchor,
                autoSpin = false, live = true, rotation = rotation, studioAvatar = avatar, studioScene = scene)
            if (guest != null) PlayerPreview(Modifier.weight(1f).fillMaxHeight(), modelScale = zoom * .42f, verticalAnchor = .62f,
                autoSpin = false, live = true, rotation = rotation, studioAvatar = guest.avatar, studioScene = scene)
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            for ((index, label) in listOf("Helmet", "Chest", "Legs", "Boots").withIndex()) {
                val bit = 1 shl index
                TitansButton(label, armor and bit != 0) { armor = armor xor bit }
            }
            TitansButton("Zoom −") { zoom = (zoom - .1f).coerceAtLeast(.5f) }
            TitansButton("Zoom +") { zoom = (zoom + .1f).coerceAtMost(2.4f) }
            if (guests.isNotEmpty()) TitansButton(guest?.name ?: "Solo") { guestIndex = if (guestIndex + 1 >= guests.size) -1 else guestIndex + 1 }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
            TitansButton("Photo") { photo(false) }
            TitansButton("Avatar PNG") { photo(true) }
            TitansButton("Camera ${slot + 1}") { pathPlaying = false; slot = (slot + 1) % 3 }
            TitansButton("+ Keyframe (${paths[slot].size})") {
                if (paths[slot].size < 30) savePath(paths[slot] + CameraFrame(rotation.yaw, rotation.pitch, zoom))
            }
            TitansButton(if (pathPlaying) "Stop path" else "Play path", pathPlaying) {
                if (paths[slot].size >= 2) pathPlaying = !pathPlaying else status = "Save two keyframes to play a camera path"
            }
            TitansButton("Clear path") { pathPlaying = false; savePath(emptyList()) }
        }
        if (status.isNotEmpty()) SocialText(status, fontSize = 12.sp, color = OneConfigTheme.current.textColorSecondary)
    }
}

private suspend fun capturePhoto(photo: PhotoRequest, avatar: TitansStudioPose.Avatar, anchor: Float): ImageBitmap? {
    val key = Any()
    PlayerPreviewRenderer.retain(key)
    try {
        PlayerPreviewRenderer.capture(PlayerPreviewSource.LocalLive, photo.yaw, photo.pitch, 512, 512,
            photo.zoom * .42f, anchor, key, avatar, photo.scene)
        repeat(40) {
            PlayerPreviewRenderer.cached(key)?.let { return it }
            delay(50)
        }
        return null
    } finally { PlayerPreviewRenderer.release(key) }
}

private fun savePhoto(bitmaps: List<ImageBitmap>, folder: java.nio.file.Path, request: PhotoRequest): String {
    val w = bitmaps.sumOf { it.width }; val h = bitmaps.maxOf { it.height }
    val source = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB)
    var x = 0
    for (bitmap in bitmaps) {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.readPixels(pixels)
        source.setRGB(x, 0, bitmap.width, bitmap.height, pixels, 0, bitmap.width)
        x += bitmap.width
    }
    val image = if (request.transparent) source else BufferedImage(w, h, BufferedImage.TYPE_INT_RGB).also { photo ->
        val graphics = photo.createGraphics()
        try {
            graphics.color = java.awt.Color(0x101923); graphics.fillRect(0, 0, w, h)
            graphics.drawImage(source, 0, 0, null)
            if (request.frame != 0) {
                graphics.color = java.awt.Color(if (request.frame == 1) 0xFFD369 else 0x80D9E8)
                graphics.drawRect(1, 1, w - 3, h - 3)
            }
        } finally { graphics.dispose() }
    }
    Files.createDirectories(folder)
    val filename = "Badlion-${if (request.transparent) "avatar" else "photo"}-${System.currentTimeMillis()}.png"
    check(ImageIO.write(image, "png", folder.resolve(filename).toFile()))
    return filename
}
