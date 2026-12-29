package org.lwjgl.opengl;

import org.robovm.rt.bro.Bro;
import org.robovm.rt.bro.annotation.Bridge;
import org.robovm.rt.bro.annotation.Library;
import org.robovm.rt.bro.annotation.Pointer;
import org.robovm.rt.bro.Struct;
import org.robovm.rt.bro.ptr.FloatPtr;
import org.robovm.rt.bro.ptr.IntPtr;

/** BakeCraft LWJGL shim: GL15 buffer objects -> iOS GLES. See GL11. */
@Library("OpenGLES")
public final class GL15 {
    // RoboVM Bro: @Bridge methods are NOT bound automatically. Without
    // Bro.bind() every call throws UnsatisfiedLinkError "... not bound"
    // (XR 2026-12-29: glViewport). CocoaTouch classes bind themselves in
    // their own static initializers; shim classes must do the same.
    static { Bro.bind(GL15.class); }
    private GL15() {}

    public static final int GL_ARRAY_BUFFER = 0x8892;
    public static final int GL_ELEMENT_ARRAY_BUFFER = 0x8893;
    public static final int GL_STATIC_DRAW = 0x88E4;
    public static final int GL_DYNAMIC_DRAW = 0x88E8;
    public static final int GL_STREAM_DRAW = 0x88E0;

    @Bridge(symbol = "glGenBuffers") private static native void nglGenBuffers(int n, @Pointer long out);
    @Bridge(symbol = "glBindBuffer") public static native void glBindBuffer(int target, int buffer);
    @Bridge(symbol = "glBufferData") private static native void nglBufferData(int target, long size, @Pointer long data, int usage);
    @Bridge(symbol = "glBufferSubData") private static native void nglBufferSubData(int target, long offset, long size, @Pointer long data);
    @Bridge(symbol = "glDeleteBuffers") private static native void nglDeleteBuffers(int n, @Pointer long buffers);

    public static int glGenBuffers() {
        IntPtr out = new IntPtr(0);
        nglGenBuffers(1, out.getHandle());
        return out.asIntBuffer(1).get(0);
    }

    /** LWJGL takes a FloatBuffer; the shim takes float[] (documented gap). */
    public static void glBufferData(int target, float[] data, int usage) {
        FloatPtr ptr = Struct.allocate(FloatPtr.class, data.length);
        ptr.asFloatBuffer(data.length).put(data);
        nglBufferData(target, (long) data.length * 4L, ptr.getHandle(), usage);
    }

    public static void glBufferData(int target, int[] data, int usage) {
        IntPtr ptr = Struct.allocate(IntPtr.class, data.length);
        ptr.asIntBuffer(data.length).put(data);
        nglBufferData(target, (long) data.length * 4L, ptr.getHandle(), usage);
    }

    public static void glBufferData(int target, long size, int usage) {
        nglBufferData(target, size, 0L, usage);
    }

    public static void glBufferSubData(int target, long offset, float[] data) {
        FloatPtr ptr = Struct.allocate(FloatPtr.class, data.length);
        ptr.asFloatBuffer(data.length).put(data);
        nglBufferSubData(target, offset, (long) data.length * 4L, ptr.getHandle());
    }

    public static void glDeleteBuffers(int buffer) {
        IntPtr in = new IntPtr(buffer);
        nglDeleteBuffers(1, in.getHandle());
    }
}
