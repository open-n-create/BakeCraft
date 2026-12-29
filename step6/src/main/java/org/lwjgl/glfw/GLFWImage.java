package org.lwjgl.glfw;
import java.nio.ByteBuffer;
import org.lwjgl.system.CustomBuffer;
import org.lwjgl.system.MemoryStack;
public class GLFWImage {
    public static class Buffer extends CustomBuffer<Buffer> {
        private int width, height; private ByteBuffer pixels;
        public Buffer(int capacity) { super(capacity); }
        public Buffer width(int w) { width = w; return this; }
        public Buffer height(int h) { height = h; return this; }
        public Buffer pixels(ByteBuffer p) { pixels = p; return this; }
        public int width() { return width; }
        public int height() { return height; }
        public ByteBuffer pixels() { return pixels; }
    }
    public static Buffer mallocStack(int capacity, MemoryStack stack) { return new Buffer(capacity); }
    public static Buffer malloc(int capacity) { return new Buffer(capacity); }
}
