package org.lwjgl.opengl;
public final class KHRDebug {
    private KHRDebug() {}
    public static void glDebugMessageCallback(GLDebugMessageCallbackI cb, long userParam) {}
    public static void glDebugMessageControl(int source, int type, int severity, int[] ids, boolean enabled) {}
}
