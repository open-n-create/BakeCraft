package org.lwjgl.glfw;
/** BakeCraft shim callback holder (LWJGL create/free shape). */
public class GLFWWindowPosCallback implements GLFWWindowPosCallbackI, AutoCloseable {
    private final GLFWWindowPosCallbackI delegate;
    protected GLFWWindowPosCallback(GLFWWindowPosCallbackI d) { delegate = d; }
    public static GLFWWindowPosCallback create(GLFWWindowPosCallbackI d) { return d == null ? null : new GLFWWindowPosCallback(d); }
    public void invoke(long window, int xpos, int ypos) { if (delegate != null) delegate.invoke(window, xpos, ypos); }
    public void free() {}
    public void close() {}
}
