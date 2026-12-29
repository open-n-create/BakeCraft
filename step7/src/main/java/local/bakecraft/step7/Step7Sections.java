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
import net.minecraft.client.gui.font.FontManager;
import net.minecraft.client.main.GameConfig;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.VanillaPackResources;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.SimpleReloadableResourceManager;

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

    public static boolean panoramaReady() { return panoramaReady; }
    public static boolean fontReady() { return font != null; }

    private static void section(VanillaSections.Progress p, String name, Section s) {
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
     * walk, though, opens a zip FileSystem over the jar URL — desktop
     * has that, RoboVM does not (our java.nio.file zipfs throws).
     * FontManager reload lists font/*.json through that walk, so
     * answer the listing directly for the font files we bake in.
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
                textures = new TextureManager(resources);
                AbstractTexture logo = textures.getTexture(new ResourceLocation(
                        "minecraft", "textures/gui/title/minecraft.png"));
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
        section(p, "step7-minecraft-init", new Section() {
            public String run() throws Exception {
                final GameConfig config = buildConfig();
                final Throwable[] failure = new Throwable[1];
                final Minecraft[] made = new Minecraft[1];
                Thread probe = new Thread(new Runnable() {
                    public void run() {
                        try {
                            // Constructor asserts the render thread
                            // (RenderTarget at Minecraft.<init>:480);
                            // claim it for the probe, restored below.
                            RenderSystem.initRenderThread();
                            made[0] = new Minecraft(config);
                        } catch (Throwable t) {
                            failure[0] = t;
                        }
                    }
                }, "bakecraft-minecraft-init-probe");
                probe.setDaemon(true);
                probe.start();
                probe.join(25000L);
                RenderSystem.initRenderThread();
                if (probe.isAlive()) {
                    StringBuilder sb = new StringBuilder(
                            "step7 minecraft-init STILL RUNNING after 25s, stack:\n");
                    StackTraceElement[] stack = probe.getStackTrace();
                    for (int i = 0; i < Math.min(stack.length, 18); i++) {
                        sb.append("  at ").append(stack[i]).append('\n');
                    }
                    return sb.toString().trim();
                }
                if (failure[0] != null) {
                    return "step7 minecraft-init stopped at:\n"
                            + VanillaSections.trace(failure[0]).trim();
                }
                Minecraft mc = made[0];
                String out = "step7 minecraft-init CONSTRUCTED font=" + (mc.font != null)
                        + " window=" + (mc.getWindow() != null)
                        + " resources=" + (mc.getResourceManager() != null);
                try { mc.stop(); } catch (Throwable ignored) {}
                return out;
            }
        });
    }

    private static GameConfig buildConfig() {
        File home = new File(System.getProperty("user.home"), "Documents");
        File gameDir = new File(home, "bakecraft");
        File assetsDir = new File(gameDir, "assets");
        File resourcePackDir = new File(gameDir, "resourcepacks");
        gameDir.mkdirs();
        assetsDir.mkdirs();
        resourcePackDir.mkdirs();
        User user = new User("Brandon", "00000000-0000-0000-0000-000000000000",
                "0", "legacy");
        return new GameConfig(
                new GameConfig.UserData(user, new PropertyMap(),
                        new PropertyMap(), Proxy.NO_PROXY),
                new DisplayData(854, 480, java.util.OptionalInt.empty(),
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
        RenderSystem.matrixMode(GL11.GL_PROJECTION);
        RenderSystem.loadIdentity();
        double aspect = guiH == 0 ? 1.0 : (double) guiW / (double) guiH;
        double f = 0.1 * Math.tan(Math.toRadians(60.0));
        GL11.glFrustum(-f * aspect, f * aspect, -f, f, 0.1, 10.0);
        RenderSystem.matrixMode(GL11.GL_MODELVIEW);
        RenderSystem.loadIdentity();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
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
}
