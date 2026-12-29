package org.lwjgl.glfw;
/** BakeCraft shim callback holder (LWJGL create/free shape). */
public class GLFWErrorCallback implements GLFWErrorCallbackI, AutoCloseable {
    private final GLFWErrorCallbackI delegate;
    protected GLFWErrorCallback(GLFWErrorCallbackI d) { delegate = d; }
    public static GLFWErrorCallback create(GLFWErrorCallbackI d) { return d == null ? null : new GLFWErrorCallback(d); }
    public void invoke(int error, long description) { if (delegate != null) delegate.invoke(error, description); }
    public void free() {}
    public void close() {}
}
