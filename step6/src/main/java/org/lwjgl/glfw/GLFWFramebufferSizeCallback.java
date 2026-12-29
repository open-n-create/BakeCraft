package org.lwjgl.glfw;
/** BakeCraft shim callback holder (LWJGL create/free shape). */
public class GLFWFramebufferSizeCallback implements GLFWFramebufferSizeCallbackI, AutoCloseable {
    private final GLFWFramebufferSizeCallbackI delegate;
    protected GLFWFramebufferSizeCallback(GLFWFramebufferSizeCallbackI d) { delegate = d; }
    public static GLFWFramebufferSizeCallback create(GLFWFramebufferSizeCallbackI d) { return d == null ? null : new GLFWFramebufferSizeCallback(d); }
    public void invoke(long window, int width, int height) { if (delegate != null) delegate.invoke(window, width, height); }
    public void free() {}
    public void close() {}
}
