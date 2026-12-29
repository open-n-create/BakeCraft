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
        System.out.println("BakeCraft Step 7 desktop pre-flight (JVM, transformed fat jar)");
        VanillaSections.Progress progress = new VanillaSections.Progress() {
            public void line(String s) { System.out.print(s); }
        };
        VanillaSections.runAll(progress);
        TitleSections.runAll(progress);
        Step7Sections.runAll(progress);
        Step7Sections.renderPanorama(427, 240, 1.0);
        TitleSections.renderTitle(427, 240);
        Step7Sections.renderText(427, 240, 1.0);
        System.out.println("title renderTitle desktop drawCalls=" + org.lwjgl.opengl.GL11.drawCallCount());
        System.out.println("title renderTitle desktop " + org.lwjgl.opengl.GL11.ffDiag());
        System.out.println("BakeCraft Step 7 desktop pre-flight done");
        // Minecraft.<init> probe / Util executors may leave non-daemon
        // threads behind; the pre-flight verdict is already printed.
        System.exit(0);
    }
}
