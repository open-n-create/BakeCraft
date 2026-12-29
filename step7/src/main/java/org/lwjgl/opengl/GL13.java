package org.lwjgl.opengl;
import bakecraft.shim.gl.GlNative;
public final class GL13 {
    private GL13() {}
    public static final int GL_TEXTURE0 = 0x84C0;
    public static final int GL_MULTISAMPLE = 0x809D;
    public static void glActiveTexture(int unit) {
        GL11.setActiveUnit(unit);
        if (GlNative.available) GlNative.glActiveTexture(unit);
    }
    public static void glClientActiveTexture(int unit) { GL11.setClientActiveUnit(unit); }
    public static void glMultiTexCoord2f(int target, float s, float t) {}
}
