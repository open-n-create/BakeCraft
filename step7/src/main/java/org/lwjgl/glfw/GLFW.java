package org.lwjgl.glfw;

import org.lwjgl.PointerBuffer;

/**
 * BakeCraft LWJGL shim: org.lwjgl.glfw.GLFW over UIKit.
 * UIKit owns the real window/context; this keeps vanilla Window /
 * InputConstants / MouseHandler / KeyboardHandler call shapes working:
 * fake window+monitor handles, framebuffer size from the GLKView
 * drawable (attach()), and a callback registry that UIKit touches feed
 * via injectTouch/injectKey. Desktop pre-flight uses the default size.
 */
public final class GLFW {
    private GLFW() {}

    public static final int GLFW_TRUE = 1, GLFW_FALSE = 0;
    public static final int GLFW_RELEASE = 0, GLFW_PRESS = 1, GLFW_REPEAT = 2;
    public static final int GLFW_CONTEXT_VERSION_MAJOR = 0x00022002;
    public static final int GLFW_CONTEXT_VERSION_MINOR = 0x00022003;
    public static final int GLFW_OPENGL_PROFILE = 0x00022008;
    public static final int GLFW_OPENGL_CORE_PROFILE = 0x00032001;
    public static final int GLFW_OPENGL_FORWARD_COMPAT = 0x00022006;
    public static final int GLFW_RESIZABLE = 0x00020003;
    public static final int GLFW_VISIBLE = 0x00020004;
    public static final int GLFW_DECORATED = 0x00020005;
    public static final int GLFW_CLIENT_API = 0x00022001;
    public static final int GLFW_OPENGL_API = 0x00030001;
    public static final int GLFW_CURSOR = 0x00033001;
    public static final int GLFW_CURSOR_NORMAL = 0x00034001;
    public static final int GLFW_CURSOR_HIDDEN = 0x00034002;
    public static final int GLFW_CURSOR_DISABLED = 0x00034003;
    public static final int GLFW_RAW_MOUSE_MOTION = 0x00033005;
    public static final int GLFW_MOUSE_BUTTON_LEFT = 0;
    public static final int GLFW_MOUSE_BUTTON_RIGHT = 1;
    public static final int GLFW_MOUSE_BUTTON_MIDDLE = 2;
    public static final int GLFW_KEY_ESCAPE = 256;
    public static final int GLFW_KEY_ENTER = 257;
    public static final int GLFW_KEY_TAB = 258;
    public static final int GLFW_KEY_BACKSPACE = 259;
    public static final int GLFW_KEY_SPACE = 32;
    public static final int GLFW_MOD_SHIFT = 0x0001;
    public static final int GLFW_MOD_CONTROL = 0x0002;
    public static final int GLFW_MOD_ALT = 0x0004;
    public static final int GLFW_MOD_SUPER = 0x0008;
    public static final int GLFW_NO_ERROR = 0;
    public static final int GLFW_CONNECTED = 0x00040001;
    public static final int GLFW_DISCONNECTED = 0x00040002;

    private static int width = 854, height = 480;
    private static boolean attached;
    private static boolean shouldClose;
    private static double startSeconds = System.nanoTime() / 1.0e9;
    private static String title = "";
    private static double cursorX, cursorY;
    private static final boolean[] buttons = new boolean[8];
    private static final boolean[] keys = new boolean[512];

    private static GLFWErrorCallbackI errorCb;
    private static GLFWCursorPosCallbackI cursorPosCb;
    private static GLFWMouseButtonCallbackI mouseButtonCb;
    private static GLFWScrollCallbackI scrollCb;
    private static GLFWDropCallbackI dropCb;
    private static GLFWKeyCallbackI keyCb;
    private static GLFWCharModsCallbackI charModsCb;
    private static GLFWCursorEnterCallbackI cursorEnterCb;
    private static GLFWFramebufferSizeCallbackI framebufferSizeCb;
    private static GLFWWindowFocusCallbackI windowFocusCb;
    private static GLFWWindowPosCallbackI windowPosCb;
    private static GLFWWindowSizeCallbackI windowSizeCb;

    /** Called by the iOS host (Main) once the GLKView exists / resizes. */
    public static void attach(int drawableWidth, int drawableHeight) {
        boolean changed = width != drawableWidth || height != drawableHeight;
        width = drawableWidth;
        height = drawableHeight;
        attached = true;
        if (changed && framebufferSizeCb != null) framebufferSizeCb.invoke(1L, width, height);
        if (changed && windowSizeCb != null) windowSizeCb.invoke(1L, width, height);
    }
    public static boolean isAttached() { return attached; }

    // --- input injection from UIKit touches (Main) ---
    // Round 11: QUEUED, never dispatched synchronously. UIKit touch
    // callbacks run outside render(); dispatching there meant a
    // Singleplayer tap ran MouseHandler -> screen.mouseClicked ->
    // setScreen(SelectWorld) init inside touchesBegan with no guard,
    // and any throw/native abort killed the app (XR Dec 29 20:53,
    // title proven, tap crashed). Vanilla GLFW queues events and
    // the game polls them in its loop; drainInjected() is that poll,
    // called from renderScreen inside the frame guard.
    // Round 38: ArrayDeque so a held world-start tap can be
    // taken out while heavy restore finishes (other buttons
    // stay alive) and put back at the FRONT for the world-load
    // thread's drain at dispatch.
    private static final java.util.ArrayDeque<double[]> injectQueue =
            new java.util.ArrayDeque<double[]>();
    private static volatile Throwable injectFailure;

    public static void injectCursorPos(double x, double y) {
        cursorX = x; cursorY = y;
        synchronized (injectQueue) {
            injectQueue.add(new double[]{0, x, y, 0, 0});
        }
    }
    public static void injectMouseButton(int button, int action, double x, double y) {
        cursorX = x; cursorY = y;
        if (button >= 0 && button < buttons.length) buttons[button] = action == GLFW_PRESS;
        synchronized (injectQueue) {
            injectQueue.add(new double[]{1, x, y, button, action});
        }
    }
    public static void injectKey(int key, int action) {
        injectKey(key, action, 0);
    }
    public static void injectKey(int key, int action, int mods) {
        if (key >= 0 && key < keys.length) keys[key] = action != GLFW_RELEASE;
        synchronized (injectQueue) {
            injectQueue.add(new double[]{2, key, action, mods, 0});
        }
    }
    /** Round 77: iOS keyboard chars -> vanilla charTyped. */
    public static void injectChar(int codepoint) {
        synchronized (injectQueue) {
            injectQueue.add(new double[]{3, codepoint, 0, 0, 0});
        }
    }
    /** Dispatch queued input on the render thread. Per-event guard:
     *  a throwing screen transition is recorded, not fatal. */
    public static int drainInjected() {
        int n = 0;
        double[] e;
        while (true) {
            synchronized (injectQueue) { e = injectQueue.poll(); }
            if (e == null) break;
            n++;
            try {
                if (e[0] == 0) {
                    if (cursorPosCb != null) cursorPosCb.invoke(1L, e[1], e[2]);
                } else if (e[0] == 1) {
                    if (cursorPosCb != null) cursorPosCb.invoke(1L, e[1], e[2]);
                    if (mouseButtonCb != null)
                        mouseButtonCb.invoke(1L, (int) e[3], (int) e[4], 0);
                } else if (e[0] == 2) {
                    if (keyCb != null)
                        keyCb.invoke(1L, (int) e[1], 0, (int) e[2],
                                (int) e[3]);
                } else if (e[0] == 3) {
                    if (charModsCb != null)
                        charModsCb.invoke(1L, (int) e[1], 0);
                }
            } catch (Throwable t) {
                if (injectFailure == null) injectFailure = t;
            }
        }
        return n;
    }
    public static int injectQueueSize() {
        synchronized (injectQueue) { return injectQueue.size(); }
    }
    /** Take every queued event out (held world-start tap). */
    public static java.util.List<double[]> takeInjectQueue() {
        synchronized (injectQueue) {
            java.util.List<double[]> out =
                    new java.util.ArrayList<double[]>(injectQueue);
            injectQueue.clear();
            return out;
        }
    }
    /** Put held events back at the front, order preserved. */
    public static void requeueFront(java.util.List<double[]> evts) {
        if (evts == null) return;
        synchronized (injectQueue) {
            for (int i = evts.size() - 1; i >= 0; i--)
                injectQueue.addFirst(evts.get(i));
        }
    }
    /** Drop the first queued press and its matching release
     *  (repeat world-start tap while one is already pending:
     *  dispatching it on main would freeze createLevel). */
    public static boolean dropFirstPress() {
        synchronized (injectQueue) {
            java.util.Iterator<double[]> it = injectQueue.iterator();
            boolean dropped = false;
            while (it.hasNext()) {
                double[] e = it.next();
                if (!dropped && e[0] == 1 && e[4] == GLFW_PRESS) {
                    it.remove(); dropped = true;
                } else if (dropped && e[0] == 1
                        && e[4] == GLFW_RELEASE) {
                    it.remove(); break;
                }
            }
            return dropped;
        }
    }
    /** First queued mouse-press coords {x,y}, or null. Round 35:
     *  world-start detection must read the QUEUED tap, not the
     *  live cursor (a later touch/release can move it). */
    public static double[] peekInjectPress() {
        synchronized (injectQueue) {
            for (double[] e : injectQueue) {
                if (e[0] == 1 && e[4] == GLFW_PRESS)
                    return new double[]{e[1], e[2]};
            }
        }
        return null;
    }
    public static Throwable takeInjectFailure() {
        Throwable t = injectFailure;
        injectFailure = null;
        return t;
    }
    public static double cursorX() { return cursorX; }
    public static double cursorY() { return cursorY; }

    public static boolean glfwInit() { return true; }
    public static void glfwTerminate() {}
    public static void glfwDefaultWindowHints() {}
    public static void glfwWindowHint(int hint, int value) {}
    public static long glfwCreateWindow(int w, int h, CharSequence t, long monitor, long share) {
        if (!attached && w > 0 && h > 0) { width = w; height = h; }
        title = t == null ? "" : t.toString();
        return 1L;
    }
    public static void glfwDestroyWindow(long window) {}
    public static void glfwMakeContextCurrent(long window) {}
    public static void glfwSwapInterval(int interval) {}
    public static boolean glfwWindowShouldClose(long window) { return shouldClose; }
    public static void glfwSetWindowShouldClose(long window, boolean v) { shouldClose = v; }
    public static void glfwPollEvents() {}
    public static void glfwWaitEventsTimeout(double timeout) {}
    public static void glfwSwapBuffers(long window) {
        try {
            Class.forName("local.bakecraft.step7.Main")
                    .getMethod("present").invoke(null);
        } catch (Throwable ignored) {}
    }
    public static double glfwGetTime() { return System.nanoTime() / 1.0e9 - startSeconds; }
    public static void glfwSetWindowTitle(long window, CharSequence t) { title = t == null ? "" : t.toString(); }
    public static String getTitle() { return title; }
    public static int getFramebufferWidth() { return width; }
    public static int getFramebufferHeight() { return height; }

    public static long glfwGetPrimaryMonitor() { return 2L; }
    public static PointerBuffer glfwGetMonitors() {
        PointerBuffer buf = new PointerBuffer(1);
        buf.put(0, 2L);
        return buf;
    }
    public static long glfwGetCurrentContext() { return 1L; }
    public static long glfwGetWindowMonitor(long window) { return 0L; }
    public static void glfwSetWindowMonitor(long window, long monitor, int x, int y, int w, int h, int refresh) {
        if (w > 0 && h > 0 && !attached) { width = w; height = h; }
    }
    public static GLFWVidMode glfwGetVideoMode(long monitor) { return new GLFWVidMode(width, height); }
    public static GLFWVidMode.Buffer glfwGetVideoModes(long monitor) {
        return new GLFWVidMode.Buffer(new GLFWVidMode[] { new GLFWVidMode(width, height) });
    }
    public static void glfwGetMonitorPos(long monitor, int[] x, int[] y) {
        if (x != null && x.length > 0) x[0] = 0;
        if (y != null && y.length > 0) y[0] = 0;
    }
    public static void glfwGetFramebufferSize(long window, int[] w, int[] h) {
        if (w != null && w.length > 0) w[0] = width;
        if (h != null && h.length > 0) h[0] = height;
    }
    public static void glfwGetWindowPos(long window, int[] x, int[] y) {
        if (x != null && x.length > 0) x[0] = 0;
        if (y != null && y.length > 0) y[0] = 0;
    }
    public static void glfwGetWindowSize(long window, int[] w, int[] h) { glfwGetFramebufferSize(window, w, h); }
    public static void glfwSetWindowIcon(long window, GLFWImage.Buffer images) {}
    public static int glfwGetError(PointerBuffer description) { return GLFW_NO_ERROR; }
    public static int glfwGetKey(long window, int key) {
        return key >= 0 && key < keys.length && keys[key] ? GLFW_PRESS : GLFW_RELEASE;
    }
    public static int glfwGetMouseButton(long window, int button) {
        return button >= 0 && button < buttons.length && buttons[button] ? GLFW_PRESS : GLFW_RELEASE;
    }
    public static void glfwSetCursorPos(long window, double x, double y) { cursorX = x; cursorY = y; }
    public static void glfwSetInputMode(long window, int mode, int value) {}
    public static int glfwGetInputMode(long window, int mode) { return GLFW_CURSOR_NORMAL; }
    public static boolean glfwRawMouseMotionSupported() { return false; }
    public static String glfwGetClipboardString(long window) { return ""; }
    public static void glfwSetClipboardString(long window, CharSequence s) {}
    public static String glfwGetKeyName(int key, int scancode) { return null; }
    public static int glfwGetKeyScancode(int key) { return 0; }

    public static GLFWErrorCallback glfwSetErrorCallback(GLFWErrorCallbackI cb) {
        GLFWErrorCallbackI old = errorCb; errorCb = cb;
        return old == null ? null : GLFWErrorCallback.create(old);
    }
    public static GLFWCursorPosCallback glfwSetCursorPosCallback(long w, GLFWCursorPosCallbackI cb) {
        GLFWCursorPosCallbackI old = cursorPosCb; cursorPosCb = cb;
        return old == null ? null : GLFWCursorPosCallback.create(old);
    }
    public static GLFWMouseButtonCallback glfwSetMouseButtonCallback(long w, GLFWMouseButtonCallbackI cb) {
        GLFWMouseButtonCallbackI old = mouseButtonCb; mouseButtonCb = cb;
        return old == null ? null : GLFWMouseButtonCallback.create(old);
    }
    public static GLFWScrollCallback glfwSetScrollCallback(long w, GLFWScrollCallbackI cb) {
        GLFWScrollCallbackI old = scrollCb; scrollCb = cb;
        return old == null ? null : GLFWScrollCallback.create(old);
    }
    public static GLFWDropCallback glfwSetDropCallback(long w, GLFWDropCallbackI cb) {
        GLFWDropCallbackI old = dropCb; dropCb = cb;
        return old == null ? null : GLFWDropCallback.create(old);
    }
    public static GLFWKeyCallback glfwSetKeyCallback(long w, GLFWKeyCallbackI cb) {
        GLFWKeyCallbackI old = keyCb; keyCb = cb;
        return old == null ? null : GLFWKeyCallback.create(old);
    }
    public static GLFWCharModsCallback glfwSetCharModsCallback(long w, GLFWCharModsCallbackI cb) {
        GLFWCharModsCallbackI old = charModsCb; charModsCb = cb;
        return old == null ? null : GLFWCharModsCallback.create(old);
    }
    public static GLFWCursorEnterCallback glfwSetCursorEnterCallback(long w, GLFWCursorEnterCallbackI cb) {
        GLFWCursorEnterCallbackI old = cursorEnterCb; cursorEnterCb = cb;
        return old == null ? null : GLFWCursorEnterCallback.create(old);
    }
    public static GLFWFramebufferSizeCallback glfwSetFramebufferSizeCallback(long w, GLFWFramebufferSizeCallbackI cb) {
        GLFWFramebufferSizeCallbackI old = framebufferSizeCb; framebufferSizeCb = cb;
        return old == null ? null : GLFWFramebufferSizeCallback.create(old);
    }
    public static GLFWWindowFocusCallback glfwSetWindowFocusCallback(long w, GLFWWindowFocusCallbackI cb) {
        GLFWWindowFocusCallbackI old = windowFocusCb; windowFocusCb = cb;
        return old == null ? null : GLFWWindowFocusCallback.create(old);
    }
    public static GLFWWindowPosCallback glfwSetWindowPosCallback(long w, GLFWWindowPosCallbackI cb) {
        GLFWWindowPosCallbackI old = windowPosCb; windowPosCb = cb;
        return old == null ? null : GLFWWindowPosCallback.create(old);
    }
    public static GLFWWindowSizeCallback glfwSetWindowSizeCallback(long w, GLFWWindowSizeCallbackI cb) {
        GLFWWindowSizeCallbackI old = windowSizeCb; windowSizeCb = cb;
        return old == null ? null : GLFWWindowSizeCallback.create(old);
    }
    public static GLFWMonitorCallback glfwSetMonitorCallback(GLFWMonitorCallbackI cb) { return null; }
}
