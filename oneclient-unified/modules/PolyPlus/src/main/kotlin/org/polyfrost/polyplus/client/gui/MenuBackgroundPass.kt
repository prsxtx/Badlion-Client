package org.polyfrost.polyplus.client.gui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import net.minecraft.client.Minecraft
import org.polyfrost.compose.backend.asComposeImageBitmap
import org.polyfrost.compose.render.PolyBitmap
import org.polyfrost.polyplus.client.PolyPlusMainMenuConfig

//? if >= 26.1 {
import net.minecraft.client.gui.GuiGraphicsExtractor
//?}

//? if < 26.1 && > 1.8.9 {
/*import net.minecraft.client.gui.GuiGraphics
*///?}

//? if = 1.8.9
//import org.lwjgl.input.Mouse

object MenuBackgroundPass {
    private const val PARALLAX_EASE = 0.02f

    private val drawScope = CanvasDrawScope()
    private val inline = InlineCanvas("menu_background")
    private val referencePanorama by lazy { loadImage("panorama_0.png") }
    private val connectionLogo by lazy { loadImage("connection-logo.png") }
    private val panoramaShade = Brush.verticalGradient(0f to Color(0x5504070D), 1f to Color(0xA0000708))

    private fun loadImage(name: String) =
        MenuBackgroundPass::class.java.getResourceAsStream("/assets/polyplus/mainmenu/reference/$name")?.use {
            runCatching { PolyBitmap.decode(it.readBytes())?.asComposeImageBitmap() }.getOrNull()
        }

    fun hasReferencePanorama(): Boolean = referencePanorama != null

    private var startNanos = 0L
    private var easedX = 0.5f
    private var easedY = 0.5f

    //? if >= 26.1 {
    @JvmStatic
    fun renderInline(ctx: GuiGraphicsExtractor, panorama: Boolean): Boolean = inline.draw(ctx) { render(it, panorama) }

    @JvmStatic
    fun renderConnection(ctx: GuiGraphicsExtractor) {
        inline.draw(ctx, ::drawConnectionLogo)
    }
    //?} elif > 1.8.9 {
    /*@JvmStatic
    fun renderInline(ctx: GuiGraphics, panorama: Boolean): Boolean = inline.draw(ctx) { render(it, panorama) }

    @JvmStatic
    fun renderConnection(ctx: GuiGraphics) {
        inline.draw(ctx, ::drawConnectionLogo)
    }
    *///?} else {
    /*@JvmStatic
    fun renderInline(panorama: Boolean): Boolean = inline.draw { render(it, panorama) }

    @JvmStatic
    fun renderConnection() {
        inline.draw(::drawConnectionLogo)
    }
    *///?}

    private fun drawConnectionLogo(canvas: Canvas) {
        val logo = connectionLogo ?: return
        val window = Minecraft.getInstance().window
        val width = window.width
        val height = window.height
        if (width <= 0 || height <= 0) return
        val logoWidth = minOf((width * 0.21f).toInt(), (height * 0.54f).toInt()).coerceAtLeast(1)
        val logoHeight = (logoWidth * logo.height / logo.width).coerceAtLeast(1)
        drawScope.draw(Density(1f), LayoutDirection.Ltr, canvas, Size(width.toFloat(), height.toFloat())) {
            drawImage(
                logo,
                dstOffset = IntOffset((width - logoWidth) / 2, (height * 0.445f).toInt() - logoHeight / 2),
                dstSize = IntSize(logoWidth, logoHeight),
            )
        }
    }

    private fun render(canvas: Canvas, panorama: Boolean) {
        val mc = Minecraft.getInstance()
        val w = mc.window.width
        val h = mc.window.height
        if (w <= 0 || h <= 0) return

        val now = System.nanoTime()
        if (startNanos == 0L) startNanos = now
        val time = (now - startNanos) / 1_000_000_000f

        val screenW = mc.window.screenWidth.coerceAtLeast(1)
        val screenH = mc.window.screenHeight.coerceAtLeast(1)
        //? if > 1.8.9 {
        val targetX = (mc.mouseHandler.xpos() / screenW).toFloat().coerceIn(0f, 1f)
        val targetY = (mc.mouseHandler.ypos() / screenH).toFloat().coerceIn(0f, 1f)
        //?} else {
        /*val targetX = (Mouse.getX().toFloat() / w).coerceIn(0f, 1f)
        val targetY = ((h - Mouse.getY()).toFloat() / h).coerceIn(0f, 1f)
        *///?}
        easedX += (targetX - easedX) * PARALLAX_EASE
        easedY += (targetY - easedY) * PARALLAX_EASE
        val mouse = Offset(easedX, easedY)

        drawScope.draw(Density(1f), LayoutDirection.Ltr, canvas, Size(w.toFloat(), h.toFloat())) {
            if (panorama) {
                val image = if (PolyPlusMainMenuConfig.customPanorama) referencePanorama else null
                if (image == null) {
                    drawPanoramaOverlay()
                } else {
                    drawImage(image, dstSize = IntSize(w, h))
                    if (!PolyPlusMainMenuConfig.hidePanoramaOverlay) drawRect(panoramaShade)
                }
            } else {
                drawMenuBackground(time, mouse)
            }
        }
    }
}
