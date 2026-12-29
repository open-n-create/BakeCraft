package org.lwjgl.opengl;
public class GLDebugMessageCallback implements GLDebugMessageCallbackI, AutoCloseable {
    private final GLDebugMessageCallbackI delegate;
    protected GLDebugMessageCallback(GLDebugMessageCallbackI d) { delegate = d; }
    public static GLDebugMessageCallback create(GLDebugMessageCallbackI d) { return d == null ? null : new GLDebugMessageCallback(d); }
    public void invoke(int s, int t, int id, int sev, int len, long msg, long user) {
        if (delegate != null) delegate.invoke(s, t, id, sev, len, msg, user);
    }
    public static String getMessage(int length, long message) { return ""; }
    public void free() {}
    public void close() {}
}
