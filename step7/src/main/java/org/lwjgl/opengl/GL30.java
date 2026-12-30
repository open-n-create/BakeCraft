package org.lwjgl.opengl;
import bakecraft.shim.gl.GlNative;
public final class GL30 {
    private GL30() {}

    public static final int GL_FRAMEBUFFER = 0x8D40;
    public static final int GL_COLOR_ATTACHMENT0 = 0x8CE0;
    public static final int GL_DEPTH_ATTACHMENT = 0x8D00;
    public static final int GL_FRAMEBUFFER_COMPLETE = 0x8CD5;

    // iOS/GLKView: the drawable framebuffer is nonzero and 0 is
    // GL_FRAMEBUFFER_UNDEFINED. Vanilla assumes desktop semantics
    // (0 = screen) in RenderTarget.unbindWrite() etc., so capture the
    // GLKView default FBO and translate bind(0) to it everywhere.
    private static int defaultFbo = 0;
    private static int boundFbo = 0;
    public static int defaultFramebuffer() { return defaultFbo; }
    public static boolean isDefaultBound() {
        return boundFbo == 0 || boundFbo == defaultFbo;
    }
    public static void captureDefaultFramebuffer() {
        if (!GlNative.available) return;
        org.robovm.rt.bro.ptr.IntPtr out = new org.robovm.rt.bro.ptr.IntPtr(0);
        GlNative.glGetIntegerv(0x8CA6, out.getHandle()); // GL_FRAMEBUFFER_BINDING
        int cur = out.asIntBuffer(1).get(0);
        if (cur != 0) defaultFbo = cur;
    }
    /**
     * Round 30: actual default-framebuffer attachment size.
     * Returns {w,h,fbo,objectType,objectName,viewportW,viewportH}
     * or null on desktop / query failure. GLKView binds its FBO
     * before the draw delegate, so at frame start the bound FBO
     * IS the drawable; its color attachment (renderbuffer on
     * GLKView) reports the true physical pixels. Round 29
     * trusted bounds*scale (landscape) while the attachment was
     * portrait 828x1792: viewport 1792x828 into a portrait
     * buffer clipped to the left strip Brandon screenshotted.
     */
    public static int[] queryDefaultAttachmentSize() {
        if (!GlNative.available) return null;
        int bound = GlNative.getIntegerv(0x8CA6, 1)[0];
        // First frame: GLKView-bound FBO is the drawable. Later:
        // stick to the captured default even if a vanilla
        // RenderTarget was left bound at frame end.
        int fbo = defaultFbo != 0 ? defaultFbo : bound;
        if (fbo == 0) return null;
        if (bound != fbo) GlNative.glBindFramebuffer(GL_FRAMEBUFFER, fbo);
        int[] vp = GlNative.getIntegerv(0x0BA2, 4); // GL_VIEWPORT
        int type = GlNative.getFramebufferAttachmentParameteri(
                GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, 0x8CD0);
        int name = GlNative.getFramebufferAttachmentParameteri(
                GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, 0x8CD1);
        int w = 0, h = 0;
        if (type == 0x8D41 && name != 0) { // GL_RENDERBUFFER
            int prevRb = GlNative.getIntegerv(0x8CA7, 1)[0];
            GlNative.glBindRenderbuffer(0x8D41, name);
            w = GlNative.getRenderbufferParameteri(0x8D42);
            h = GlNative.getRenderbufferParameteri(0x8D43);
            GlNative.glBindRenderbuffer(0x8D41, prevRb);
        } else if (type == 0x1702 && name != 0) { // GL_TEXTURE
            int prevTex = GlNative.getIntegerv(0x8069, 1)[0];
            GlNative.glBindTexture(0x0DE1, name);
            w = GlNative.getTexLevelParameteri(0, 0x1000);
            h = GlNative.getTexLevelParameteri(0, 0x1001);
            GlNative.glBindTexture(0x0DE1, prevTex);
        }
        if (bound != fbo && bound != 0)
            GlNative.glBindFramebuffer(GL_FRAMEBUFFER, bound);
        if (w <= 0 || h <= 0) return null;
        defaultFbo = fbo;
        return new int[]{w, h, fbo, type, name, vp[2], vp[3]};
    }
    public static int glGenFramebuffers() { return GlNative.genOne(2); }
    public static void glBindFramebuffer(int target, int fb) {
        boundFbo = fb;
        if (!GlNative.available) return;
        if (defaultFbo == 0) captureDefaultFramebuffer();
        if (fb == 0 && defaultFbo != 0) fb = defaultFbo;
        GlNative.glBindFramebuffer(target, fb);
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
    public static int glGetFramebufferAttachmentParameteri(int target, int att, int pname) {
        return GlNative.getFramebufferAttachmentParameteri(target, att, pname);
    }
    public static void glBlitFramebuffer(int sx0, int sy0, int sx1, int sy1,
            int dx0, int dy0, int dx1, int dy1, int mask, int filter) {
        if (GlNative.available) GlNative.glBlitFramebuffer(sx0, sy0, sx1, sy1, dx0, dy0, dx1, dy1, mask, filter);
    }
}
