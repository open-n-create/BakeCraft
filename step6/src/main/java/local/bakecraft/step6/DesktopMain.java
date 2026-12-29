package local.bakecraft.step6;

/**
 * Desktop JVM pre-flight for the Step 6 vanilla sections. Not reachable
 * from the iOS Main, so RoboVM tree-shaking excludes it from the IPA.
 * CI runs this (runVanillaDesktop) against the exact transformed fat jar
 * that gets AOT-compiled, so a section that cannot run at all fails here
 * with a readable trace instead of only on Brandon's XR.
 */
public final class DesktopMain {
    private DesktopMain() {}

    public static void main(String[] args) {
        System.out.println("BakeCraft Step 6 desktop pre-flight (JVM, transformed fat jar)");
        VanillaSections.Progress progress = new VanillaSections.Progress() {
            public void line(String s) { System.out.print(s); }
        };
        VanillaSections.runAll(progress);
        TitleSections.runAll(progress);
        TitleSections.renderTitle(427, 240);
        System.out.println("title renderTitle desktop drawCalls=" + org.lwjgl.opengl.GL11.drawCallCount());
        System.out.println("title renderTitle desktop " + org.lwjgl.opengl.GL11.ffDiag());
        System.out.println("BakeCraft Step 6 desktop pre-flight done");
    }
}
