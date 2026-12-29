package org.lwjgl.glfw;
/** BakeCraft shim callback holder (LWJGL create/free shape). */
public class GLFWMonitorCallback implements GLFWMonitorCallbackI, AutoCloseable {
    private final GLFWMonitorCallbackI delegate;
    protected GLFWMonitorCallback(GLFWMonitorCallbackI d) { delegate = d; }
    public static GLFWMonitorCallback create(GLFWMonitorCallbackI d) { return d == null ? null : new GLFWMonitorCallback(d); }
    public void invoke(long monitor, int event) { if (delegate != null) delegate.invoke(monitor, event); }
    public void free() {}
    public void close() {}
}
