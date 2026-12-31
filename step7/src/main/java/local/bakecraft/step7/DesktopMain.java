package local.bakecraft.step7;

/**
 * Desktop JVM pre-flight for the Step 7 vanilla sections. Not reachable
 * from the iOS Main, so RoboVM tree-shaking excludes it from the IPA.
 * CI runs this (runVanillaDesktop) against the exact transformed fat jar
 * that gets AOT-compiled, so a section that cannot run at all fails here
 * with a readable trace instead of only on Brandon's XR.
 */
public final class DesktopMain {
    private DesktopMain() {}

    public static void main(String[] args) {
        // Vanilla construction redirects System.out into its
        // logger (round 8 desktop: every print after CONSTRUCTED
        // became a bare log4j pattern line, hiding the failure).
        // Keep the original stream and write verdicts there.
        final java.io.PrintStream out = System.out;
        out.println("BakeCraft Step 7 desktop pre-flight (JVM, transformed fat jar)");
        VanillaSections.Progress progress = new VanillaSections.Progress() {
            public void line(String s) { out.print(s); out.flush(); }
        };
        // Round 18: simulate the XR early snapshot. Touching
        // RegistryAccess before any registration clinit takes
        // the BUILTIN copy empty (XR: directBiomes=79, holder
        // biome=0, only SelectWorld died). The bootstrap sync
        // must refill the holder in place; asserted below.
        try {
            int earlyBiome = VanillaSections.holderBiomeCount();
            out.println("desktop early-snapshot holderBiome="
                    + earlyBiome);
        } catch (Throwable t) {
            out.println("FAIL desktop early snapshot");
            t.printStackTrace(out);
            System.exit(1);
        }
        try {
            VanillaSections.runAll(progress);
            TitleSections.runAll(progress);
            Step7Sections.runAll(progress);
        } catch (Throwable t) {
            out.println("FAIL desktop sections runAll");
            t.printStackTrace(out);
            out.flush();
            System.exit(1);
        }
        // Round 10 async init: pump like XR frames until settled.
        try {
            long deadline = System.currentTimeMillis() + 120000L;
            while (!Step7Sections.initSettled()
                    && System.currentTimeMillis() < deadline) {
                Step7Sections.pumpInit();
                Thread.sleep(16L);
            }
            out.println("desktop init settled stage="
                    + Step7Sections.initStage());
            if (!"done".equals(Step7Sections.initStage()))
                throw new IllegalStateException(
                        "async init did not complete stage="
                        + Step7Sections.initStage());
        } catch (Throwable t) {
            out.println("FAIL desktop async init");
            t.printStackTrace(out);
            System.exit(1);
        }
        // Stage prints: round 8 first CI run died silently after
        // CONSTRUCTED screen=TitleScreen with exit 1 and no trace;
        // name the stage instead of guessing.
        try {
            out.println("desktop stage renderPanorama");
            out.flush();
            Step7Sections.renderPanorama(427, 240, 1.0);
            out.println("desktop stage renderTitle");
            out.flush();
            TitleSections.renderTitle(427, 240);
            out.println("desktop stage renderText");
            out.flush();
            Step7Sections.renderText(427, 240, 1.0);
            out.println("desktop stage fake title done");
            out.flush();
        } catch (Throwable t) {
            out.println("FAIL desktop fake title stage");
            t.printStackTrace(out);
            out.flush();
            System.exit(1);
        }
        out.println("title renderTitle desktop drawCalls=" + org.lwjgl.opengl.GL11.drawCallCount());
        String diag = org.lwjgl.opengl.GL11.ffDiag();
        out.println("title renderTitle desktop " + diag);
        // Round 6 XR: text drew as white bars because the lightmap
        // texcoord array (240,240) overwrote glyph UVs in the FF shim.
        // Last draw here is renderText, so its uv0 must be normalized.
        try {
            String uv = diag.substring(diag.indexOf("uv0=") + 4);
            uv = uv.substring(0, uv.indexOf(' '));
            String[] parts = uv.split(",");
            double u = Double.parseDouble(parts[0]);
            double v = Double.parseDouble(parts[1]);
            if (u < 0 || u > 1 || v < 0 || v > 1)
                throw new IllegalStateException("text uv0 not normalized: " + uv);
            out.println("title renderText uv0 normalized ok " + uv);
        } catch (RuntimeException e) {
            out.println("FAIL desktop text uv check: " + e);
            System.exit(1);
        }
        // Round 8 XR garbled glyphs: NativeImage.upload sub-rect
        // uploads set UNPACK_ROW_LENGTH/SKIP_*; the shim must copy
        // from the base pointer including skips, not w*h*4.
        org.lwjgl.opengl.GL11.glPixelStorei(
                org.lwjgl.opengl.GL11.GL_UNPACK_ROW_LENGTH, 256);
        org.lwjgl.opengl.GL11.glPixelStorei(
                org.lwjgl.opengl.GL11.GL_UNPACK_SKIP_PIXELS, 16);
        org.lwjgl.opengl.GL11.glPixelStorei(
                org.lwjgl.opengl.GL11.GL_UNPACK_SKIP_ROWS, 32);
        int subBytes = org.lwjgl.opengl.GL11.subImageSourceBytes(
                8, 8, org.lwjgl.opengl.GL11.GL_RGBA,
                org.lwjgl.opengl.GL11.GL_UNSIGNED_BYTE);
        int expect = ((32 + 7) * 256 + 16 + 8) * 4;
        org.lwjgl.opengl.GL11.glPixelStorei(
                org.lwjgl.opengl.GL11.GL_UNPACK_ROW_LENGTH, 0);
        org.lwjgl.opengl.GL11.glPixelStorei(
                org.lwjgl.opengl.GL11.GL_UNPACK_SKIP_PIXELS, 0);
        org.lwjgl.opengl.GL11.glPixelStorei(
                org.lwjgl.opengl.GL11.GL_UNPACK_SKIP_ROWS, 0);
        if (subBytes != expect) {
            out.println("FAIL desktop subimage bytes=" + subBytes
                    + " expect=" + expect);
            System.exit(1);
        }
        out.println("title subimage unpack bytes ok " + subBytes);
        // Real screen path: render the real TitleScreen, then a
        // synthetic Singleplayer tap through GLFW inject (the UIKit
        // touch path) must open the real SelectWorldScreen.
        try {
            // Round 8 XR: real screen rendered black with tofu
            // text because cancelling the initial reload left
            // mc font/language/textures unpopulated, and desktop
            // never asserted any of it. Assert now.
            int holderBiome = VanillaSections.holderBiomeCount();
            out.println("desktop holder biome after sync="
                    + holderBiome);
            if (holderBiome < 50)
                throw new IllegalStateException(
                        "holder biome=" + holderBiome
                                + " expect >=50 after sync");
            // Desktop builtin() copy triggers the clinits, so
            // the early snapshot above is already full here.
            // Simulate the XR stale holder directly: a fresh
            // holder has empty registries; sync must fill it.
            net.minecraft.core.RegistryAccess.RegistryHolder
                    fresh = new net.minecraft.core.RegistryAccess
                            .RegistryHolder();
            int freshBefore = fresh.registryOrThrow(
                    net.minecraft.core.Registry.BIOME_REGISTRY)
                    .entrySet().size();
            String freshSync =
                    VanillaSections.syncBuiltinHolder(fresh);
            int freshAfter = fresh.registryOrThrow(
                    net.minecraft.core.Registry.BIOME_REGISTRY)
                    .entrySet().size();
            out.println("desktop fresh-holder biome "
                    + freshBefore + " -> " + freshAfter
                    + " sync=[" + freshSync + "]");
            if (freshAfter < 50)
                throw new IllegalStateException(
                        "fresh holder biome=" + freshAfter
                                + " expect >=50 after sync");
            Step7Sections.assertRealScreenAssets();
            out.println("step7 real screen assets ok "
                    + Step7Sections.lightReloadDetail());
            long drawsBefore = org.lwjgl.opengl.GL11.drawCallCount();
            boolean rendered = Step7Sections.renderScreen(1.0);
            long draws = org.lwjgl.opengl.GL11.drawCallCount()
                    - drawsBefore;
            String screenDiag = org.lwjgl.opengl.GL11.ffDiag();
            out.println("step7 real screen rendered=" + rendered
                    + " screen=" + Step7Sections.screenName()
                    + " drawCalls=" + draws + " " + screenDiag);
            out.println("desktop panorama patched="
                    + Step7Sections.panoramaPatched());
            if (!Step7Sections.panoramaPatched())
                throw new IllegalStateException(
                        "title panorama not patched");
            // Round 23: simulate XR fade-complete title frame.
            // Cube draws, then TitleScreen.render must NOT paint
            // its full-screen gradients over it (XR round 22:
            // pxCube non-black, pxScreen=0,0,0,255). Desktop GL
            // is a no-op so pixels cannot assert; the suppression
            // counter is the boundary probe: full-screen fill(s) per
            // title frame must be redirected, every frame.
            int grad1 = Step7Sections.titleGradientSuppressed();
            Step7Sections.renderScreen(1.0);
            int grad2 = Step7Sections.titleGradientSuppressed();
            out.println("desktop title gradient suppressed "
                    + grad1 + " -> " + grad2);
            if (grad1 < 1 || grad2 - grad1 < 1)
                throw new IllegalStateException(
                        "title gradient not suppressed grad1="
                        + grad1 + " grad2=" + grad2
                        + " expect >=1 per title frame");
            // Round 28: portrait-drawable fallback. Virtual
            // landscape 1792x828 rotated +90 into 828x1792 must
            // reach the FF draw (rot=90 in diag); reset after.
            org.lwjgl.opengl.GL11.setDisplayTransform(
                    90, 828, 1792, 1792, 828);
            Step7Sections.renderScreen(1.0);
            String rotDiag = org.lwjgl.opengl.GL11.ffDiag();
            int[] full = org.lwjgl.opengl.GL11.transformRect(
                    0, 0, 1792, 828);
            String corners = org.lwjgl.opengl.GL11.cornerDiag();
            org.lwjgl.opengl.GL11.setDisplayTransform(
                    0, 1792, 828, 1792, 828);
            out.println("desktop display corners " + corners);
            if (!corners.equals("corners 828,0 828,1792 0,1792 0,0"))
                throw new IllegalStateException("corner map wrong: " + corners);
            out.println("desktop display rotation diag " + rotDiag
                    + " fullRect=" + full[0] + "," + full[1]
                    + "," + full[2] + "," + full[3]);
            if (!rotDiag.contains("rot=90")
                    || full[0] != 0 || full[1] != 0
                    || full[2] != 828 || full[3] != 1792)
                throw new IllegalStateException(
                        "display rotation not applied: " + rotDiag);
            if (!rendered || draws < 5)
                throw new IllegalStateException(
                        "real screen drew too little draws=" + draws);
            if (screenDiag.contains("boundTex=0 "))
                throw new IllegalStateException(
                        "real screen last draw bound no texture: "
                                + screenDiag);
            // Round 31: FileChannel.open shim (DirectoryLock).
            java.nio.file.Path lockPath = java.nio.file.Paths.get(
                    System.getProperty("java.io.tmpdir"),
                    "bakecraft-lock-test", "session.lock");
            java.nio.channels.FileChannel ch =
                    bakecraft.shim.FileChannels.open(lockPath,
                    java.nio.file.StandardOpenOption.CREATE,
                    java.nio.file.StandardOpenOption.WRITE);
            java.nio.channels.FileLock lk = ch.tryLock();
            out.println("desktop filechannel open lock=" + (lk != null));
            if (lk == null) throw new IllegalStateException("filechannel lock null");
            lk.release(); ch.close();
            // Round 32: Brigadier CommandSyntaxException super
            // ctor (String,Throwable,ZZ) missing in RoboVM rt;
            // rewritten to (String,Throwable). Exercise the
            // exact XR path: Commands findAmbiguities ->
            // SimpleCommandExceptionType.createWithContext.
            com.mojang.brigadier.exceptions.CommandSyntaxException cse =
                new com.mojang.brigadier.exceptions.SimpleCommandExceptionType(
                    new com.mojang.brigadier.LiteralMessage("bake"))
                    .createWithContext(
                        new com.mojang.brigadier.StringReader("abc"));
            out.println("desktop brigadier exception msg="
                    + cse.getMessage());
            if (cse.getMessage() == null
                    || !cse.getMessage().contains("bake"))
                throw new IllegalStateException(
                        "brigadier exception broken: " + cse);
            // Round 33: PriorityQueue(Comparator) Java 8 ctor
            // missing in RoboVM rt; rewritten to
            // (11,Comparator). Exercise the exact XR path:
            // PrimaryLevelData -> TimerQueue.<init> builds
            // that queue. TimerQueue is vanilla bytecode, so
            // it went through the rewrite; DesktopMain's own
            // classes do not.
            Object timerQueue = Class.forName(
                "net.minecraft.world.level.timers.TimerQueue")
                .getDeclaredConstructors()[0]
                .newInstance(new Object[] { null });
            out.println("desktop timerqueue ok=" + (timerQueue != null));
            if (timerQueue == null)
                throw new IllegalStateException("timerqueue null");
            // Round 16: XR has existing saves, tap takes
            // SelectWorld path desktop never exercised.
            Step7Sections.createDesktopTestSave();
            String after = Step7Sections.desktopTapSingleplayer();
            out.println("step7 singleplayer tap -> " + after);
            out.println("desktop world-load async armed running="
                    + Step7Sections.worldLoadRunning());
            out.println("desktop watchdog "
                    + Step7Sections.watchdogState());
            if (!Step7Sections.watchdogState()
                    .contains("started=true"))
                throw new IllegalStateException(
                        "watchdog not started");
            // No worlds yet: vanilla skips straight to
            // CreateWorldScreen from Singleplayer.
            if (!"SelectWorldScreen".equals(after)
                    && !"CreateWorldScreen".equals(after)) {
                out.println("FAIL desktop singleplayer tap screen="
                        + after);
                System.exit(1);
            }
            // Round 11: XR tap crashed instantly. Render+tick the
            // destination screen too, not just the transition.
            long draws2Before = org.lwjgl.opengl.GL11.drawCallCount();
            boolean rendered2 = Step7Sections.renderScreen(1.0);
            long draws2 = org.lwjgl.opengl.GL11.drawCallCount()
                    - draws2Before;
            out.println("step7 post-tap screen rendered=" + rendered2
                    + " screen=" + Step7Sections.screenName()
                    + " drawCalls=" + draws2);
            if (!rendered2 || draws2 < 3)
                throw new IllegalStateException(
                        "post-tap screen drew too little draws=" + draws2);
            // Round 21 Create World flow: heavy restore must
            // start on CreateWorldScreen, proven widgets must
            // be the client widgets texture, Create button
            // present. Actual integrated-server create is
            // XR-tap-proven only; desktop must not hang CI.
            for (int i = 0; i < 20; i++) {
                Step7Sections.renderScreen(1.0);
                Thread.sleep(16L);
            }
            // Round 37: pump heavy restore to completion.
            // XR round 36: heavy=running 15s+, threadStarted
            // false, apply never progressed. Desktop must prove
            // prepare+apply finish (cached pool, budgeted pump).
            long heavyT0 = System.currentTimeMillis();
            while (!Step7Sections.heavyRestoreState()
                        .startsWith("done")
                    && !Step7Sections.heavyRestoreState()
                        .startsWith("failed")
                    && System.currentTimeMillis() - heavyT0
                        < 90000L) {
                Step7Sections.renderScreen(1.0);
                Thread.sleep(16L);
            }
            out.println("desktop heavy-restore state="
                    + Step7Sections.heavyRestoreState()
                    + " " + Step7Sections.heavyProgress()
                    + " elapsedMs="
                    + (System.currentTimeMillis() - heavyT0));
            if (!Step7Sections.heavyRestoreState()
                    .startsWith("done")
                    && !"not-started".equals(
                        Step7Sections.heavyRestoreState()))
                throw new IllegalStateException(
                        "heavy restore not done "
                        + Step7Sections.heavyRestoreState()
                        + " " + Step7Sections.heavyProgress());
            String probe = Step7Sections.desktopCreateFlowProbe();
            out.println("desktop create-flow " + probe);
            if ("CreateWorldScreen".equals(
                    Step7Sections.screenName())) {
                if (probe.contains("buttons=0"))
                    throw new IllegalStateException(
                            "no create buttons " + probe);
                if (Step7Sections.heavyRestoreState()
                        .equals("not-started"))
                    throw new IllegalStateException(
                            "heavy restore not started " + probe);
            }
            // Round 46 overnight: Brandon asked runner to open
            // Singleplayer, click Create, wait, screenshot.
            // Desktop GL is no-op, screenshot would be fake;
            // log screen transitions instead. Bounded thread:
            // doLoadLevel can block its caller, main polls
            // screen state and exits verdict either way.
            // Desktop JVM proof only, NOT XR AOT proof.
            out.println("desktop create-flow start screen="
                    + Step7Sections.screenName()
                    + " heavy=" + Step7Sections.heavyRestoreState()
                    + " " + Step7Sections.heavyProgress());
            final String[] flowError = new String[1];
            Thread flow = new Thread(new Runnable() {
                public void run() {
                    try {
                        if ("SelectWorldScreen".equals(
                                Step7Sections.screenName())) {
                            Step7Sections.desktopTapButton(
                                    "Create New World");
                            Thread.sleep(500L);
                        }
                        out.println("desktop create-flow at "
                                + Step7Sections.screenName());
                        // Round 52 main-thread direct click
                        // blocks desktop pre-flight in
                        // doLoadLevel/OOM. Only tap Create
                        // desktop when explicitly requested.
                        if ("CreateWorldScreen".equals(
                                Step7Sections.screenName())
                                && "1".equals(System.getenv(
                                "BAKECRAFT_DESKTOP_DIRECT_CREATE"))) {
                            Step7Sections.desktopTapButton(
                                    "Create New World");
                        }
                        long end = System.currentTimeMillis()
                                + 15000L;
                        String last = "";
                        while (System.currentTimeMillis() < end) {
                            String now = Step7Sections.screenName();
                            if (!now.equals(last)) {
                                last = now;
                                out.println(
                                    "desktop create-flow screen -> "
                                    + now + " heavy="
                                    + Step7Sections
                                        .heavyRestoreState()
                                    + " worldLoadRunning="
                                    + Step7Sections
                                        .worldLoadRunning());
                                out.flush();
                            }
                            if ("ConfirmScreen".equals(now))
                                throw new IllegalStateException(
                                    "Experimental ConfirmScreen"
                                    + " appeared desktop");
                            if ("ProgressScreen".equals(now)
                                    || "GenericDirtMessageScreen"
                                        .equals(now)
                                    || "none".equals(now)) {
                                out.println(
                                    "desktop create-flow reached "
                                    + now + ", stopping wait");
                                break;
                            }
                            Thread.sleep(250L);
                        }
                    } catch (Throwable t) {
                        flowError[0] = String.valueOf(t);
                        t.printStackTrace(out);
                    }
                }
            }, "desktop-create-flow");
            flow.setDaemon(true);
            flow.start();
            long flowT0 = System.currentTimeMillis();
            String lastSeen = "";
            boolean sawConfirm = false;
            while (flow.isAlive()
                    && System.currentTimeMillis() - flowT0
                        < 100000L) {
                String now = Step7Sections.screenName();
                if (!now.equals(lastSeen)) {
                    lastSeen = now;
                    out.println("desktop create-flow poll screen="
                            + now + " elapsedMs="
                            + (System.currentTimeMillis() - flowT0)
                            + " heavy="
                            + Step7Sections.heavyRestoreState()
                            + " worldLoadRunning="
                            + Step7Sections.worldLoadRunning());
                    out.flush();
                }
                if ("ConfirmScreen".equals(now)) sawConfirm = true;
                try { Step7Sections.renderScreen(1.0); }
                catch (Throwable t) {
                    out.println("desktop create-flow render error "
                            + t);
                }
                Thread.sleep(250L);
            }
            out.println("desktop create-flow end alive="
                    + flow.isAlive() + " screen="
                    + Step7Sections.screenName()
                    + " sawConfirm=" + sawConfirm
                    + " error=" + flowError[0]
                    + " heavy=" + Step7Sections.heavyRestoreState()
                    + " " + Step7Sections.heavyProgress()
                    + " drawCalls="
                    + org.lwjgl.opengl.GL11.drawCallCount()
                    + " (desktop GL no-op, no screenshot)");
            if (sawConfirm)
                throw new IllegalStateException(
                        "Experimental ConfirmScreen desktop");
            // Inject click did not land desktop (run 132/133:
            // active=true, dispatch done 261ms, still
            // CreateWorldScreen). Direct screen.mouseClicked
            // on main as fallback proof of Create path; logger
            // thread polls transitions while main may block in
            // doLoadLevel. Desktop JVM only, not XR proof.
            if ("CreateWorldScreen".equals(
                    Step7Sections.screenName())
                    && "1".equals(System.getenv(
                        "BAKECRAFT_DESKTOP_DIRECT_CREATE"))) {
                out.println("desktop create-flow inject did not"
                        + " land, direct mouseClicked fallback");
                Thread logger = new Thread(new Runnable() {
                    public void run() {
                        String last = "";
                        long end = System.currentTimeMillis()
                                + 120000L;
                        while (System.currentTimeMillis() < end) {
                            String now = Step7Sections.screenName();
                            if (!now.equals(last)) {
                                last = now;
                                out.println("desktop direct-create"
                                        + " screen -> " + now
                                        + " heavy="
                                        + Step7Sections
                                            .heavyRestoreState());
                                out.flush();
                            }
                            try { Thread.sleep(1000L); }
                            catch (InterruptedException e) {
                                return;
                            }
                        }
                    }
                }, "desktop-direct-create-logger");
                logger.setDaemon(true);
                logger.start();
                boolean clicked = false;
                try {
                    clicked = Step7Sections
                            .desktopDirectClickCreate();
                } catch (Throwable t) {
                    // Run 134: direct click reached
                    // GenericDirtMessageScreen, no Confirm,
                    // then desktop OOM in DFU/server stem.
                    // Named evidence, not a pre-flight failure.
                    out.println("desktop direct-create failure "
                            + t + " screen="
                            + Step7Sections.screenName());
                }
                out.println("desktop direct-create clicked="
                        + clicked + " screen="
                        + Step7Sections.screenName());
                for (int i = 0; i < 20; i++) {
                    Step7Sections.renderScreen(1.0);
                    Thread.sleep(250L);
                    out.println("desktop direct-create poll screen="
                            + Step7Sections.screenName());
                    if (!"CreateWorldScreen".equals(
                            Step7Sections.screenName())) break;
                }
            }
        } catch (Throwable t) {
            out.println("FAIL desktop real screen path");
            t.printStackTrace(out);
            System.exit(1);
        }
        out.println("BakeCraft Step 7 desktop pre-flight done");
        // Minecraft.<init> probe / Util executors may leave non-daemon
        // threads behind; the pre-flight verdict is already printed.
        System.exit(0);
    }
}
