package org.lwjgl.glfw;
import org.lwjgl.system.CustomBuffer;
/** BakeCraft shim: one fake video mode = the UIKit drawable size. */
public class GLFWVidMode {
    private final int width, height;
    public GLFWVidMode(int w, int h) { width = w; height = h; }
    public int width() { return width; }
    public int height() { return height; }
    public int redBits() { return 8; }
    public int greenBits() { return 8; }
    public int blueBits() { return 8; }
    public int refreshRate() { return 60; }
    public static class Buffer extends CustomBuffer<Buffer> {
        private final GLFWVidMode[] modes;
        public Buffer(GLFWVidMode[] modes) { super(modes.length); this.modes = modes; }
        private GLFWVidMode cur() { return modes[Math.min(position, modes.length - 1)]; }
        public int width() { return cur().width(); }
        public int height() { return cur().height(); }
        public int redBits() { return 8; }
        public int greenBits() { return 8; }
        public int blueBits() { return 8; }
        public int refreshRate() { return 60; }
    }
}
