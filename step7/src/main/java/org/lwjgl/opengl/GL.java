package org.lwjgl.opengl;
public final class GL {
    private GL() {}
    private static final GLCapabilities CAPS = new GLCapabilities();
    public static GLCapabilities createCapabilities() { return CAPS; }
    public static GLCapabilities getCapabilities() { return CAPS; }
    public static void setCapabilities(GLCapabilities caps) {}
}
