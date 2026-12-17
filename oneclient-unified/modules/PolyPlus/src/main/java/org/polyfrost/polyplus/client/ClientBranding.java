package org.polyfrost.polyplus.client;

import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.nio.ByteBuffer;
import javax.imageio.ImageIO;
import org.apache.logging.log4j.LogManager;
import org.lwjgl.system.MemoryUtil;
import org.polyfrost.oneconfig.api.platform.v1.Platform;
import org.polyfrost.polyplus.PolyPlusConstants;

//? if =1.8.9 || >=26.3 {
import org.lwjgl.sdl.SDLPixels;
import org.lwjgl.sdl.SDLSurface;
import org.lwjgl.sdl.SDLVideo;
import org.lwjgl.sdl.SDL_Surface;
//?} else {
/*import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWImage;
import org.lwjgl.system.MemoryStack;
*///?}

/** Applies the local client's display branding on the render thread. */
public final class ClientBranding {
    private static long lastUpdate;
    private static long iconWindow;
    private static boolean failed;

    private ClientBranding() {}

    public static void update() {
        DiscordStateReporter.update();
        if (failed) return;
        long now = System.nanoTime();
        if (now - lastUpdate < 1_000_000_000L) return;
        lastUpdate = now;
        try {
            long window = Platform.compatibility().windowHandle();
            if (window == 0) return;
            String title = "Badlion Client | Minecraft " + PolyPlusConstants.INSTANCE.getMINECRAFT_VERSION();
            //? if =1.8.9 || >=26.3 {
            SDLVideo.SDL_SetWindowTitle(window, title);
            //?} else {
            /*GLFW.glfwSetWindowTitle(window, title);
            *///?}
            if (iconWindow != window) {
                setIcon(window);
                iconWindow = window;
                LogManager.getLogger("Badlion Client").info("Badlion Client window title and icon applied");
            }
        } catch (Exception | LinkageError failure) {
            failed = true;
            LogManager.getLogger("Badlion Client").warn("Could not apply window branding", failure);
        }
    }

    private static void setIcon(long window) throws Exception {
        try (InputStream stream = ClientBranding.class.getResourceAsStream("/assets/polyplus/mainmenu/badlion.png")) {
            if (stream == null) throw new IllegalStateException("Missing Badlion Client icon");
            BufferedImage image = ImageIO.read(stream);
            if (image == null) throw new IllegalStateException("Invalid Badlion Client icon");
            int width = image.getWidth(), height = image.getHeight();
            ByteBuffer pixels = MemoryUtil.memAlloc(width * height * 4);
            try {
                for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) {
                    int argb = image.getRGB(x, y);
                    pixels.put((byte) (argb >> 16)).put((byte) (argb >> 8)).put((byte) argb).put((byte) (argb >> 24));
                }
                pixels.flip();
                //? if =1.8.9 || >=26.3 {
                SDL_Surface surface = SDLSurface.SDL_CreateSurfaceFrom(width, height, SDLPixels.SDL_PIXELFORMAT_RGBA32, pixels, width * 4);
                if (surface == null) throw new IllegalStateException("Could not create client icon surface");
                try { SDLVideo.SDL_SetWindowIcon(window, surface); }
                finally { SDLSurface.SDL_DestroySurface(surface); }
                //?} else {
                /*try (MemoryStack stack = MemoryStack.stackPush()) {
                    GLFWImage.Buffer icons = GLFWImage.malloc(1, stack);
                    icons.position(0).width(width).height(height).pixels(pixels);
                    GLFW.glfwSetWindowIcon(window, icons);
                }
                *///?}
            } finally { MemoryUtil.memFree(pixels); }
        }
    }
}
