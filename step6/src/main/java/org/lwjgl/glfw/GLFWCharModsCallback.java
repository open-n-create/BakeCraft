package org.lwjgl.glfw;
/** BakeCraft shim callback holder (LWJGL create/free shape). */
public class GLFWCharModsCallback implements GLFWCharModsCallbackI, AutoCloseable {
    private final GLFWCharModsCallbackI delegate;
    protected GLFWCharModsCallback(GLFWCharModsCallbackI d) { delegate = d; }
    public static GLFWCharModsCallback create(GLFWCharModsCallbackI d) { return d == null ? null : new GLFWCharModsCallback(d); }
    public void invoke(long window, int codepoint, int mods) { if (delegate != null) delegate.invoke(window, codepoint, mods); }
    public void free() {}
    public void close() {}
}
