package org.lwjgl.opengl;
public final class ARBFramebufferObject {
    private ARBFramebufferObject() {}
    public static int glGenFramebuffers() { return GL30.glGenFramebuffers(); }
    public static void glBindFramebuffer(int t, int fb) { GL30.glBindFramebuffer(t, fb); }
    public static void glFramebufferTexture2D(int t, int a, int tt, int tex, int l) {
        GL30.glFramebufferTexture2D(t, a, tt, tex, l);
    }
    public static int glCheckFramebufferStatus(int t) { return GL30.glCheckFramebufferStatus(t); }
    public static void glDeleteFramebuffers(int fb) { GL30.glDeleteFramebuffers(fb); }
    public static int glGetFramebufferAttachmentParameteri(int t, int a, int p) { return 0; }
}
