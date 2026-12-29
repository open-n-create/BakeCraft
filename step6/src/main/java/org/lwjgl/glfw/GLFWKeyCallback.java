package org.lwjgl.glfw;
/** BakeCraft shim callback holder (LWJGL create/free shape). */
public class GLFWKeyCallback implements GLFWKeyCallbackI, AutoCloseable {
    private final GLFWKeyCallbackI delegate;
    protected GLFWKeyCallback(GLFWKeyCallbackI d) { delegate = d; }
    public static GLFWKeyCallback create(GLFWKeyCallbackI d) { return d == null ? null : new GLFWKeyCallback(d); }
    public void invoke(long window, int key, int scancode, int action, int mods) { if (delegate != null) delegate.invoke(window, key, scancode, action, mods); }
    public void free() {}
    public void close() {}
}
