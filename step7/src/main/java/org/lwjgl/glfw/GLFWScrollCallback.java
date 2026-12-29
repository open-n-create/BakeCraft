package org.lwjgl.glfw;
/** BakeCraft shim callback holder (LWJGL create/free shape). */
public class GLFWScrollCallback implements GLFWScrollCallbackI, AutoCloseable {
    private final GLFWScrollCallbackI delegate;
    protected GLFWScrollCallback(GLFWScrollCallbackI d) { delegate = d; }
    public static GLFWScrollCallback create(GLFWScrollCallbackI d) { return d == null ? null : new GLFWScrollCallback(d); }
    public void invoke(long window, double xoffset, double yoffset) { if (delegate != null) delegate.invoke(window, xoffset, yoffset); }
    public void free() {}
    public void close() {}
}
