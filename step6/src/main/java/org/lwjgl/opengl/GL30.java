package org.lwjgl.opengl;
import bakecraft.shim.gl.GlNative;
public final class GL30 {
    private GL30() {}

    public static final int GL_FRAMEBUFFER = 0x8D40;
    public static final int GL_COLOR_ATTACHMENT0 = 0x8CE0;
    public static final int GL_DEPTH_ATTACHMENT = 0x8D00;
    public static final int GL_FRAMEBUFFER_COMPLETE = 0x8CD5;

    public static int glGenFramebuffers() { return GlNative.genOne(2); }
    public static void glBindFramebuffer(int target, int fb) {
        if (GlNative.available) GlNative.glBindFramebuffer(target, fb);
    }
    public static void glFramebufferTexture2D(int target, int att, int textarget, int tex, int level) {
        if (GlNative.available) GlNative.glFramebufferTexture2D(target, att, textarget, tex, level);
    }
    public static int glCheckFramebufferStatus(int target) {
        return GlNative.available ? GlNative.glCheckFramebufferStatus(target) : GL_FRAMEBUFFER_COMPLETE;
    }
    public static void glDeleteFramebuffers(int fb) {
        if (GlNative.available) GlNative.glDeleteFramebuffers(1, GlNative.intsPtr(new int[]{fb}, 0, 1));
    }
    public static int glGetFramebufferAttachmentParameteri(int target, int att, int pname) { return 0; }
    public static void glBlitFramebuffer(int sx0, int sy0, int sx1, int sy1,
            int dx0, int dy0, int dx1, int dy1, int mask, int filter) {
        if (GlNative.available) GlNative.glBlitFramebuffer(sx0, sy0, sx1, sy1, dx0, dy0, dx1, dy1, mask, filter);
    }
}
