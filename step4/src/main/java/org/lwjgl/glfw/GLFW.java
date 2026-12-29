package org.lwjgl.glfw;

/**
 * BakeCraft LWJGL shim: minimal org.lwjgl.glfw.GLFW subset.
 *
 * On desktop GLFW owns the window/context/input. On iOS there is no GLFW:
 * UIKit owns the window, GLKView/EAGLContext owns the GLES context, and
 * touches arrive as UITouch. This shim keeps the LWJGL call shape so game
 * code structured like Minecraft's (init -> createWindow -> loop:
 * pollEvents / swapBuffers) compiles unchanged, while Main wires the real
 * UIKit objects in via attach(). glfwSwapBuffers is a marker only: GLKView
 * presents the renderbuffer when the draw callback returns.
 */
public final class GLFW {
    private GLFW() {}

    public static final int GLFW_TRUE = 1, GLFW_FALSE = 0;
    public static final int GLFW_CONTEXT_VERSION_MAJOR = 0x00022002;
    public static final int GLFW_CONTEXT_VERSION_MINOR = 0x00022003;
    public static final int GLFW_OPENGL_PROFILE = 0x00022008;
    public static final int GLFW_OPENGL_CORE_PROFILE = 0x00032001;
    public static final int GLFW_RESIZABLE = 0x00020003;
    public static final int GLFW_KEY_ESCAPE = 256;

    private static int width, height;
    private static boolean shouldClose;
    private static double startSeconds = System.nanoTime() / 1.0e9;

    /** Called by the iOS host (Main) once the GLKView exists. */
    public static void attach(int drawableWidth, int drawableHeight) {
        width = drawableWidth;
        height = drawableHeight;
    }

    public static boolean glfwInit() { return true; }
    public static void glfwTerminate() {}
    public static void glfwWindowHint(int hint, int value) { /* iOS: context is fixed GLES */ }

    public static long glfwCreateWindow(int w, int h, CharSequence title, long monitor, long share) {
        if (width == 0) { width = w; height = h; }
        return 1L; // opaque fake handle; real surface is the GLKView
    }

    public static void glfwMakeContextCurrent(long window) { /* GLKView sets EAGLContext */ }
    public static void glfwSwapInterval(int interval) { /* CADisplayLink paces frames */ }
    public static boolean glfwWindowShouldClose(long window) { return shouldClose; }
    public static void glfwSetWindowShouldClose(long window, boolean value) { shouldClose = value; }
    public static void glfwPollEvents() { /* UIKit run loop delivers touches */ }
    public static void glfwSwapBuffers(long window) { /* GLKView presents after draw */ }
    public static void glfwDestroyWindow(long window) {}
    public static double glfwGetTime() { return System.nanoTime() / 1.0e9 - startSeconds; }
    public static int getFramebufferWidth() { return width; }
    public static int getFramebufferHeight() { return height; }
}
