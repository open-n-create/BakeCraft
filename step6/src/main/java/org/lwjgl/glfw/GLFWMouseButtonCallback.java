package org.lwjgl.glfw;
/** BakeCraft shim callback holder (LWJGL create/free shape). */
public class GLFWMouseButtonCallback implements GLFWMouseButtonCallbackI, AutoCloseable {
    private final GLFWMouseButtonCallbackI delegate;
    protected GLFWMouseButtonCallback(GLFWMouseButtonCallbackI d) { delegate = d; }
    public static GLFWMouseButtonCallback create(GLFWMouseButtonCallbackI d) { return d == null ? null : new GLFWMouseButtonCallback(d); }
    public void invoke(long window, int button, int action, int mods) { if (delegate != null) delegate.invoke(window, button, action, mods); }
    public void free() {}
    public void close() {}
}
