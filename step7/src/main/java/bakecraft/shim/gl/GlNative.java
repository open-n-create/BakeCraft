package bakecraft.shim.gl;

import org.robovm.rt.VM;
import org.robovm.rt.bro.Bro;
import org.robovm.rt.bro.Struct;
import org.robovm.rt.bro.annotation.Bridge;
import org.robovm.rt.bro.annotation.Library;
import org.robovm.rt.bro.annotation.Pointer;
import org.robovm.rt.bro.ptr.BytePtr;
import org.robovm.rt.bro.ptr.FloatPtr;
import org.robovm.rt.bro.ptr.IntPtr;

/**
 * BakeCraft Step 6: raw iOS OpenGL ES bridge for the LWJGL shim.
 * On desktop (pre-flight JVM) Bro.bind fails and available=false:
 * every LWJGL GL call becomes a recorded no-op / fake id, so vanilla
 * Blaze3D code paths execute identically without a GPU. On the XR the
 * same calls are real GLES3 calls into OpenGLES.framework.
 */
@Library("OpenGLES")
public final class GlNative {
    public static final boolean available;
    static {
        boolean ok;
        try { Bro.bind(GlNative.class); ok = true; }
        catch (Throwable t) { ok = false; }
        available = ok;
    }
    private GlNative() {}

    @Bridge(symbol = "glClearColor") public static native void glClearColor(float r, float g, float b, float a);
    @Bridge(symbol = "glClear") public static native void glClear(int mask);
    @Bridge(symbol = "glClearDepthf") public static native void glClearDepthf(float d);
    @Bridge(symbol = "glClearStencil") public static native void glClearStencil(int s);
    @Bridge(symbol = "glViewport") public static native void glViewport(int x, int y, int w, int h);
    @Bridge(symbol = "glEnable") public static native void glEnable(int cap);
    @Bridge(symbol = "glDisable") public static native void glDisable(int cap);
    @Bridge(symbol = "glCullFace") public static native void glCullFace(int mode);
    @Bridge(symbol = "glFrontFace") public static native void glFrontFace(int mode);
    @Bridge(symbol = "glDrawArrays") public static native void glDrawArrays(int mode, int first, int count);
    @Bridge(symbol = "glDrawElements") public static native void glDrawElements(int mode, int count, int type, @Pointer long offset);
    @Bridge(symbol = "glGetError") public static native int glGetError();
    @Bridge(symbol = "glFinish") public static native void glFinish();
    @Bridge(symbol = "glFlush") public static native void glFlush();
    @Bridge(symbol = "glBlendFunc") public static native void glBlendFunc(int s, int d);
    @Bridge(symbol = "glBlendFuncSeparate") public static native void glBlendFuncSeparate(int s, int d, int sa, int da);
    @Bridge(symbol = "glBlendColor") public static native void glBlendColor(float r, float g, float b, float a);
    @Bridge(symbol = "glBlendEquation") public static native void glBlendEquation(int mode);
    @Bridge(symbol = "glDepthFunc") public static native void glDepthFunc(int f);
    @Bridge(symbol = "glDepthMask") public static native void glDepthMask(boolean m);
    @Bridge(symbol = "glColorMask") public static native void glColorMask(boolean r, boolean g, boolean b, boolean a);
    @Bridge(symbol = "glScissor") public static native void glScissor(int x, int y, int w, int h);
    @Bridge(symbol = "glPixelStorei") public static native void glPixelStorei(int pname, int param);
    @Bridge(symbol = "glLineWidth") public static native void glLineWidth(float w);
    @Bridge(symbol = "glPolygonOffset") public static native void glPolygonOffset(float f, float u);
    @Bridge(symbol = "glStencilFunc") public static native void glStencilFunc(int f, int ref, int mask);
    @Bridge(symbol = "glStencilMask") public static native void glStencilMask(int mask);
    @Bridge(symbol = "glStencilOp") public static native void glStencilOp(int fail, int zfail, int zpass);
    @Bridge(symbol = "glReadPixels") public static native void glReadPixels(int x, int y, int w, int h, int format, int type, @Pointer long pixels);
    @Bridge(symbol = "glGetIntegerv") public static native void glGetIntegerv(int pname, @Pointer long out);
    @Bridge(symbol = "glGetFloatv") public static native void glGetFloatv(int pname, @Pointer long out);
    @Bridge(symbol = "glGetString") public static native @Pointer long glGetStringPtr(int name);

    @Bridge(symbol = "glGenTextures") public static native void glGenTextures(int n, @Pointer long out);
    @Bridge(symbol = "glBindTexture") public static native void glBindTexture(int target, int tex);
    @Bridge(symbol = "glActiveTexture") public static native void glActiveTexture(int unit);
    @Bridge(symbol = "glTexParameteri") public static native void glTexParameteri(int target, int pname, int param);
    @Bridge(symbol = "glTexParameterf") public static native void glTexParameterf(int target, int pname, float param);
    @Bridge(symbol = "glTexImage2D") public static native void glTexImage2D(int target, int level, int internal,
            int w, int h, int border, int format, int type, @Pointer long pixels);
    @Bridge(symbol = "glTexSubImage2D") public static native void glTexSubImage2D(int target, int level,
            int x, int y, int w, int h, int format, int type, @Pointer long pixels);
    @Bridge(symbol = "glCopyTexSubImage2D") public static native void glCopyTexSubImage2D(int target, int level,
            int xoff, int yoff, int x, int y, int w, int h);
    @Bridge(symbol = "glDeleteTextures") public static native void glDeleteTextures(int n, @Pointer long tex);
    @Bridge(symbol = "glGetTexLevelParameteriv") public static native void glGetTexLevelParameteriv(int target, int level, int pname, @Pointer long out);
    @Bridge(symbol = "glGenerateMipmap") public static native void glGenerateMipmap(int target);

    @Bridge(symbol = "glGenBuffers") public static native void glGenBuffers(int n, @Pointer long out);
    @Bridge(symbol = "glBindBuffer") public static native void glBindBuffer(int target, int buf);
    @Bridge(symbol = "glBufferData") public static native void glBufferData(int target, long size, @Pointer long data, int usage);
    @Bridge(symbol = "glBufferSubData") public static native void glBufferSubData(int target, long off, long size, @Pointer long data);
    @Bridge(symbol = "glDeleteBuffers") public static native void glDeleteBuffers(int n, @Pointer long bufs);

    @Bridge(symbol = "glCreateShader") public static native int glCreateShader(int type);
    @Bridge(symbol = "glShaderSource") public static native void glShaderSource(int shader, int count, @Pointer long strings, @Pointer long lengths);
    @Bridge(symbol = "glCompileShader") public static native void glCompileShader(int shader);
    @Bridge(symbol = "glGetShaderiv") public static native void glGetShaderiv(int shader, int pname, @Pointer long out);
    @Bridge(symbol = "glGetShaderInfoLog") public static native void glGetShaderInfoLog(int shader, int bufSize, @Pointer long len, @Pointer long log);
    @Bridge(symbol = "glCreateProgram") public static native int glCreateProgram();
    @Bridge(symbol = "glAttachShader") public static native void glAttachShader(int program, int shader);
    @Bridge(symbol = "glLinkProgram") public static native void glLinkProgram(int program);
    @Bridge(symbol = "glGetProgramiv") public static native void glGetProgramiv(int program, int pname, @Pointer long out);
    @Bridge(symbol = "glGetProgramInfoLog") public static native void glGetProgramInfoLog(int program, int bufSize, @Pointer long len, @Pointer long log);
    @Bridge(symbol = "glUseProgram") public static native void glUseProgram(int program);
    @Bridge(symbol = "glDeleteShader") public static native void glDeleteShader(int shader);
    @Bridge(symbol = "glDeleteProgram") public static native void glDeleteProgram(int program);
    @Bridge(symbol = "glGetAttribLocation") public static native int glGetAttribLocation(int program, @Pointer long name);
    @Bridge(symbol = "glGetUniformLocation") public static native int glGetUniformLocation(int program, @Pointer long name);
    @Bridge(symbol = "glEnableVertexAttribArray") public static native void glEnableVertexAttribArray(int i);
    @Bridge(symbol = "glDisableVertexAttribArray") public static native void glDisableVertexAttribArray(int i);
    @Bridge(symbol = "glVertexAttribPointer") public static native void glVertexAttribPointer(int i, int size, int type, boolean norm, int stride, @Pointer long off);
    @Bridge(symbol = "glVertexAttrib4f") public static native void glVertexAttrib4f(int i, float x, float y, float z, float w);
    @Bridge(symbol = "glVertexAttrib2f") public static native void glVertexAttrib2f(int i, float x, float y);
    @Bridge(symbol = "glUniform1i") public static native void glUniform1i(int loc, int v);
    @Bridge(symbol = "glUniform1f") public static native void glUniform1f(int loc, float v);
    @Bridge(symbol = "glUniform2f") public static native void glUniform2f(int loc, float a, float b);
    @Bridge(symbol = "glUniform3f") public static native void glUniform3f(int loc, float a, float b, float c);
    @Bridge(symbol = "glUniform4f") public static native void glUniform4f(int loc, float a, float b, float c, float d);
    @Bridge(symbol = "glUniform1iv") public static native void glUniform1iv(int loc, int count, @Pointer long v);
    @Bridge(symbol = "glUniform2iv") public static native void glUniform2iv(int loc, int count, @Pointer long v);
    @Bridge(symbol = "glUniform3iv") public static native void glUniform3iv(int loc, int count, @Pointer long v);
    @Bridge(symbol = "glUniform4iv") public static native void glUniform4iv(int loc, int count, @Pointer long v);
    @Bridge(symbol = "glUniform1fv") public static native void glUniform1fv(int loc, int count, @Pointer long v);
    @Bridge(symbol = "glUniform2fv") public static native void glUniform2fv(int loc, int count, @Pointer long v);
    @Bridge(symbol = "glUniform3fv") public static native void glUniform3fv(int loc, int count, @Pointer long v);
    @Bridge(symbol = "glUniform4fv") public static native void glUniform4fv(int loc, int count, @Pointer long v);
    @Bridge(symbol = "glUniformMatrix2fv") public static native void glUniformMatrix2fv(int loc, int count, boolean t, @Pointer long v);
    @Bridge(symbol = "glUniformMatrix3fv") public static native void glUniformMatrix3fv(int loc, int count, boolean t, @Pointer long v);
    @Bridge(symbol = "glUniformMatrix4fv") public static native void glUniformMatrix4fv(int loc, int count, boolean t, @Pointer long v);

    @Bridge(symbol = "glGenFramebuffers") public static native void glGenFramebuffers(int n, @Pointer long out);
    @Bridge(symbol = "glBindFramebuffer") public static native void glBindFramebuffer(int target, int fb);
    @Bridge(symbol = "glFramebufferTexture2D") public static native void glFramebufferTexture2D(int target, int att, int textarget, int tex, int level);
    @Bridge(symbol = "glCheckFramebufferStatus") public static native int glCheckFramebufferStatus(int target);
    @Bridge(symbol = "glDeleteFramebuffers") public static native void glDeleteFramebuffers(int n, @Pointer long fbs);
    @Bridge(symbol = "glGetFramebufferAttachmentParameteriv") public static native void glGetFramebufferAttachmentParameteriv(int target, int att, int pname, @Pointer long out);
    @Bridge(symbol = "glBlitFramebuffer") public static native void glBlitFramebuffer(int sx0, int sy0, int sx1, int sy1,
            int dx0, int dy0, int dx1, int dy1, int mask, int filter);
    @Bridge(symbol = "glGetRenderbufferParameteriv") public static native void glGetRenderbufferParameteriv(int target, int pname, @Pointer long out);
    @Bridge(symbol = "glGenRenderbuffers") public static native void glGenRenderbuffers(int n, @Pointer long out);
    @Bridge(symbol = "glBindRenderbuffer") public static native void glBindRenderbuffer(int target, int rb);
    @Bridge(symbol = "glRenderbufferStorage") public static native void glRenderbufferStorage(int target, int internal, int w, int h);
    @Bridge(symbol = "glFramebufferRenderbuffer") public static native void glFramebufferRenderbuffer(int target, int att, int rbtarget, int rb);
    @Bridge(symbol = "glDeleteRenderbuffers") public static native void glDeleteRenderbuffers(int n, @Pointer long rbs);

    /** Round 30: query helpers for actual framebuffer size.
     *  Bounds/drawable dims lied in LiveContainer (round 29:
     *  bounds landscape, attachment portrait, left-strip render);
     *  the GL attachment itself is the only authority. */
    public static int[] getIntegerv(int pname, int count) {
        int[] out = new int[count];
        if (!available) return out;
        IntPtr ptr = Struct.allocate(IntPtr.class, count);
        glGetIntegerv(pname, ptr.getHandle());
        ptr.asIntBuffer(count).get(out);
        return out;
    }
    public static int getFramebufferAttachmentParameteri(
            int target, int att, int pname) {
        if (!available) return 0;
        IntPtr out = new IntPtr(0);
        glGetFramebufferAttachmentParameteriv(target, att, pname,
                out.getHandle());
        return out.asIntBuffer(1).get(0);
    }
    public static int getRenderbufferParameteri(int pname) {
        if (!available) return 0;
        IntPtr out = new IntPtr(0);
        glGetRenderbufferParameteriv(0x8D41, pname, out.getHandle());
        return out.asIntBuffer(1).get(0);
    }
    public static int getTexLevelParameteri(int level, int pname) {
        if (!available) return 0;
        IntPtr out = new IntPtr(0);
        glGetTexLevelParameteriv(0x0DE1, level, pname, out.getHandle());
        return out.asIntBuffer(1).get(0);
    }

    public static int shaderStatus(int shader) {
        IntPtr out = new IntPtr(0);
        glGetShaderiv(shader, 0x8B81, out.getHandle()); // GL_COMPILE_STATUS
        return out.asIntBuffer(1).get(0);
    }
    public static int programStatus(int program) {
        IntPtr out = new IntPtr(0);
        glGetProgramiv(program, 0x8B82, out.getHandle()); // GL_LINK_STATUS
        return out.asIntBuffer(1).get(0);
    }

    // helpers shared by the LWJGL classes
    public static int genOne(int kind) {
        if (!available) return 1000 + kind;
        IntPtr out = new IntPtr(0);
        if (kind == 0) glGenTextures(1, out.getHandle());
        else if (kind == 1) glGenBuffers(1, out.getHandle());
        else if (kind == 2) glGenFramebuffers(1, out.getHandle());
        else glGenRenderbuffers(1, out.getHandle());
        return out.asIntBuffer(1).get(0);
    }
    public static long bytesPtr(byte[] data) {
        if (data == null) return 0L;
        BytePtr ptr = Struct.allocate(BytePtr.class, Math.max(1, data.length));
        ptr.asByteBuffer(data.length).put(data);
        return ptr.getHandle();
    }
    public static long floatsPtr(float[] data, int offset, int length) {
        FloatPtr ptr = Struct.allocate(FloatPtr.class, Math.max(1, length));
        ptr.asFloatBuffer(length).put(data, offset, length);
        return ptr.getHandle();
    }
    public static long intsPtr(int[] data, int offset, int length) {
        IntPtr ptr = Struct.allocate(IntPtr.class, Math.max(1, length));
        ptr.asIntBuffer(length).put(data, offset, length);
        return ptr.getHandle();
    }
    public static long asciiZ(String s) { return BytePtr.toBytePtrAsciiZ(s).getHandle(); }
    public static long pointerArray(long ptr) {
        BytePtr.BytePtrPtr arr = Struct.allocate(BytePtr.BytePtrPtr.class, 1);
        VM.setPointer(arr.getHandle(), ptr);
        return arr.getHandle();
    }
    /** glReadPixels into a fresh byte[w*h*4] (bytesPtr copies in
     *  only, so readback needs its own allocation to read out). */
    public static byte[] readPixels(int x, int y, int w, int h) {
        byte[] out = new byte[Math.max(4, w * h * 4)];
        if (!available) return out;
        BytePtr ptr = Struct.allocate(BytePtr.class, out.length);
        glReadPixels(x, y, w, h, 0x1908, 0x1401, ptr.getHandle());
        ptr.asByteBuffer(out.length).get(out);
        return out;
    }
    public static String readAsciiZ(long addr, int cap) {
        if (addr == 0) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < cap; i++) {
            byte b = VM.getByte(addr + i);
            if (b == 0) break;
            sb.append((char) (b & 0xFF));
        }
        return sb.toString();
    }
}
