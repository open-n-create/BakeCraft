package org.lwjgl.glfw;
/** BakeCraft shim callback holder (LWJGL create/free shape). */
public class GLFWWindowSizeCallback implements GLFWWindowSizeCallbackI, AutoCloseable {
    private final GLFWWindowSizeCallbackI delegate;
    protected GLFWWindowSizeCallback(GLFWWindowSizeCallbackI d) { delegate = d; }
    public static GLFWWindowSizeCallback create(GLFWWindowSizeCallbackI d) { return d == null ? null : new GLFWWindowSizeCallback(d); }
    public void invoke(long window, int width, int height) { if (delegate != null) delegate.invoke(window, width, height); }
    public void free() {}
    public void close() {}
}
