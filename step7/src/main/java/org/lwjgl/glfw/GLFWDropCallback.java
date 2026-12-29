package org.lwjgl.glfw;
/** BakeCraft shim callback holder (LWJGL create/free shape). */
public class GLFWDropCallback implements GLFWDropCallbackI, AutoCloseable {
    private final GLFWDropCallbackI delegate;
    protected GLFWDropCallback(GLFWDropCallbackI d) { delegate = d; }
    public static GLFWDropCallback create(GLFWDropCallbackI d) { return d == null ? null : new GLFWDropCallback(d); }
    public void invoke(long window, int count, long names) { if (delegate != null) delegate.invoke(window, count, names); }
    public void free() {}
    public void close() {}

    public static String getName(long names, int index) { return ""; }
}
