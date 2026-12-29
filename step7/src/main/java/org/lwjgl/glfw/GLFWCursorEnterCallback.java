package org.lwjgl.glfw;
/** BakeCraft shim callback holder (LWJGL create/free shape). */
public class GLFWCursorEnterCallback implements GLFWCursorEnterCallbackI, AutoCloseable {
    private final GLFWCursorEnterCallbackI delegate;
    protected GLFWCursorEnterCallback(GLFWCursorEnterCallbackI d) { delegate = d; }
    public static GLFWCursorEnterCallback create(GLFWCursorEnterCallbackI d) { return d == null ? null : new GLFWCursorEnterCallback(d); }
    public void invoke(long window, boolean entered) { if (delegate != null) delegate.invoke(window, entered); }
    public void free() {}
    public void close() {}
}
