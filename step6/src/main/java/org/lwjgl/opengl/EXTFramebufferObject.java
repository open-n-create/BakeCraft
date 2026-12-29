package org.lwjgl.opengl;
public final class EXTFramebufferObject {
    private EXTFramebufferObject() {}
    public static int glGenFramebuffersEXT() { return GL30.glGenFramebuffers(); }
    public static void glBindFramebufferEXT(int t, int fb) { GL30.glBindFramebuffer(t, fb); }
    public static void glFramebufferTexture2DEXT(int t, int a, int tt, int tex, int l) {
        GL30.glFramebufferTexture2D(t, a, tt, tex, l);
    }
    public static int glCheckFramebufferStatusEXT(int t) { return GL30.glCheckFramebufferStatus(t); }
    public static void glDeleteFramebuffersEXT(int fb) { GL30.glDeleteFramebuffers(fb); }
    public static int glGetFramebufferAttachmentParameteriEXT(int t, int a, int p) { return 0; }
}
