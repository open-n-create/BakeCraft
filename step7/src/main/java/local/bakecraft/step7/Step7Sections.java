package local.bakecraft.step7;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.net.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Predicate;

import com.mojang.authlib.properties.PropertyMap;
import com.mojang.blaze3d.platform.DisplayData;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.math.Vector3f;

import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.font.FontManager;
import net.minecraft.client.main.GameConfig;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.VanillaPackResources;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.server.packs.resources.SimpleReloadableResourceManager;

import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL11;

/**
 * BakeCraft Step 7: font text, panorama / resource manager, and the
 * Minecraft.<init> path.
 *
 * Step 6 proved the title layout (dirt/logo/buttons) but had no text:
 * no resource manager, no Font. Step 7 builds the real vanilla stack
 * the title screen actually stands on, in isolated sections:
 *  - SimpleReloadableResourceManager + VanillaPackResources over the
 *    classpath assets baked into the fat jar (font definitions,
 *    atlases, lang, splashes, real panorama faces from the asset
 *    index fetched at build time)
 *  - TextureManager loading through that resource manager
 *  - FontManager reload listener (reads font/default.json, loads the
 *    bitmap glyph providers) -> Font, width/draw checks
 *  - panorama faces loaded as textures; renderPanorama draws the
 *    rotating cube through vanilla BufferBuilder (CubeMap.render
 *    itself needs a Minecraft instance for the window, so the cube
 *    geometry here is ours, the textures and vertex path vanilla)
 *  - GameConfig/User construction, then a guarded Minecraft.<init>
 *    probe on its own thread with a timeout: wherever the real
 *    constructor stops (sound/OpenAL, reload futures, ...) is named
 *    in the log instead of hanging the frame loop.
 * renderText() then draws the button labels, splash and version
 * strings with the real Font over the Step 6 title layout.
 */
public final class Step7Sections {
    private Step7Sections() {}

    private interface Section { String run() throws Exception; }

    private static SimpleReloadableResourceManager resources;
    private static VanillaPackResources vanillaPack;
    private static TextureManager textures;
    private static Font font;
    private static String splash = "";
    private static final int[] panoramaTex = new int[6];
    private static boolean panoramaReady;
    private static Minecraft minecraft;
    private static VanillaSections.Progress progress;
    private static String lastScreenName = "";
    private static boolean screenTextureManagerRegistered;
    private static Object panoramaPatchedScreen;
    private static boolean panoramaPatchOk;
    private static boolean titleProbeLogged;
    private static String cubeFfDiag = "none";
    private static String cubePixel = "none";
    private static String screenPixel = "none";
    // Round 23: TitleScreen.render's two full-screen
    // fill calls paint over the proven cube drawn
    // before screen.render (XR round 22 pixel probe:
    // pxCube=100,4,0,255 cube drew, pxScreen=0,0,0,255
    // after screen). Round 10 fake title had no gradient.
    // RewriteVisitor redirects those calls here; counter
    // proves suppression engaged (desktop assert + XR log).
    private static int titleGradientSuppressed;
    public static int titleGradientSuppressed() {
        return titleGradientSuppressed;
    }
    public static void suppressTitleGradient(
            com.mojang.blaze3d.vertex.PoseStack pose,
            int x1, int y1, int x2, int y2, int color) {
        titleGradientSuppressed++;
    }
    public static void suppressTitleGradient(
            com.mojang.blaze3d.vertex.PoseStack pose,
            int x1, int y1, int x2, int y2, int c1, int c2) {
        titleGradientSuppressed++;
    }
    public static void suppressTitleGradient(Object screen,
            com.mojang.blaze3d.vertex.PoseStack pose,
            int x1, int y1, int x2, int y2, int c1, int c2) {
        titleGradientSuppressed++;
    }
    public static void suppressTitleGradient(Object screen,
            com.mojang.blaze3d.vertex.PoseStack pose,
            int x1, int y1, int x2, int y2, int color) {
        titleGradientSuppressed++;
    }
    private static long lastScreenTickMs;
    // Round 21 Create World flow.
    private static String heavyRestoreState = "not-started";
    private static java.util.concurrent.CompletableFuture
            heavyRestoreFuture;
    private static final java.util.Queue<Runnable> heavyApplyQueue =
            new java.util.concurrent.ConcurrentLinkedQueue<Runnable>();
    private static long heavyRestoreStartMs;
    public static String heavyRestoreState() {
        return heavyRestoreState;
    }
    // Round 37: heavy listeners were unwrapped (invisible in
    // logs), prepare pool was 2 threads (async chains starve),
    // apply pumped 1 task/frame at ~10 FPS. Track progress.
    private static final java.util.concurrent.atomic.AtomicInteger
            heavyPrepareCount =
            new java.util.concurrent.atomic.AtomicInteger();
    private static final java.util.Set<String> heavyPrepareDone =
            java.util.Collections.synchronizedSet(
                    new java.util.HashSet<String>());
    private static final java.util.concurrent.atomic.AtomicInteger
            heavyApplyDone =
            new java.util.concurrent.atomic.AtomicInteger();
    private static int heavyListenerTotal;
    private static final java.util.Map<String,
            CompletableFuture<?>> heavyFutures =
            java.util.Collections.synchronizedMap(
                    new java.util.LinkedHashMap<String,
                            CompletableFuture<?>>());
    public static String heavyProgress() {
        return "heavyPrepare=" + heavyPrepareCount.get()
                + "/" + heavyListenerTotal
                + " " + heavyPrepareDone
                + " heavyApplyDone=" + heavyApplyDone.get()
                + " heavyApplyQueue=" + heavyApplyQueue.size()
                + " heavyFutureDone="
                + (heavyRestoreFuture != null
                        && heavyRestoreFuture.isDone())
                + " heavyIncomplete=" + heavyIncomplete();
    }
    // Round 34: Proceed/Create/Play froze XR — integrated
    // server start (makeServerStem -> prepareLevel) ran
    // synchronously inside drainInjected on the render
    // thread, so no frame, no COPY LOGS. Worlds still saved
    // (SelectWorld list proved level.dat written). Dispatch
    // world-start taps on a daemon thread; render loop draws
    // a loading screen + watchdog stage logs meanwhile.
    private static volatile boolean modelReloadDone;
    private static final class GatedApply implements Runnable {
        final Runnable body;
        GatedApply(Runnable b) { body = b; }
        public void run() { body.run(); }
    }
    // Round 62: TextureManager apply resets every byPath
    // texture (PreloadedTexture panorama/widgets/logo
    // re-decode + re-upload). Round 61 XR: those tasks kept
    // landing after dispatch, queue=8 at ProgressScreen
    // memUsedMB=1490, queue=6 at LevelLoadingScreen 1532MB,
    // level/player null, main stalled in heavy-apply so the
    // square/percentage never presented. Tag them; pump
    // defers them once world load dispatched until
    // level+player exist. Proven GUI textures stay put.
    private static final class DeferredTextureApply
            implements Runnable {
        final Runnable body;
        DeferredTextureApply(Runnable b) { body = b; }
        public void run() { body.run(); }
    }
    private static final java.util.concurrent.atomic.AtomicInteger
            deferredTextureApplies =
            new java.util.concurrent.atomic.AtomicInteger();
    private static volatile boolean levelReadyCached;
    private static boolean levelReady() {
        if (levelReadyCached) return true;
        try {
            Object level = minecraft.getClass()
                    .getField("level").get(minecraft);
            Object player = minecraft.getClass()
                    .getField("player").get(minecraft);
            if (level != null && player != null) {
                levelReadyCached = true;
                plog("round62 level ready, deferred texture"
                        + " applies released queue="
                        + heavyApplyQueue.size()
                        + " deferred="
                        + deferredTextureApplies.get()
                        + " memUsedMB=" + memUsedMb() + "\n");
                return true;
            }
        } catch (Throwable ignored) {}
        return false;
    }
    // Round 65: vanilla Minecraft.tick() ticks
    // pendingConnection; Connection.tick() flushes the
    // outgoing queue. doLoadLevel sends handshake+login
    // right after async connectToLocalServer, channel not
    // open yet, so both queue. Our render loop never called
    // minecraft.tick()/connection.tick(), so login never
    // left the client (round64: 100%, server ticking,
    // Netty Local Client idle, level/player null).
    private static String lastJoinState = "";
    private static long lastJoinLogMs;
    private static Object fieldVal(Object o, String name) {
        try {
            java.lang.reflect.Field f =
                o.getClass().getDeclaredField(name);
            f.setAccessible(true);
            return f.get(o);
        } catch (Throwable t) { return null; }
    }
    private static void setField(Object o, String name,
            Object v) {
        try {
            java.lang.reflect.Field f =
                o.getClass().getDeclaredField(name);
            f.setAccessible(true);
            f.set(o, v);
        } catch (Throwable ignored) {}
    }
    private static void tickPendingConnection() {
        if (minecraft == null) return;
        try {
            Object conn = fieldVal(minecraft,
                "pendingConnection");
            if (conn == null) return;
            Object listener = fieldVal(conn,
                "packetListener");
            Object queue = fieldVal(conn, "queue");
            Object channel = fieldVal(conn, "channel");
            String state = "listener=" + (listener == null
                    ? "null"
                    : listener.getClass().getSimpleName())
                + " queue=" + (queue instanceof
                    java.util.Collection
                    ? ((java.util.Collection) queue).size()
                    : -1)
                + " sent=" + fieldVal(conn, "sentPackets")
                + " recv=" + fieldVal(conn,
                    "receivedPackets")
                + " channel=" + (channel == null ? "null"
                    : channel.getClass().getSimpleName())
                + " " + levelPlayerState()
                + " pendingTasks="
                + minecraft.getPendingTasksCount()
                + " opts=rd" + minecraft.options.renderDistance
                + "/mip" + minecraft.options.mipmapLevels
                + "/fov" + (int) minecraft.options.fov
                + "/" + minecraft.options.graphicsMode
                    + " screen=" + screenName();
            long now = System.currentTimeMillis();
            if (!state.equals(lastJoinState)
                    || now - lastJoinLogMs >= 5000L) {
                lastJoinState = state;
                lastJoinLogMs = now;
                plog("round65 join " + state + "\n");
            }
            conn.getClass().getMethod("tick").invoke(conn);
        } catch (Throwable t) {
            plog("FAIL round65 connection tick\n"
                + VanillaSections.trace(t));
        }
    }
    // Round 66: player is IN WORLD (round 65 join proved:
    // ReceivingLevelScreen -> screen none, level=ClientLevel
    // player=LocalPlayer) but render loop only drew screens,
    // so gray clear. Vanilla runTick: timer advance ->
    // minecraft.tick() per 50ms -> clear/bind main target ->
    // gameRenderer.render(partial, nanos, true), which
    // itself draws renderLevel + Gui HUD + overlay + screen.
    // Slice: tick at 20tps (cap 3/frame, drop backlog so a
    // slow frame can't spiral), render gameRenderer straight
    // to the default FBO Main already bound (skip
    // mainRenderTarget blit shader risk; renderLevel does
    // not rebind targets). Guarded: a throwing tick/render
    // logs and the loop (COPY LOGS) stays alive.
    private static long inWorldTickAccumMs;
    private static long inWorldLastFrameMs;
    private static long inWorldFrames;
    private static long inWorldTicks;
    private static long inWorldDiagMs;
    private static long inWorldDiagFrames;
    private static boolean inWorldFirstFrameLogged;
    private static boolean round72Lifted;
    private static boolean round74ProjLogged;
    private static long round76Kicked;
    private static int round76LastKick;
    private static boolean round80RdRaised;
    private static long lastInWorldFailLogMs;
    private static boolean inWorld() {
        return minecraft != null && minecraft.level != null
                && minecraft.player != null;
    }
    // Round 77: Bedrock-simple phone touch controls.
    // UIKit callbacks only QUEUE events (round 11 lesson);
    // drainTouchControls() runs on render thread before tick.
    // Movement/jump/sneak = vanilla KeyMappings (KeyboardInput
    // reads them); break/use = keyAttack/keyUse down+clickCount
    // (Minecraft.handleKeybinds start/continue attack/use);
    // camera = direct player rot; inventory/pause/chat =
    // vanilla screens. Overlay drawn after HUD, translucent.
    private static final java.util.ArrayDeque<double[]>
            touchQueue = new java.util.ArrayDeque<double[]>();
    private static final java.util.Map<Integer, Integer>
            touchRoles = new java.util.HashMap<Integer, Integer>();
    private static final java.util.Map<Integer, double[]>
            touchLast = new java.util.HashMap<Integer, double[]>();
    private static float joyX, joyY;
    private static long touchEvents;
    private static String touchLastAction = "none";
    private static boolean touchLogged;
    // roles: 0 camera 1 joystick 2 jump 3 sneak 4 break 5 use 6 tap
    public static boolean touchControlsActive() {
        return inWorld() && minecraft.screen == null;
    }
    public static void queueTouch(int id, int action,
            double vx, double vy) {
        synchronized (touchQueue) {
            touchQueue.add(new double[]{id, action, vx, vy});
        }
    }
    public static boolean keyboardWanted() {
        if (minecraft == null || minecraft.screen == null)
            return false;
        try {
            for (Object child : minecraft.screen.children()) {
                if (child instanceof net.minecraft.client.gui
                        .components.EditBox
                        && ((net.minecraft.client.gui.components
                        .EditBox) child).canConsumeInput())
                    return true;
            }
        } catch (Throwable ignored) {}
        return false;
    }
    private static boolean roleHeld(int role) {
        return touchRoles.containsValue(role);
    }
    private static void clickKey(
            net.minecraft.client.KeyMapping km) {
        try {
            km.setDown(true);
            java.lang.reflect.Field f = km.getClass()
                    .getDeclaredField("clickCount");
            f.setAccessible(true);
            f.setInt(km, f.getInt(km) + 1);
        } catch (Throwable t) {
            inWorldFail("round77 clickKey", t);
        }
    }
    private static void applyTouchKeys() {
        if (minecraft == null) return;
        net.minecraft.client.Options o = minecraft.options;
        boolean joy = roleHeld(1);
        o.keyUp.setDown(joy && joyY < -0.35f);
        o.keyDown.setDown(joy && joyY > 0.35f);
        o.keyLeft.setDown(joy && joyX < -0.35f);
        o.keyRight.setDown(joy && joyX > 0.35f);
        o.keySprint.setDown(joy && joyY < -0.85f
                && Math.sqrt(joyX * joyX + joyY * joyY) > 0.92);
        o.keyJump.setDown(roleHeld(2));
        o.keyShift.setDown(roleHeld(3));
        if (!roleHeld(4)) o.keyAttack.setDown(false);
        if (!roleHeld(5)) o.keyUse.setDown(false);
    }
    private static void releaseTouchKeys() {
        touchRoles.clear();
        touchLast.clear();
        joyX = 0; joyY = 0;
        if (minecraft == null) return;
        net.minecraft.client.Options o = minecraft.options;
        o.keyUp.setDown(false); o.keyDown.setDown(false);
        o.keyLeft.setDown(false); o.keyRight.setDown(false);
        o.keySprint.setDown(false); o.keyJump.setDown(false);
        o.keyShift.setDown(false); o.keyAttack.setDown(false);
        o.keyUse.setDown(false);
    }
    private static boolean inRect(double x, double y,
            double x1, double y1, double x2, double y2) {
        return x >= x1 && x <= x2 && y >= y1 && y <= y2;
    }
    private static boolean inCircle(double x, double y,
            double cx, double cy, double r) {
        double dx = x - cx, dy = y - cy;
        return dx * dx + dy * dy <= r * r;
    }
    private static void drainTouchControls() {
        while (true) {
            double[] e;
            synchronized (touchQueue) { e = touchQueue.poll(); }
            if (e == null) break;
            touchEvents++;
            if (!touchLogged) {
                touchLogged = true;
                plog("round77 touch controls active\n");
            }
            try {
                int id = (int) e[0], action = (int) e[1];
                double scale = minecraft.getWindow()
                        .getGuiScale();
                if (scale <= 0) scale = 1;
                double gx = e[2] / scale, gy = e[3] / scale;
                int guiW = minecraft.getWindow()
                        .getGuiScaledWidth();
                int guiH = minecraft.getWindow()
                        .getGuiScaledHeight();
                if (action == 0) { // down
                    int role = 0;
                    if (!touchControlsActive()) {
                        role = 6;
                    } else if (inRect(gx, gy, guiW - 40, 6,
                            guiW - 6, 32)) {
                        role = 6; touchLastAction = "pause";
                        releaseTouchKeys();
                        minecraft.setScreen(
                            new net.minecraft.client.gui
                            .screens.PauseScreen(true));
                    } else if (inRect(gx, gy, guiW - 86, 6,
                            guiW - 44, 32)) {
                        role = 6; touchLastAction = "inventory";
                        releaseTouchKeys();
                        minecraft.setScreen(
                            new net.minecraft.client.gui
                            .screens.inventory.InventoryScreen(
                            minecraft.player));
                    } else if (inRect(gx, gy, guiW - 140, 6,
                            guiW - 90, 32)) {
                        role = 6; touchLastAction = "chat";
                        releaseTouchKeys();
                        minecraft.setScreen(
                            new net.minecraft.client.gui
                            .screens.ChatScreen(""));
                    } else if (inRect(gx, gy, guiW - 190, 6,
                            guiW - 144, 32)) {
                        role = 6; touchLastAction = "command";
                        releaseTouchKeys();
                        minecraft.setScreen(
                            new net.minecraft.client.gui
                            .screens.ChatScreen("/"));
                    } else if (gy >= guiH - 24
                            && gx >= guiW / 2 - 91
                            && gx < guiW / 2 + 91) {
                        role = 6;
                        int slot = (int) ((gx
                                - (guiW / 2 - 91)) / 20.2);
                        if (slot < 0) slot = 0;
                        if (slot > 8) slot = 8;
                        minecraft.player.inventory.selected
                                = slot;
                        touchLastAction = "hotbar" + slot;
                    } else if (inCircle(gx, gy, guiW - 52,
                            guiH - 62, 27)) {
                        role = 2; touchLastAction = "jump";
                    } else if (inCircle(gx, gy, guiW - 116,
                            guiH - 44, 23)) {
                        role = 3; touchLastAction = "sneak";
                    } else if (inCircle(gx, gy, guiW - 58,
                            guiH - 128, 27)) {
                        role = 4; touchLastAction = "break";
                        clickKey(minecraft.options.keyAttack);
                    } else if (inCircle(gx, gy, guiW - 126,
                            guiH - 112, 25)) {
                        role = 5; touchLastAction = "use";
                        clickKey(minecraft.options.keyUse);
                    } else if (gx < guiW * 0.38
                            && gy > guiH * 0.34) {
                        role = 1; touchLastAction = "joystick";
                        joyX = (float) ((gx - 64) / 42.0);
                        joyY = (float) ((gy
                                - (guiH - 64)) / 42.0);
                        float m = (float) Math.sqrt(
                                joyX * joyX + joyY * joyY);
                        if (m > 1f) { joyX /= m; joyY /= m; }
                    } else {
                        role = 0; touchLastAction = "camera";
                    }
                    touchRoles.put(id, role);
                    touchLast.put(id, new double[]{gx, gy});
                } else if (action == 1) { // move
                    Integer role = touchRoles.get(id);
                    double[] last = touchLast.get(id);
                    if (role != null && last != null) {
                        if (role == 0
                                && minecraft.player != null) {
                            minecraft.player.yRot +=
                                    (float) ((gx - last[0])
                                            * 0.55);
                            minecraft.player.xRot +=
                                    (float) ((gy - last[1])
                                            * 0.45);
                            if (minecraft.player.xRot > 90f)
                                minecraft.player.xRot = 90f;
                            if (minecraft.player.xRot < -90f)
                                minecraft.player.xRot = -90f;
                        } else if (role == 1) {
                            joyX = (float) ((gx - 64) / 42.0);
                            joyY = (float) ((gy
                                    - (guiH - 64)) / 42.0);
                            float m = (float) Math.sqrt(
                                    joyX * joyX + joyY * joyY);
                            if (m > 1f) {
                                joyX /= m; joyY /= m;
                            }
                        }
                        touchLast.put(id,
                                new double[]{gx, gy});
                    }
                } else { // up / cancel
                    Integer role = touchRoles.remove(id);
                    touchLast.remove(id);
                    if (role != null && role == 1
                            && !roleHeld(1)) {
                        joyX = 0; joyY = 0;
                    }
                }
                applyTouchKeys();
            } catch (Throwable t) {
                inWorldFail("round77 touch", t);
            }
        }
        if (minecraft != null && minecraft.screen != null
                && !touchRoles.isEmpty()
                && !roleHeld(6)) {
            // Screen opened: no stuck movement keys.
            boolean onlyTap = true;
            for (Integer r : touchRoles.values())
                if (r != 6) onlyTap = false;
            if (!onlyTap) releaseTouchKeys();
        }
    }
    private static void touchCircle(PoseStack pose,
            int cx, int cy, int r, int color) {
        for (int y = -r; y <= r; y += 4) {
            int w = (int) Math.sqrt(Math.max(0,
                    r * r - y * y));
            net.minecraft.client.gui.GuiComponent.fill(
                    pose, cx - w, cy + y, cx + w,
                    cy + y + 4, color);
        }
    }
    private static void touchLabel(PoseStack pose,
            String s, int cx, int cy) {
        int w = minecraft.font.width(s);
        minecraft.font.drawShadow(pose, s, cx - w / 2f,
                cy - 4f, 0xFFFFFF);
    }
    private static long overlayDraws;
    private static String overlayDiag = "none";
    private static void drawTouchOverlay() {
        if (!touchControlsActive()) return;
        try {
            // Round 79: Brandon round78: keyboard/commands
            // work (invisible CMD hit-test fires), overlay
            // NOT there, gray box top-right. Cause: overlay
            // drew AFTER blitToScreen, to the default FBO.
            // FF-shim draws to default get the portrait-
            // fallback display-rotation matrix premultiplied
            // (GL11.rotatedDefault), so controls rotated/
            // clipped offscreen; HUD survives because it
            // draws into the main target and blits. Fix:
            // caller now draws overlay INSIDE main target
            // before unbind/blit, same proven path as HUD/
            // chat screen. Explicit direct-GL state reset
            // bypassing GlStateManager cache (round 22
            // lesson: cached disables no-op while real GL
            // depth/scissor/blend differs), full viewport.
            GL11.glViewport(0, 0,
                    minecraft.getWindow().getWidth(),
                    minecraft.getWindow().getHeight());
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
            GL11.glColorMask(true, true, true, true);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA,
                    GL11.GL_ONE_MINUS_SRC_ALPHA);
            applyGuiOrtho();
            int guiW = minecraft.getWindow()
                    .getGuiScaledWidth();
            int guiH = minecraft.getWindow()
                    .getGuiScaledHeight();
            PoseStack pose = new PoseStack();
            int bg = 0x99000000, active = 0xCCFFFFFF;
            // top buttons: CMD CHAT INV pause
            String[] top = {"CMD", "CHAT", "INV", "II"};
            int[] tx = {guiW - 190, guiW - 140,
                    guiW - 86, guiW - 40};
            int[] tw = {46, 50, 42, 34};
            for (int i = 0; i < 4; i++) {
                net.minecraft.client.gui.GuiComponent.fill(
                        pose, tx[i], 6, tx[i] + tw[i], 32, bg);
                touchLabel(pose, top[i],
                        tx[i] + tw[i] / 2, 19);
            }
            // joystick
            touchCircle(pose, 64, guiH - 64, 42, bg);
            touchCircle(pose, 64 + (int) (joyX * 26),
                    guiH - 64 + (int) (joyY * 26), 18,
                    roleHeld(1) ? active : 0x77FFFFFF);
            // right buttons
            touchCircle(pose, guiW - 52, guiH - 62, 25,
                    roleHeld(2) ? active : bg);
            touchLabel(pose, "JUMP", guiW - 52, guiH - 62);
            touchCircle(pose, guiW - 116, guiH - 44, 21,
                    roleHeld(3) ? active : bg);
            touchLabel(pose, "SNEAK", guiW - 116, guiH - 44);
            touchCircle(pose, guiW - 58, guiH - 128, 25,
                    roleHeld(4) ? active : bg);
            touchLabel(pose, "BREAK", guiW - 58,
                    guiH - 128);
            touchCircle(pose, guiW - 126, guiH - 112, 23,
                    roleHeld(5) ? active : bg);
            touchLabel(pose, "USE", guiW - 126,
                    guiH - 112);
            RenderSystem.disableBlend();
            overlayDraws++;
            if (overlayDraws == 1 || overlayDraws % 300 == 0) {
                overlayDiag = "gui=" + guiW + "x" + guiH
                        + " win=" + minecraft.getWindow()
                                .getWidth() + "x"
                        + minecraft.getWindow().getHeight()
                        + " rot=" + GL11.displayRotation()
                        + " glErr=0x" + Integer.toHexString(
                                GL11.glGetError());
                plog("round79 overlay draws=" + overlayDraws
                        + " " + overlayDiag + "\n");
            }
        } catch (Throwable t) {
            inWorldFail("round77 overlay", t);
        }
    }
    private static void inWorldFail(String where, Throwable t) {
        long now = System.currentTimeMillis();
        if (now - lastInWorldFailLogMs >= 5000L) {
            lastInWorldFailLogMs = now;
            plog("FAIL round66 " + where + " frames="
                    + inWorldFrames + " ticks=" + inWorldTicks
                    + " screen=" + screenName() + "\n"
                    + VanillaSections.trace(t));
        }
    }
    private static float tickInWorld() {
        long now = System.currentTimeMillis();
        if (inWorldLastFrameMs == 0) inWorldLastFrameMs = now;
        inWorldTickAccumMs += now - inWorldLastFrameMs;
        inWorldLastFrameMs = now;
        int n = 0;
        while (inWorldTickAccumMs >= 50L && n < 3) {
            inWorldTickAccumMs -= 50L;
            n++;
            stage("inworld-tick");
            try {
                minecraft.tick();
                inWorldTicks++;
            } catch (Throwable t) {
                inWorldFail("minecraft.tick", t);
                break;
            }
        }
        if (inWorldTickAccumMs >= 50L)
            inWorldTickAccumMs = 49L; // drop backlog
        return inWorldTickAccumMs / 50.0f;
    }
    private static String pixelProbeAt(int fx, int fy) {
        try {
            int fbW = GLFW.getFramebufferWidth();
            int fbH = GLFW.getFramebufferHeight();
            java.nio.ByteBuffer buf =
                    java.nio.ByteBuffer.allocate(4);
            GL11.glReadPixels(Math.max(0, fbW * fx / 8),
                    Math.max(0, fbH * fy / 8), 1, 1,
                    GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buf);
            return (buf.get(0) & 0xFF) + "," + (buf.get(1) & 0xFF)
                    + "," + (buf.get(2) & 0xFF);
        } catch (Throwable t) {
            return "err";
        }
    }
    private static void renderInWorld(float partial) {
        stage("inworld-render");
        int errPre = GL11.glGetError();
        try {
            // Round 67: vanilla runTick binds main target,
            // gameRenderer draws level+HUD there, unbind +
            // blitToScreen presents. Round 66 rendered level
            // to default and HUD into main target (never
            // blitted): white sky, no HUD.
            RenderSystem.replayQueue();
            // Round 69: smartCull BFS stops at sections whose
            // compiled visibility is empty/uncompiled, so with
            // async compile lagging only the camera section
            // ever enters renderChunks (49 client chunks,
            // rendered=1, toCompile=0). Vanilla's own
            // smartCull=false path expands by frustum +
            // hasAllNeighbors only.
            if (minecraft.smartCull) {
                minecraft.smartCull = false;
                try { minecraft.levelRenderer.needsUpdate(); }
                catch (Throwable ignored) {}
                plog("round69 smartCull off\n");
            }
            // Round 70: round69 bfs=1, dirty=399, layered=1,
            // pC=000. setupRender BFS only queues dirty
            // sections it visits; visiting neighbors needs
            // viewArea origins around the player +
            // hasAllNeighbors + frustum. Player xChunk is
            // never written client-side (server tracking
            // field), so setupRender's reposition gate is
            // unreliable after teleport. Force the vanilla
            // state correct every frame: chunk coords,
            // viewArea reposition (no-op if origins already
            // right), sane fov. Then directly enqueue near
            // dirty sections for compile and inject near
            // sections into renderChunks so terrain draws
            // even if BFS still stops at 1.
            try {
                minecraft.player.xChunk = (int) Math.floor(
                        minecraft.player.getX() / 16.0);
                minecraft.player.yChunk = (int) Math.floor(
                        minecraft.player.getY() / 16.0);
                minecraft.player.zChunk = (int) Math.floor(
                        minecraft.player.getZ() / 16.0);
                if (minecraft.options.fov < 30.0
                        || minecraft.options.fov > 110.0) {
                    plog("round70 fov fix "
                            + minecraft.options.fov + "->70\n");
                    minecraft.options.fov = 70.0;
                }
                Object va70 = fieldVal(
                        minecraft.levelRenderer, "viewArea");
                if (va70 != null) {
                    va70.getClass().getMethod(
                            "repositionCamera",
                            double.class, double.class)
                        .invoke(va70, minecraft.player.getX(),
                                minecraft.player.getZ());
                }
            } catch (Throwable t) {
                inWorldFail("round70 reposition", t);
            }
            // Round 72: terrain compiles (layered 1->25,
            // chunks=25, bfs=90, vboDraws climbing) but
            // Brandon sees sky + gray sliver. Player pos is
            // y=4 every world (eye/feet air, onGround=false):
            // camera is underground/below the surface
            // sections that compiled, looking level/up
            // (rot 0/0 then -85/7) through uncompiled cave
            // sections at sky. One-time lift shortly after
            // join if well below the heightmap surface:
            // creative flight on, pitch to slight down-look,
            // re-dirty sections around the new position.
            try {
                if (!round72Lifted && inWorldFrames < 1800
                        && minecraft.level.getChunkSource()
                                .getLoadedChunksCount() > 0) {
                    int sx = (int) Math.floor(
                            minecraft.player.getX());
                    int sz = (int) Math.floor(
                            minecraft.player.getZ());
                    int surf = minecraft.level.getHeight(
                            net.minecraft.world.level.levelgen
                                    .Heightmap.Types
                                    .MOTION_BLOCKING, sx, sz);
                    // Round 73: heightmap reads surf=4 on XR
                    // (spawn y=4 every world, lift never
                    // fired). Bypass it: scan the actual
                    // block column top-down for first non-air.
                    int scanSurf = -1;
                    String scanBlock = "?";
                    if (minecraft.level.hasChunk(sx >> 4,
                            sz >> 4)) {
                        net.minecraft.core.BlockPos.MutableBlockPos
                                mp = new net.minecraft.core
                                .BlockPos.MutableBlockPos();
                        for (int y = 255; y > 0; y--) {
                            mp.set(sx, y, sz);
                            net.minecraft.world.level.block
                                    .state.BlockState bs =
                                    minecraft.level
                                            .getBlockState(mp);
                            if (!bs.isAir()) {
                                scanSurf = y;
                                scanBlock = "" + net.minecraft
                                        .core.Registry.BLOCK
                                        .getKey(bs.getBlock());
                                break;
                            }
                        }
                    }
                    if (scanSurf > 8 && minecraft.player.getY()
                            < scanSurf - 8) {
                        surf = scanSurf;
                        round72Lifted = true;
                        double ox = minecraft.player.getX();
                        double oy = minecraft.player.getY();
                        double oz = minecraft.player.getZ();
                        minecraft.player.setPosAndOldPos(
                                ox, surf + 1.0, oz);
                        minecraft.player.setDeltaMovement(
                                0, 0, 0);
                        if (minecraft.player.abilities
                                .mayfly) {
                            minecraft.player.abilities
                                    .flying = true;
                            minecraft.player
                                    .onUpdateAbilities();
                        }
                        if (minecraft.player.xRot < -30f
                                || minecraft.player.xRot > 60f)
                            minecraft.player.xRot = 20f;
                        for (int cx = -2; cx <= 2; cx++)
                            for (int cy = -1; cy <= 2; cy++)
                                for (int cz = -2; cz <= 2; cz++)
                                    minecraft.levelRenderer
                                        .setSectionDirty(
                                            sx / 16 + cx,
                                            surf / 16 + cy,
                                            sz / 16 + cz);
                        minecraft.levelRenderer.needsUpdate();
                        plog("round73 lift from=" + (int) ox
                                + "," + (int) oy + ","
                                + (int) oz + " scanSurf=" + surf
                                + " block=" + scanBlock
                                + " toY=" + (surf + 1)
                                + " xRot="
                                + (int) minecraft.player.xRot
                                + "\n");
                    } else if (scanSurf > 8
                            && inWorldFrames > 300) {
                        round72Lifted = true; // on surface
                    }
                }
            } catch (Throwable t) {
                inWorldFail("round72 lift", t);
            }
            // Round 74: only 2 giant blocks visible, chunks=1
            // bfs=1 despite layered=20. NaN projection also
            // poisons vanilla Frustum (built from the same
            // Matrix4f in renderLevel), so setupRender BFS
            // culls every neighbor section; GL guard alone
            // only fixed drawing. Sanitize every GameRenderer
            // input to getProjectionMatrix/getFov before
            // render, NaN-safe (NaN comparisons are false, so
            // round70 fov range check missed NaN). Log once.
            try {
                Object gr = minecraft.gameRenderer;
                float zoom = ((Float) fieldVal(gr, "zoom"))
                        .floatValue();
                float gfov = ((Float) fieldVal(gr, "fov"))
                        .floatValue();
                float gold = ((Float) fieldVal(gr, "oldFov"))
                        .floatValue();
                float grd = ((Float) fieldVal(gr,
                        "renderDistance")).floatValue();
                boolean bad = !(zoom > 0f) || zoom > 4f
                        || !(gfov >= 0.1f) || gfov > 1.5f
                        || !(gold >= 0.1f) || gold > 1.5f
                        || !(minecraft.options.fov >= 30.0)
                        || minecraft.options.fov > 110.0;
                if (!round74ProjLogged || bad) {
                    round74ProjLogged = true;
                    plog("round74 projFields zoom=" + zoom
                            + " fov=" + gfov + " oldFov=" + gold
                            + " renderDist=" + grd
                            + " optsFov="
                            + minecraft.options.fov
                            + " win=" + minecraft.getWindow()
                                    .getWidth() + "x"
                            + minecraft.getWindow()
                                    .getHeight()
                            + " bad=" + bad + "\n");
                }
                if (!(zoom > 0f) || zoom > 4f)
                    setField(gr, "zoom", 1.0f);
                if (!(gfov >= 0.1f) || gfov > 1.5f)
                    setField(gr, "fov", 1.0f);
                if (!(gold >= 0.1f) || gold > 1.5f)
                    setField(gr, "oldFov", 1.0f);
                if (!(minecraft.options.fov >= 30.0)
                        || minecraft.options.fov > 110.0)
                    minecraft.options.fov = 70.0;
            } catch (Throwable t) {
                inWorldFail("round74 proj sanitize", t);
            }
            // Round 80: Brandon round79: UI works, could
            // move, terrain after the bedrock would not
            // generate. Load forces renderDistance=2 for
            // memory, and IntegratedServer.tickServer sets
            // server viewDistance=max(2, rd-1)=2, viewArea
            // is 5x5 columns: walking reaches the loaded
            // edge in ~32 blocks and edge sections fail
            // hasAllNeighbors, so nothing ahead compiles.
            // Once joined and settled (load peak past),
            // raise rd to 4 through vanilla allChanged
            // (recreates viewArea); server then raises view
            // distance to 3 and streams a wider radius.
            try {
                if (!round80RdRaised && inWorldFrames > 300
                        && minecraft.options.renderDistance
                                < 4
                        && memUsedMb() < 1100L) {
                    round80RdRaised = true;
                    int oldRd = minecraft.options
                            .renderDistance;
                    minecraft.options.renderDistance = 4;
                    minecraft.levelRenderer.allChanged();
                    plog("round80 renderDistance " + oldRd
                            + "->4 memUsedMB=" + memUsedMb()
                            + "\n");
                }
            } catch (Throwable t) {
                inWorldFail("round80 rd raise", t);
            }
            // Round 76: Brandon: terrain places BLOCK BY
            // BLOCK as he looks at it. Cause: our near
            // compile enqueue ran only in the 5s diag, and
            // vanilla setupRender (rerun on every camera
            // rotation) REPLACES chunksToCompile and rebuilds
            // renderChunks from the frustum BFS, discarding
            // that enqueue; dirty sections then only compile
            // when the BFS/frustum reaches them, i.e. where
            // he looks, one section at a time (sync rebuild
            // for near/player-dirty). Fix: every frame,
            // directly start async rebuilds for ALL near
            // dirty sections regardless of look direction,
            // nearest first, capped per frame so fps holds.
            // Uploads drain in vanilla compileChunksUntil.
            try {
                Object va76 = fieldVal(
                        minecraft.levelRenderer, "viewArea");
                Object disp76 = fieldVal(
                        minecraft.levelRenderer,
                        "chunkRenderDispatcher");
                Object[] secs76 = va76 == null ? null
                        : (Object[]) fieldVal(va76, "chunks");
                round76LastKick = 0;
                if (secs76 != null && disp76 != null) {
                    final double px76 = minecraft.player.getX();
                    final double pz76 = minecraft.player.getZ();
                    java.util.List<net.minecraft.client
                            .renderer.chunk
                            .ChunkRenderDispatcher.RenderChunk>
                            dirty76 = new java.util.ArrayList<
                            net.minecraft.client.renderer.chunk
                            .ChunkRenderDispatcher.RenderChunk>();
                    for (Object sec : secs76) {
                        if (sec == null) continue;
                        net.minecraft.client.renderer.chunk
                                .ChunkRenderDispatcher.RenderChunk
                                rc = (net.minecraft.client
                                .renderer.chunk
                                .ChunkRenderDispatcher
                                .RenderChunk) sec;
                        if (!rc.isDirty()) continue;
                        net.minecraft.core.BlockPos o =
                                rc.getOrigin();
                        double dx = o.getX() + 8 - px76;
                        double dz = o.getZ() + 8 - pz76;
                        if (dx * dx + dz * dz >= 6400.0
                                || o.getY() > 96) continue;
                        try {
                            if (!rc.hasAllNeighbors()) continue;
                        } catch (Throwable ignored) {}
                        dirty76.add(rc);
                    }
                    java.util.Collections.sort(dirty76,
                            new java.util.Comparator<
                            net.minecraft.client.renderer.chunk
                            .ChunkRenderDispatcher
                            .RenderChunk>() {
                        public int compare(
                                net.minecraft.client.renderer
                                .chunk.ChunkRenderDispatcher
                                .RenderChunk a,
                                net.minecraft.client.renderer
                                .chunk.ChunkRenderDispatcher
                                .RenderChunk b) {
                            double da = Math.pow(
                                    a.getOrigin().getX() + 8
                                            - px76, 2)
                                    + Math.pow(a.getOrigin()
                                            .getZ() + 8 - pz76,
                                            2);
                            double db = Math.pow(
                                    b.getOrigin().getX() + 8
                                            - px76, 2)
                                    + Math.pow(b.getOrigin()
                                            .getZ() + 8 - pz76,
                                            2);
                            return Double.compare(da, db);
                        }
                    });
                    int budget = 8;
                    for (net.minecraft.client.renderer.chunk
                            .ChunkRenderDispatcher.RenderChunk rc
                            : dirty76) {
                        if (budget-- <= 0) break;
                        rc.rebuildChunkAsync(
                                (net.minecraft.client.renderer
                                .chunk.ChunkRenderDispatcher)
                                disp76);
                        rc.setNotDirty();
                        round76Kicked++;
                        round76LastKick++;
                    }
                }
            } catch (Throwable t) {
                inWorldFail("round76 compile kick", t);
            }
            RenderSystem.enableTexture();
            RenderSystem.enableCull();
            RenderSystem.enableDepthTest();
            com.mojang.blaze3d.pipeline.RenderTarget main =
                    minecraft.getMainRenderTarget();
            if (main != null) main.bindWrite(true);
            minecraft.gameRenderer.render(partial,
                    System.nanoTime(), true);
            int errRender = GL11.glGetError();
            // Round 79: touch overlay inside main target,
            // before blit (see drawTouchOverlay). After
            // blit it drew to default FBO and the FF
            // display-rotation matrix clipped it.
            drawTouchOverlay();
            if (main != null) {
                main.unbindWrite();
                main.blitToScreen(
                        minecraft.getWindow().getWidth(),
                        minecraft.getWindow().getHeight());
            }
            inWorldFrames++;
            if (inWorldFrames % 300 == 1) {
                plog("round67 present errPre=0x"
                        + Integer.toHexString(errPre)
                        + " errRender=0x"
                        + Integer.toHexString(errRender)
                        + " errBlit=0x" + Integer.toHexString(
                                GL11.glGetError())
                        + " pxCenter=" + pixelProbeAt(4, 4)
                        + " pxCorner=" + pixelProbeAt(1, 1)
                        + " pxHud=" + pixelProbeAt(4, 0)
                        + " pxGrid=" + pixelProbeAt(2, 6) + "|"
                        + pixelProbeAt(4, 6) + "|"
                        + pixelProbeAt(6, 6) + "|"
                        + pixelProbeAt(2, 4) + "|"
                        + pixelProbeAt(6, 4) + "|"
                        + pixelProbeAt(2, 2) + "|"
                        + pixelProbeAt(4, 2) + "|"
                        + pixelProbeAt(6, 2)
                        + " " + GL11.vboDiag() + "\n");
            }
            if (!inWorldFirstFrameLogged) {
                inWorldFirstFrameLogged = true;
                plog("round66 first inworld frame partial="
                        + partial + " pos="
                        + (int) minecraft.player.getX() + ","
                        + (int) minecraft.player.getY() + ","
                        + (int) minecraft.player.getZ()
                        + " memUsedMB=" + memUsedMb()
                        + " glErr=0x" + Integer.toHexString(
                                GL11.glGetError()) + "\n");
            }
        } catch (Throwable t) {
            inWorldFail("gameRenderer.render", t);
        }
        stage("inworld-render-done");
        long now = System.currentTimeMillis();
        if (now - inWorldDiagMs >= 5000L) {
            long dt = Math.max(1L, now - inWorldDiagMs);
            long fps = inWorldDiagMs == 0 ? 0
                    : (inWorldFrames - inWorldDiagFrames)
                            * 1000L / dt;
            inWorldDiagMs = now;
            inWorldDiagFrames = inWorldFrames;
            int chunks = -1;
            try {
                java.lang.reflect.Method m = minecraft
                        .levelRenderer.getClass()
                        .getDeclaredMethod(
                                "countRenderedChunks");
                m.setAccessible(true);
                chunks = (Integer) m.invoke(
                        minecraft.levelRenderer);
            } catch (Throwable ignored) {}
            int toCompile = -1;
            try {
                Object s = fieldVal(minecraft.levelRenderer,
                        "chunksToCompile");
                if (s instanceof java.util.Collection)
                    toCompile = ((java.util.Collection) s)
                            .size();
            } catch (Throwable ignored) {}
            String atlas = "?";
            try {
                AbstractTexture at = minecraft
                        .getTextureManager().getTexture(
                                new ResourceLocation("minecraft",
                                        "textures/atlas"
                                                + "/blocks.png"));
                atlas = at == null ? "null" : "" + at.getId();
            } catch (Throwable ignored) {}
            String mainInfo = "?";
            try {
                com.mojang.blaze3d.pipeline.RenderTarget mt =
                        minecraft.getMainRenderTarget();
                mainInfo = mt.width + "x" + mt.height
                        + " tex=" + mt.getColorTextureId()
                        + " fbo=" + mt.frameBufferId;
            } catch (Throwable ignored) {}
            String eye = "?";
            try {
                net.minecraft.core.BlockPos bp =
                        minecraft.player.blockPosition();
                eye = net.minecraft.core.Registry.BLOCK.getKey(minecraft.level.getBlockState(bp.above())
                        .getBlock())
                        + " feet=" + net.minecraft.core.Registry
                        .BLOCK.getKey(minecraft.level
                        .getBlockState(bp).getBlock())
                        + " onGround="
                        + minecraft.player.isOnGround()
                        + " clientChunks=" + minecraft.level
                        .getChunkSource().getLoadedChunksCount();
            } catch (Throwable t) { eye = "err:" + t; }
            String sections = "";
            try {
                Object va = fieldVal(minecraft.levelRenderer,
                        "viewArea");
                Object[] secs = (Object[]) fieldVal(va,
                        "chunks");
                int dirty = 0, layered = 0, empty = 0;
                int[] layeredY = new int[16];
                int nearDirty = 0;
                int near = 0, nearNeighbors = 0;
                int minOx = Integer.MAX_VALUE;
                int maxOx = Integer.MIN_VALUE;
                int minOz = Integer.MAX_VALUE;
                int maxOz = Integer.MIN_VALUE;
                double px = minecraft.player.getX();
                double py = minecraft.player.getY();
                double pz = minecraft.player.getZ();
                java.util.List<Object> nearSecs =
                        new java.util.ArrayList<Object>();
                for (Object sec : secs) {
                    if (sec == null) continue;
                    net.minecraft.client.renderer.chunk
                        .ChunkRenderDispatcher.RenderChunk rc =
                        (net.minecraft.client.renderer.chunk
                        .ChunkRenderDispatcher.RenderChunk) sec;
                    if (rc.isDirty()) dirty++;
                    net.minecraft.core.BlockPos o =
                            rc.getOrigin();
                    if (rc.getCompiledChunk()
                            .hasNoRenderableLayers()) empty++;
                    else {
                        layered++;
                        int sy = o.getY() / 16;
                        if (sy >= 0 && sy < 16) layeredY[sy]++;
                    }
                    minOx = Math.min(minOx, o.getX());
                    maxOx = Math.max(maxOx, o.getX());
                    minOz = Math.min(minOz, o.getZ());
                    maxOz = Math.max(maxOz, o.getZ());
                    double dx = o.getX() + 8 - px;
                    double dz = o.getZ() + 8 - pz;
                    // Round 73: 3D radius from y=4 never
                    // enqueued the surface Y=64 section;
                    // solid underground sections compile
                    // empty (no exposed faces), so layered
                    // was Y=0 only. Horizontal radius, all
                    // Y up to 96, so surface compiles.
                    if (dx * dx + dz * dz < 4096.0
                            && o.getY() <= 96) {
                        near++;
                        nearSecs.add(rc);
                        try {
                            if (rc.hasAllNeighbors())
                                nearNeighbors++;
                        } catch (Throwable ignored) {}
                        if (rc.isDirty()) nearDirty++;
                    }
                }
                Object rcList = fieldVal(
                        minecraft.levelRenderer,
                        "renderChunks");
                int bfs = rcList instanceof java.util.Collection
                        ? ((java.util.Collection) rcList).size()
                        : -1;
                // Round 70: direct compile enqueue + draw
                // list injection for near sections. Vanilla
                // compileChunksUntil drains chunksToCompile
                // every renderLevel regardless of BFS;
                // renderChunkLayer draws renderChunks.
                int enqueued = 0, injected = 0;
                try {
                    Object toComp = fieldVal(
                            minecraft.levelRenderer,
                            "chunksToCompile");
                    if (toComp instanceof java.util.Set) {
                        for (Object rc : nearSecs) {
                            if (((net.minecraft.client
                                    .renderer.chunk
                                    .ChunkRenderDispatcher
                                    .RenderChunk) rc).isDirty()
                                    && ((java.util.Set) toComp)
                                            .add(rc))
                                enqueued++;
                        }
                    }
                } catch (Throwable ignored) {}
                try {
                    if (rcList instanceof java.util.List) {
                        java.util.List list =
                                (java.util.List) rcList;
                        java.util.Set<Object> present =
                                new java.util.HashSet<Object>();
                        for (Object info : list) {
                            present.add(fieldVal(info,
                                    "chunk"));
                        }
                        Class<?> infoCls = Class.forName(
                            "net.minecraft.client.renderer"
                            + ".LevelRenderer$RenderChunkInfo");
                        java.lang.reflect.Constructor<?> ctor =
                                infoCls.getDeclaredConstructor(
                            net.minecraft.client.renderer
                                    .LevelRenderer.class,
                            net.minecraft.client.renderer.chunk
                                    .ChunkRenderDispatcher
                                    .RenderChunk.class,
                            net.minecraft.core.Direction.class,
                            int.class);
                        ctor.setAccessible(true);
                        for (Object rc : nearSecs) {
                            if (!present.contains(rc)) {
                                list.add(ctor.newInstance(
                                        minecraft.levelRenderer,
                                        rc, null, 0));
                                injected++;
                            }
                        }
                    }
                } catch (Throwable t) {
                    sections = "injectErr:" + t + " ";
                }
                // No forced needsUpdate: it would clear the
                // injected renderChunks next setupRender.
                StringBuilder ly = new StringBuilder();
                for (int i = 0; i < 16; i++)
                    if (layeredY[i] > 0)
                        ly.append(i * 16).append(':')
                                .append(layeredY[i])
                                .append(',');
                String camInfo = "?";
                try {
                    net.minecraft.client.Camera cam =
                            minecraft.gameRenderer
                                    .getMainCamera();
                    net.minecraft.world.phys.Vec3 cp =
                            cam.getPosition();
                    int surf = minecraft.level.getHeight(
                            net.minecraft.world.level.levelgen
                                    .Heightmap.Types
                                    .MOTION_BLOCKING,
                            (int) Math.floor(px),
                            (int) Math.floor(pz));
                    camInfo = "cam=" + String.format(
                                    "%.2f,%.2f,%.2f",
                                    cp.x, cp.y, cp.z)
                            + " eyeH=" + String.format("%.2f",
                                    minecraft.player
                                            .getEyeHeight())
                            + " feetY=" + String.format("%.2f",
                                    minecraft.player.getY())
                            + " camRot=" + (int) cam.getXRot()
                            + "/" + (int) cam.getYRot()
                            + " surf=" + surf
                            + " layeredY=" + ly;
                } catch (Throwable t) {
                    camInfo = "camErr:" + t;
                }
                sections += camInfo
                        + " secs=" + secs.length
                        + " dirty=" + dirty
                        + " layered=" + layered
                        + " empty=" + empty
                        + " bfs=" + bfs
                        + " near=" + near
                        + " nearDirty=" + nearDirty
                        + " nearNeighbors=" + nearNeighbors
                        + " enqueued=" + enqueued
                        + " injected=" + injected
                        + " originsX=" + minOx + ".." + maxOx
                        + " originsZ=" + minOz + ".." + maxOz
                        + " fov=" + minecraft.options.fov
                        + " stats=" + minecraft.levelRenderer
                                .getChunkStatistics()
                        + " rot=" + (int) minecraft.player
                                .xRot + "/"
                        + (int) minecraft.player.yRot
                        + " velY=" + String.format("%.2f",
                                minecraft.player
                                .getDeltaMovement().y);
            } catch (Throwable t) {
                sections = "err:" + t;
            }
            // Round 80 diag: split terrain-streaming
            // walls. serverView + server player pos vs
            // client pos: if server pos lags client,
            // movement packets are not landing; if server
            // pos tracks but clientChunks stays 49 and
            // origins do not shift, chunk sending/cache
            // is the wall; if chunks grow but layered
            // does not, compile kick is the wall.
            String serverInfo = "server=?";
            try {
                Object srv = minecraft.getSingleplayerServer();
                if (srv != null) {
                    Object pl = srv.getClass()
                            .getMethod("getPlayerList")
                            .invoke(srv);
                    int vd = (Integer) pl.getClass()
                            .getMethod("getViewDistance")
                            .invoke(pl);
                    java.util.List players =
                            (java.util.List) pl.getClass()
                            .getMethod("getPlayers")
                            .invoke(pl);
                    String sp = "none";
                    if (!players.isEmpty()) {
                        Object p0 = players.get(0);
                        sp = (int) ((Double) p0.getClass()
                                .getMethod("getX")
                                .invoke(p0)).doubleValue()
                            + "," + (int) ((Double) p0
                                .getClass().getMethod("getY")
                                .invoke(p0)).doubleValue()
                            + "," + (int) ((Double) p0
                                .getClass().getMethod("getZ")
                                .invoke(p0)).doubleValue();
                    }
                    Object conn80 = fieldVal(minecraft,
                            "pendingConnection");
                    serverInfo = "rd=" + minecraft.options
                            .renderDistance
                            + " serverView=" + vd
                            + " serverPos=" + sp
                            + " sent=" + (conn80 == null
                                ? "?" : fieldVal(conn80,
                                    "sentPackets"))
                            + " recv=" + (conn80 == null
                                ? "?" : fieldVal(conn80,
                                    "receivedPackets"));
                }
            } catch (Throwable t) {
                serverInfo = "serverErr:" + t;
            }
            plog("round80 inworld kicked=" + round76Kicked
                    + " lastKick=" + round76LastKick
                    + " frames=" + inWorldFrames
                    + " ticks=" + inWorldTicks + " fps~" + fps
                    + " pos=" + (int) minecraft.player.getX()
                    + "," + (int) minecraft.player.getY()
                    + "," + (int) minecraft.player.getZ()
                    + " chunks=" + chunks
                    + " toCompile=" + toCompile
                    + " atlasTex=" + atlas
                    + " main=" + mainInfo
                    + " vboDraws=" + GL11.vboDrawCount()
                    + " vboVerts=" + GL11.vboVertexCount()
                    + " draws=" + GL11.drawCallCount()
                    + " eye=" + eye
                    + " " + serverInfo
                    + " " + sections
                    + " projNaN=" + GL11.projNaNCount()
                    + " projSrc=" + GL11.projNaNDiag()
                    + " ctrl=camMove:ok,input:"
                    + (minecraft.player.input == null
                            ? "null" : "present")
                    + ",abilities:mayfly="
                    + minecraft.player.abilities.mayfly
                    + "/flying="
                    + minecraft.player.abilities.flying
                    + " entities=" + minecraft.level
                            .getEntityCount()
                    + " touchEv=" + touchEvents
                    + " touchLast=" + touchLastAction
                    + " overlayDraws=" + overlayDraws
                    + " overlay=" + overlayDiag
                    + " joy=" + String.format("%.2f,%.2f",
                            joyX, joyY)
                    + " screen=" + screenName()
                    + " memUsedMB=" + memUsedMb()
                    + " glErr=0x" + Integer.toHexString(
                            GL11.glGetError()) + "\n");
        }
    }
    private static long memUsedMb() {
        Runtime r = Runtime.getRuntime();
        return (r.totalMemory() - r.freeMemory())
                / (1024L * 1024L);
    }
    private static String heavyIncomplete() {
        StringBuilder sb = new StringBuilder("[");
        synchronized (heavyFutures) {
            for (java.util.Map.Entry<String,
                    CompletableFuture<?>> e
                    : heavyFutures.entrySet()) {
                if (!e.getValue().isDone())
                    sb.append(e.getKey()).append(',');
            }
        }
        return sb.append(']').toString();
    }
    private static volatile boolean fontRefreshed;
    private static volatile boolean worldLoadRunning;
    private static volatile boolean worldLoadDone;
    private static volatile Throwable worldLoadFailure;
    private static String worldLoadFrom;
    private static Screen worldLoadBeforeScreen;
    private static long worldLoadStartMs;
    private static long worldLoadWatchdogMs;
    public static boolean worldLoadRunning() {
        return worldLoadRunning;
    }
    public static String watchdogState() {
        return "started=" + watchdogStarted
                + " stage=" + renderStage
                + " heartbeatAgeMs="
                + (System.currentTimeMillis()
                        - renderHeartbeatMs);
    }
    // Round 36: XR Proceed flashed a bar then froze on the
    // ConfirmScreen, COPY LOGS dead = UIKit main thread blocked
    // inside a frame. Round 35 pumped heavy-restore apply tasks
    // on main WHILE the world-load thread ran createLevel
    // against the same resource/texture managers, and drained
    // up to 1000 client tasks unbounded per frame. Fix:
    // (1) serialize - heavy restore finishes (pumped on main,
    // as in menus) BEFORE the world-load thread starts;
    // (2) client-task pump is time-budgeted per frame;
    // (3) invisible watchdog thread: render heartbeat + stage
    // markers, and if main stalls >3s during/after world load
    // it appends a full thread dump to Documents/watchdog.txt
    // (own file, append mode - never contends with result.txt
    // whole-file rewrites). COPY LOGS appends its tail.
    // Brandon: vanilla loading only - no custom overlay/bar is
    // drawn; the vanilla screen/overlay renders as usual while
    // async dispatch + watchdog stay invisible.
    private static volatile long renderHeartbeatMs;
    private static volatile String renderStage = "boot";
    private static volatile boolean worldLoadThreadStarted;
    // Round 38: XR buttons dead after Singleplayer except COPY
    // LOGS. worldLoadRunning suppressed ALL input while the
    // heavy gate waited (ModelManager prepare >15s on XR), so
    // Create looked broken. Hold only the world-start tap's
    // events; other buttons dispatch normally while waiting,
    // and navigating away cancels the pending load.
    private static java.util.List<double[]> heldWorldStartEvents;
    private static double worldLoadPressGuiX;
    private static double worldLoadPressGuiY;
    private static volatile long worldLoadDoneMs;
    private static boolean watchdogStarted;
    private static long lastSlowTaskLogMs;

    private static void stage(String s) {
        renderStage = s;
        renderHeartbeatMs = System.currentTimeMillis();
    }

    private static java.io.File watchdogFile() {
        java.io.File docs = new java.io.File(
                System.getProperty("user.home"), "Documents");
        docs.mkdirs();
        return new java.io.File(docs, "watchdog.txt");
    }

    private static synchronized void watchdogAppend(String s) {
        try {
            java.io.FileWriter w = new java.io.FileWriter(
                    watchdogFile(), true);
            w.write(s);
            w.close();
        } catch (Throwable ignored) {}
    }

    private static void startWatchdog() {
        if (watchdogStarted) return;
        watchdogStarted = true;
        Thread t = new Thread(new Runnable() {
            public void run() {
                long lastDumpMs = 0;
                long lastBeatLogMs = 0;
                while (true) {
                    try { Thread.sleep(1000L); }
                    catch (InterruptedException e) { return; }
                    long now = System.currentTimeMillis();
                    boolean inWindow = worldLoadRunning
                            || levelReadyCached
                            || (worldLoadDoneMs > 0
                                    && now - worldLoadDoneMs
                                            < 120000L);
                    if (!inWindow) continue;
                    long stale = now - renderHeartbeatMs;
                    if (stale > 3000L
                            && now - lastDumpMs >= 10000L) {
                        lastDumpMs = now;
                        StringBuilder sb = new StringBuilder();
                        sb.append("watchdog STALL at ")
                          .append(now)
                          .append(" heartbeatStaleMs=")
                          .append(stale)
                          .append(" renderStage=")
                          .append(renderStage)
                          .append(" screen=")
                          .append(screenName())
                          .append(" heavy=")
                          .append(heavyRestoreState)
                          .append(" worldLoadRunning=")
                          .append(worldLoadRunning)
                          .append(" threadStarted=")
                          .append(worldLoadThreadStarted)
                          .append("\n");
                        try {
                            java.util.Map<Thread,
                                    StackTraceElement[]> all =
                                    Thread.getAllStackTraces();
                            for (java.util.Map.Entry<Thread,
                                    StackTraceElement[]> e
                                    : all.entrySet()) {
                                sb.append("thread ")
                                  .append(e.getKey().getName())
                                  .append(" state=")
                                  .append(e.getKey().getState())
                                  .append("\n");
                                StackTraceElement[] st =
                                        e.getValue();
                                int cap = Math.min(st.length, 40);
                                for (int i = 0; i < cap; i++)
                                    sb.append("  at ")
                                      .append(st[i])
                                      .append("\n");
                            }
                        } catch (Throwable th) {
                            sb.append("dump failed ")
                              .append(th).append("\n");
                        }
                        watchdogAppend(sb.toString());
                    } else if (stale <= 3000L
                            && now - lastBeatLogMs >= 5000L) {
                        lastBeatLogMs = now;
                        watchdogAppend("watchdog beat at " + now
                                + " stage=" + renderStage
                    + " screen=" + screenName()
                                + " heavy=" + heavyRestoreState
                                + " running=" + worldLoadRunning
                                + " threadStarted="
                                + worldLoadThreadStarted
                                + diag() + "\n");
                    }
                }
            }
        }, "bakecraft-watchdog");
        t.setDaemon(true);
        t.start();
    }

    /** Time-budgeted client task pump: never drain an
     *  unbounded queue on the UIKit main thread. A single
     *  blocking task still blocks (vanilla semantics), but
     *  the watchdog dump will name it via renderStage. */
    private static void pumpClientTasks(long budgetMs,
            String label) {
        long start = System.currentTimeMillis();
        int n = 0;
        while (System.currentTimeMillis() - start < budgetMs) {
            long t0 = System.currentTimeMillis();
            boolean did;
            try { did = minecraft.pollTask(); }
            catch (Throwable t) {
                if (progress != null) progress.line(
                        "FAIL client-task " + label + "\n"
                        + VanillaSections.trace(t));
                return;
            }
            if (!did) break;
            n++;
            long dt = System.currentTimeMillis() - t0;
            if (dt > 200L
                    && t0 - lastSlowTaskLogMs > 5000L) {
                lastSlowTaskLogMs = t0;
                if (progress != null) progress.line(
                        "world-load slow client-task label="
                        + label + " ms=" + dt
                    + " screen=" + screenName() + "\n");
            }
        }
        if (n > 0) stage(label + "-tasks-" + n);
    }

    /** Round 25: drawable changed (rotation to landscape);
     *  sync vanilla Window fb/gui + screen layout. */
    public static String syncWindowSize(int fbW, int fbH) {
        if (minecraft == null) return "no-minecraft fb=" + fbW + "x" + fbH;
        try {
            minecraft.resizeDisplay();
        } catch (Throwable t) {
            return "resizeDisplay failed " + t;
        }
        com.mojang.blaze3d.platform.Window win = minecraft.getWindow();
        return "fb=" + win.getWidth() + "x" + win.getHeight()
                + " gui=" + win.getGuiScaledWidth() + "x"
                + win.getGuiScaledHeight()
                + " scale=" + win.getGuiScale();
    }

    public static boolean minecraftReady() {
        return minecraft != null
                && (minecraft.screen != null || levelReadyCached)
                && (initDone || fallbackReady);
    }
    public static boolean initSettled() { return initDone || initFailed; }
    public static int keptListenerCount() { return keptCount; }
    public static int removedListenerCount() { return removedCount; }
    public static String initStage() { return initStage; }
    public static String screenName() {
        return minecraft == null || minecraft.screen == null ? "none"
                : minecraft.screen.getClass().getSimpleName();
    }

    public static boolean panoramaReady() { return panoramaReady; }
    public static boolean fontReady() { return font != null; }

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

    private static final Executor DIRECT = new Executor() {
        public void execute(Runnable r) { r.run(); }
    };

    /**
     * VanillaPackResources reads single resources from the classpath,
     * which works in the fat jar / RoboVM bundle. Its getResources
     * walk opens a zip FileSystem over the jar URL — desktop has
     * that, and since round 5 our java.nio.file jarfs does too.
     * FontManager reload lists font/*.json through that walk;
     * answering the listing directly for the font files we bake in
     * stays as a belt-and-braces shortcut.
     */
    private static final class BakePack extends VanillaPackResources {
        BakePack() { super("minecraft"); }
        @Override
        public java.util.Collection<ResourceLocation> getResources(
                PackType type, String namespace, String path, int maxDepth,
                Predicate<String> filter) {
            if ("font".equals(path)) {
                List<ResourceLocation> out = new ArrayList<ResourceLocation>();
                String[] fonts = {"default", "uniform", "alt", "illageralt"};
                for (String f : fonts) {
                    String p = "font/" + f + ".json";
                    if (filter.test(p) && hasResource(type,
                            new ResourceLocation(namespace, p))) {
                        out.add(new ResourceLocation(namespace, p));
                    }
                }
                return out;
            }
            return super.getResources(type, namespace, path, maxDepth, filter);
        }
    }

    public static void runAll(final VanillaSections.Progress p) {
        progress = p;
        section(p, "step7-resources", new Section() {
            public String run() throws Exception {
                vanillaPack = new BakePack();
                resources = new SimpleReloadableResourceManager(PackType.CLIENT_RESOURCES);
                resources.add(vanillaPack);
                String[] probe = {
                    "font/default.json", "textures/font/ascii.png",
                    "textures/gui/title/background/panorama_0.png",
                    "textures/gui/title/minecraft.png",
                    "lang/en_us.json", "texts/splashes.txt"
                };
                StringBuilder sb = new StringBuilder();
                for (String path : probe) {
                    ResourceLocation loc = new ResourceLocation("minecraft", path);
                    sb.append(path).append('=').append(resources.hasResource(loc)).append(' ');
                }
                java.util.Collection<ResourceLocation> fonts =
                        resources.listResources("font", new Predicate<String>() {
                            public boolean test(String s) { return s.endsWith(".json"); }
                        });
                Resource splashRes = resources.getResource(
                        new ResourceLocation("minecraft", "texts/splashes.txt"));
                List<String> lines = new ArrayList<String>();
                BufferedReader br = new BufferedReader(new InputStreamReader(
                        splashRes.getInputStream(), "UTF-8"));
                String line;
                while ((line = br.readLine()) != null) {
                    line = line.trim();
                    if (!line.isEmpty()) lines.add(line);
                }
                br.close();
                if (!lines.isEmpty()) {
                    splash = lines.get(new Random().nextInt(lines.size()));
                }
                return "step7 resources namespaces=" + resources.getNamespaces()
                        + " fontJsons=" + fonts.size() + " " + sb
                        + "splashes=" + lines.size() + " splash=\"" + splash + "\"";
            }
        });
        section(p, "step7-textures", new Section() {
            public String run() throws Exception {
                if (resources == null) {
                    throw new IllegalStateException(
                            "step7-resources failed earlier; no resource "
                            + "manager (see its FAIL above)");
                }
                textures = new TextureManager(resources);
                // RenderStateShard texture setup binds through this
                // manager (patched lambdas -> RenderShards), since
                // Minecraft.getInstance().getTextureManager() is null
                // until Minecraft.<init> completes.
                bakecraft.shim.RenderShards.registerTextureManager(textures);
                ResourceLocation logoLoc = new ResourceLocation(
                        "minecraft", "textures/gui/title/minecraft.png");
                net.minecraft.client.renderer.texture.SimpleTexture logo =
                        new net.minecraft.client.renderer.texture.SimpleTexture(logoLoc);
                logo.load(resources);
                textures.register(logoLoc, logo);
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < 6; i++) {
                    // Load directly: TextureManager.getTexture swallows
                    // load failures and returns null, hiding the cause.
                    ResourceLocation loc = new ResourceLocation(
                            "minecraft",
                            "textures/gui/title/background/panorama_" + i + ".png");
                    net.minecraft.client.renderer.texture.SimpleTexture face =
                            new net.minecraft.client.renderer.texture.SimpleTexture(loc);
                    face.load(resources);
                    textures.register(loc, face);
                    panoramaTex[i] = face.getId();
                    sb.append(panoramaTex[i]).append(',');
                }
                panoramaReady = panoramaTex[0] > 0;
                return "step7 textures logoId=" + logo.getId()
                        + " panoramaIds=" + sb + " ready=" + panoramaReady;
            }
        });
        section(p, "step7-font", new Section() {
            public String run() throws Exception {
                if (resources == null || textures == null) {
                    throw new IllegalStateException(
                            "step7-resources/textures failed earlier; "
                            + "see FAIL above");
                }
                FontManager fontManager = new FontManager(textures);
                resources.registerReloadListener(fontManager.getReloadListener());
                List<PackResources> packs = new ArrayList<PackResources>();
                packs.add(vanillaPack);
                CompletableFuture<net.minecraft.util.Unit> done = resources.reload(
                        DIRECT, DIRECT, packs,
                        CompletableFuture.completedFuture(
                                net.minecraft.util.Unit.INSTANCE));
                done.join();
                font = fontManager.createFont();
                return "step7 font lineHeight=" + font.lineHeight
                        + " width(Singleplayer)=" + font.width("Singleplayer")
                        + " width(Multiplayer)=" + font.width("Multiplayer")
                        + " width(Options)=" + font.width("Options")
                        + " width(Minecraft 1.16.5)=" + font.width("Minecraft 1.16.5");
            }
        });
        section(p, "step7-gameconfig", new Section() {
            public String run() {
                GameConfig config = buildConfig();
                return "step7 gameconfig user=" + config.user.user.getName()
                        + " gameDir=" + config.location.gameDirectory.getPath()
                        + " assetIndex=" + (config.location.getAssetIndex() != null)
                        + " version=" + config.game.launchVersion
                        + " demo=" + config.game.demo;
            }
        });
        section(p, "step7-rsa", new Section() {
            public String run() throws Exception {
                // Exactly what authlib does in
                // YggdrasilMinecraftSessionService.<init>: load the
                // bundled DER key through KeyFactory "RSA". On device
                // this needs BakeRsaProvider (runtime providers are
                // tree-shaken); failure here is the yggdrasil Error
                // that stopped Minecraft.<init> in round 5.
                java.io.InputStream in = com.mojang.authlib.yggdrasil
                        .YggdrasilMinecraftSessionService.class
                        .getResourceAsStream("/yggdrasil_session_pubkey.der");
                if (in == null) {
                    throw new IllegalStateException(
                            "yggdrasil_session_pubkey.der not on classpath");
                }
                java.io.ByteArrayOutputStream bos =
                        new java.io.ByteArrayOutputStream();
                byte[] buf = new byte[4096];
                int n;
                while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
                in.close();
                java.security.PublicKey key = java.security.KeyFactory
                        .getInstance("RSA")
                        .generatePublic(new java.security.spec
                                .X509EncodedKeySpec(bos.toByteArray()));
                java.security.interfaces.RSAPublicKey rsa =
                        (java.security.interfaces.RSAPublicKey) key;
                java.security.Signature sig = java.security.Signature
                        .getInstance("SHA1withRSA");
                sig.initVerify(key);
                sig.update("bakecraft".getBytes("UTF-8"));
                boolean bogus = sig.verify(new byte[
                        (rsa.getModulus().bitLength() + 7) / 8]);
                return "step7 rsa yggdrasil key bits="
                        + rsa.getModulus().bitLength()
                        + " exponent=" + rsa.getPublicExponent()
                        + " provider=" + java.security.KeyFactory
                                .getInstance("RSA").getProvider().getName()
                        + " bogusSigVerifies=" + bogus;
            }
        });
        section(p, "step7-minecraft-init", new Section() {
            public String run() throws Exception {
                // Constructor asserts the render thread (RenderTarget
                // at Minecraft.<init>:480) and initRenderThread is
                // one-shot, so the probe runs on this (render) thread
                // exactly like the real client. Wherever it stops is
                // named by the section trace.
                p.line("step7 minecraft-init entering Minecraft.<init>...\n");
                Minecraft mc;
                try {
                    mc = new Minecraft(buildConfig());
                } catch (Throwable t) {
                    return "step7 minecraft-init stopped at:\n"
                            + VanillaSections.trace(t).trim();
                }
                minecraft = mc;
                String out = "step7 minecraft-init CONSTRUCTED font=" + (mc.font != null)
                        + " window=" + (mc.getWindow() != null)
                        + " resources=" + (mc.getResourceManager() != null);
                // Bypass the initial FULL resource reload overlay:
                // atlas stitching + model baking OOMs desktop at
                // 6g heap and would kill the 3GB XR. But round 8
                // XR proved cancelling it outright leaves the
                // client's own font/language/textures unpopulated:
                // black panorama/buttons, tofu-box text. So cancel
                // the heavy reload, then run a LIGHT reload on the
                // client's resource manager with only the title
                // listeners (font, language, splash, colormaps),
                // skipping model/atlas/sound baking. World join
                // still needs full reload solved - named.
                String overlayState = "none";
                if (mc.getOverlay() != null) {
                    overlayState = mc.getOverlay().getClass()
                            .getSimpleName() + "-bypassed";
                    try {
                        if (cancelReloadFuture(mc.getOverlay(), 0)) {
                            overlayState += "+reload-cancelled";
                        }
                    } catch (Throwable ignored) {
                        overlayState += "+cancel-failed";
                    }
                    mc.setOverlay(null);
                }
                // Round 9 XR: synchronous lightReload().join() on
                // the render/main thread froze the whole app hard
                // (no menu, COPY LOGS dead). Start it async now;
                // Main pumps apply tasks + textures per frame with
                // a watchdog, fallback title if it stalls.
                savedOverlayState = overlayState;
                out += " " + startLightReload(mc);
                return out + " overlayState=" + overlayState
                        + " gui=" + mc.getWindow().getGuiScaledWidth()
                        + "x" + mc.getWindow().getGuiScaledHeight()
                        + " scale=" + mc.getWindow().getGuiScale()
                        + " initStage=" + initStage;
            }
        });
    }

    private static String lightReloadDetail = "not-run";
    private static final List<Object> removedListeners =
            new ArrayList<Object>();
    public static String lightReloadDetail() { return lightReloadDetail; }

    // Find a List field on obj whose elements' class names contain
    // needle (field names are mapping-dependent; element type is not).
    private static List findListField(Object obj, String needle)
            throws Exception {
        for (java.lang.reflect.Field f
                : obj.getClass().getDeclaredFields()) {
            if (java.lang.reflect.Modifier.isStatic(f.getModifiers()))
                continue;
            f.setAccessible(true);
            Object v = f.get(obj);
            if (v instanceof List && !((List) v).isEmpty()
                    && ((List) v).get(0) != null
                    && ((List) v).get(0).getClass().getName()
                            .contains(needle)) {
                return (List) v;
            }
        }
        return null;
    }

    private static Object findFieldOfType(Object obj, String typeName)
            throws Exception {
        for (java.lang.reflect.Field f
                : obj.getClass().getDeclaredFields()) {
            if (java.lang.reflect.Modifier.isStatic(f.getModifiers()))
                continue;
            f.setAccessible(true);
            Object v = f.get(obj);
            if (v != null && v.getClass().getName().equals(typeName))
                return v;
        }
        return null;
    }

    // ---- Async light-reload init (round 10) ----
    // Round 9 blocked render/main thread in reload().join() and
    // froze XR hard. Now: prepare on daemon threads, apply tasks
    // queued and pumped per frame on render thread, textures one
    // per frame, watchdog with named fallback to fallback title.
    private static volatile String initStage = "not-started";
    private static volatile boolean initDone;
    private static volatile boolean initFailed;
    private static volatile boolean fallbackReady;
    private static int wrappedCount;
    private static boolean datapackProbed;
    private static int datapackPoolCount = -1;
    private static int datapackBiomeCount = -1;
    private static final java.util.Set<String> prepareDone =
            java.util.Collections.synchronizedSet(
                    new java.util.HashSet<String>());

    private static void plog(String s) {
        if (progress != null) progress.line(s);
    }

    private static String listenerName(Object l) {
        String s = l.getClass().getSimpleName();
        return s == null || s.isEmpty() ? l.getClass().getName() : s;
    }

    // Round 13: XR kept=5/removed=14 correct, yet futureDone=false
    // applyQueue=0 at 5s. Wrap each kept listener so COPY LOGS
    // names which prepare stalls (font unicode decode is suspect
    // on A12) instead of one opaque future.
    private static final class LoggingListener
            implements PreparableReloadListener {
        private final PreparableReloadListener delegate;
        private final String name;
        private final boolean heavy;
        LoggingListener(PreparableReloadListener d) {
            this(d, false);
        }
        LoggingListener(PreparableReloadListener d, boolean h) {
            delegate = d;
            name = listenerName(d);
            heavy = h;
        }
        public CompletableFuture<Void> reload(
                final PreparationBarrier barrier,
                ResourceManager rm,
                ProfilerFiller preparationsProfiler,
                ProfilerFiller reloadProfiler,
                Executor preparationsExecutor,
                final Executor reloadExecutor) {
            final long t0 = System.currentTimeMillis();
            plog((heavy ? "heavy " : "") + "listener prepare start " + name
                    + " thread=" + Thread.currentThread().getName()
                    + "\n");
            PreparationBarrier wrappedBarrier = new PreparationBarrier() {
                public <T> CompletableFuture<T> wait(T result) {
                    plog((heavy ? "heavy " : "") + "listener prepare done " + name
                            + " elapsedMs="
                            + (System.currentTimeMillis() - t0)
                            + " thread="
                            + Thread.currentThread().getName() + "\n");
                    prepareDone.add(name);
                    if (heavy) {
                        heavyPrepareDone.add(name);
                        heavyPrepareCount.incrementAndGet();
                    }
                    return barrier.wait(result);
                }
            };
            Executor wrappedApply = new Executor() {
                public void execute(final Runnable r) {
                    Runnable task = new Runnable() {
                        public void run() {
                            plog((heavy ? "heavy " : "")
                                    + "listener apply start " + name
                                    + "\n");
                            try { r.run(); } finally {
                                if (heavy)
                                    heavyApplyDone.incrementAndGet();
                                plog((heavy ? "heavy " : "")
                                        + "listener apply done " + name
                                        + " elapsedMs="
                                        + (System.currentTimeMillis()
                                                - t0) + "\n");
                            }
                        }
                    };
                    // Item/Block apply reads ModelManager models;
                    // immediate barrier let them run first (NPE
                    // desktop run 119). Gate until model done.
                    if (heavy && !modelReloadDone
                            && (name.contains("ItemRenderer")
                                || name.contains(
                                    "BlockRenderDispatcher")))
                        reloadExecutor.execute(
                                new GatedApply(task));
                    // Round 63: exact only - Painting/
                    // MobEffectTextureManager contains the
                    // substring but their apply must run or
                    // counted heavy completion blocks.
                    else if (heavy && name.equals(
                            "TextureManager"))
                        reloadExecutor.execute(
                                new DeferredTextureApply(task));
                    else reloadExecutor.execute(task);
                }
            };
            CompletableFuture<Void> f = delegate.reload(
                    wrappedBarrier, rm, preparationsProfiler,
                    reloadProfiler, preparationsExecutor,
                    wrappedApply);
            return f.whenComplete((v, th) -> {
                if (th != null) plog("FAIL "
                        + (heavy ? "heavy " : "") + "listener "
                        + name + "\n"
                        + VanillaSections.trace(th));
                else plog((heavy ? "heavy " : "")
                        + "listener reload complete " + name
                        + " elapsedMs="
                        + (System.currentTimeMillis() - t0) + "\n");
            });
        }
    }
    private static CompletableFuture reloadFuture;
    private static final java.util.Queue<Runnable> applyQueue =
            new java.util.concurrent.ConcurrentLinkedQueue<Runnable>();
    private static long initStartMs;
    private static long lastWatchdogMs;
    private static int texIndex;
    private static String keptDetail = "";
    private static int removedCount;
    private static int keptCount;
    private static int packCount;
    private static String savedOverlayState = "none";
    private static final String[] TEX_PATHS = {
        "textures/gui/widgets.png",
        "textures/gui/title/minecraft.png",
        "textures/gui/title/background/panorama_0.png",
        "textures/gui/title/background/panorama_1.png",
        "textures/gui/title/background/panorama_2.png",
        "textures/gui/title/background/panorama_3.png",
        "textures/gui/title/background/panorama_4.png",
        "textures/gui/title/background/panorama_5.png",
    };
    private static final StringBuilder texDetail = new StringBuilder();

    private static boolean isLightListener(String n) {
        return n.contains("Language") || n.contains("Font")
                || n.contains("Splash") || n.contains("GrassColor")
                || n.contains("FoliageColor");
    }

    private static int listenerScore(Object o) {
        if (o == null) return 0;
        String n = o.getClass().getName();
        int score = 0;
        if (n.contains("ReloadListener")) score += 2;
        if (isLightListener(n)) score += 2;
        // Interface check: PreparableReloadListener etc.
        for (Class c = o.getClass(); c != null; c = c.getSuperclass()) {
            for (Class i : c.getInterfaces()) {
                if (i.getName().contains("ReloadListener")) score += 3;
            }
            if (c.getName().contains("ReloadListener")) score += 2;
        }
        return score;
    }

    private static List findListenersList(Object rm) throws Exception {
        List best = null;
        int bestScore = -1;
        StringBuilder dump = new StringBuilder();
        for (Class c = rm.getClass(); c != null
                && !c.getName().equals("java.lang.Object");
                c = c.getSuperclass()) {
            for (java.lang.reflect.Field f : c.getDeclaredFields()) {
                if (java.lang.reflect.Modifier.isStatic(
                        f.getModifiers())) continue;
                f.setAccessible(true);
                Object v = f.get(rm);
                if (!(v instanceof List)) continue;
                List list = (List) v;
                int score = 0;
                StringBuilder elems = new StringBuilder();
                for (Object o : list) {
                    score += listenerScore(o);
                    if (elems.length() < 400) {
                        elems.append(o == null ? "null"
                            : o.getClass().getSimpleName())
                            .append(',');
                    }
                }
                dump.append("listener-field ")
                    .append(c.getSimpleName()).append('.')
                    .append(f.getName())
                    .append(" size=").append(list.size())
                    .append(" score=").append(score)
                    .append(" [").append(elems).append("]\n");
                if (score > bestScore) {
                    bestScore = score;
                    best = list;
                }
            }
        }
        if (progress != null) progress.line(dump.toString());
        return bestScore > 0 ? best : null;
    }

    private static String startLightReload(Minecraft mc) {
        try {
            Object rm = mc.getResourceManager();
            // Round 12 XR: kept=[] removed=1 vs desktop kept=5
            // removed=14. findListField returned the FIRST list
            // whose first element matched; getDeclaredFields()
            // order differs under RoboVM AOT, so XR grabbed a
            // 1-element list and the real 19 listeners ran the
            // heavy reload untouched (future never done).
            // Scan every list field (incl. superclasses), log
            // them all, pick the one scoring most reload
            // listeners. Never reload heavy on a bad pick.
            List listeners = findListenersList(rm);
            StringBuilder kept = new StringBuilder();
            int removed = 0;
            int keptN = 0;
            if (listeners != null) {
                java.util.Iterator it = listeners.iterator();
                while (it.hasNext()) {
                    Object l = it.next();
                    String n = l.getClass().getName();
                    boolean light = n.contains("Language")
                            || n.contains("Font")
                            || n.contains("Splash")
                            || n.contains("GrassColor")
                            || n.contains("FoliageColor");
                    if (light) {
                        keptN++;
                        kept.append(l.getClass().getSimpleName())
                                .append(',');
                    } else {
                        removedListeners.add(l);
                        it.remove();
                        removed++;
                    }
                }
                // Wrap kept listeners for per-listener logging.
                for (int i = 0; i < listeners.size(); i++) {
                    Object l = listeners.get(i);
                    if (l instanceof PreparableReloadListener) {
                        listeners.set(i, new LoggingListener(
                                (PreparableReloadListener) l));
                        wrappedCount++;
                    }
                }
                plog("listener wrapped=" + wrappedCount
                        + " processors="
                        + Runtime.getRuntime().availableProcessors()
                        + "\n");
            }
            keptDetail = kept.toString();
            keptCount = keptN;
            removedCount = removed;
            if (keptN < 4 || removed < 10) {
                // Wrong list picked (or none): do NOT start a
                // heavy reload that stalls XR. Fail named so
                // watchdog fallback menu stays usable and the
                // field dump above shows what XR actually has.
                initFailed = true;
                initStage = "fallback:listener-pick kept=" + keptN
                        + " removed=" + removed;
                lightReloadDetail = "lightReload FAILED listener-pick"
                        + " kept=[" + keptDetail + "] keptN=" + keptN
                        + " removed=" + removed;
                if (progress != null) progress.line(
                        "FAIL " + lightReloadDetail + "\n");
                return lightReloadDetail;
            }
            List packs = new ArrayList();
            if (vanillaPack != null) packs.add(vanillaPack);
            packCount = packs.size();
            // Bounded named pool (was thread-per-task): XR-class
            // threading, prepare tasks visible by thread name.
            final java.util.concurrent.atomic.AtomicInteger seq =
                    new java.util.concurrent.atomic.AtomicInteger();
            Executor background = java.util.concurrent.Executors
                    .newFixedThreadPool(4,
                    new java.util.concurrent.ThreadFactory() {
                        public Thread newThread(Runnable r) {
                            Thread t = new Thread(r,
                                    "bakecraft-prepare-"
                                            + seq.incrementAndGet());
                            t.setDaemon(true);
                            return t;
                        }
                    });
            Executor apply = new Executor() {
                public void execute(Runnable r) { applyQueue.add(r); }
            };
            initStartMs = System.currentTimeMillis();
            lastWatchdogMs = initStartMs;
            initStage = "light-reload-wait";
            reloadFuture = ((SimpleReloadableResourceManager) rm).reload(
                    background, apply, packs,
                    CompletableFuture.completedFuture(
                            net.minecraft.util.Unit.INSTANCE));
            lightReloadDetail = "lightReload started async kept=["
                    + keptDetail + "] removed=" + removedCount;
            return lightReloadDetail;
        } catch (Throwable t) {
            initFailed = true;
            initStage = "light-reload-start-failed";
            lightReloadDetail = "lightReload FAILED start\n"
                    + VanillaSections.trace(t).trim();
            return lightReloadDetail;
        }
    }

    private static void failInit(String why) {
        initFailed = true;
        initStage = "fallback:" + why;
        // Round 13: fallback menu must be tappable, not a dead
        // picture. Put real TitleScreen up guarded; taps then
        // dispatch through the round-11 queued/guarded path.
        try {
            if (minecraft != null && minecraft.screen == null)
                registerProvenTextures();
            minecraft.setScreen(new TitleScreen());
            fallbackReady = minecraft != null
                    && minecraft.screen != null;
        } catch (Throwable t) {
            plog("FAIL fallback set-screen\n"
                    + VanillaSections.trace(t));
        }
        if (progress != null) progress.line(
                "FAIL init watchdog " + why
                + " prepareDone=" + prepareDone
                + " - fallback title tappable=" + fallbackReady
                    + " screen=" + screenName() + "\n");
    }

    /** Called every frame (Main) / loop (DesktopMain). Never joins. */
    public static void pumpInit() {
        if (initDone || initFailed || minecraft == null) return;
        long now = System.currentTimeMillis();
        long elapsed = now - initStartMs;
        // XR init legitimately took 32s (round 12 log); only
        // watchdog when prepare progress stalls, hard cap 90s.
        if (elapsed > 90000L) {
            failInit("timeout stage=" + initStage
                    + " elapsedMs=" + elapsed
                    + " applyQueue=" + applyQueue.size()
                    + " futureDone=" + (reloadFuture != null
                            && reloadFuture.isDone()));
            return;
        }
        if (now - lastWatchdogMs >= 5000L) {
            lastWatchdogMs = now;
            if (progress != null) progress.line(
                    "init waiting stage=" + initStage
                    + " elapsedMs=" + elapsed
                    + " applyQueue=" + applyQueue.size()
                    + " futureDone=" + (reloadFuture != null
                            && reloadFuture.isDone())
                    + " prepareDone=" + prepareDone + "\n");
        }
        // Pump apply tasks on render thread (GL uploads live here),
        // bounded per frame so UI/COPY LOGS stay alive.
        for (int i = 0; i < 2; i++) {
            Runnable r = applyQueue.poll();
            if (r == null) break;
            try { r.run(); } catch (Throwable t) {
                if (progress != null) progress.line(
                        "FAIL light-reload apply task\n"
                        + VanillaSections.trace(t));
                failInit("apply-task-threw");
                return;
            }
        }
        try {
            for (int i = 0; i < 100 && minecraft.pollTask(); i++) {}
        } catch (Throwable ignored) {}
        if (reloadFuture == null || !reloadFuture.isDone()) return;
        if (reloadFuture.isCompletedExceptionally()) {
            try { reloadFuture.join(); } catch (Throwable t) {
                if (progress != null) progress.line(
                        "FAIL light-reload future\n"
                        + VanillaSections.trace(t));
            }
            failInit("reload-future-exceptional");
            return;
        }
        // Reload applied. Preload title textures one per frame.
        if (texIndex < TEX_PATHS.length) {
            initStage = "preload-texture " + TEX_PATHS[texIndex];
            try {
                ResourceLocation loc = new ResourceLocation(
                        "minecraft", TEX_PATHS[texIndex]);
                AbstractTexture t =
                        minecraft.getTextureManager().getTexture(loc);
                texDetail.append(TEX_PATHS[texIndex].substring(
                        TEX_PATHS[texIndex].lastIndexOf('/') + 1))
                        .append('=')
                        .append(t == null ? "null" : "" + t.getId())
                        .append(' ');
                if (progress != null) progress.line(
                        "init texture " + texDetail + "\n");
            } catch (Throwable t) {
                if (progress != null) progress.line(
                        "FAIL preload texture " + TEX_PATHS[texIndex]
                        + "\n" + VanillaSections.trace(t));
                failInit("texture-preload-threw");
                return;
            }
            texIndex++;
            return;
        }
        // Datapack probe (round 14): XR Singleplayer transition
        // failed in ListPoolElement codec, elements empty, while
        // desktop reached CreateWorldScreen. Probe server-pack
        // listing + one pool JSON here so COPY LOGS names the
        // layer (listing vs stream vs decode) before any tap.
        if (!datapackProbed) {
            datapackProbed = true;
            initStage = "datapack-probe";
            try {
                VanillaPackResources serverPack =
                        new VanillaPackResources("minecraft");
                String[] probePaths = {
                    "worldgen/template_pool", "worldgen/biome",
                    "worldgen", "", "tags"
                };
                int best = 0;
                StringBuilder probeLog = new StringBuilder();
                for (String pp : probePaths) {
                    java.util.Collection<ResourceLocation> found =
                            serverPack.getResources(
                                    PackType.SERVER_DATA, "minecraft",
                                    pp, 10,
                                    new Predicate<String>() {
                                        public boolean test(String s) {
                                            return s.endsWith(".json");
                                        }
                                    });
                    probeLog.append(pp.isEmpty() ? "<root>" : pp)
                            .append('=').append(found.size())
                            .append(' ');
                    if (found.size() > best) best = found.size();
                    if (pp.equals("worldgen/template_pool")
                            && !found.isEmpty()) {
                        datapackPoolCount = found.size();
                    }
                }
                // Also via a SERVER_DATA resource manager, the
                // exact shape datapack registry loading uses.
                SimpleReloadableResourceManager serverRm =
                        new SimpleReloadableResourceManager(
                                PackType.SERVER_DATA);
                serverRm.add(serverPack);
                java.util.Collection<ResourceLocation> viaRm =
                        serverRm.listResources(
                                "worldgen/template_pool",
                                new Predicate<String>() {
                                    public boolean test(String s) {
                                        return s.endsWith(".json");
                                    }
                                });
                probeLog.append("viaRm=").append(viaRm.size());
                if (datapackPoolCount < 0)
                    datapackPoolCount = viaRm.size();
                String sample = viaRm.isEmpty() ? "none"
                        : viaRm.iterator().next().toString();
                int bytes = -1;
                if (!viaRm.isEmpty()) {
                    java.io.InputStream in = serverPack.getResource(
                            PackType.SERVER_DATA,
                            viaRm.iterator().next());
                    bytes = 0;
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = in.read(buf)) > 0) bytes += n;
                    in.close();
                }
                // Template pools are code-registered builtin
                // (client jar has no worldgen/template_pool JSON:
                // root=2782 tags=147 worldgen=0 on desktop).
                // XR codec crash = builtin registry empty/stale.
                try {
                    // Round 15: DIRECT call, not reflection. XR
                    // round 14: reflective builtin() threw
                    // InvocationTargetException (cause swallowed)
                    // while desktop registered 126 pools. RoboVM
                    // tree-shaking strips classes only reached
                    // via Class.forName/invoke, so the builtin
                    // registry graph must be compile-time
                    // reachable (plus forceLink in robovm.xml).
                    // 1.16.5 Mojang: no DynamicRegistries class
                    // (compile errors runs 61/62 both packages);
                    // desktop reflection succeeded via
                    // core.RegistryAccess.builtin().
                    // Round 16: XR pools=126 fixed, then
                    // SelectWorld died Missing biome
                    // nether_wastes. RegistryAccess.builtin()
                    // snapshots BuiltinRegistries copies on
                    // FIRST call; registration clinits that
                    // have not run yet copy empty. Touch every
                    // registration class directly BEFORE the
                    // first builtin() call in this process.
                    Object touched = new Object[] {
                        net.minecraft.data.worldgen.Pools
                                .bootstrap(),
                        net.minecraft.data.worldgen.biome.Biomes
                                .PLAINS,
                        net.minecraft.data.worldgen.Features
                                .END_SPIKE,
                        net.minecraft.data.worldgen.Carvers.CAVE,
                        net.minecraft.data.worldgen
                                .SurfaceBuilders.BADLANDS,
                        net.minecraft.data.worldgen
                                .StructureFeatures.PILLAGER_OUTPOST,
                        net.minecraft.data.worldgen
                                .ProcessorLists.EMPTY,
                        net.minecraft.world.level.dimension
                                .DimensionType.OVERWORLD_LOCATION,
                        net.minecraft.world.level.levelgen
                                .NoiseGeneratorSettings.OVERWORLD
                    };
                    probeLog.append(" touched=")
                            .append(java.util.Arrays
                                    .hashCode((Object[]) touched)
                                    != 0);
                    // Direct registry vs snapshot: distinguishes
                    // clinit-not-run (direct=0) from stale
                    // BUILTIN snapshot (direct=79, biome=0).
                    probeLog.append(" directBiome=")
                            .append(net.minecraft.data
                                    .BuiltinRegistries.BIOME
                                    .entrySet().size())
                            .append(" directFeature=")
                            .append(net.minecraft.data
                                    .BuiltinRegistries
                                    .CONFIGURED_FEATURE
                                    .entrySet().size());
                    try {
                        java.io.InputStream bin = serverPack
                                .getResource(PackType.SERVER_DATA,
                                        new ResourceLocation(
                                                "minecraft",
                                                "worldgen/biome/plains.json"));
                        int bb = 0; byte[] buf2 = new byte[8192];
                        int nn;
                        while ((nn = bin.read(buf2)) > 0) bb += nn;
                        bin.close();
                        probeLog.append(" plainsJsonBytes=")
                                .append(bb);
                    } catch (Throwable e) {
                        probeLog.append(" plainsJsonBytes=ERR:")
                                .append(e.getClass()
                                        .getSimpleName());
                    }
                    // Round 18: XR snapshot stale (direct=79,
                    // holder=0); sync in place before counting
                    // so probe + SelectWorld see full registries.
                    probeLog.append(" sync=[")
                            .append(VanillaSections
                                    .syncBuiltinHolder())
                            .append(']');
                    net.minecraft.core.RegistryAccess
                            .RegistryHolder access =
                            net.minecraft.core.RegistryAccess
                                    .builtin();
                    // Round 20 identity probe: sync target vs
                    // probe/transition holder (XR biome=0 after
                    // sync +79, feature persisted).
                    try {
                        Object biomeReg = access.registryOrThrow(
                                net.minecraft.core.Registry
                                        .BIOME_REGISTRY);
                        net.minecraft.core.RegistryAccess
                                .RegistryHolder copy =
                                new net.minecraft.core
                                        .RegistryAccess
                                        .RegistryHolder();
                        probeLog.append(" idHolder=")
                            .append(System.identityHashCode(access))
                            .append(" idBiomeReg=")
                            .append(System.identityHashCode(biomeReg))
                            .append(" idDirectBiome=")
                            .append(System.identityHashCode(
                                net.minecraft.data.BuiltinRegistries
                                        .BIOME))
                            .append(" idCopy=")
                            .append(System.identityHashCode(copy))
                            .append(" copyBiome=")
                            .append(copy.registryOrThrow(
                                net.minecraft.core.Registry
                                        .BIOME_REGISTRY)
                                .entrySet().size())
                            .append(" copySurface=")
                            .append(copy.registryOrThrow(
                                net.minecraft.core.Registry
                                        .CONFIGURED_SURFACE_BUILDER_REGISTRY)
                                .entrySet().size())
                            .append(" copyCarver=")
                            .append(copy.registryOrThrow(
                                net.minecraft.core.Registry
                                        .CONFIGURED_CARVER_REGISTRY)
                                .entrySet().size())
                            .append(" copyFeature=")
                            .append(copy.registryOrThrow(
                                net.minecraft.core.Registry
                                        .CONFIGURED_FEATURE_REGISTRY)
                                .entrySet().size());
                    } catch (Throwable e) {
                        probeLog.append(" identity=ERR:").append(e);
                    }
                    // Probe every dynamic registry count.
                    Object[][] regs = {
                        {"biome", net.minecraft.core.Registry
                                .BIOME_REGISTRY},
                        {"dimension_type",
                                net.minecraft.core.Registry
                                        .DIMENSION_TYPE_REGISTRY},
                        {"level_stem",
                                net.minecraft.core.Registry
                                        .LEVEL_STEM_REGISTRY},
                        {"noise", net.minecraft.core.Registry
                                .NOISE_GENERATOR_SETTINGS_REGISTRY},
                        {"configured_surface_builder",
                                net.minecraft.core.Registry
                                        .CONFIGURED_SURFACE_BUILDER_REGISTRY},
                        {"configured_carver",
                                net.minecraft.core.Registry
                                        .CONFIGURED_CARVER_REGISTRY},
                        {"configured_feature",
                                net.minecraft.core.Registry
                                        .CONFIGURED_FEATURE_REGISTRY},
                        {"configured_structure_feature",
                                net.minecraft.core.Registry
                                        .CONFIGURED_STRUCTURE_FEATURE_REGISTRY},
                        {"processor_list",
                                net.minecraft.core.Registry
                                        .PROCESSOR_LIST_REGISTRY},
                        {"template_pool",
                                net.minecraft.core.Registry
                                        .TEMPLATE_POOL_REGISTRY}
                    };
                    for (Object[] r : regs) {
                        int n = -1;
                        try {
                            n = access.registryOrThrow(
                                    (net.minecraft.resources
                                            .ResourceKey) r[1])
                                    .entrySet().size();
                        } catch (Throwable e) {
                            probeLog.append(' ').append(r[0])
                                    .append("=ERR");
                        }
                        if (n >= 0)
                            probeLog.append(' ').append(r[0])
                                    .append('=').append(n);
                        if ("biome".equals(r[0]))
                            datapackBiomeCount = n;
                        if ("template_pool".equals(r[0]))
                            datapackPoolCount = n;
                    }
                    // If builtin snapshot still lacks biomes
                    // (builtin() was called earlier in init),
                    // load datapack registries from the baked
                    // data/ JSON, the vanilla server route.
                    if (datapackBiomeCount < 50) {
                        try {
                            net.minecraft.core.RegistryAccess
                                    .load(access,
                                    net.minecraft.resources
                                            .RegistryReadOps.create(
                                            com.mojang.serialization
                                                    .JsonOps.INSTANCE,
                                            serverRm, access));
                            datapackBiomeCount = access
                                    .registryOrThrow(
                                            net.minecraft.core
                                                    .Registry
                                                    .BIOME_REGISTRY)
                                    .entrySet().size();
                            datapackPoolCount = access
                                    .registryOrThrow(
                                            net.minecraft.core
                                                    .Registry
                                                    .TEMPLATE_POOL_REGISTRY)
                                    .entrySet().size();
                            probeLog.append(" afterLoad biome=")
                                    .append(datapackBiomeCount)
                                    .append(" template_pool=")
                                    .append(datapackPoolCount);
                        } catch (Throwable e) {
                            probeLog.append(" load=ERR:")
                                    .append(e);
                            plog("FAIL registry load\n"
                                    + VanillaSections.trace(e));
                        }
                    }
                    probeLog.append(" builtinPools=")
                            .append(datapackPoolCount);
                } catch (Throwable t) {
                    Throwable cause = t;
                    while (cause instanceof
                            java.lang.reflect
                                    .InvocationTargetException
                            && cause.getCause() != null)
                        cause = cause.getCause();
                    probeLog.append(" builtinPools=ERR:")
                            .append(cause);
                    plog("FAIL builtin pools\n"
                            + VanillaSections.trace(cause));
                }
                plog("datapack probe " + probeLog
                        + " pools=" + datapackPoolCount
                        + " sample=" + sample
                        + " sampleBytes=" + bytes + "\n");
            } catch (Throwable t) {
                plog("FAIL datapack probe\n"
                        + VanillaSections.trace(t));
            }
            return;
        }
        // Font fix + detail + real screen, once.
        initStage = "set-screen";
        try {
            String fontFix = "kept";
            if (minecraft.font.width("Singleplayer") < 10) {
                Object fm = findFieldOfType(minecraft,
                        "net.minecraft.client.gui.font.FontManager");
                if (fm != null) {
                    Font fresh = ((FontManager) fm).createFont();
                    java.lang.reflect.Field ff =
                            Minecraft.class.getField("font");
                    ff.setAccessible(true);
                    try {
                        java.lang.reflect.Field mod =
                                java.lang.reflect.Field.class
                                        .getDeclaredField("modifiers");
                        mod.setAccessible(true);
                        mod.setInt(ff, ff.getModifiers()
                                & ~java.lang.reflect.Modifier.FINAL);
                    } catch (Throwable ignored) {}
                    ff.set(minecraft, fresh);
                    fontFix = "replaced";
                } else {
                    fontFix = "no-fontmanager";
                }
            }
            String i18n = net.minecraft.client.resources.language.I18n
                    .get("menu.singleplayer");
            lightReloadDetail = "lightReload kept=[" + keptDetail
                    + "] removed=" + removedCount
                    + " packs=" + packCount
                    + " fontW=" + minecraft.font.width("Singleplayer")
                    + " fontFix=" + fontFix
                    + " i18nSingleplayer=\"" + i18n + "\""
                    + " tex[" + texDetail + "]"
                    + " widgetsRes="
                    + ((SimpleReloadableResourceManager)
                            minecraft.getResourceManager()).hasResource(
                            new ResourceLocation("minecraft",
                                    "textures/gui/widgets.png"))
                    + " elapsedMs=" + elapsed;
            // Round 21: proven textures were only registered
            // on the fallback path, so normal init left client
            // widgets/logo sampling black (button backgrounds
            // invisible/black on XR rounds 19-20).
            registerProvenTextures();
            minecraft.setScreen(new TitleScreen());
            lastScreenName = screenName();
            initDone = true;
            initStage = "done";
            if (progress != null) progress.line(
                    "step7 init done " + lightReloadDetail
                    + " overlayState=" + savedOverlayState
                    + " screen=" + lastScreenName + "\n");
        } catch (Throwable t) {
            if (progress != null) progress.line(
                    "FAIL init set-screen\n"
                    + VanillaSections.trace(t));
            failInit("set-screen-threw");
        }
    }

    /**
     * Round 20: client TextureManager widgets/logo/panorama
     * textures sample black on XR (Options buttons black
     * rectangles, title button backgrounds invisible, vanilla
     * logo never showed), while the fake-title textures
     * (TitleSections widgets/logo, Step7 panorama faces) are
     * XR-proven. Register the proven GL ids into the client
     * manager under the vanilla locations so AbstractWidget /
     * TitleScreen binds land on textures that actually draw.
     */
    private static void registerProvenTextures() {
        try {
            net.minecraft.client.renderer.texture.TextureManager tm =
                    minecraft.getTextureManager();
            registerProven(tm, "textures/gui/widgets.png",
                    TitleSections.widgetsTextureId());
            registerProven(tm, "textures/gui/title/minecraft.png",
                    TitleSections.logoTextureId());
            registerProven(tm, "textures/gui/title/edition.png",
                    TitleSections.editionTextureId());
            for (int i = 0; i < 6; i++) {
                registerProven(tm,
                        "textures/gui/title/background/panorama_"
                                + i + ".png", panoramaTex[i]);
            }
            if (progress != null) progress.line(
                    "proven textures registered widgets="
                    + TitleSections.widgetsTextureId()
                    + " logo=" + TitleSections.logoTextureId()
                    + " panorama=" + panoramaTex[0] + ".."
                    + panoramaTex[5] + "\n");
        } catch (Throwable t) {
            if (progress != null) progress.line(
                    "FAIL proven textures\n"
                    + VanillaSections.trace(t));
        }
    }

    private static void registerProven(
            net.minecraft.client.renderer.texture.TextureManager tm,
            String path, final int glId) {
        if (glId <= 0) return;
        ResourceLocation loc = new ResourceLocation("minecraft", path);
        tm.register(loc,
                new net.minecraft.client.renderer.texture
                        .AbstractTexture() {
                    @Override
                    public void load(
                            net.minecraft.server.packs.resources
                                    .ResourceManager rm) {}
                    @Override
                    public int getId() { return glId; }
                    // AbstractTexture.bind() binds its id FIELD
                    // (-1 here), not getId(); without this the
                    // proven registration still samples black.
                    @Override
                    public void bind() {
                        org.lwjgl.opengl.GL13.glActiveTexture(
                                GL11.GL_TEXTURE0);
                        RenderSystem.bindTexture(glId);
                    }
                    @Override
                    public void releaseId() {}
                });
    }

    /** Desktop assertion: what XR round 8 lacked must be present. */
    public static void assertRealScreenAssets() {
        if (minecraft == null)
            throw new IllegalStateException("no Minecraft instance");
        if (lightReloadDetail.contains("FAILED"))
            throw new IllegalStateException(lightReloadDetail);
        // Round 12: XR picked wrong list field (kept=[] removed=1)
        // while desktop kept 5/removed 14. Assert exact counts.
        // Round 15: desktop builtin pools = 126; XR reflective
        // call threw and pools=0. Require the full builtin set.
        if (datapackPoolCount < 100)
            throw new IllegalStateException(
                    "datapack probe pools=" + datapackPoolCount
                    + " expect >=100 builtin template pools");
        // Round 16: XR pools fixed, biome registry empty ->
        // Missing nether_wastes on SelectWorld transition.
        if (datapackBiomeCount < 50)
            throw new IllegalStateException(
                    "datapack probe biomes=" + datapackBiomeCount
                    + " expect >=50 builtin biomes");
        if (wrappedCount != 5)
            throw new IllegalStateException(
                    "listener wrapped=" + wrappedCount + " expect 5");
        if (keptCount != 5 || removedCount != 14)
            throw new IllegalStateException(
                    "listener pick kept=" + keptCount
                    + " removed=" + removedCount
                    + " expect kept=5 removed=14 "
                    + lightReloadDetail);
        int w = minecraft.font.width("Singleplayer");
        if (w < 10)
            throw new IllegalStateException(
                    "mc.font tofu width=" + w + " " + lightReloadDetail);
        String i18n = net.minecraft.client.resources.language.I18n
                .get("menu.singleplayer");
        if (i18n == null || i18n.equals("menu.singleplayer")
                || i18n.isEmpty())
            throw new IllegalStateException(
                    "language not loaded i18n=" + i18n);
        String[] paths = {
            "textures/gui/widgets.png",
            "textures/gui/title/minecraft.png",
            "textures/gui/title/background/panorama_0.png"
            // ascii.png is not a SimpleTexture: glyphs upload via
            // FontManager atlases; fontW/i18n asserts cover it.
        };
        for (String path : paths) {
            ResourceLocation loc =
                    new ResourceLocation("minecraft", path);
            if (!((SimpleReloadableResourceManager)
                    minecraft.getResourceManager()).hasResource(loc))
                throw new IllegalStateException(
                        "mc resources missing " + path);
            AbstractTexture t =
                    minecraft.getTextureManager().getTexture(loc);
            if (t == null || t.getId() == 0)
                throw new IllegalStateException(
                        "texture not uploaded " + path
                                + " id=" + (t == null ? "null" : t.getId()));
        }
    }

    // LoadingOverlay.reload is a ReloadInstance wrapping the
    // reload CompletableFuture; find and cancel it recursively.
    private static boolean cancelReloadFuture(Object target, int depth)
            throws Exception {
        if (target == null || depth > 3) return false;
        for (java.lang.reflect.Field f
                : target.getClass().getDeclaredFields()) {
            if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) {
                continue;
            }
            f.setAccessible(true);
            Object value = f.get(target);
            if (value == null) continue;
            if (value.getClass().getName()
                    .contains("CompletableFuture")) {
                value.getClass().getMethod("cancel", boolean.class)
                        .invoke(value, true);
                return true;
            }
            if (f.getName().equals("reload")
                    && cancelReloadFuture(value, depth + 1)) {
                return true;
            }
        }
        return false;
    }

    private static GameConfig buildConfig() {
        File home = new File(System.getProperty("user.home"), "Documents");
        File gameDir = new File(home, "bakecraft");
        File assetsDir = new File(gameDir, "assets");
        File resourcePackDir = new File(gameDir, "resourcepacks");
        gameDir.mkdirs();
        new File(gameDir, "saves").mkdirs();
        assetsDir.mkdirs();
        resourcePackDir.mkdirs();
        User user = new User("Brandon", "00000000-0000-0000-0000-000000000000",
                "0", "legacy");
        return new GameConfig(
                new GameConfig.UserData(user, new PropertyMap(),
                        new PropertyMap(), Proxy.NO_PROXY),
                new DisplayData(Math.max(320, GLFW.getFramebufferWidth()),
                        Math.max(240, GLFW.getFramebufferHeight()),
                        java.util.OptionalInt.empty(),
                        java.util.OptionalInt.empty(), false),
                new GameConfig.FolderData(gameDir, resourcePackDir, assetsDir, "1.16"),
                new GameConfig.GameData(false, "1.16.5", "release", false, false),
                new GameConfig.ServerData(null, 25565));
    }

    /**
     * Rotating panorama cube behind the title layout. Textures are the
     * real asset-index faces loaded through TextureManager; geometry
     * goes through vanilla Tesselator/BufferBuilder into the FF shim.
     * guiW/guiH only set the aspect; projection is perspective.
     */
    public static void renderPanorama(int guiW, int guiH, double seconds) {
        if (!panoramaReady) return;
        // FF shim samples unit 0 only; a stale active unit
        // (font lightmap setup) sends binds elsewhere and the
        // cube samples a stale black texture.
        org.lwjgl.opengl.GL13.glActiveTexture(GL11.GL_TEXTURE0);
        // Round 22: sync GlStateManager's cache too. Direct GL
        // disables bypass the cache, so applyGuiOrtho's
        // RenderSystem.enableBlend() later no-oped (cache thought
        // blend still on) while real blend was off -- TitleScreen's
        // translucent fade/gradient fill then painted OPAQUE black
        // over the cube (XR rounds 12-21: panorama black after
        // init-done, opaque buttons/text/logo fine, cube draw
        // itself clean err=0). Fake title has no full-screen
        // translucent fill, which is why round 10 looked fine.
        RenderSystem.disableBlend();
        RenderSystem.disableAlphaTest();
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        GL11.glColorMask(true, true, true, true);
        RenderSystem.matrixMode(GL11.GL_PROJECTION);
        RenderSystem.loadIdentity();
        double aspect = guiH == 0 ? 1.0 : (double) guiW / (double) guiH;
        double f = 0.1 * Math.tan(Math.toRadians(60.0));
        GL11.glFrustum(-f * aspect, f * aspect, -f, f, 0.1, 10.0);
        RenderSystem.matrixMode(GL11.GL_MODELVIEW);
        RenderSystem.loadIdentity();
        // Depth test ON for the cube: with depth+cull both off, all
        // six faces paint in draw order and the far face covers the
        // near one (round 5 XR: big black polygon over the panorama).
        // Nearest face must win per pixel; Main clears depth again
        // before the title/text so GUI depth starts clean.
        RenderSystem.enableDepthTest();
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glDepthFunc(GL11.GL_LEQUAL);
        GL11.glDepthMask(true);
        RenderSystem.disableCull();
        GL11.glDisable(GL11.GL_CULL_FACE);
        RenderSystem.enableTexture();
        RenderSystem.color4f(1f, 1f, 1f, 1f);
        float spin = (float) (seconds * 2.0 % 360.0);
        GL11.glRotatef(10f, 1f, 0f, 0f);
        GL11.glRotatef(spin, 0f, 1f, 0f);
        // Cube faces, panorama_0..5 in vanilla order:
        // +x, -x, +y, -y, +z, -z (CubeMap texture order).
        float[][][] faces = {
            {{1,-1,1},{1,-1,-1},{1,1,-1},{1,1,1}},
            {{-1,-1,-1},{-1,-1,1},{-1,1,1},{-1,1,-1}},
            {{-1,1,1},{1,1,1},{1,1,-1},{-1,1,-1}},
            {{-1,-1,-1},{1,-1,-1},{1,-1,1},{-1,-1,1}},
            {{-1,-1,1},{1,-1,1},{1,1,1},{-1,1,1}},
            {{1,-1,-1},{-1,-1,-1},{-1,1,-1},{1,1,-1}}
        };
        Tesselator tesselator = Tesselator.getInstance();
        for (int i = 0; i < 6; i++) {
            if (panoramaTex[i] <= 0) continue;
            RenderSystem.bindTexture(panoramaTex[i]);
            BufferBuilder builder = tesselator.getBuilder();
            builder.begin(GL11.GL_QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            float[][] v = faces[i];
            builder.vertex(v[0][0], v[0][1], v[0][2]).uv(0, 1).color(255, 255, 255, 255).endVertex();
            builder.vertex(v[1][0], v[1][1], v[1][2]).uv(1, 1).color(255, 255, 255, 255).endVertex();
            builder.vertex(v[2][0], v[2][1], v[2][2]).uv(1, 0).color(255, 255, 255, 255).endVertex();
            builder.vertex(v[3][0], v[3][1], v[3][2]).uv(0, 0).color(255, 255, 255, 255).endVertex();
            builder.end();
            BufferUploader.end(builder);
        }
        RenderSystem.disableDepthTest();
    }

    /**
     * Button labels, splash and version strings with the real Font,
     * over the Step 6 title layout (same button geometry).
     */
    public static void renderText(int guiW, int guiH, double seconds) {
        if (font == null) return;
        RenderSystem.matrixMode(GL11.GL_PROJECTION);
        RenderSystem.loadIdentity();
        RenderSystem.ortho(0.0, guiW, guiH, 0.0, 1000.0, 3000.0);
        RenderSystem.matrixMode(GL11.GL_MODELVIEW);
        RenderSystem.loadIdentity();
        RenderSystem.translatef(0f, 0f, -2000f);
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        PoseStack pose = new PoseStack();
        String[] labels = {"Singleplayer", "Multiplayer", "Options"};
        int bx = guiW / 2 - 100;
        int by = guiH / 4 + 48;
        for (int i = 0; i < labels.length; i++) {
            int x = guiW / 2 - font.width(labels[i]) / 2;
            int y = by + i * 24 + 6;
            font.drawShadow(pose, labels[i], x, y, 0xFFFFFF);
        }
        if (!splash.isEmpty()) {
            pose.pushPose();
            pose.translate(guiW / 2 + 90, 70, 0);
            pose.mulPose(Vector3f.ZP.rotationDegrees(-20f));
            float scale = 1.8f - 0.1f * (float) Math.abs(
                    Math.sin(seconds * Math.PI * 2.0 / 0.5) * 0.1);
            int w = font.width(splash);
            if (w > 0) scale = Math.min(scale, 100f / (w / 2f));
            pose.scale(scale, scale, scale);
            font.drawShadow(pose, splash, -w / 2f, -8f, 0xFFFF00);
            pose.popPose();
        }
        font.drawShadow(pose, "Minecraft 1.16.5", 2, guiH - 10, 0xFFFFFF);
        String copy = "Copyright Mojang AB. Do not distribute!";
        font.drawShadow(pose, copy, guiW - font.width(copy) - 2, guiH - 10, 0xFFFFFF);
        RenderSystem.disableBlend();
    }


    /**
     * Round 18: real TitleScreen panorama is black on XR (fake
     * title panorama was fine; ~2s in, init done swaps to the
     * real screen and the background goes black; guard-restored
     * TitleScreen same). Vanilla CubeMap/PanoramaRenderer path
     * does not produce visible faces through the FF shim, while
     * renderPanorama (same textures, our cube) is XR-proven.
     * Patch each new TitleScreen instance's PanoramaRenderer
     * field with a subclass drawing the proven cube, then
     * restore the GUI ortho TitleScreen expects afterwards.
     * Also rebinds/logs the client TextureManager panorama ids.
     */
    public static void ensureTitlePanorama() {
        if (minecraft == null
                || !(minecraft.screen instanceof TitleScreen)
                || minecraft.screen == panoramaPatchedScreen)
            return;
        try {
            StringBuilder ids = new StringBuilder();
            for (int i = 0; i < 6; i++) {
                AbstractTexture t = minecraft.getTextureManager()
                        .getTexture(new ResourceLocation("minecraft",
                                "textures/gui/title/background/"
                                        + "panorama_" + i + ".png"));
                if (i > 0) ids.append(',');
                ids.append(t == null ? "null" : "" + t.getId());
            }
            java.lang.reflect.Field found = null;
            for (Class c = minecraft.screen.getClass();
                    c != null && found == null;
                    c = c.getSuperclass()) {
                for (java.lang.reflect.Field f
                        : c.getDeclaredFields()) {
                    if (f.getType().getName().equals(
                            "net.minecraft.client.renderer"
                                    + ".PanoramaRenderer")) {
                        found = f;
                        break;
                    }
                }
            }
            if (found == null) {
                if (progress != null) progress.line(
                        "FAIL panorama patch: no PanoramaRenderer"
                                + " field\n");
                panoramaPatchedScreen = minecraft.screen;
                return;
            }
            found.setAccessible(true);
            // Round 21: TitleScreen fade gradient paints over
            // the proven cube drawn before screen.render (XR:
            // panorama visible in fake title, black ~2s in
            // once real screen takes over). Complete the fade
            // instantly: set long timestamp fields old.
            StringBuilder fadeFields = new StringBuilder();
            for (Class c = minecraft.screen.getClass();
                    c != null; c = c.getSuperclass()) {
                for (java.lang.reflect.Field f
                        : c.getDeclaredFields()) {
                    if (f.getType() == long.class
                            && !java.lang.reflect.Modifier
                                    .isStatic(f.getModifiers())) {
                        f.setAccessible(true);
                        fadeFields.append(f.getName()).append('=')
                                .append(f.getLong(minecraft.screen))
                                .append(' ');
                        f.setLong(minecraft.screen,
                                System.currentTimeMillis()
                                        - 60000L);
                    }
                }
            }
            if (progress != null) progress.line(
                    "title fade fields " + fadeFields + "\n");
            net.minecraft.client.renderer.PanoramaRenderer patched =
                    new net.minecraft.client.renderer.PanoramaRenderer(
                            new net.minecraft.client.renderer.CubeMap(
                                    new ResourceLocation(
                                            "textures/gui/title"
                                                    + "/background"
                                                    + "/panorama"))) {
                        @Override
                        public void render(float partial,
                                float alpha) {
                            // Round 19: no-op. Proven cube is
                            // drawn by renderScreen BEFORE the
                            // real screen (fake-title order,
                            // XR round 10); vanilla CubeMap
                            // path paints black on XR and the
                            // round-18 in-screen cube did too.
                        }
                    };
            found.set(minecraft.screen, patched);
            panoramaPatchOk = true;
            panoramaPatchedScreen = minecraft.screen;
            if (progress != null) progress.line(
                    "panorama patched screen="
                            + screenName()
                            + " clientTexIds=" + ids
                            + " cubeTexIds="
                            + panoramaTex[0] + "," + panoramaTex[1]
                            + "," + panoramaTex[2] + ","
                            + panoramaTex[3] + "," + panoramaTex[4]
                            + "," + panoramaTex[5]
                            + " ready=" + panoramaReady + "\n");
        } catch (Throwable t) {
            panoramaPatchedScreen = minecraft.screen;
            if (progress != null) progress.line(
                    "FAIL panorama patch\n"
                            + VanillaSections.trace(t));
        }
    }

    public static boolean panoramaPatched() {
        return minecraft != null
                && minecraft.screen != null
                && minecraft.screen == panoramaPatchedScreen;
    }

    private static void applyGuiOrtho() {
        org.lwjgl.opengl.GL13.glActiveTexture(GL11.GL_TEXTURE0);
        int guiW = minecraft.getWindow().getGuiScaledWidth();
        int guiH = minecraft.getWindow().getGuiScaledHeight();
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
        // Round 22: force real GL blend on regardless of
        // GlStateManager cache (see renderPanorama). A cached
        // no-op here leaves TitleScreen's translucent gradient
        // painting opaque black over the panorama cube.
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA,
                GL11.GL_ONE_MINUS_SRC_ALPHA);
        RenderSystem.color4f(1f, 1f, 1f, 1f);
    }

    /** Pixel probe (GL origin bottom-left) for frame sequence. */
    private static String pixelProbe() {
        try {
            int fbW = GLFW.getFramebufferWidth();
            int fbH = GLFW.getFramebufferHeight();
            java.nio.ByteBuffer buf =
                    java.nio.ByteBuffer.allocate(4);
            GL11.glReadPixels(Math.max(0, fbW / 8),
                    Math.max(0, fbH / 2), 1, 1,
                    GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buf);
            return (buf.get(0) & 0xFF) + "," + (buf.get(1) & 0xFF)
                    + "," + (buf.get(2) & 0xFF) + ","
                    + (buf.get(3) & 0xFF);
        } catch (Throwable t) {
            return "err:" + t;
        }
    }

    private static String diag() {
        Runtime r = Runtime.getRuntime();
        long used = (r.totalMemory() - r.freeMemory()) / 1048576L;
        long total = r.totalMemory() / 1048576L;
        String prog = "";
        try {
            if (minecraft != null && minecraft.screen != null) {
                java.lang.reflect.Field f = minecraft.screen
                        .getClass().getDeclaredField("progress");
                f.setAccessible(true);
                prog = " progress=" + f.get(minecraft.screen);
            }
        } catch (Throwable ignored) {}
        String lvl = "";
        try {
            if (minecraft != null) {
                Object level = minecraft.getClass()
                        .getField("level").get(minecraft);
                Object player = minecraft.getClass()
                        .getField("player").get(minecraft);
                lvl = " level=" + (level == null ? "null"
                        : level.getClass().getSimpleName())
                        + " player=" + (player == null ? "null"
                        : player.getClass().getSimpleName());
            }
        } catch (Throwable ignored) {}
        String tops = "";
        try {
            StringBuilder sb = new StringBuilder(" tops=[");
            for (java.util.Map.Entry<Thread, StackTraceElement[]> e
                    : Thread.getAllStackTraces().entrySet()) {
                String n = e.getKey().getName();
                if (n.contains("Server") || n.contains("Worker")
                        || n.contains("IO-Worker")) {
                    StackTraceElement[] st = e.getValue();
                    sb.append(n).append('=')
                      .append(st.length == 0 ? "idle"
                              : st[0].getClassName() + "."
                              + st[0].getMethodName())
                      .append(';');
                }
            }
            tops = sb.append(']').toString();
        } catch (Throwable ignored) {}
        return " memUsedMB=" + used + " memTotalMB=" + total
                + " threads=" + Thread.activeCount() + prog + lvl
                + " " + heavyProgress() + tops;
    }

    private static long memFreeMb() {
        Runtime r = Runtime.getRuntime();
        return (r.maxMemory() - (r.totalMemory()
                - r.freeMemory())) / (1024L * 1024L);
    }
    private static long memMaxMb() {
        return Runtime.getRuntime().maxMemory()
                / (1024L * 1024L);
    }

    /**
     * Round 21: restore heavy reload listeners removed for
     * light init (ModelManager, ItemRenderer,
     * BlockRenderDispatcher, LevelRenderer, SearchRegistry,
     * ParticleEngine, Painting/MobEffect textures,
     * SoundManager, TextureManager...) before world load.
     * Async prepare on bounded pool, apply pumped 2/frame in
     * renderScreen so UI/COPY LOGS stay alive; never joins.
     * Guarded: failure logs stage, Create tap still dispatches
     * through the guarded input path.
     */
    public static void startHeavyRestore() {
        if (!"not-started".equals(heavyRestoreState)) return;
        try {
            heavyRestoreState = "starting";
            heavyRestoreStartMs = System.currentTimeMillis();
            // Round 61: set memory options BEFORE ModelManager
            // stitches/uploads atlas. Setting mipmaps off at
            // dispatch was too late, atlas already resident.
            try {
                Object opts = minecraft.getClass()
                        .getField("options").get(minecraft);
                opts.getClass().getField("renderDistance")
                        .setInt(opts, 2);
                opts.getClass().getField("mipmapLevels")
                        .setInt(opts, 0);
            } catch (Throwable ignored) {}
            Object rm = minecraft.getResourceManager();
            List listeners = findListenersList(rm);
            if (listeners == null)
                throw new IllegalStateException(
                        "no listeners list");
            int added = 0;
            for (Object l : removedListeners) {
                if (!listeners.contains(l)) {
                    listeners.add(l);
                    added++;
                }
            }
            // Wrap heavy listeners so prepare/apply progress is
            // named in COPY LOGS (round 36: only light listeners
            // logged, heavy stall was invisible).
            heavyListenerTotal = 0;
            for (int i = 0; i < listeners.size(); i++) {
                Object l = listeners.get(i);
                if (l instanceof PreparableReloadListener
                        && !(l instanceof LoggingListener)) {
                    listeners.set(i, new LoggingListener(
                            (PreparableReloadListener) l, true));
                    heavyListenerTotal++;
                }
            }
            List packs = new ArrayList();
            if (vanillaPack != null) packs.add(vanillaPack);
            final java.util.concurrent.atomic.AtomicInteger seq =
                    new java.util.concurrent.atomic.AtomicInteger();
            // Cached pool, not fixed-2: vanilla listeners chain
            // supplyAsync on preparationsExecutor; a 2-thread
            // pool starves/deadlocks those chains (barrier never
            // releases, apply queue stays empty, XR round 36).
            Executor background = java.util.concurrent.Executors
                    .newCachedThreadPool(
                    new java.util.concurrent.ThreadFactory() {
                        public Thread newThread(Runnable r) {
                            Thread t = new Thread(r,
                                    "bakecraft-heavy-"
                                            + seq.incrementAndGet());
                            t.setDaemon(true);
                            return t;
                        }
                    });
            Executor apply = new Executor() {
                public void execute(Runnable r) {
                    heavyApplyQueue.add(r);
                }
            };
            // Round 37b: vanilla SimpleReloadableResourceManager
            // barrier never released heavy apply (desktop run
            // 114: all 19 prepare done, light apply ran, heavy
            // apply queue stayed empty 128s, future never done).
            // Orchestrate listeners ourselves: immediate barrier,
            // apply enqueued per listener as its prepare finishes,
            // manual completion count (no allOf/barrier chain).
            // Set packs field like vanilla reload() would.
            for (Class c = rm.getClass(); c != null;
                    c = c.getSuperclass()) {
                for (java.lang.reflect.Field f
                        : c.getDeclaredFields()) {
                    if (java.lang.reflect.Modifier.isStatic(
                            f.getModifiers())) continue;
                    f.setAccessible(true);
                    Object v = f.get(rm);
                    if (v instanceof List && !((List) v).isEmpty()
                            && ((List) v).get(0)
                                    instanceof PackResources) {
                        f.set(rm, packs);
                    }
                }
            }
            final CompletableFuture<Void> allDone =
                    new CompletableFuture<Void>();
            heavyRestoreFuture = allDone;
            final java.util.concurrent.atomic.AtomicInteger
                    remaining =
                    new java.util.concurrent.atomic
                            .AtomicInteger(0);
            final java.util.concurrent.atomic.AtomicReference
                    <Throwable> firstFailure =
                    new java.util.concurrent.atomic
                            .AtomicReference<Throwable>();
            ProfilerFiller profiler =
                    net.minecraft.util.profiling
                            .InactiveProfiler.INSTANCE;
            PreparableReloadListener.PreparationBarrier immediate =
                    new PreparableReloadListener
                            .PreparationBarrier() {
                        public <T> CompletableFuture<T> wait(
                                T result) {
                            return CompletableFuture
                                    .completedFuture(result);
                        }
                    };
            // ModelManager prepare is the long pole on XR
            // (round 37: still running 15s+ after Create tap,
            // Item/Block apply gated behind it). Start it
            // FIRST so it gets the prepare pool before the
            // other 18 listeners thrash it.
            java.util.List ordered = new ArrayList(listeners);
            java.util.Collections.sort(ordered,
                    new java.util.Comparator() {
                        public int compare(Object a, Object b) {
                            String an = a instanceof LoggingListener
                                    ? ((LoggingListener) a).name
                                    : listenerName(a);
                            String bn = b instanceof LoggingListener
                                    ? ((LoggingListener) b).name
                                    : listenerName(b);
                            boolean am = an.startsWith("ModelManager");
                            boolean bm = bn.startsWith("ModelManager");
                            return am == bm ? 0 : (am ? -1 : 1);
                        }
                    });
            int idx = 0;
            for (Object lo : ordered) {
                // Round 61 font: heavy orchestration reran the
                // 5 light listeners too. FontManager apply
                // closed the proven menu font atlas and made a
                // fresh empty one, loading text invisible.
                // Only removed/heavy listeners run here.
                if (lo instanceof LoggingListener
                        && !((LoggingListener) lo).heavy)
                    continue;
                final String lname = (lo instanceof LoggingListener
                        ? ((LoggingListener) lo).name
                        : listenerName(lo)) + "#" + (idx++);
                // TextureManager reload future never completes
                // (desktop run 119: sole incomplete, apply never
                // enqueued). Call it, but do not gate on it.
                final boolean counted =
                        !lname.startsWith("TextureManager");
                if (counted) remaining.incrementAndGet();
                CompletableFuture<Void> lf;
                try {
                    lf = ((PreparableReloadListener) lo).reload(
                            immediate, (ResourceManager) rm,
                            profiler, profiler, background, apply);
                } catch (Throwable t) {
                    lf = new CompletableFuture<Void>();
                    lf.completeExceptionally(t);
                }
                if (lf == null)
                    lf = CompletableFuture.completedFuture(null);
                heavyFutures.put(lname, lf);
                lf.whenComplete((v, th) -> {
                    if (lname.startsWith("ModelManager"))
                        modelReloadDone = true;
                    if (th != null)
                        firstFailure.compareAndSet(null, th);
                    // Listener failures (e.g. SoundManager ALC10
                    // shim missing) are logged per-listener and
                    // do not fail heavy restore as a whole.
                    if (counted
                            && remaining.decrementAndGet() == 0)
                        allDone.complete(null);
                });
            }
            heavyRestoreState = "running added=" + added
                    + " listeners=" + listeners.size();
            if (progress != null) progress.line(
                    "create-world stage=heavy-restore-start "
                    + heavyRestoreState
                    + " memFreeMB=" + memFreeMb()
                    + " memMaxMB=" + memMaxMb() + "\n");
        } catch (Throwable t) {
            heavyRestoreState = "failed";
            if (progress != null) progress.line(
                    "FAIL create-world heavy-restore-start\n"
                    + VanillaSections.trace(t));
        }
    }

    private static long lastLoadGcMs;
    private static void pumpHeavyRestore() {
        if (heavyRestoreFuture == null
                && heavyApplyQueue.isEmpty()) return;
        // Round 75: round74 Buffet world crashed in
        // LevelLoading, deferred count 9800+ mem 1.44GB.
        // Count was rescans: yieldSleep pumped every 50ms,
        // each scan re-queued the same deferred texture
        // tasks and incremented. Park them: if nothing
        // runnable, return without churn/count/log.
        boolean anyRunnable = false;
        for (Runnable r : heavyApplyQueue) {
            if (r instanceof DeferredTextureApply
                    && !levelReady()) continue;
            if (r instanceof GatedApply
                    && !modelReloadDone) continue;
            anyRunnable = true;
            break;
        }
        if (!anyRunnable
                && !(heavyRestoreFuture != null
                    && heavyRestoreFuture.isDone()))
            return;
        // Round 37: budgeted apply pump (8ms/frame, at least
        // one task). Round 36's 1 task/frame at ~10 FPS meant
        // hundreds of apply tasks took minutes.
        long pumpDeadline = System.currentTimeMillis() + 8L;
        // Round 38: gated Item/Block apply at the head must not
        // block the pump (round 37 applyQueue=2 sat unpumped
        // while waiting). Skip gated tasks, run everything
        // behind them (incl. ModelManager apply, which is what
        // un-gates them), re-queue gated at the end.
        java.util.List<Runnable> deferred =
                new ArrayList<Runnable>();
        int scanned = heavyApplyQueue.size();
        for (int i = 0; i < scanned; i++) {
            if (i > 0 && System.currentTimeMillis()
                    >= pumpDeadline) break;
            Runnable r = heavyApplyQueue.poll();
            if (r == null) break;
            if (r instanceof GatedApply && !modelReloadDone) {
                deferred.add(r);
                continue;
            }
            // Round 63: defer from heavy start, not just
            // after dispatch. TextureManager apply resets
            // every byPath texture; FontTexture.load is a
            // no-op, so a reset before dispatch blanks the
            // glyph atlas (round 62: square, no percentage).
            if (r instanceof DeferredTextureApply
                    && !levelReady()) {
                deferred.add(r);
                continue;
            }
            stage("heavy-apply");
            long t0 = System.currentTimeMillis();
            try { r.run(); } catch (Throwable t) {
                heavyRestoreState = "failed-apply";
                if (progress != null) progress.line(
                        "FAIL create-world heavy-restore apply\n"
                        + VanillaSections.trace(t));
                heavyRestoreFuture = null;
                return;
            }
            long dt = System.currentTimeMillis() - t0;
            if (dt > 200L && progress != null) progress.line(
                    "create-world heavy-apply slow ms=" + dt
                    + " queue=" + heavyApplyQueue.size() + "\n");
            // Round 62: ModelManager apply ran 29s on XR and
            // leaves bakery garbage resident into dispatch.
            // Collect once after any multi-second apply.
            if (dt > 5000L) {
                System.gc();
                plog("round62 gc after heavy-apply ms=" + dt
                        + " memUsedMB=" + memUsedMb() + "\n");
            }
            stage("heavy-apply-done");
        }
        for (Runnable d : deferred) heavyApplyQueue.add(d);
        // Round 63: deferred TextureManager applies stay
        // queued until level+player; they must not block
        // heavy-done / dispatch gate.
        boolean queueOnlyDeferred = true;
        for (Runnable r : heavyApplyQueue)
            if (!(r instanceof DeferredTextureApply))
                queueOnlyDeferred = false;
        if (heavyRestoreFuture != null
                && heavyRestoreFuture.isDone()
                && queueOnlyDeferred) {
            long ms = System.currentTimeMillis()
                    - heavyRestoreStartMs;
            if (heavyRestoreFuture
                    .isCompletedExceptionally()) {
                heavyRestoreState = "failed-future";
                try { heavyRestoreFuture.join(); }
                catch (Throwable t) {
                    if (progress != null) progress.line(
                            "FAIL create-world heavy-restore"
                            + " future\n"
                            + VanillaSections.trace(t));
                }
            } else {
                heavyRestoreState = "done";
                // Reload may replace client textures; proven
                // widgets/logo must win again for buttons.
                registerProvenTextures();
                if (progress != null) progress.line(
                        "create-world stage=heavy-restore-done"
                        + " elapsedMs=" + ms
                        + " memFreeMB=" + memFreeMb()
                        + " memMaxMB=" + memMaxMb() + "\n");
            }
            heavyRestoreFuture = null;
        }
    }

    /** Desktop: Create New World button present on screen. */
    public static String desktopCreateFlowProbe() {
        StringBuilder sb = new StringBuilder();
        sb.append("screen=").append(screenName())
          .append(" heavyRestore=").append(heavyRestoreState);
        try {
            int buttons = 0;
            for (Class c = minecraft.screen.getClass();
                    c != null; c = c.getSuperclass()) {
                for (java.lang.reflect.Field f
                        : c.getDeclaredFields()) {
                    if (java.lang.reflect.Modifier.isStatic(
                            f.getModifiers())) continue;
                    f.setAccessible(true);
                    Object v = f.get(minecraft.screen);
                    if (v instanceof List) {
                        for (Object w : (List) v) {
                            if (w != null && w.getClass()
                                    .getName().contains(
                                            "Button")) buttons++;
                        }
                    } else if (v != null && v.getClass()
                            .getName().contains("Button")) {
                        buttons++;
                    }
                }
            }
            sb.append(" buttons=").append(buttons);
            AbstractTexture wt = minecraft.getTextureManager()
                    .getTexture(new ResourceLocation("minecraft",
                            "textures/gui/widgets.png"));
            sb.append(" widgetsId=")
              .append(wt == null ? "null" : "" + wt.getId())
              .append(" provenWidgets=")
              .append(TitleSections.widgetsTextureId());
        } catch (Throwable t) {
            sb.append(" probeErr=").append(t);
        }
        return sb.toString();
    }

    /**
     * Render the real current screen (TitleScreen, then wherever
     * taps take it) the way Minecraft's GUI pass does: ortho over
     * GUI-scaled coordinates, PoseStack, mouse in GUI coords.
     * Screen tick runs at vanilla 20 tps. Transitions are logged
     * into the copyable log the frame after the tap lands.
     */
    private static boolean isWorldStartTap(String screen) {
        int guiW = minecraft.getWindow().getGuiScaledWidth();
        int guiH = minecraft.getWindow().getGuiScaledHeight();
        double scale = minecraft.getWindow().getGuiScale();
        double[] press = GLFW.peekInjectPress();
        if (press == null) return false;
        double mx = scale > 0 ? press[0] / scale : 0;
        double my = scale > 0 ? press[1] / scale : 0;
        if ("ConfirmScreen".equals(screen)) return mx < guiW / 2;
        if ("CreateWorldScreen".equals(screen)
                || "SelectWorldScreen".equals(screen)) {
            return mx < guiW / 2 && my > guiH * 0.75;
        }
        return false;
    }

    /**
     * Round 36 invisible world-load coordinator. Brandon:
     * vanilla loading only - NO custom overlay/bar drawn.
     * This runs at the top of renderScreen, then the vanilla
     * screen/overlay renders exactly as usual. It only:
     * serializes heavy restore before dispatch, starts the
     * world-load thread once, budgets client tasks, and logs
     * watchdog stage lines (invisible, COPY LOGS/result.txt).
     */
    // Round 43: replaces Thread.yield spin in
    // Minecraft.doLoadLevel (bytecode patch in build.gradle).
    public static int processorCount() { return 3; }

    // Round 55: Java 8 unsigned helpers missing in rt.
    // Chunk gen BitStorage.cellIndex crashed on
    // Integer.toUnsignedLong.
    public static long intToUnsignedLong(int x) {
        return x & 0xffffffffL;
    }
    public static String intToUnsignedString(int x) {
        return Long.toString(x & 0xffffffffL);
    }
    public static String intToUnsignedString(int x, int radix) {
        return Long.toString(x & 0xffffffffL, radix);
    }
    public static int intParseUnsignedInt(String s) {
        long v = Long.parseLong(s);
        if (v < 0 || v > 0xffffffffL)
            throw new NumberFormatException(s);
        return (int) v;
    }
    public static int intParseUnsignedInt(String s, int radix) {
        long v = Long.parseLong(s, radix);
        if (v < 0 || v > 0xffffffffL)
            throw new NumberFormatException(s);
        return (int) v;
    }
    public static int intDivideUnsigned(int a, int b) {
        return (int) ((a & 0xffffffffL) / (b & 0xffffffffL));
    }
    public static int intRemainderUnsigned(int a, int b) {
        return (int) ((a & 0xffffffffL) % (b & 0xffffffffL));
    }
    public static int intCompareUnsigned(int a, int b) {
        long x = a & 0xffffffffL, y = b & 0xffffffffL;
        return x < y ? -1 : (x == y ? 0 : 1);
    }
    public static String longToUnsignedString(long x) {
        if (x >= 0) return Long.toString(x);
        long q = (x >>> 1) / 5, r = x - q * 10;
        return Long.toString(q) + Long.toString(r);
    }
    public static String longToUnsignedString(long x, int radix) {
        if (x >= 0) return Long.toString(x, radix);
        long q = (x >>> 1) / (radix >>> 1);
        if (radix % 2 == 1) q = (x - radix) / radix;
        long r = x - q * radix;
        return Long.toString(q, radix) + Long.toString(r, radix);
    }
    public static long longParseUnsignedLong(String s) {
        return longParseUnsignedLong(s, 10);
    }
    public static long longParseUnsignedLong(String s, int radix) {
        long v = 0;
        for (int i = 0; i < s.length(); i++) {
            int d = Character.digit(s.charAt(i), radix);
            if (d < 0) throw new NumberFormatException(s);
            v = v * radix + d;
        }
        return v;
    }
    public static long longDivideUnsigned(long a, long b) {
        if (b < 0) return a < 0 && a >= b ? 1 : 0;
        if (a >= 0) return a / b;
        long q = ((a >>> 1) / b) << 1;
        long r = a - q * b;
        return r < 0 || r >= b ? q + 1 : q;
    }
    public static long longRemainderUnsigned(long a, long b) {
        return a - longDivideUnsigned(a, b) * b;
    }
    public static int longCompareUnsigned(long a, long b) {
        return a == b ? 0 : ((a < b) ^ (a < 0) ^ (b < 0) ? -1 : 1);
    }

    // Round 54: RoboVM rt has no RSA KeyPairGenerator.
    // IntegratedServer.initServer crashes generating
    // its login-encryption keypair. Singleplayer never
    // uses it; return a stub pair.
    public static java.security.KeyPair fakeKeyPair() {
        java.security.PublicKey pub = new java.security.PublicKey() {
            public String getAlgorithm() { return "RSA"; }
            public String getFormat() { return "X.509"; }
            public byte[] getEncoded() { return new byte[0]; }
        };
        java.security.PrivateKey priv = new java.security.PrivateKey() {
            public String getAlgorithm() { return "RSA"; }
            public String getFormat() { return "PKCS#8"; }
            public byte[] getEncoded() { return new byte[0]; }
        };
        return new java.security.KeyPair(pub, priv);
    }

    // Round 63: DataFixerUpper bootstrap (Worker-Bootstrap
    // PointFreeRule/TypeRewriteRule hashCode) never finishes
    // on XR and allocates through world load (round 62 mem
    // 1368->1541MB at LevelLoadingScreen). Same-version
    // 1.16.5 singleplayer needs no fixes: build.gradle
    // patches DataFixers.createFixerUpper() to return this
    // identity fixer, so no builder/bootstrap tasks exist.
    // Older-version data is passed through unfixed and
    // logged once - guard, not silent.
    private static volatile boolean identityDfuLogged;
    public static java.util.concurrent.Executor
            droppingExecutor() {
        // DFU optimization tasks dropped: never run, so
        // Worker-Bootstrap stops burning. Schemas/types
        // still register synchronously in addFixers.
        return new java.util.concurrent.Executor() {
            public void execute(Runnable r) {}
        };
    }
    public static com.mojang.datafixers.DataFixer
            wrapDataFixer(
                    final com.mojang.datafixers.DataFixer real) {
        return new com.mojang.datafixers.DataFixer() {
            public <T> com.mojang.serialization.Dynamic<T> update(
                    com.mojang.datafixers.DSL.TypeReference type,
                    com.mojang.serialization.Dynamic<T> input,
                    int version, int newVersion) {
                if (version < newVersion
                        && !identityDfuLogged) {
                    identityDfuLogged = true;
                    plog("round63 identity DFU: skipping fix "
                            + version + "->" + newVersion
                            + " type=" + type
                            + " (older-version data unfixed)\n");
                }
                return input;
            }
            public com.mojang.datafixers.schemas.Schema
                    getSchema(int version) {
                return real.getSchema(version);
            }
        };
    }

    // Round 64: DefaultChannelId clinit (MAC/process-id/
    // logger discovery) dies on RoboVM; AbstractChannel
    // .newId patched in build.gradle to this deterministic
    // in-process id for the singleplayer memory channel.
    private static final java.util.concurrent.atomic.AtomicInteger
            channelIdSeq =
            new java.util.concurrent.atomic.AtomicInteger();
    public static io.netty.channel.ChannelId newChannelId() {
        final int seq = channelIdSeq.getAndIncrement();
        plog("round64 channel id seq=" + seq
                + " memUsedMB=" + memUsedMb() + "\n");
        return new io.netty.channel.ChannelId() {
            public String asShortText() {
                return "bakecraft-" + seq;
            }
            public String asLongText() {
                return "bakecraft-channel-" + seq;
            }
            public int compareTo(
                    io.netty.channel.ChannelId other) {
                return asLongText().compareTo(
                        other.asLongText());
            }
            public String toString() { return asShortText(); }
        };
    }
    private static String levelPlayerState() {
        try {
            Object level = minecraft.getClass()
                    .getField("level").get(minecraft);
            Object player = minecraft.getClass()
                    .getField("player").get(minecraft);
            return "level=" + (level != null)
                    + " player=" + (player != null)
                    + " memUsedMB=" + memUsedMb();
        } catch (Throwable t) {
            return "level=? player=? memUsedMB="
                    + memUsedMb();
        }
    }

    // Round 63 font: after heavy, close FontSet glyph
    // textures, clear stitched glyphs, restitch digits/%
    // by drawing offscreen on main thread. Logs atlas ids
    // before/after so XR log proves new upload.
    private static String fontAtlasIds(Object fontManager)
            throws Exception {
        StringBuilder sb = new StringBuilder();
        java.lang.reflect.Field fsField = fontManager
                .getClass().getDeclaredField("fontSets");
        fsField.setAccessible(true);
        java.util.Map sets = (java.util.Map) fsField
                .get(fontManager);
        for (Object set : sets.values()) {
            java.lang.reflect.Field tField = set.getClass()
                    .getDeclaredField("textures");
            tField.setAccessible(true);
            for (Object tex : (java.util.List) tField.get(set)) {
                java.lang.reflect.Method getId = tex.getClass()
                        .getMethod("getId");
                sb.append(getId.invoke(tex)).append(',');
            }
        }
        return sb.toString();
    }

    private static void rebuildFontGlyphs() throws Exception {
        Object fm = findFieldOfType(minecraft,
                "net.minecraft.client.gui.font.FontManager");
        if (fm == null) {
            plog("round63 font rebuild: no FontManager\n");
            return;
        }
        String before = fontAtlasIds(fm);
        java.lang.reflect.Field fsField = fm.getClass()
                .getDeclaredField("fontSets");
        fsField.setAccessible(true);
        java.util.Map sets = (java.util.Map) fsField.get(fm);
        for (Object set : sets.values()) {
            java.lang.reflect.Field tField = set.getClass()
                    .getDeclaredField("textures");
            tField.setAccessible(true);
            java.util.List textures =
                    (java.util.List) tField.get(set);
            for (Object tex : textures) {
                try {
                    tex.getClass().getMethod("close")
                            .invoke(tex);
                } catch (Throwable ignored) {}
            }
            textures.clear();
            java.lang.reflect.Field gField = set.getClass()
                    .getDeclaredField("glyphs");
            gField.setAccessible(true);
            ((java.util.Map) gField.get(set)).clear();
        }
        // Restitch digits/%/letters into fresh FontTexture.
        PoseStack pose = new PoseStack();
        minecraft.font.draw(pose,
                "0123456789%Loading terrain",
                -400f, -400f, 0xFFFFFF);
        plog("round63 font rebuilt atlasBefore=" + before
                + " atlasAfter=" + fontAtlasIds(fm)
                + " width=" + minecraft.font.width("100%")
                + " memUsedMB=" + memUsedMb() + "\n");
    }

    public static void yieldSleep() {
        stage("doLoadLevel-wait");
        // Round 60: heavy apply queue stuck at 12 during
        // doLoadLevel, Item/Block gated, memory 1.46GB.
        // Pump apply on main while waiting server.
        try { pumpHeavyRestore(); } catch (Throwable ignored) {}
        // Round 75: Buffet/normal world gen climbs past
        // 1.4GB before join (round73 superflat joined at
        // ~850MB). Collect throttled while waiting so
        // chunk-gen garbage does not jetsam the load.
        long nowGc = System.currentTimeMillis();
        if (nowGc - lastLoadGcMs > 5000L
                && memUsedMb() > 1050L) {
            lastLoadGcMs = nowGc;
            System.gc();
            plog("round75 load gc memUsedMB=" + memUsedMb()
                    + " deferredParked="
                    + heavyApplyQueue.size() + "\n");
        }
        // Round 61 font: createFont only made a new Font
        // wrapper over same FontSet, it never re-uploaded
        // glyphs. Heavy no longer reruns FontManager, so
        // proven menu atlas stays alive. Just re-register
        // proven GUI textures after heavy TextureManager.
        if (!fontRefreshed && "done".equals(heavyRestoreState)) {
            fontRefreshed = true;
            try {
                rebuildFontGlyphs();
            } catch (Throwable t) {
                plog("FAIL round63 font rebuild\n"
                        + VanillaSections.trace(t));
            }
        }
        try { Thread.sleep(50L); }
        catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static void serviceWorldLoad() {
        long nowMs = System.currentTimeMillis();
        stage("world-load-service");
        if (worldLoadDone) {
            worldLoadRunning = false;
            worldLoadDone = false;
            worldLoadDoneMs = nowMs;
            if (progress != null) progress.line(
                    "world-load stage=done from=" + worldLoadFrom
                    + " to=" + screenName() + " elapsedMs="
                    + (nowMs - worldLoadStartMs)
                    + " heavy=" + heavyRestoreState
                    + " round64 handoff " + levelPlayerState()
                    + "\n");
            watchdogAppend("world-load done at " + nowMs
                    + " to=" + screenName() + "\n");
            if (worldLoadFailure != null) {
                if (progress != null) progress.line(
                        "FAIL world-load from=" + worldLoadFrom
                        + " to=" + screenName() + "\n"
                        + VanillaSections.trace(worldLoadFailure));
                worldLoadFailure = null;
                try {
                    if (worldLoadBeforeScreen != null)
                        minecraft.setScreen(
                                worldLoadBeforeScreen);
                    else minecraft.setScreen(new TitleScreen());
                } catch (Throwable t2) {
                    if (progress != null) progress.line(
                            "FAIL world-load restore\n"
                            + VanillaSections.trace(t2));
                }
            }
            return;
        }
        if (nowMs - worldLoadWatchdogMs >= 5000L) {
            worldLoadWatchdogMs = nowMs;
            if (progress != null) progress.line(
                    "world-load stage=waiting from=" + worldLoadFrom
                    + " screen=" + screenName() + " elapsedMs="
                    + (nowMs - worldLoadStartMs)
                    + " heavy=" + heavyRestoreState
                    + " " + heavyProgress()
                    + " threadStarted=" + worldLoadThreadStarted
                    + " memFreeMB=" + memFreeMb() + "\n");
        }
        if (!worldLoadThreadStarted) {
            // Serialize: heavy-restore apply (GL/texture work
            // on main) must finish before createLevel runs on
            // the world-load thread against the same managers.
            // Round 35 ran both concurrently -> main froze.
            // Round 39: Proceed must not re-enter the heavy
            // gate. Create already waited for heavy restore
            // before ConfirmScreen appeared; gating Proceed
            // again held the tap invisibly for another 20s
            // (XR: Proceed did nothing). Dispatch now.
            // Round 43: watchdog Dec 31 showed main spinning
            // in Minecraft.doLoadLevel Thread.yield for 75s+
            // on ProgressScreen while ModelManager heavy
            // prepare + 5 DataFixerUpper bootstrap workers
            // saturated the A12. Dispatching after only 5s
            // made world load compete with heavy restore.
            // Hold the tap until heavy restore finishes, but
            // round 44 XR proved ModelManager prepare does
            // not finish within 120s on the A12 (gate held,
            // input dropped, still incomplete). Cap gate at
            // 30s head start, then dispatch anyway; repeat
            // input is dropped while waiting (round 44) and
            // doLoadLevel sleeps instead of spinning.
            if (heavyRestoreFuture != null
                    && !"ConfirmScreen".equals(worldLoadFrom)
                    && nowMs - worldLoadStartMs < 100000L) {
                pumpHeavyRestore();
                return;
            }
            if (heavyRestoreFuture != null
                    && progress != null) progress.line(
                    "world-load heavy-gate timeout, dispatching"
                    + " anyway heavy=" + heavyRestoreState
                    + "\n");
            // Round 57: native memory kill during chunk
            // gen. Cut render distance to 4 before dispatch.
            try {
                Object opts = minecraft.getClass()
                        .getField("options").get(minecraft);
                opts.getClass().getField("renderDistance")
                        .setInt(opts, 2);
                // Round 61: mipmaps off, atlas memory cut.
                try { opts.getClass().getField("mipmapLevels")
                        .setInt(opts, 0); } catch (Throwable ignored) {}
                System.gc();
                if (progress != null) progress.line(
                        "world-load renderDistance=2\n");
            } catch (Throwable ignored) {}
            worldLoadThreadStarted = true;
            // Round 51: held inject events drained on the
            // world-load thread never land (XR round 45:
            // dispatch done 805ms, still CreateWorldScreen;
            // desktop inject same). Drop held events, call
            // screen.mouseClicked directly like desktop
            // fallback that reached LevelLoadingScreen.
            heldWorldStartEvents = null;
            if (progress != null) progress.line(
                    "world-load stage=dispatch from="
                    + worldLoadFrom + " heavy="
                    + heavyRestoreState + " elapsedMs="
                    + (nowMs - worldLoadStartMs)
                    + " memUsedMB=" + memUsedMb()
                    + " queue=" + heavyApplyQueue.size()
                    + "\n");
            watchdogAppend("world-load dispatch at " + nowMs
                    + " from=" + worldLoadFrom + " heavy="
                    + heavyRestoreState + "\n");
            // Round 52: direct mouseClicked on world-load
            // thread hit Create (GenericDirtMessageScreen)
            // then died RenderSystem called from wrong
            // thread in Minecraft.forceSetScreen/runTick.
            // Click must land on render/main thread like
            // round 33. Gate/sleep/input-drop protections
            // stay; main blocks in doLoadLevel managedBlock
            // while vanilla ProgressScreen renders.
            try {
                Screen s = minecraft.screen;
                boolean hit = s != null
                    && s.mouseClicked(
                        worldLoadPressGuiX,
                        worldLoadPressGuiY, 0);
                if (progress != null) progress.line(
                    "world-load direct mouseClicked main"
                    + " x=" + worldLoadPressGuiX
                    + " y=" + worldLoadPressGuiY
                    + " hit=" + hit
                    + " screen=" + screenName()
                    + "\n");
            } catch (Throwable th) {
                worldLoadFailure = th;
            }
            worldLoadDone = true;
            return;
        }
        // World thread running: budgeted client tasks only.
        // Heavy apply is NOT pumped concurrently anymore.
        pumpClientTasks(6L, "world-load");
    }

    public static boolean renderScreen(double seconds) {
        if (!minecraftReady()) return false;
        stage("frame-start");
        startWatchdog();
        // Round 36: invisible coordinator only; vanilla screen
        // below renders the loading UI (no custom overlay).
        if (worldLoadRunning) serviceWorldLoad();
        if (!screenTextureManagerRegistered) {
            // RenderType shard texture binds must resolve in the
            // client's own TextureManager once its font/screen
            // textures are the ones being drawn (before this, the
            // fake title text used Step7Sections' manager).
            bakecraft.shim.RenderShards.registerTextureManager(
                    minecraft.getTextureManager());
            screenTextureManagerRegistered = true;
        }
        // Round 11: dispatch queued touches HERE, inside the frame
        // guard, never in the UIKit callback (XR Singleplayer tap
        // crash). A throwing transition is logged with trace and
        // the title is restored instead of the app dying.
        String beforeInput = screenName();
        Screen beforeScreen = minecraft.screen;
        if (!worldLoadRunning && GLFW.injectQueueSize() > 0
                && "CreateWorldScreen".equals(beforeInput)
                && progress != null) {
            progress.line("create-world stage=dispatch"
                    + " heavyRestore=" + heavyRestoreState
                    + " memFreeMB=" + memFreeMb()
                    + " memMaxMB=" + memMaxMb() + "\n");
        }
        if (!worldLoadRunning && GLFW.injectQueueSize() > 0
                && progress != null) {
            // Flushed to result.txt by Main's Progress impl BEFORE
            // dispatch: if this transition native-crashes, the last
            // line on disk names the stage it died in.
            progress.line(">> input dispatch screen=" + beforeInput
                    + " queued=" + GLFW.injectQueueSize() + "\n");
        }
        if (!worldLoadRunning && GLFW.injectQueueSize() > 0
                && isWorldStartTap(beforeInput)) {
            worldLoadFrom = beforeInput;
            worldLoadBeforeScreen = beforeScreen;
            // Round 80: save/quit/reload. Per-load state
            // from the previous world must not leak into
            // the next load: levelReadyCached=true would
            // release deferred TextureManager applies
            // before the new level exists, lift/rd-raise
            // would never re-run, frame counters gate the
            // lift window. (Reload server crash itself was
            // ImageIO in updateStatusIcon, shimmed.)
            levelReadyCached = false;
            round72Lifted = false;
            round80RdRaised = false;
            fontRefreshed = false;
            inWorldFrames = 0;
            inWorldTicks = 0;
            inWorldFirstFrameLogged = false;
            worldLoadFailure = null;
            worldLoadDone = false;
            worldLoadThreadStarted = false;
            worldLoadRunning = true;
            worldLoadStartMs = System.currentTimeMillis();
            worldLoadWatchdogMs = worldLoadStartMs - 5000L;
            if (progress != null) progress.line(
                    "world-load stage=start from=" + beforeInput
                    + " queued=" + GLFW.injectQueueSize()
                    + " press=" + java.util.Arrays.toString(
                            GLFW.peekInjectPress())
                    + " heavy=" + heavyRestoreState + "\n");
            watchdogAppend("world-load start at "
                    + worldLoadStartMs + " from=" + beforeInput
                    + " heavy=" + heavyRestoreState + "\n");
            double[] wp = GLFW.peekInjectPress();
            double ws = minecraft.getWindow().getGuiScale();
            if (wp != null && ws > 0) {
                worldLoadPressGuiX = wp[0] / ws;
                worldLoadPressGuiY = wp[1] / ws;
            }
            heldWorldStartEvents = GLFW.takeInjectQueue();
            serviceWorldLoad();
        }
        // While the world-load THREAD runs, queued input must
        // not dispatch into a half-loaded client. But while
        // only WAITING for heavy restore (thread not started,
        // round 38), buttons stay alive: the world-start tap
        // is held out of the queue, repeat world-start taps
        // are dropped (dispatching one on main would freeze
        // createLevel), everything else dispatches normally,
        // and navigating away cancels the pending load.
        boolean waitingForHeavy = worldLoadRunning
                && !worldLoadThreadStarted;
        // Round 44: watchdog Dec 31 round 43 proved a repeat
        // Create press still reached drainInjected on main
        // while waiting (stack: renderScreen drainInjected ->
        // MouseHandler -> CreateWorldScreen.onCreate ->
        // doLoadLevel freeze), despite dropFirstPress. While
        // waiting for heavy, dispatch NO input at all: drop
        // queued events, keep rendering + COPY LOGS alive.
        // Gate is max 180s and waiting logs every 5s.
        if (waitingForHeavy && GLFW.injectQueueSize() > 0) {
            GLFW.takeInjectQueue();
            if (progress != null) progress.line(
                    "world-load input dropped while waiting"
                    + " screen=" + beforeInput + " heavy="
                    + heavyRestoreState + "\n");
        }
        if (!worldLoadRunning) {
        GLFW.drainInjected();
        Throwable injectFail = GLFW.takeInjectFailure();
        if (injectFail != null) {
            if (progress != null) progress.line(
                    "FAIL screen-transition from=" + beforeInput
                    + " to=" + screenName() + "\n"
                    + VanillaSections.trace(injectFail));
            // Restore the screen the tap came from (Create
            // World failure must not dump user to title).
            try {
                if (beforeScreen != null)
                    minecraft.setScreen(beforeScreen);
                else minecraft.setScreen(new TitleScreen());
            } catch (Throwable t2) {
                if (progress != null) progress.line(
                        "FAIL screen-transition restore\n"
                        + VanillaSections.trace(t2));
            }
        }
        }
        if (waitingForHeavy
                && !screenName().equals(worldLoadFrom)) {
            if (progress != null) progress.line(
                    "world-load cancelled from=" + worldLoadFrom
                    + " to=" + screenName()
                    + " (navigated away while waiting)\n");
            worldLoadRunning = false;
            heldWorldStartEvents = null;
        }
        String now = screenName();
        if (!now.equals(lastScreenName)) {
            lastScreenName = now;
            if (progress != null) {
                progress.line("step7 screen -> " + now + "\n");
                if ("CreateWorldScreen".equals(now)
                        || now.contains("Level")
                        || now.contains("Loading")) {
                    progress.line("create-world stage=screen:"
                            + now + " heavyRestore="
                            + heavyRestoreState
                            + " memUsedMB=" + memUsedMb()
                            + " queue=" + heavyApplyQueue.size()
                            + " deferredTex="
                            + deferredTextureApplies.get()
                            + " memFreeMB=" + memFreeMb()
                            + " memMaxMB=" + memMaxMb() + "\n");
                }
            }
            if ("CreateWorldScreen".equals(now)
                    || "SelectWorldScreen".equals(now)) {
                startHeavyRestore();
            }
        }
        if (!worldLoadThreadStarted) pumpHeavyRestore();
        // Round 62: once level+player exist, drain deferred
        // TextureManager applies budgeted per frame.
        else if (!heavyApplyQueue.isEmpty() && levelReady())
            pumpHeavyRestore();
        // Drain the client's own task queue like its run loop
        // does: resource-reload apply stages (and the
        // LoadingOverlay clear) are queued on Minecraft's
        // executor, and MouseHandler ignores screen clicks while
        // an overlay is up. Without this the real TitleScreen
        // renders but Singleplayer taps do nothing (desktop
        // round 8: tap -> TitleScreen).
        // Round 71: round70 XR stuck LevelLoading 100%,
        // listener=ClientPacketListener recv9 then recv0,
        // level/player false, server stopServer/saveAll.
        // Round70 terrain code is inWorld-gated and never
        // ran pre-join; join packets (handleLogin/keepalive
        // via ensureRunningOnSameThread) queue as client
        // tasks behind video-settings texture reload work,
        // pumped only 8ms/frame, so server login/keepalive
        // timed out and integrated server stopped. During
        // join, connection+client tasks get priority:
        // tick, pump 40ms, tick again, every frame.
        if (worldLoadThreadStarted && !inWorld()) {
            tickPendingConnection();
            pumpClientTasks(40L, "join");
            tickPendingConnection();
        } else if (!waitingForHeavy) {
            pumpClientTasks(8L, "frame");
            if (worldLoadThreadStarted)
                tickPendingConnection();
        }
        // Round 66: in-world, minecraft.tick() ticks screen,
        // gui, gameMode, levelRenderer, level entities and
        // pendingConnection itself; don't double-tick screen.
        drainTouchControls();
        boolean inWorldNow = inWorld();
        float inWorldPartial = 1.0f;
        if (inWorldNow) {
            inWorldPartial = tickInWorld();
        } else {
            long nowMs = System.currentTimeMillis();
            if (nowMs - lastScreenTickMs >= 50L) {
                lastScreenTickMs = nowMs;
                stage("screen-tick-" + screenName());
                if (minecraft.screen != null)
                    minecraft.screen.tick();
                stage("screen-tick-done");
            }
        }
        // Round 38: start heavy restore at the title screen
        // (once light init is done) instead of on
        // Create/Select entry. ModelManager prepare takes
        // 15s+ on XR; starting on Create meant Brandon's
        // Create tap always hit the gate. Vanilla reloads
        // everything before title anyway - this is the same
        // work, just not blocking the title from appearing.
        if (initDone && "not-started".equals(heavyRestoreState))
            startHeavyRestore();
        ensureTitlePanorama();
        int guiW = minecraft.getWindow().getGuiScaledWidth();
        int guiH = minecraft.getWindow().getGuiScaledHeight();
        boolean titleScreen =
                minecraft.screen instanceof TitleScreen;
        if (titleScreen) {
            // Round 19: fake-title order that was XR-proven
            // round 10 (init still waiting then, so Main drew
            // cube+logo+text; real TitleScreen from round 12
            // lost panorama AND logo, splash/buttons fine).
            int errBeforeCube = GL11.glGetError();
            renderPanorama(guiW, guiH, seconds);
            cubeFfDiag = GL11.ffDiag()
                    + " errBefore=0x"
                    + Integer.toHexString(errBeforeCube)
                    + " errAfterCube=0x"
                    + Integer.toHexString(GL11.glGetError());
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);
            if (!titleProbeLogged) cubePixel = pixelProbe();
        }
        // Round 67: in-world GameRenderer owns projection/state;
        // gui-ortho here disabled depth/cull before level draw.
        if (!inWorldNow) applyGuiOrtho();
        if (titleScreen) {
            // Round 22: logo BEFORE the real screen so vanilla
            // splash (drawn inside screen.render) paints over
            // it; round 19-21 drew logo after and it covered
            // the yellow splash text on XR.
            TitleSections.renderLogoOnly(guiW, guiH);
            applyGuiOrtho();
        }
        double scale = minecraft.getWindow().getGuiScale();
        int mouseX = scale > 0 ? (int) (GLFW.cursorX() / scale) : 0;
        int mouseY = scale > 0 ? (int) (GLFW.cursorY() / scale) : 0;
        PoseStack pose = new PoseStack();
        if (inWorldNow) {
            // GameRenderer.render draws level + HUD + overlay
            // + screen; our gui-ortho above is overwritten by
            // its own projection setup, same as vanilla.
            renderInWorld(inWorldPartial);
            // Round 79: overlay drawn inside renderInWorld
            // (main target, pre-blit), not here post-blit.
        } else {
            stage("screen-render-" + screenName());
            if (minecraft.screen != null)
                minecraft.screen.render(pose, mouseX, mouseY,
                        1.0f);
            stage("screen-render-done");
        }
        if (titleScreen) {
            if (!titleProbeLogged) screenPixel = pixelProbe();
            if (!titleProbeLogged && progress != null) {
                titleProbeLogged = true;
                AbstractTexture clientLogo = minecraft
                        .getTextureManager().getTexture(
                                new ResourceLocation("minecraft",
                                        "textures/gui/title"
                                                + "/minecraft.png"));
                progress.line("title probe patchOk="
                        + panoramaPatchOk
                        + " cubeTex=" + panoramaTex[0] + ","
                        + panoramaTex[1] + "," + panoramaTex[2]
                        + "," + panoramaTex[3] + ","
                        + panoramaTex[4] + "," + panoramaTex[5]
                        + " ready=" + panoramaReady
                        + " logoTex=" + TitleSections.logoTextureId()
                        + " editionTex="
                        + TitleSections.editionTextureId()
                        + " clientLogoId=" + (clientLogo == null
                                ? "null" : "" + clientLogo.getId())
                        + " pxCube=" + cubePixel
                        + " pxScreen=" + screenPixel
                        + " gradSuppressed="
                        + titleGradientSuppressed
                        + " cubeFf=[" + cubeFfDiag + "]"
                        + " ff=" + GL11.ffDiag()
                        + " glErr=0x" + Integer.toHexString(
                                GL11.glGetError()) + "\n");
            }
        }
        // LoadingOverlay only clears (onFinish + setOverlay
        // null) from its render once the reload future lands and
        // the fade completes; MouseHandler ignores screen clicks
        // while it is up, so it must render every frame.
        if (!inWorldNow && minecraft.getOverlay() != null) {
            stage("overlay-render");
            minecraft.getOverlay().render(pose, mouseX, mouseY, 1.0f);
            stage("overlay-render-done");
        }
        RenderSystem.disableBlend();
        return true;
    }

    /**
     * Desktop pre-flight only: synthetic tap on the real
     * Singleplayer button (centre of the first title button, in
     * drawable pixels) through the same GLFW inject path UIKit
     * touches use, then one render so the transition logs.
     * Returns the resulting screen name.
     */
    /** Desktop only: existing save so tap takes SelectWorld path. */
    public static void createDesktopTestSave() throws Exception {
        File dir = new File(new File(
                minecraft.gameDirectory, "saves"), "BakeCraftTest");
        dir.mkdirs();
        net.minecraft.nbt.CompoundTag data =
                new net.minecraft.nbt.CompoundTag();
        data.putString("LevelName", "BakeCraftTest");
        data.putInt("GameType", 0);
        data.putInt("DataVersion", 2586);
        data.putLong("LastPlayed", System.currentTimeMillis());
        data.putLong("RandomSeed", 12345L);
        net.minecraft.nbt.CompoundTag version =
                new net.minecraft.nbt.CompoundTag();
        version.putInt("Id", 2586);
        version.putString("Name", "1.16.5");
        version.putBoolean("Snapshot", false);
        data.put("Version", version);
        net.minecraft.nbt.CompoundTag root =
                new net.minecraft.nbt.CompoundTag();
        root.put("Data", data);
        net.minecraft.nbt.NbtIo.writeCompressed(root,
                new File(dir, "level.dat"));
    }

    private static int widgetInt(Object w, String name)
            throws Exception {
        for (Class c = w.getClass(); c != null;
                c = c.getSuperclass()) {
            try {
                java.lang.reflect.Field f =
                        c.getDeclaredField(name);
                f.setAccessible(true);
                return f.getInt(w);
            } catch (NoSuchFieldException ignored) {}
        }
        throw new NoSuchFieldException(name);
    }

    /** Desktop only: tap a button by visible text via GLFW inject. */
    public static boolean desktopTapButton(String text)
            throws Exception {
        if (!minecraftReady() || minecraft.screen == null)
            return false;
        double scale = minecraft.getWindow().getGuiScale();
        for (Class c = minecraft.screen.getClass(); c != null;
                c = c.getSuperclass()) {
            for (java.lang.reflect.Field f
                    : c.getDeclaredFields()) {
                if (java.lang.reflect.Modifier.isStatic(
                        f.getModifiers())) continue;
                f.setAccessible(true);
                Object v = f.get(minecraft.screen);
                java.util.List items = v instanceof List
                        ? (List) v
                        : java.util.Collections.singletonList(v);
                for (Object w : items) {
                    if (w == null) continue;
                    String msg = null;
                    try {
                        Object m = w.getClass().getMethod(
                                "getMessage").invoke(w);
                        if (m != null) {
                            try {
                                msg = String.valueOf(m.getClass()
                                        .getMethod("getString")
                                        .invoke(m));
                            } catch (Throwable ignored2) {
                                msg = m.toString();
                            }
                        }
                    } catch (Throwable ignored) {}
                    if (msg == null || !msg.contains(text))
                        continue;
                    int x = widgetInt(w, "x");
                    int y = widgetInt(w, "y");
                    int wid = widgetInt(w, "width");
                    int hei = widgetInt(w, "height");
                    double px = (x + wid / 2) * scale;
                    double py = (y + hei / 2) * scale;
                    String active = "?";
                    try {
                        active = String.valueOf(widgetInt(w,
                                "active"));
                    } catch (Throwable ignored3) {
                        try {
                            java.lang.reflect.Field af =
                                    w.getClass().getField("active");
                            active = String.valueOf(
                                    af.getBoolean(w));
                        } catch (Throwable ignored4) {}
                    }
                    if (progress != null) progress.line(
                            "desktop tap button '" + text
                            + "' msg=" + msg + " at=" + px
                            + "," + py + " gui=" + (x + wid / 2)
                            + "," + (y + hei / 2)
                            + " active=" + active + " screen="
                            + screenName() + "\n");
                    GLFW.injectMouseButton(0, GLFW.GLFW_PRESS,
                            px, py);
                    GLFW.injectMouseButton(0, GLFW.GLFW_RELEASE,
                            px, py);
                    // No renderScreen here: desktop flow thread
                    // injects, main thread renders (RenderSystem
                    // wrong-thread otherwise, run 131 desktop).
                    return true;
                }
            }
        }
        if (progress != null) progress.line(
                "desktop tap button NOT FOUND '" + text
                + "' screen=" + screenName() + "\n");
        return false;
    }

    /** Desktop only: direct CreateWorldScreen.mouseClicked. */
    public static boolean desktopDirectClickCreate()
            throws Exception {
        if (!minecraftReady() || minecraft.screen == null)
            return false;
        int guiW = minecraft.getWindow().getGuiScaledWidth();
        int guiH = minecraft.getWindow().getGuiScaledHeight();
        double x = guiW / 2 - 80;
        double y = guiH - 28 + 10;
        if (progress != null) progress.line(
                "desktop direct mouseClicked gui=" + x + "," + y
                    + " screen=" + screenName() + "\n");
        return minecraft.screen.mouseClicked(x, y, 0);
    }

    public static String desktopTapSingleplayer() throws Exception {
        if (!minecraftReady()) return "none";
        // Wait for the initial resource reload / LoadingOverlay
        // to clear, as XR frames would over the first seconds.
        for (int i = 0; i < 600 && minecraft.getOverlay() != null; i++) {
            renderScreen(1.0);
            Thread.sleep(50L);
        }
        if (progress != null) {
            progress.line("step7 overlay after wait="
                    + (minecraft.getOverlay() == null ? "none"
                            : minecraft.getOverlay().getClass()
                                    .getSimpleName()) + "\n");
        }
        int guiW = minecraft.getWindow().getGuiScaledWidth();
        int guiH = minecraft.getWindow().getGuiScaledHeight();
        double scale = minecraft.getWindow().getGuiScale();
        double x = (guiW / 2) * scale;
        double y = (guiH / 4 + 48 + 10) * scale;
        GLFW.injectMouseButton(0, GLFW.GLFW_PRESS, x, y);
        GLFW.injectMouseButton(0, GLFW.GLFW_RELEASE, x, y);
        renderScreen(1.0);
        return screenName();
    }
}
