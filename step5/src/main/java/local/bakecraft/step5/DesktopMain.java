package local.bakecraft.step5;

/**
 * Desktop JVM pre-flight for the Step 5 vanilla sections. Not reachable
 * from the iOS Main, so RoboVM tree-shaking excludes it from the IPA.
 * CI runs this (runVanillaDesktop) against the exact transformed fat jar
 * that gets AOT-compiled, so a section that cannot run at all fails here
 * with a readable trace instead of only on Brandon's XR.
 */
public final class DesktopMain {
    private DesktopMain() {}

    public static void main(String[] args) {
        System.out.println("BakeCraft Step 5 desktop pre-flight (JVM, transformed fat jar)");
        VanillaSections.runAll(new VanillaSections.Progress() {
            public void line(String s) { System.out.print(s); }
        });
        System.out.println("BakeCraft Step 5 desktop pre-flight done");
    }
}
