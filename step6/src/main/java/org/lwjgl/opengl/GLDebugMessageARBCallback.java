package org.lwjgl.opengl;
public class GLDebugMessageARBCallback implements GLDebugMessageARBCallbackI, AutoCloseable {
    private final GLDebugMessageARBCallbackI delegate;
    protected GLDebugMessageARBCallback(GLDebugMessageARBCallbackI d) { delegate = d; }
    public static GLDebugMessageARBCallback create(GLDebugMessageARBCallbackI d) { return d == null ? null : new GLDebugMessageARBCallback(d); }
    public void invoke(int s, int t, int id, int sev, int len, long msg, long user) {
        if (delegate != null) delegate.invoke(s, t, id, sev, len, msg, user);
    }
    public static String getMessage(int length, long message) { return ""; }
    public void free() {}
    public void close() {}
}
