package org.lwjgl.glfw;
/** BakeCraft shim callback holder (LWJGL create/free shape). */
public class GLFWWindowFocusCallback implements GLFWWindowFocusCallbackI, AutoCloseable {
    private final GLFWWindowFocusCallbackI delegate;
    protected GLFWWindowFocusCallback(GLFWWindowFocusCallbackI d) { delegate = d; }
    public static GLFWWindowFocusCallback create(GLFWWindowFocusCallbackI d) { return d == null ? null : new GLFWWindowFocusCallback(d); }
    public void invoke(long window, boolean focused) { if (delegate != null) delegate.invoke(window, focused); }
    public void free() {}
    public void close() {}
}
