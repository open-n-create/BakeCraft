package org.lwjgl.opengl;
import java.nio.ByteBuffer;
import bakecraft.shim.gl.GlNative;
public final class GL15 {
    private GL15() {}
    public static final int GL_ARRAY_BUFFER = 0x8892;
    public static final int GL_ELEMENT_ARRAY_BUFFER = 0x8893;
    public static final int GL_STATIC_DRAW = 0x88E4;
    public static final int GL_DYNAMIC_DRAW = 0x88E8;
    public static final int GL_STREAM_DRAW = 0x88E0;
    public static int glGenBuffers() { return GlNative.genOne(1); }
    public static void glBindBuffer(int target, int buffer) {
        // Round 67: GL11 must know when client-array pointers are
        // actually VBO offsets (chunk VertexBuffer draws).
        if (target == GL_ARRAY_BUFFER)
            GL11.setBoundArrayBuffer(buffer);
        if (GlNative.available) GlNative.glBindBuffer(target, buffer);
    }
    public static void glBufferData(int target, ByteBuffer data, int usage) {
        if (!GlNative.available) return;
        ByteBuffer d = data.duplicate();
        byte[] bytes = new byte[d.remaining()];
        d.get(bytes);
        GlNative.glBufferData(target, bytes.length, GlNative.bytesPtr(bytes), usage);
    }
    public static void glBufferData(int target, float[] data, int usage) {
        if (GlNative.available) GlNative.glBufferData(target, (long) data.length * 4L,
                GlNative.floatsPtr(data, 0, data.length), usage);
    }
    public static void glBufferData(int target, int[] data, int usage) {
        if (GlNative.available) GlNative.glBufferData(target, (long) data.length * 4L,
                GlNative.intsPtr(data, 0, data.length), usage);
    }
    public static void glBufferData(int target, long size, int usage) {
        if (GlNative.available) GlNative.glBufferData(target, size, 0L, usage);
    }
    public static void glBufferSubData(int target, long offset, float[] data) {
        if (GlNative.available) GlNative.glBufferSubData(target, offset, (long) data.length * 4L,
                GlNative.floatsPtr(data, 0, data.length));
    }
    public static void glDeleteBuffers(int buffer) {
        if (GlNative.available) GlNative.glDeleteBuffers(1, GlNative.intsPtr(new int[]{buffer}, 0, 1));
    }
}
