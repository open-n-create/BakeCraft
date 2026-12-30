package local.bakecraft.step7;

import java.io.InputStream;
import java.util.OptionalInt;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.DisplayData;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Monitor;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.ScreenManager;
import com.mojang.blaze3d.platform.TextureUtil;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.platform.WindowEventHandler;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;

import net.minecraft.client.gui.GuiComponent;
import net.minecraft.client.gui.screens.TitleScreen;

import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/**
 * BakeCraft Step 6: title-screen path.
 *
 * Real vanilla pieces, isolated sections like Step 5:
 *  - RenderSystem.initRenderThread + real Window construction over the
 *    GLFW shim (monitor/vidmode/callbacks/GL.createCapabilities/FBO init)
 *  - InputConstants mouse/keyboard callback registration, fed by UIKit
 *    touches through GLFW.inject* (synthetic tap in the section)
 *  - title assets from the official jar (build-time extracted):
 *    NativeImage.read (STB shim PNG decoder) -> TextureUtil upload
 *  - Tesselator/BufferBuilder/BufferUploader quad through GlStateManager
 *    client arrays into the fixed-function GLES emulation
 *  - MainTarget framebuffer
 *  - real TitleScreen object construction
 * Then renderTitle() draws the title layout every frame with vanilla
 * GuiComponent.fill/blit + PoseStack: background, MINECRAFT logo,
 * edition strip, Singleplayer/Multiplayer/Options button regions from
 * widgets.png. This is the title path, not yet Minecraft.<init>:
 * no resource manager/font/sound/options, buttons are hit-tested by
 * the input callbacks but do not launch a world.
 */
public final class TitleSections {
    private TitleSections() {}

    private interface Section { String run() throws Exception; }

    private static Window window;
    private static int logoTex, widgetsTex, editionTex, backgroundTex;
    private static int logoW, logoH;
    private static volatile int taps;
    private static volatile double lastTapX, lastTapY;
    private static volatile boolean buttonPressed;
    public static int tapCount() { return taps; }
    public static boolean buttonPressed() { return buttonPressed; }

    private static void section(VanillaSections.Progress p, String name, Section s) {
        p.line(">> " + name + " ...\n");
        long start = System.nanoTime();
        try {
            String out = s.run();
            long ms = (System.nanoTime() - start) / 1000000L;
            p.line(out + "  [" + name + " " + ms + "ms]\n");
        } catch (Throwable t) {
            p.line("FAIL " + name + "\n" + VanillaSections.trace(t) + "\n");
        }
    }

    private static InputStream resource(String path) throws Exception {
        InputStream in = TitleSections.class.getResourceAsStream(path);
        if (in == null) throw new Exception("missing resource " + path);
        return in;
    }

    private static int lastCenterPixel;
    private static int loadTexture(String path, int[] dims) throws Exception {
        NativeImage image = NativeImage.read(resource(path));
        try {
            // Evidence the PNG decode produced real pixels (round 2
            // title invisible: texture alpha 0 vs no fragments was
            // indistinguishable from the screenshot alone).
            lastCenterPixel = image.getPixelRGBA(image.getWidth() / 2, image.getHeight() / 2);
            int id = TextureUtil.generateTextureId();
            RenderSystem.bindTexture(id);
            TextureUtil.prepareImage(id, image.getWidth(), image.getHeight());
            image.upload(0, 0, 0, false);
            RenderSystem.texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
            RenderSystem.texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
            if (dims != null) { dims[0] = image.getWidth(); dims[1] = image.getHeight(); }
            return id;
        } finally {
            image.close();
        }
    }

    public static void runAll(final VanillaSections.Progress p) {
        section(p, "title-rendersystem", new Section() {
            public String run() {
                RenderSystem.initRenderThread();
                return "title rendersystem onRenderThread=" + RenderSystem.isOnRenderThread()
                        + " caps OpenGL30=" + GL.createCapabilities().OpenGL30
                        + " fboInit=" + GlStateManager._init_fbo(GL.getCapabilities());
            }
        });
        section(p, "title-window", new Section() {
            public String run() {
                int w = GLFW.getFramebufferWidth();
                int h = GLFW.getFramebufferHeight();
                WindowEventHandler handler = new WindowEventHandler() {
                    public void setWindowActive(boolean active) {}
                    public void resizeDisplay() {}
                    public void cursorEntered() {}
                };
                ScreenManager screens = new ScreenManager(new com.mojang.blaze3d.platform.MonitorCreator() {
                    public Monitor createMonitor(long monitor) { return new Monitor(monitor); }
                });
                window = new Window(handler, screens,
                        new DisplayData(w, h, OptionalInt.empty(), OptionalInt.empty(), false),
                        null, "Minecraft 1.16.5");
                window.setGuiScale(window.calculateScale(0, false));
                return "title window handle=" + window.getWindow()
                        + " fb=" + window.getWidth() + "x" + window.getHeight()
                        + " gui=" + window.getGuiScaledWidth() + "x" + window.getGuiScaledHeight()
                        + " scale=" + window.getGuiScale()
                        + " refresh=" + window.getRefreshRate();
            }
        });
        section(p, "title-input", new Section() {
            public String run() {
                long handle = window != null ? window.getWindow() : 1L;
                InputConstants.setupMouseCallbacks(handle,
                        new org.lwjgl.glfw.GLFWCursorPosCallbackI() {
                            public void invoke(long win, double x, double y) {
                                lastTapX = x; lastTapY = y;
                            }
                        },
                        new org.lwjgl.glfw.GLFWMouseButtonCallbackI() {
                            public void invoke(long win, int button, int action, int mods) {
                                if (action == GLFW.GLFW_PRESS) { taps++; buttonPressed = true; }
                                if (action == GLFW.GLFW_RELEASE) buttonPressed = false;
                            }
                        },
                        new org.lwjgl.glfw.GLFWScrollCallbackI() {
                            public void invoke(long win, double x, double y) {}
                        },
                        new org.lwjgl.glfw.GLFWDropCallbackI() {
                            public void invoke(long win, int count, long names) {}
                        });
                InputConstants.setupKeyboardCallbacks(handle,
                        new org.lwjgl.glfw.GLFWKeyCallbackI() {
                            public void invoke(long win, int key, int scan, int action, int mods) {}
                        },
                        new org.lwjgl.glfw.GLFWCharModsCallbackI() {
                            public void invoke(long win, int codepoint, int mods) {}
                        });
                int before = taps;
                GLFW.injectMouseButton(0, GLFW.GLFW_PRESS, 100, 100);
                GLFW.injectMouseButton(0, GLFW.GLFW_RELEASE, 100, 100);
                GLFW.drainInjected(); // round 11: queued input
                return "title input callbacks registered syntheticTap=" + (taps - before)
                        + " cursor=" + (int) lastTapX + "," + (int) lastTapY
                        + " keyDownEsc=" + InputConstants.isKeyDown(handle, GLFW.GLFW_KEY_ESCAPE);
            }
        });
        section(p, "title-assets", new Section() {
            public String run() throws Exception {
                int[] dims = new int[2];
                logoTex = loadTexture("/assets/minecraft/textures/gui/title/minecraft.png", dims);
                logoW = dims[0]; logoH = dims[1];
                editionTex = loadTexture("/assets/minecraft/textures/gui/title/edition.png", null);
                widgetsTex = loadTexture("/assets/minecraft/textures/gui/widgets.png", null);
                backgroundTex = loadTexture("/assets/minecraft/textures/gui/options_background.png", null);
                int bgPixel = lastCenterPixel;
                NativeImage ascii = NativeImage.read(
                        resource("/assets/minecraft/textures/font/ascii.png"));
                int asciiW = ascii.getWidth(), asciiH = ascii.getHeight();
                ascii.close();
                InputStream splash = resource("/assets/minecraft/texts/splashes.txt");
                int splashBytes = 0;
                byte[] buf = new byte[4096];
                int n;
                while ((n = splash.read(buf)) > 0) splashBytes += n;
                splash.close();
                return "title assets logo=" + logoW + "x" + logoH + " tex=" + logoTex
                        + " widgetsTex=" + widgetsTex + " editionTex=" + editionTex
                        + " bgTex=" + backgroundTex
                        + " bgCenterPixel=0x" + Integer.toHexString(bgPixel)
                        + " ascii=" + asciiW + "x" + asciiH + " splashBytes=" + splashBytes;
            }
        });
        section(p, "title-bufferbuilder", new Section() {
            public String run() {
                long before = GL11.drawCallCount();
                Tesselator tesselator = Tesselator.getInstance();
                BufferBuilder builder = tesselator.getBuilder();
                builder.begin(GL11.GL_QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                builder.vertex(0, 20, 0).uv(0, 1).color(255, 255, 255, 255).endVertex();
                builder.vertex(20, 20, 0).uv(1, 1).color(255, 255, 255, 255).endVertex();
                builder.vertex(20, 0, 0).uv(1, 0).color(255, 255, 255, 255).endVertex();
                builder.vertex(0, 0, 0).uv(0, 0).color(255, 255, 255, 255).endVertex();
                builder.end();
                BufferUploader.end(builder);
                // ffDiag carries expanded v0/uv0: desktop must show
                // v0=0.0,20.0,0.0 uv0=0.0,1.0 or endian read is broken.
                return "title bufferbuilder quad draws=" + (GL11.drawCallCount() - before)
                        + " verts=" + GL11.vertexCount() + " " + GL11.ffDiag();
            }
        });
        section(p, "title-fbo", new Section() {
            public String run() {
                RenderTarget target = null;
                try {
                    target = new RenderTarget(256, 256, true, false);
                    // Constructor ends unbindWrite() -> framebuffer 0,
                    // which is UNDEFINED on iOS (status 0x8219 round 3).
                    // Bind the target before checking its status.
                    target.bindWrite(false);
                    int status = GlStateManager.glCheckFramebufferStatus(0x8D40);
                    target.unbindWrite();
                    return "title fbo RenderTarget 256x256 status=0x" + Integer.toHexString(status)
                            + " colorTex=" + target.getColorTextureId()
                            + " depthTex=" + target.getDepthTextureId()
                            + " defaultFbo=" + GL30.defaultFramebuffer();
                } finally {
                    // Never leave the RenderTarget FBO bound: round 2's
                    // constructor threw in checkStatus, so destroyBuffers
                    // never ran and the incomplete FBO stayed bound for
                    // the rest of that frame.
                    if (target != null) target.destroyBuffers();
                }
            }
        });
        section(p, "title-screen-object", new Section() {
            public String run() {
                TitleScreen screen = new TitleScreen();
                return "title TitleScreen constructed pause=" + screen.isPauseScreen()
                        + " closeOnEsc=" + screen.shouldCloseOnEsc()
                        + " cubeMap=" + (TitleScreen.CUBE_MAP != null);
            }
        });
    }

    /**
     * Per-frame title layout through vanilla GuiComponent. guiW/guiH are
     * GUI-scaled coordinates; the caller sets the viewport to the real
     * drawable and this sets the vanilla ortho projection.
     */
    public static void renderTitle(int guiW, int guiH) {
        RenderSystem.matrixMode(GL11.GL_PROJECTION);
        RenderSystem.loadIdentity();
        RenderSystem.ortho(0.0, guiW, guiH, 0.0, 1000.0, 3000.0);
        RenderSystem.matrixMode(GL11.GL_MODELVIEW);
        RenderSystem.loadIdentity();
        RenderSystem.translatef(0f, 0f, -2000f);
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.color4f(1f, 1f, 1f, 1f);

        PoseStack pose = new PoseStack();
        // Step 7: when the real panorama is up it is the background;
        // dirt is only the fallback.
        boolean panorama = Step7Sections.panoramaReady();
        if (!panorama) {
            GuiComponent.fill(pose, 0, 0, guiW, guiH, 0xFF402E1E);
        }
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.color4f(1f, 1f, 1f, 1f);
        // Background: tiled options_background (dirt) darkened, vanilla-style.
        if (!panorama && backgroundTex != 0) {
            RenderSystem.enableTexture();
            RenderSystem.bindTexture(backgroundTex);
            RenderSystem.color4f(0.35f, 0.35f, 0.35f, 1f);
            for (int x = 0; x < guiW; x += 32) {
                for (int y = 0; y < guiH; y += 32) {
                    GuiComponent.blit(pose, x, y, 0f, 0f, 32, 32, 32, 32);
                }
            }
            RenderSystem.color4f(1f, 1f, 1f, 1f);
        } else if (!panorama) {
            GuiComponent.fill(pose, 0, 0, guiW, guiH, 0xFF202020);
        }

        // Logo: minecraft.png is a 256x256 sheet, title layout
        // centres it at guiW/2-137, y=30 (vanilla TitleScreen constants).
        if (logoTex != 0) {
            RenderSystem.enableTexture();
            RenderSystem.bindTexture(logoTex);
            int logoX = guiW / 2 - 137;
            GuiComponent.blit(pose, logoX, 30, 0f, 0f, 155, 44, 256, 256);
            // Right half of the logo sheet (the "RAFT" continuation).
            GuiComponent.blit(pose, logoX + 155, 30, 0f, 45f, 119, 44, 256, 256);
        }
        if (editionTex != 0) {
            RenderSystem.bindTexture(editionTex);
            GuiComponent.blit(pose, guiW / 2 - 64, 67, 0f, 0f, 128, 14, 128, 16);
        }

        // Buttons from widgets.png: 200x20, v=66 normal / 86 hover-ish.
        if (widgetsTex != 0) {
            RenderSystem.bindTexture(widgetsTex);
            int bx = guiW / 2 - 100;
            int by = guiH / 4 + 48;
            for (int i = 0; i < 3; i++) {
                float v = (buttonPressed && i == 0) ? 86f : 66f;
                GuiComponent.blit(pose, bx, by + i * 24, 0f, v, 200, 20, 256, 256);
            }
        }
        RenderSystem.disableBlend();
        RenderSystem.enableDepthTest();
    }

    public static int logoTextureId() { return logoTex; }
    public static int widgetsTextureId() { return widgetsTex; }
    public static int editionTextureId() { return editionTex; }

    /**
     * Round 19: proven logo/edition blit (fake-title path,
     * XR round 10) drawn over the real TitleScreen, whose
     * vanilla logo texture never appeared on XR (real-screen
     * path first ran round 12: black bg, no logo, splash and
     * buttons fine). Caller sets GUI ortho first.
     */
    public static void renderLogoOnly(int guiW, int guiH) {
        PoseStack pose = new PoseStack();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        // Round 22: force real blend (cache can no-op, see
        // Step7Sections.renderPanorama).
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA,
                GL11.GL_ONE_MINUS_SRC_ALPHA);
        RenderSystem.color4f(1f, 1f, 1f, 1f);
        RenderSystem.enableTexture();
        if (logoTex != 0) {
            RenderSystem.bindTexture(logoTex);
            int logoX = guiW / 2 - 137;
            GuiComponent.blit(pose, logoX, 30, 0f, 0f, 155, 44, 256, 256);
            GuiComponent.blit(pose, logoX + 155, 30, 0f, 45f, 119, 44, 256, 256);
        }
        if (editionTex != 0) {
            RenderSystem.bindTexture(editionTex);
            GuiComponent.blit(pose, guiW / 2 - 64, 67, 0f, 0f, 128, 14, 128, 16);
        }
        RenderSystem.disableBlend();
    }
}
