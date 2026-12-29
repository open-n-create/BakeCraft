package org.lwjgl.opengl;
public final class EXTFramebufferBlit {
    private EXTFramebufferBlit() {}
    public static void glBlitFramebufferEXT(int sx0, int sy0, int sx1, int sy1,
            int dx0, int dy0, int dx1, int dy1, int mask, int filter) {
        GL30.glBlitFramebuffer(sx0, sy0, sx1, sy1, dx0, dy0, dx1, dy1, mask, filter);
    }
}
