package org.lwjgl.opengl;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import bakecraft.shim.gl.GlNative;
public final class GL20 {
    private GL20() {}
    public static final int GL_VERTEX_SHADER = 0x8B31;
    public static final int GL_FRAGMENT_SHADER = 0x8B30;
    public static final int GL_COMPILE_STATUS = 0x8B81;
    public static final int GL_LINK_STATUS = 0x8B82;
    public static final int GL_INFO_LOG_LENGTH = 0x8B84;
    private static int fakeId = 2000;
    private static final java.util.Map<Integer, Integer> SHADER_TYPES =
            new java.util.HashMap<Integer, Integer>();
    public static int glCreateShader(int type) {
        int id = GlNative.available ? GlNative.glCreateShader(type) : fakeId++;
        SHADER_TYPES.put(Integer.valueOf(id), Integer.valueOf(type));
        return id;
    }

    /**
     * Normalize any shader vanilla (or our own chunk code) hands us to
     * GLSL ES 3.00. Three dialects show up: desktop GLSL 150 (in/out,
     * texture()), GLSL ES 1.00 (attribute/varying/texture2D/
     * gl_FragColor) and ES 3.00 already. The first Step 6 XR run died
     * here: the chunk shader was ES 1.00, this method prepended
     * "#version 300 es" and GLES rejected every attribute line
     * ("Invalid storage qualifiers 'attribute'"), so no program, FPS 0.
     * Legacy spellings are now translated, not just re-headed.
     */
    static String translateShader(String source, int type) {
        String src = source;
        if (src.startsWith("#version 300 es")) return src;
        src = src.replaceFirst("#version[^\n]*\n?", "");
        boolean fragment = type == GL_FRAGMENT_SHADER;
        boolean legacy = src.contains("attribute ") || src.contains("varying ")
                || src.contains("texture2D") || src.contains("gl_FragColor");
        if (legacy) {
            if (fragment) {
                src = src.replaceAll("\\bvarying\\b", "in");
                src = src.replaceAll("\\btexture2D\\b", "texture");
                src = src.replaceAll("\\bgl_FragColor\\b", "bakeFragColor");
                String header = "out vec4 bakeFragColor;\n";
                if (!src.contains("precision ")) {
                    header = "precision mediump float;\n" + header;
                }
                src = header + src;
            } else {
                src = src.replaceAll("\\battribute\\b", "in");
                src = src.replaceAll("\\bvarying\\b", "out");
            }
        } else if (fragment && !src.contains("precision ")) {
            src = "precision mediump float;\n" + src;
        }
        return "#version 300 es\n" + src;
    }

    public static void glShaderSource(int shader, CharSequence source) {
        if (!GlNative.available) return;
        Integer type = SHADER_TYPES.get(Integer.valueOf(shader));
        String src = translateShader(source.toString(),
                type != null ? type.intValue() : GL_VERTEX_SHADER);
        GlNative.glShaderSource(shader, 1, GlNative.pointerArray(GlNative.asciiZ(src)), 0L);
    }
    public static void glCompileShader(int shader) {
        if (GlNative.available) GlNative.glCompileShader(shader);
    }
    public static int glGetShaderi(int shader, int pname) {
        if (!GlNative.available) return pname == GL_INFO_LOG_LENGTH ? 0 : 1;
        org.robovm.rt.bro.ptr.IntPtr out = new org.robovm.rt.bro.ptr.IntPtr(0);
        GlNative.glGetShaderiv(shader, pname, out.getHandle());
        return out.asIntBuffer(1).get(0);
    }
    public static String glGetShaderInfoLog(int shader, int maxLength) {
        if (!GlNative.available) return "";
        int len = Math.max(1, Math.min(maxLength, glGetShaderi(shader, GL_INFO_LOG_LENGTH) + 1));
        org.robovm.rt.bro.ptr.BytePtr buf = org.robovm.rt.bro.Struct.allocate(
                org.robovm.rt.bro.ptr.BytePtr.class, len);
        GlNative.glGetShaderInfoLog(shader, len, 0L, buf.getHandle());
        return GlNative.readAsciiZ(buf.getHandle(), len);
    }
    public static String glGetShaderInfoLog(int shader) { return glGetShaderInfoLog(shader, 1024); }
    public static int glCreateProgram() {
        return GlNative.available ? GlNative.glCreateProgram() : fakeId++;
    }
    public static void glAttachShader(int program, int shader) {
        if (GlNative.available) GlNative.glAttachShader(program, shader);
    }
    public static void glLinkProgram(int program) {
        if (GlNative.available) GlNative.glLinkProgram(program);
    }
    public static int glGetProgrami(int program, int pname) {
        if (!GlNative.available) return pname == GL_INFO_LOG_LENGTH ? 0 : 1;
        org.robovm.rt.bro.ptr.IntPtr out = new org.robovm.rt.bro.ptr.IntPtr(0);
        GlNative.glGetProgramiv(program, pname, out.getHandle());
        return out.asIntBuffer(1).get(0);
    }
    public static String glGetProgramInfoLog(int program, int maxLength) {
        if (!GlNative.available) return "";
        int len = Math.max(1, Math.min(maxLength, glGetProgrami(program, GL_INFO_LOG_LENGTH) + 1));
        org.robovm.rt.bro.ptr.BytePtr buf = org.robovm.rt.bro.Struct.allocate(
                org.robovm.rt.bro.ptr.BytePtr.class, len);
        GlNative.glGetProgramInfoLog(program, len, 0L, buf.getHandle());
        return GlNative.readAsciiZ(buf.getHandle(), len);
    }
    public static String glGetProgramInfoLog(int program) { return glGetProgramInfoLog(program, 1024); }
    public static void glUseProgram(int program) {
        if (GlNative.available) GlNative.glUseProgram(program);
    }
    public static void glDeleteShader(int shader) {
        if (GlNative.available) GlNative.glDeleteShader(shader);
    }
    public static void glDeleteProgram(int program) {
        if (GlNative.available) GlNative.glDeleteProgram(program);
    }
    public static int glGetAttribLocation(int program, CharSequence name) {
        return GlNative.available ? GlNative.glGetAttribLocation(program, GlNative.asciiZ(name.toString())) : 0;
    }
    public static int glGetUniformLocation(int program, CharSequence name) {
        return GlNative.available ? GlNative.glGetUniformLocation(program, GlNative.asciiZ(name.toString())) : 0;
    }
    public static void glEnableVertexAttribArray(int index) {
        if (GlNative.available) GlNative.glEnableVertexAttribArray(index);
    }
    public static void glDisableVertexAttribArray(int index) {
        if (GlNative.available) GlNative.glDisableVertexAttribArray(index);
    }
    public static void glVertexAttribPointer(int index, int size, int type, boolean normalized, int stride, long offset) {
        if (GlNative.available) GlNative.glVertexAttribPointer(index, size, type, normalized, stride, offset);
    }
    public static void glUniform1i(int loc, int v) { if (GlNative.available) GlNative.glUniform1i(loc, v); }
    public static void glUniform1f(int loc, float v) { if (GlNative.available) GlNative.glUniform1f(loc, v); }
    public static void glUniform3f(int loc, float a, float b, float c) {
        if (GlNative.available) GlNative.glUniform3f(loc, a, b, c);
    }
    public static void glUniform4f(int loc, float a, float b, float c, float d) {
        if (GlNative.available) GlNative.glUniform4f(loc, a, b, c, d);
    }
    private static float[] floats(FloatBuffer buf) {
        FloatBuffer d = buf.duplicate();
        float[] a = new float[d.remaining()]; d.get(a); return a;
    }
    private static int[] ints(IntBuffer buf) {
        IntBuffer d = buf.duplicate();
        int[] a = new int[d.remaining()]; d.get(a); return a;
    }
    public static void glUniform1iv(int loc, IntBuffer v) {
        if (GlNative.available) { int[] a = ints(v); GlNative.glUniform1iv(loc, a.length, GlNative.intsPtr(a, 0, a.length)); }
    }
    public static void glUniform2iv(int loc, IntBuffer v) {
        if (GlNative.available) { int[] a = ints(v); GlNative.glUniform2iv(loc, a.length / 2, GlNative.intsPtr(a, 0, a.length)); }
    }
    public static void glUniform3iv(int loc, IntBuffer v) {
        if (GlNative.available) { int[] a = ints(v); GlNative.glUniform3iv(loc, a.length / 3, GlNative.intsPtr(a, 0, a.length)); }
    }
    public static void glUniform4iv(int loc, IntBuffer v) {
        if (GlNative.available) { int[] a = ints(v); GlNative.glUniform4iv(loc, a.length / 4, GlNative.intsPtr(a, 0, a.length)); }
    }
    public static void glUniform1fv(int loc, FloatBuffer v) {
        if (GlNative.available) { float[] a = floats(v); GlNative.glUniform1fv(loc, a.length, GlNative.floatsPtr(a, 0, a.length)); }
    }
    public static void glUniform2fv(int loc, FloatBuffer v) {
        if (GlNative.available) { float[] a = floats(v); GlNative.glUniform2fv(loc, a.length / 2, GlNative.floatsPtr(a, 0, a.length)); }
    }
    public static void glUniform3fv(int loc, FloatBuffer v) {
        if (GlNative.available) { float[] a = floats(v); GlNative.glUniform3fv(loc, a.length / 3, GlNative.floatsPtr(a, 0, a.length)); }
    }
    public static void glUniform4fv(int loc, FloatBuffer v) {
        if (GlNative.available) { float[] a = floats(v); GlNative.glUniform4fv(loc, a.length / 4, GlNative.floatsPtr(a, 0, a.length)); }
    }
    public static void glUniformMatrix2fv(int loc, boolean transpose, FloatBuffer v) {
        if (GlNative.available) { float[] a = floats(v); GlNative.glUniformMatrix2fv(loc, a.length / 4, transpose, GlNative.floatsPtr(a, 0, a.length)); }
    }
    public static void glUniformMatrix3fv(int loc, boolean transpose, FloatBuffer v) {
        if (GlNative.available) { float[] a = floats(v); GlNative.glUniformMatrix3fv(loc, a.length / 9, transpose, GlNative.floatsPtr(a, 0, a.length)); }
    }
    public static void glUniformMatrix4fv(int loc, boolean transpose, FloatBuffer v) {
        if (GlNative.available) { float[] a = floats(v); GlNative.glUniformMatrix4fv(loc, a.length / 16, transpose, GlNative.floatsPtr(a, 0, a.length)); }
    }
    public static void glUniformMatrix4fv(int loc, boolean transpose, float[] value) {
        if (GlNative.available) GlNative.glUniformMatrix4fv(loc, 1, transpose, GlNative.floatsPtr(value, 0, value.length));
    }
    public static void glScissor(int x, int y, int w, int h) {
        int[] r = GL11.transformRect(x, y, w, h);
        if (GlNative.available) GlNative.glScissor(r[0], r[1], r[2], r[3]);
    }
    public static void glCopyTexSubImage2D(int target, int level, int xoff, int yoff, int x, int y, int w, int h) {
        if (GlNative.available) GlNative.glCopyTexSubImage2D(target, level, xoff, yoff, x, y, w, h);
    }
}
