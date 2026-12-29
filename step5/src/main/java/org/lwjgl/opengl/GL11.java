package org.lwjgl.opengl;

import org.robovm.rt.VM;
import org.robovm.rt.bro.Bro;
import org.robovm.rt.bro.annotation.Bridge;
import org.robovm.rt.bro.annotation.Library;
import org.robovm.rt.bro.annotation.Pointer;
import org.robovm.rt.bro.ptr.BytePtr;
import org.robovm.rt.bro.Struct;
import org.robovm.rt.bro.ptr.IntPtr;

/**
 * BakeCraft LWJGL shim: subset of org.lwjgl.opengl.GL11 (LWJGL 3.2.2 API
 * surface, same names/constants as desktop) backed by real iOS OpenGL ES
 * via RoboVM @Bridge calls into OpenGLES.framework. No JNI, no JIT: these
 * become direct native calls in the AOT binary.
 *
 * Only the calls listed here exist. Anything else Minecraft uses is a
 * compile-time absence, not a silent stub. See step4/LWJGL_SHIM.md.
 */
@Library("OpenGLES")
public final class GL11 {
    // RoboVM Bro: @Bridge methods are NOT bound automatically. Without
    // Bro.bind() every call throws UnsatisfiedLinkError "... not bound"
    // (XR 2026-12-29: glViewport). CocoaTouch classes bind themselves in
    // their own static initializers; shim classes must do the same.
    static { Bro.bind(GL11.class); }
    private GL11() {}

    // Constants (values identical in desktop GL and GLES)
    public static final int GL_FALSE = 0, GL_TRUE = 1;
    public static final int GL_TRIANGLES = 0x0004;
    public static final int GL_UNSIGNED_BYTE = 0x1401, GL_UNSIGNED_SHORT = 0x1403;
    public static final int GL_UNSIGNED_INT = 0x1405, GL_FLOAT = 0x1406;
    public static final int GL_DEPTH_TEST = 0x0B71, GL_CULL_FACE = 0x0B44;
    public static final int GL_BLEND = 0x0BE2, GL_TEXTURE_2D = 0x0DE1;
    public static final int GL_COLOR_BUFFER_BIT = 0x4000, GL_DEPTH_BUFFER_BIT = 0x0100;
    public static final int GL_RGBA = 0x1908, GL_RGB = 0x1907;
    public static final int GL_NEAREST = 0x2600, GL_LINEAR = 0x2601;
    public static final int GL_TEXTURE_MAG_FILTER = 0x2800, GL_TEXTURE_MIN_FILTER = 0x2801;
    public static final int GL_TEXTURE_WRAP_S = 0x2802, GL_TEXTURE_WRAP_T = 0x2803;
    public static final int GL_REPEAT = 0x2901, GL_CLAMP_TO_EDGE = 0x812F;
    public static final int GL_VENDOR = 0x1F00, GL_RENDERER = 0x1F01;
    public static final int GL_VERSION = 0x1F02, GL_SHADING_LANGUAGE_VERSION = 0x8B8C;
    public static final int GL_TEXTURE0 = 0x84C0;
    public static final int GL_BACK = 0x0405, GL_FRONT = 0x0404;

    @Bridge(symbol = "glClearColor") public static native void glClearColor(float r, float g, float b, float a);
    @Bridge(symbol = "glClear") public static native void glClear(int mask);
    @Bridge(symbol = "glViewport") public static native void glViewport(int x, int y, int w, int h);
    @Bridge(symbol = "glEnable") public static native void glEnable(int cap);
    @Bridge(symbol = "glDisable") public static native void glDisable(int cap);
    @Bridge(symbol = "glCullFace") public static native void glCullFace(int mode);
    @Bridge(symbol = "glDrawArrays") public static native void glDrawArrays(int mode, int first, int count);
    @Bridge(symbol = "glDrawElements") public static native void glDrawElements(int mode, int count, int type, @Pointer long offset);
    @Bridge(symbol = "glGetError") public static native int glGetError();
    @Bridge(symbol = "glFinish") public static native void glFinish();
    @Bridge(symbol = "glFlush") public static native void glFlush();

    @Bridge(symbol = "glGenTextures") private static native void nglGenTextures(int n, @Pointer long out);
    @Bridge(symbol = "glBindTexture") public static native void glBindTexture(int target, int texture);
    @Bridge(symbol = "glActiveTexture") public static native void glActiveTexture(int texture);
    @Bridge(symbol = "glTexParameteri") public static native void glTexParameteri(int target, int pname, int param);
    @Bridge(symbol = "glTexImage2D") private static native void nglTexImage2D(int target, int level, int internalformat,
            int width, int height, int border, int format, int type, @Pointer long pixels);
    @Bridge(symbol = "glDeleteTextures") private static native void nglDeleteTextures(int n, @Pointer long textures);
    @Bridge(symbol = "glGetString") private static native @Pointer long nglGetString(int name);

    public static int glGenTextures() {
        IntPtr out = new IntPtr(0);
        nglGenTextures(1, out.getHandle());
        return out.asIntBuffer(1).get(0);
    }

    public static void glTexImage2D(int target, int level, int internalformat, int width, int height,
                                    int border, int format, int type, byte[] pixels) {
        BytePtr ptr = null;
        if (pixels != null) {
            ptr = Struct.allocate(BytePtr.class, pixels.length);
            ptr.asByteBuffer(pixels.length).put(pixels);
        }
        nglTexImage2D(target, level, internalformat, width, height, border, format, type,
                ptr == null ? 0L : ptr.getHandle());
    }

    public static void glDeleteTextures(int texture) {
        IntPtr in = new IntPtr(texture);
        nglDeleteTextures(1, in.getHandle());
    }

    public static String glGetString(int name) {
        long addr = nglGetString(name);
        if (addr == 0) return "(null)";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 256; i++) {
            byte b = VM.getByte(addr + i);
            if (b == 0) break;
            sb.append((char) (b & 0xFF));
        }
        return sb.toString();
    }
}
