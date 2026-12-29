package org.lwjgl.opengl;

import org.robovm.rt.VM;
import org.robovm.rt.bro.Struct;
import org.robovm.rt.bro.Bro;
import org.robovm.rt.bro.annotation.Bridge;
import org.robovm.rt.bro.annotation.Library;
import org.robovm.rt.bro.annotation.Pointer;
import org.robovm.rt.bro.ptr.BytePtr;
import org.robovm.rt.bro.ptr.FloatPtr;
import org.robovm.rt.bro.ptr.IntPtr;

/** BakeCraft LWJGL shim: GL20 shaders/programs/attribs -> iOS GLES. See GL11. */
@Library("OpenGLES")
public final class GL20 {
    // RoboVM Bro: @Bridge methods are NOT bound automatically. Without
    // Bro.bind() every call throws UnsatisfiedLinkError "... not bound"
    // (XR 2026-12-29: glViewport). CocoaTouch classes bind themselves in
    // their own static initializers; shim classes must do the same.
    static { Bro.bind(GL20.class); }
    private GL20() {}

    public static final int GL_VERTEX_SHADER = 0x8B31;
    public static final int GL_FRAGMENT_SHADER = 0x8B30;
    public static final int GL_COMPILE_STATUS = 0x8B81;
    public static final int GL_LINK_STATUS = 0x8B82;
    public static final int GL_INFO_LOG_LENGTH = 0x8B84;

    @Bridge(symbol = "glCreateShader") public static native int glCreateShader(int type);
    @Bridge(symbol = "glShaderSource") private static native void nglShaderSource(int shader, int count,
            @Pointer long strings, @Pointer long lengths);
    @Bridge(symbol = "glCompileShader") public static native void glCompileShader(int shader);
    @Bridge(symbol = "glGetShaderiv") private static native void nglGetShaderiv(int shader, int pname, @Pointer long out);
    @Bridge(symbol = "glGetShaderInfoLog") private static native void nglGetShaderInfoLog(int shader, int bufSize,
            @Pointer long length, @Pointer long infoLog);
    @Bridge(symbol = "glCreateProgram") public static native int glCreateProgram();
    @Bridge(symbol = "glAttachShader") public static native void glAttachShader(int program, int shader);
    @Bridge(symbol = "glLinkProgram") public static native void glLinkProgram(int program);
    @Bridge(symbol = "glGetProgramiv") private static native void nglGetProgramiv(int program, int pname, @Pointer long out);
    @Bridge(symbol = "glGetProgramInfoLog") private static native void nglGetProgramInfoLog(int program, int bufSize,
            @Pointer long length, @Pointer long infoLog);
    @Bridge(symbol = "glUseProgram") public static native void glUseProgram(int program);
    @Bridge(symbol = "glDeleteShader") public static native void glDeleteShader(int shader);
    @Bridge(symbol = "glGetAttribLocation") private static native int nglGetAttribLocation(int program, @Pointer long name);
    @Bridge(symbol = "glGetUniformLocation") private static native int nglGetUniformLocation(int program, @Pointer long name);
    @Bridge(symbol = "glEnableVertexAttribArray") public static native void glEnableVertexAttribArray(int index);
    @Bridge(symbol = "glDisableVertexAttribArray") public static native void glDisableVertexAttribArray(int index);
    @Bridge(symbol = "glVertexAttribPointer") public static native void glVertexAttribPointer(int index, int size,
            int type, boolean normalized, int stride, @Pointer long offset);
    @Bridge(symbol = "glUniformMatrix4fv") private static native void nglUniformMatrix4fv(int location, int count,
            boolean transpose, @Pointer long value);
    @Bridge(symbol = "glUniform1i") public static native void glUniform1i(int location, int v0);
    @Bridge(symbol = "glUniform1f") public static native void glUniform1f(int location, float v0);
    @Bridge(symbol = "glUniform3f") public static native void glUniform3f(int location, float v0, float v1, float v2);
    @Bridge(symbol = "glUniform4f") public static native void glUniform4f(int location, float v0, float v1, float v2, float v3);

    public static void glShaderSource(int shader, CharSequence source) {
        BytePtr str = BytePtr.toBytePtrAsciiZ(source.toString());
        BytePtr.BytePtrPtr arr = Struct.allocate(BytePtr.BytePtrPtr.class, 1);
        VM.setPointer(arr.getHandle(), str.getHandle());
        nglShaderSource(shader, 1, arr.getHandle(), 0L);
    }

    public static int glGetShaderi(int shader, int pname) {
        IntPtr out = new IntPtr(0);
        nglGetShaderiv(shader, pname, out.getHandle());
        return out.asIntBuffer(1).get(0);
    }

    public static int glGetProgrami(int program, int pname) {
        IntPtr out = new IntPtr(0);
        nglGetProgramiv(program, pname, out.getHandle());
        return out.asIntBuffer(1).get(0);
    }

    public static String glGetShaderInfoLog(int shader) {
        int len = Math.max(1, glGetShaderi(shader, GL_INFO_LOG_LENGTH));
        BytePtr buf = Struct.allocate(BytePtr.class, len + 1);
        nglGetShaderInfoLog(shader, len + 1, 0L, buf.getHandle());
        return readAsciiZ(buf.getHandle(), len + 1);
    }

    public static String glGetProgramInfoLog(int program) {
        int len = Math.max(1, glGetProgrami(program, GL_INFO_LOG_LENGTH));
        BytePtr buf = Struct.allocate(BytePtr.class, len + 1);
        nglGetProgramInfoLog(program, len + 1, 0L, buf.getHandle());
        return readAsciiZ(buf.getHandle(), len + 1);
    }

    private static String readAsciiZ(long addr, int cap) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < cap; i++) {
            byte b = VM.getByte(addr + i);
            if (b == 0) break;
            sb.append((char) (b & 0xFF));
        }
        return sb.toString();
    }

    public static int glGetAttribLocation(int program, CharSequence name) {
        return nglGetAttribLocation(program, BytePtr.toBytePtrAsciiZ(name.toString()).getHandle());
    }

    public static int glGetUniformLocation(int program, CharSequence name) {
        return nglGetUniformLocation(program, BytePtr.toBytePtrAsciiZ(name.toString()).getHandle());
    }

    public static void glUniformMatrix4fv(int location, boolean transpose, float[] value) {
        FloatPtr ptr = Struct.allocate(FloatPtr.class, value.length);
        ptr.asFloatBuffer(value.length).put(value);
        nglUniformMatrix4fv(location, 1, transpose, ptr.getHandle());
    }
}
