package org.lwjgl.glfw;
/** BakeCraft shim callback holder (LWJGL create/free shape). */
public class GLFWCursorPosCallback implements GLFWCursorPosCallbackI, AutoCloseable {
    private final GLFWCursorPosCallbackI delegate;
    protected GLFWCursorPosCallback(GLFWCursorPosCallbackI d) { delegate = d; }
    public static GLFWCursorPosCallback create(GLFWCursorPosCallbackI d) { return d == null ? null : new GLFWCursorPosCallback(d); }
    public void invoke(long window, double xpos, double ypos) { if (delegate != null) delegate.invoke(window, xpos, ypos); }
    public void free() {}
    public void close() {}
}
