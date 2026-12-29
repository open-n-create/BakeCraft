package org.lwjgl.opengl;
import bakecraft.shim.gl.GlNative;
public final class GL14 {
    private GL14() {}
    public static final int GL_FUNC_ADD = 0x8006;
    public static void glBlendColor(float r, float g, float b, float a) {
        if (GlNative.available) GlNative.glBlendColor(r, g, b, a);
    }
    public static void glBlendEquation(int mode) {
        if (GlNative.available) GlNative.glBlendEquation(mode);
    }
    public static void glBlendFuncSeparate(int s, int d, int sa, int da) {
        if (GlNative.available) GlNative.glBlendFuncSeparate(s, d, sa, da);
    }
}
