package org.lwjgl.opengl;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.ArrayDeque;
import java.util.Deque;

import bakecraft.shim.gl.GlNative;
import org.lwjgl.system.MemoryUtil;

/**
 * BakeCraft Step 6 LWJGL shim: org.lwjgl.opengl.GL11.
 *
 * Vanilla 1.16.5 Blaze3D is a fixed-function client: matrix stacks,
 * glVertexPointer/glColorPointer/glTexCoordPointer client arrays,
 * GL_QUADS, alpha test, texture enable. iOS GLES3 has none of that.
 * This shim emulates the fixed-function state in Java and, at
 * glDrawArrays, expands the client arrays (resolved through
 * MemoryUtil's fake-address registry back to BufferBuilder's exact
 * bytes) into an interleaved VBO drawn with one internal GLES3 shader.
 * QUADS become triangles. Lighting/fog/texgen are recorded no-ops
 * (documented in STEP6_NOTES.md), everything the title/GUI path needs
 * is real. On desktop pre-flight GlNative.available=false and draws
 * are counted instead of rendered, so the same vanilla code executes.
 */
public final class GL11 {
    private GL11() {}

    public static final int GL_FALSE = 0, GL_TRUE = 1;
    public static final int GL_POINTS = 0x0000, GL_LINES = 0x0001;
    public static final int GL_LINE_LOOP = 0x0002, GL_LINE_STRIP = 0x0003;
    public static final int GL_TRIANGLES = 0x0004, GL_TRIANGLE_STRIP = 0x0005;
    public static final int GL_TRIANGLE_FAN = 0x0006, GL_QUADS = 0x0007;
    public static final int GL_BYTE = 0x1400, GL_UNSIGNED_BYTE = 0x1401;
    public static final int GL_SHORT = 0x1402, GL_UNSIGNED_SHORT = 0x1403;
    public static final int GL_INT = 0x1404, GL_UNSIGNED_INT = 0x1405;
    public static final int GL_FLOAT = 0x1406, GL_DOUBLE = 0x140A;
    public static final int GL_DEPTH_TEST = 0x0B71, GL_CULL_FACE = 0x0B44;
    public static final int GL_BLEND = 0x0BE2, GL_TEXTURE_2D = 0x0DE1;
    public static final int GL_ALPHA_TEST = 0x0BC0, GL_SCISSOR_TEST = 0x0C11;
    public static final int GL_COLOR_BUFFER_BIT = 0x4000, GL_DEPTH_BUFFER_BIT = 0x0100;
    public static final int GL_STENCIL_BUFFER_BIT = 0x0400;
    public static final int GL_RGBA = 0x1908, GL_RGB = 0x1907, GL_ALPHA = 0x1906;
    public static final int GL_LUMINANCE = 0x1909, GL_LUMINANCE_ALPHA = 0x190A;
    public static final int GL_NEAREST = 0x2600, GL_LINEAR = 0x2601;
    public static final int GL_NEAREST_MIPMAP_LINEAR = 0x2702;
    public static final int GL_LINEAR_MIPMAP_LINEAR = 0x2703;
    public static final int GL_TEXTURE_MAG_FILTER = 0x2800, GL_TEXTURE_MIN_FILTER = 0x2801;
    public static final int GL_TEXTURE_WRAP_S = 0x2802, GL_TEXTURE_WRAP_T = 0x2803;
    public static final int GL_REPEAT = 0x2901, GL_CLAMP_TO_EDGE = 0x812F;
    public static final int GL_VENDOR = 0x1F00, GL_RENDERER = 0x1F01;
    public static final int GL_VERSION = 0x1F02, GL_SHADING_LANGUAGE_VERSION = 0x8B8C;
    public static final int GL_TEXTURE0 = 0x84C0;
    public static final int GL_BACK = 0x0405, GL_FRONT = 0x0404;
    public static final int GL_FRONT_AND_BACK = 0x0408;
    public static final int GL_MODELVIEW = 0x1700, GL_PROJECTION = 0x1701, GL_TEXTURE = 0x1702;
    public static final int GL_MODELVIEW_MATRIX = 0x0BA6, GL_PROJECTION_MATRIX = 0x0BA7;
    public static final int GL_VIEWPORT = 0x0BA2;
    public static final int GL_VERTEX_ARRAY = 0x8074, GL_COLOR_ARRAY = 0x8076;
    public static final int GL_TEXTURE_COORD_ARRAY = 0x8078, GL_NORMAL_ARRAY = 0x8075;
    public static final int GL_NEVER = 0x0200, GL_LESS = 0x0201, GL_EQUAL = 0x0202;
    public static final int GL_LEQUAL = 0x0203, GL_GREATER = 0x0204;
    public static final int GL_NOTEQUAL = 0x0205, GL_GEQUAL = 0x0206, GL_ALWAYS = 0x0207;
    public static final int GL_ZERO = 0, GL_ONE = 1;
    public static final int GL_SRC_COLOR = 0x0300, GL_ONE_MINUS_SRC_COLOR = 0x0301;
    public static final int GL_SRC_ALPHA = 0x0302, GL_ONE_MINUS_SRC_ALPHA = 0x0303;
    public static final int GL_DST_ALPHA = 0x0304, GL_ONE_MINUS_DST_ALPHA = 0x0305;
    public static final int GL_DST_COLOR = 0x0306, GL_ONE_MINUS_DST_COLOR = 0x0307;
    public static final int GL_UNPACK_ALIGNMENT = 0x0CF5, GL_PACK_ALIGNMENT = 0x0D05;
    public static final int GL_UNPACK_ROW_LENGTH = 0x0CF2;
    public static final int GL_UNPACK_SKIP_ROWS = 0x0CF3;
    public static final int GL_UNPACK_SKIP_PIXELS = 0x0CF4;
    public static final int GL_TEXTURE_WIDTH = 0x1000, GL_TEXTURE_HEIGHT = 0x1001;
    public static final int GL_MAX_TEXTURE_SIZE = 0x0D33;
    public static final int GL_FILL = 0x1B02, GL_LINE = 0x1B01, GL_POINT = 0x1B00;
    public static final int GL_SMOOTH = 0x1D01, GL_FLAT = 0x1D00;
    public static final int GL_LIGHTING = 0x0B50, GL_FOG = 0x0B60;
    public static final int GL_COLOR_MATERIAL = 0x0B57;
    public static final int GL_TEXTURE_ENV = 0x2300, GL_TEXTURE_ENV_MODE = 0x2200;
    public static final int GL_MODULATE = 0x2100, GL_REPLACE = 0x1E01;
    public static final int GL_KEEP = 0x1E00, GL_INCR = 0x1E02, GL_DECR = 0x1E03;
    public static final int GL_CW = 0x0900, GL_CCW = 0x0901;
    public static final int GL_NO_ERROR = 0;

    // ---- fixed-function state ----
    private static int matrixMode = GL_MODELVIEW;
    private static final Deque<float[]> modelView = new ArrayDeque<float[]>();
    private static final Deque<float[]> projection = new ArrayDeque<float[]>();
    private static final Deque<float[]> textureMat = new ArrayDeque<float[]>();
    static {
        modelView.push(identity()); projection.push(identity()); textureMat.push(identity());
    }
    private static final float[] currentColor = {1f, 1f, 1f, 1f};
    // Round 68: vanilla texture enable is PER UNIT
    // (GlStateManager.TEXTURES[activeTexture]); a single bool
    // meant lightmap-unit disable killed chunk texturing
    // (useTex=false, white terrain) and GlStateManager's
    // cache never re-enabled unit 0.
    private static final boolean[] texEnabledUnits = new boolean[8];
    private static boolean alphaEnabled;
    private static boolean texEnabled() { return texEnabledUnits[0]; }
    private static int alphaFunc = GL_ALWAYS;
    private static float alphaRef;
    private static int boundTexture, activeUnit, clientUnit;
    private static final int[] boundTextures = new int[8];
    private static final int[] viewport = {0, 0, 854, 480};
    // Round 28: LiveContainer can keep the GLKView drawable portrait
    // (828x1792) while the device/interface is landscape, ignoring
    // the guest plist + VC mask. Main then gives vanilla a virtual
    // landscape framebuffer (1792x828) and sets this rotation; the
    // FF shader MVP is premultiplied so the proven title fills the
    // portrait buffer rotated, and the compositor presents it
    // landscape. 0 = drawable already landscape, +90/-90 = fallback.
    private static int displayRotation;
    private static int physicalW, physicalH, virtualW, virtualH;
    public static void setDisplayTransform(int rotationDegrees,
            int physW, int physH, int virtW, int virtH) {
        displayRotation = rotationDegrees;
        physicalW = physW; physicalH = physH;
        virtualW = virtW; virtualH = virtH;
    }
    public static int displayRotation() { return displayRotation; }
    private static boolean rotatedDefault() {
        return displayRotation != 0 && GL30.isDefaultBound();
    }
    private static float[] displayMatrix() {
        float[] m = identity();
        if (displayRotation == 90) { m[0] = 0; m[1] = 1; m[4] = -1; m[5] = 0; }
        else if (displayRotation == -90) { m[0] = 0; m[1] = -1; m[4] = 1; m[5] = 0; }
        return m;
    }
    /** Virtual landscape rect (GL bottom origin) -> physical rect. */
    public static int[] transformRect(int x, int y, int w, int h) {
        if (!rotatedDefault() || virtualW <= 0 || virtualH <= 0)
            return new int[]{x, y, w, h};
        double sx = (double) physicalW / virtualH;
        double sy = (double) physicalH / virtualW;
        if (displayRotation == 90) {
            return new int[]{(int) Math.round((virtualH - y - h) * sx),
                    (int) Math.round(x * sy),
                    (int) Math.round(h * sx), (int) Math.round(w * sy)};
        }
        return new int[]{(int) Math.round(y * sx),
                (int) Math.round((virtualW - x - w) * sy),
                (int) Math.round(h * sx), (int) Math.round(w * sy)};
    }
    /** Desktop diag: virtual NDC corners -> physical pixels. */
    public static String cornerDiag() {
        float[] m = displayMatrix();
        float[][] corners = {{-1,-1},{1,-1},{1,1},{-1,1}};
        StringBuilder sb = new StringBuilder("corners");
        for (float[] c : corners) {
            float x = m[0]*c[0] + m[4]*c[1] + m[12];
            float y = m[1]*c[0] + m[5]*c[1] + m[13];
            int px = Math.round((x + 1f) / 2f * physicalW);
            int py = Math.round((y + 1f) / 2f * physicalH);
            sb.append(" ").append(px).append(",").append(py);
        }
        return sb.toString();
    }
    private static long drawCalls, verticesDrawn;
    public static long drawCallCount() { return drawCalls; }
    public static long vertexCount() { return verticesDrawn; }
    // Round 67: chunk VertexBuffer draws bind a VBO then set
    // client-array pointers to small byte offsets into it
    // (VertexFormat.setupBufferState(0): pos@0 color@12 uv@16
    // lightmap@24 stride 28). The FF expansion resolved those
    // offsets as client memory, got null, and drew every chunk
    // vertex at fallback 0,0,0 white uv0,0: degenerate terrain,
    // sky/fog white screen, Java expansion of every chunk vert
    // per frame (fps~4). Track the bound array buffer and draw
    // VBOs natively through the FF shader + a quad index buffer.
    private static int boundArrayBuffer;
    private static long vboDraws, vboVerts;
    private static String vboDiag = "vbo: none yet";
    public static void setBoundArrayBuffer(int buffer) {
        boundArrayBuffer = buffer;
    }
    public static long vboDrawCount() { return vboDraws; }
    public static long vboVertexCount() { return vboVerts; }
    public static String vboDiag() { return vboDiag; }

    private static class PointerState {
        boolean enabled; int size, type, stride; long address;
    }
    private static final PointerState vertexPtr = new PointerState();
    private static final PointerState colorPtr = new PointerState();
    // One texcoord array per client-active texture unit. Vanilla
    // POSITION_COLOR_TEX_LIGHTMAP (font text) sets unit 0 = glyph UVs
    // (floats) then unit 2 = lightmap shorts (240,240); a single shared
    // pointer meant the lightmap overwrote the UVs and every glyph
    // sampled one white texel (XR round 6 white bars, uv0=240,240).
    private static final PointerState[] texPtrs = new PointerState[8];
    static { for (int i = 0; i < texPtrs.length; i++) texPtrs[i] = new PointerState(); }
    private static final PointerState normalPtr = new PointerState();

    private static float[] identity() {
        float[] m = new float[16]; m[0] = m[5] = m[10] = m[15] = 1f; return m;
    }
    private static Deque<float[]> stack() {
        return matrixMode == GL_PROJECTION ? projection
             : matrixMode == GL_TEXTURE ? textureMat : modelView;
    }
    private static float[] multiply(float[] a, float[] b) {
        float[] r = new float[16];
        for (int c = 0; c < 4; c++)
            for (int row = 0; row < 4; row++) {
                float s = 0;
                for (int k = 0; k < 4; k++) s += a[k * 4 + row] * b[c * 4 + k];
                r[c * 4 + row] = s;
            }
        return r;
    }
    // Round 73: round72 VBO diag pj=NaN,NaN,NaN,NaN every
    // draw: projection stack top is NaN, so NO 3D geometry
    // can present (sky = clear color, HUD = ortho, both
    // unaffected). Guard: a NaN-diag result multiplied into
    // the PROJECTION stack is replaced with a sane
    // perspective and logged once with the offending input,
    // so terrain draws and the log names the source matrix.
    private static int projNaN;
    private static boolean projNaNLogged;
    public static int projNaNCount() { return projNaN; }
    // Round 74: stdout is not in Brandon's copied log, so
    // the NaN source diag must be readable by Step7/plog.
    private static String projNaNDiag = "none";
    public static String projNaNDiag() { return projNaNDiag; }
    private static boolean nanDiag(float[] m) {
        return Float.isNaN(m[0]) || Float.isNaN(m[5])
                || Float.isNaN(m[10]) || Float.isNaN(m[15]);
    }
    private static float[] sanePerspective() {
        float aspect = viewport[3] > 0
                ? (float) viewport[2] / (float) viewport[3]
                : 1792f / 828f;
        float f = 1f / (float) Math.tan(
                Math.toRadians(70.0) / 2.0);
        float[] m = new float[16];
        m[0] = f / aspect; m[5] = f;
        float near = 0.05f, far = 512f;
        m[10] = (far + near) / (near - far);
        m[11] = -1f;
        m[14] = 2f * far * near / (near - far);
        return m;
    }
    private static float[] saneProjection() {
        float[] p = projection.peek();
        if (p != null && nanDiag(p)) {
            projNaN++;
            return sanePerspective();
        }
        return p;
    }
    private static void mulCurrent(float[] m) {
        Deque<float[]> s = stack();
        float[] prev = s.pop();
        float[] r = multiply(prev, m);
        if (matrixMode == GL_PROJECTION && nanDiag(r)) {
            projNaN++;
            if (!projNaNLogged) {
                projNaNLogged = true;
                projNaNDiag = "input=" + m[0] + "," + m[5]
                        + "," + m[10] + "," + m[14] + ","
                        + m[15] + " prev=" + prev[0] + ","
                        + prev[5] + "," + prev[10] + ","
                        + prev[15];
            }
            r = sanePerspective();
        }
        s.push(r);
    }

    // ---- matrix ----
    public static void glMatrixMode(int mode) { matrixMode = mode; }
    public static void glLoadIdentity() { Deque<float[]> s = stack(); s.pop(); s.push(identity()); }
    public static void glPushMatrix() { stack().push(stack().peek().clone()); }
    public static void glPopMatrix() { if (stack().size() > 1) stack().pop(); }
    public static void glOrtho(double l, double r, double b, double t, double n, double f) {
        float[] m = identity();
        m[0] = (float) (2.0 / (r - l));
        m[5] = (float) (2.0 / (t - b));
        m[10] = (float) (-2.0 / (f - n));
        m[12] = (float) (-(r + l) / (r - l));
        m[13] = (float) (-(t + b) / (t - b));
        m[14] = (float) (-(f + n) / (f - n));
        mulCurrent(m);
    }
    public static void glFrustum(double l, double r, double b, double t, double n, double f) {
        float[] m = new float[16];
        m[0] = (float) (2.0 * n / (r - l));
        m[5] = (float) (2.0 * n / (t - b));
        m[8] = (float) ((r + l) / (r - l));
        m[9] = (float) ((t + b) / (t - b));
        m[10] = (float) (-(f + n) / (f - n));
        m[11] = -1f;
        m[14] = (float) (-2.0 * f * n / (f - n));
        mulCurrent(m);
    }
    public static void glTranslatef(float x, float y, float z) {
        float[] m = identity(); m[12] = x; m[13] = y; m[14] = z; mulCurrent(m);
    }
    public static void glTranslated(double x, double y, double z) {
        glTranslatef((float) x, (float) y, (float) z);
    }
    public static void glScalef(float x, float y, float z) {
        float[] m = identity(); m[0] = x; m[5] = y; m[10] = z; mulCurrent(m);
    }
    public static void glScaled(double x, double y, double z) {
        glScalef((float) x, (float) y, (float) z);
    }
    public static void glRotatef(float angle, float x, float y, float z) {
        double len = Math.sqrt(x * x + y * y + z * z);
        if (len == 0) return;
        x /= len; y /= len; z /= len;
        double rad = Math.toRadians(angle);
        float c = (float) Math.cos(rad), s = (float) Math.sin(rad), ic = 1 - c;
        float[] m = identity();
        m[0] = c + x * x * ic;       m[1] = y * x * ic + z * s;   m[2] = z * x * ic - y * s;
        m[4] = x * y * ic - z * s;   m[5] = c + y * y * ic;       m[6] = z * y * ic + x * s;
        m[8] = x * z * ic + y * s;   m[9] = y * z * ic - x * s;   m[10] = c + z * z * ic;
        mulCurrent(m);
    }
    public static void glMultMatrixf(FloatBuffer buf) {
        float[] m = new float[16];
        FloatBuffer d = buf.duplicate();
        for (int i = 0; i < 16 && d.hasRemaining(); i++) m[i] = d.get();
        mulCurrent(m);
    }
    public static void glGetFloatv(int pname, FloatBuffer buf) {
        float[] src = pname == GL_PROJECTION_MATRIX ? projection.peek()
                    : pname == GL_MODELVIEW_MATRIX ? modelView.peek() : null;
        if (src != null) {
            FloatBuffer d = buf.duplicate();
            for (int i = 0; i < 16 && d.hasRemaining(); i++) d.put(src[i]);
        } else if (GlNative.available) {
            GlNative.glGetFloatv(pname, GlNative.floatsPtr(new float[16], 0, 16));
        }
    }

    // ---- state ----
    public static void glClearColor(float r, float g, float b, float a) {
        if (GlNative.available) GlNative.glClearColor(r, g, b, a);
    }
    public static void glClear(int mask) { if (GlNative.available) GlNative.glClear(mask); }
    public static void glClearDepth(double d) { if (GlNative.available) GlNative.glClearDepthf((float) d); }
    public static void glClearStencil(int s) { if (GlNative.available) GlNative.glClearStencil(s); }
    public static void glViewport(int x, int y, int w, int h) {
        viewport[0] = x; viewport[1] = y; viewport[2] = w; viewport[3] = h;
        int[] r = transformRect(x, y, w, h);
        if (GlNative.available) GlNative.glViewport(r[0], r[1], r[2], r[3]);
    }
    /** Host-only: physical drawable viewport, no virtual transform. */
    public static void glViewportPhysical(int x, int y, int w, int h) {
        if (GlNative.available) GlNative.glViewport(x, y, w, h);
    }
    // Only GLES3-valid caps may reach the native driver; desktop
    // caps (TEXTURE_2D, ALPHA_TEST, LIGHTING, FOG, NORMALIZE,
    // RESCALE_NORMAL, POINT_SMOOTH, LINE_SMOOTH, MULTISAMPLE...)
    // are recorded/no-op here. Passing them through was the
    // round 8 XR glErr=0x500 (GL_INVALID_ENUM) in frame one.
    private static boolean glesCap(int cap) {
        switch (cap) {
            case 0x0BE2: // BLEND
            case 0x0B44: // CULL_FACE
            case 0x0B71: // DEPTH_TEST
            case 0x0BD0: // DITHER
            case 0x8037: // POLYGON_OFFSET_FILL
            case 0x809E: // SAMPLE_ALPHA_TO_COVERAGE
            case 0x80A0: // SAMPLE_COVERAGE
            case 0x0C11: // SCISSOR_TEST
            case 0x0B90: // STENCIL_TEST
            case 0x8C89: // RASTERIZER_DISCARD
            case 0x8DB9: // SAMPLE_SHADING (ES3.1, harmless if rejected once)
                return true;
            default:
                return false;
        }
    }
    public static void glEnable(int cap) {
        if (cap == GL_TEXTURE_2D) { if (activeUnit>=0&&activeUnit<8) texEnabledUnits[activeUnit]=true; return; }
        if (cap == GL_ALPHA_TEST) { alphaEnabled = true; return; }
        if (!glesCap(cap)) return;
        if (GlNative.available) GlNative.glEnable(cap);
    }
    public static void glDisable(int cap) {
        if (cap == GL_TEXTURE_2D) { if (activeUnit>=0&&activeUnit<8) texEnabledUnits[activeUnit]=false; return; }
        if (cap == GL_ALPHA_TEST) { alphaEnabled = false; return; }
        if (!glesCap(cap)) return;
        if (GlNative.available) GlNative.glDisable(cap);
    }
    public static void glCullFace(int mode) { if (GlNative.available) GlNative.glCullFace(mode); }
    public static void glFrontFace(int mode) { if (GlNative.available) GlNative.glFrontFace(mode); }
    public static void glBlendFunc(int s, int d) { if (GlNative.available) GlNative.glBlendFunc(s, d); }
    public static void glDepthFunc(int f) { if (GlNative.available) GlNative.glDepthFunc(f); }
    public static void glDepthMask(boolean m) { if (GlNative.available) GlNative.glDepthMask(m); }
    public static void glColorMask(boolean r, boolean g, boolean b, boolean a) {
        if (GlNative.available) GlNative.glColorMask(r, g, b, a);
    }
    public static void glAlphaFunc(int func, float ref) { alphaFunc = func; alphaRef = ref; }
    public static void glColor4f(float r, float g, float b, float a) {
        currentColor[0] = r; currentColor[1] = g; currentColor[2] = b; currentColor[3] = a;
    }
    public static void glNormal3f(float x, float y, float z) {}
    public static void glLineWidth(float w) { if (GlNative.available) GlNative.glLineWidth(w); }
    public static void glPolygonMode(int face, int mode) {}
    public static void glPolygonOffset(float f, float u) {
        if (GlNative.available) { GlNative.glEnable(0x8037); GlNative.glPolygonOffset(f, u); }
    }
    public static void glShadeModel(int mode) {}
    public static void glLogicOp(int op) {}
    public static void glColorMaterial(int face, int mode) {}
    public static void glFogf(int pname, float param) {}
    public static void glFogi(int pname, int param) {}
    public static void glFogfv(int pname, float[] params) {}
    public static void glLightfv(int light, int pname, FloatBuffer params) {}
    public static void glLightModelfv(int pname, FloatBuffer params) {}
    public static void glTexEnvi(int target, int pname, int param) {}
    public static void glTexGeni(int coord, int pname, int param) {}
    public static void glTexGenfv(int coord, int pname, FloatBuffer params) {}
    // Unpack pixel-store state. NativeImage.upload sets ROW_LENGTH /
    // SKIP_PIXELS / SKIP_ROWS and passes a pointer to the base of the
    // full image for each glyph sub-rectangle of the font atlas.
    // Round 7 XR glyphs were garbled because glTexSubImage2D copied
    // only w*h*4 contiguous bytes and ignored this state, so every
    // glyph upload read the wrong rows. Full-image uploads (logo,
    // panorama, widgets) looked perfect, matching the screenshot.
    private static int unpackRowLength, unpackSkipPixels, unpackSkipRows;
    public static void glPixelStorei(int pname, int param) {
        if (pname == GL_UNPACK_ROW_LENGTH) unpackRowLength = param;
        else if (pname == GL_UNPACK_SKIP_PIXELS) unpackSkipPixels = param;
        else if (pname == GL_UNPACK_SKIP_ROWS) unpackSkipRows = param;
        if (GlNative.available) GlNative.glPixelStorei(pname, param);
    }
    private static int bytesPerPixel(int format, int type) {
        int comps = format == GL_RGBA || format == 0x80E1 ? 4   // RGBA/BGRA
                  : format == GL_RGB || format == 0x80E0 ? 3    // RGB/BGR
                  : format == 0x8227 ? 2                        // RG
                  : 1;                                          // RED/ALPHA/LUMINANCE/depth
        return comps * typeSize(type);
    }
    /**
     * Bytes from the base pointer GLES will read for a sub-image
     * upload under the current unpack state (skips included). The
     * shim copies exactly this many bytes from the base and lets
     * GLES3 honour ROW_LENGTH/SKIP_* itself; copying only the
     * sub-rectangle would double-apply the skips.
     */
    public static int subImageSourceBytes(int w, int h, int format, int type) {
        if (w <= 0 || h <= 0) return 0;
        int rowPixels = unpackRowLength > 0 ? unpackRowLength : w;
        long pixels = (long) (unpackSkipRows + h - 1) * rowPixels
                + unpackSkipPixels + w;
        long bytes = pixels * bytesPerPixel(format, type);
        return bytes > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) bytes;
    }
    public static void glPixelTransferf(int pname, float param) {}
    public static void glPushAttrib(int mask) {}
    public static void glPopAttrib() {}
    public static void glStencilFunc(int f, int ref, int mask) {
        if (GlNative.available) GlNative.glStencilFunc(f, ref, mask);
    }
    public static void glStencilMask(int mask) { if (GlNative.available) GlNative.glStencilMask(mask); }
    public static void glStencilOp(int fail, int zfail, int zpass) {
        if (GlNative.available) GlNative.glStencilOp(fail, zfail, zpass);
    }
    public static int glGetError() { return GlNative.available ? GlNative.glGetError() : 0; }
    public static void glFinish() { if (GlNative.available) GlNative.glFinish(); }
    public static void glFlush() { if (GlNative.available) GlNative.glFlush(); }
    public static int glGetInteger(int pname) {
        if (pname == GL_MAX_TEXTURE_SIZE) return 4096;
        if (pname == GL_VIEWPORT) return viewport[2];
        return 0;
    }
    public static String glGetString(int name) {
        if (!GlNative.available) {
            if (name == GL_VENDOR) return "BakeCraft";
            if (name == GL_RENDERER) return "BakeCraft GLES shim (desktop)";
            if (name == GL_VERSION) return "OpenGL ES 3.0 (shim)";
            if (name == GL_SHADING_LANGUAGE_VERSION) return "OpenGL ES GLSL ES 3.00";
            return "";
        }
        return GlNative.readAsciiZ(GlNative.glGetStringPtr(name), 256);
    }
    public static void glReadPixels(int x, int y, int w, int h, int format, int type, ByteBuffer pixels) {
        if (!GlNative.available || pixels == null) return;
        // Round 22: actually return the pixels (probe readback was
        // discarding them, so frame-sequence probes read zeros).
        int[] r = transformRect(x, y, w, h);
        byte[] data = GlNative.readPixels(r[0], r[1],
                Math.max(1, r[2]), Math.max(1, r[3]));
        ByteBuffer d = pixels.duplicate();
        d.put(data, 0, Math.min(data.length, d.remaining()));
    }

    // ---- textures ----
    public static int glGenTextures() { return GlNative.genOne(0); }
    public static void glGenTextures(int[] textures) {
        for (int i = 0; i < textures.length; i++) textures[i] = glGenTextures();
    }
    public static void glBindTexture(int target, int texture) {
        if (activeUnit >= 0 && activeUnit < boundTextures.length)
            boundTextures[activeUnit] = texture;
        boundTexture = boundTextures[0];
        if (GlNative.available) GlNative.glBindTexture(target, texture);
    }
    public static void glDeleteTextures(int texture) {
        if (GlNative.available) GlNative.glDeleteTextures(1, GlNative.intsPtr(new int[]{texture}, 0, 1));
    }
    public static void glDeleteTextures(int[] textures) {
        for (int t : textures) glDeleteTextures(t);
    }
    public static void glTexParameteri(int target, int pname, int param) {
        if (GlNative.available) GlNative.glTexParameteri(target, pname, param);
    }
    public static void glTexParameterf(int target, int pname, float param) {
        if (GlNative.available) GlNative.glTexParameterf(target, pname, param);
    }
    // Desktop GL internal formats that GLES3 rejects, translated to
    // sized GLES3 equivalents (internal, format, type). Root cause of
    // the Step 6 round-2 XR FAIL title-fbo
    // GL_FRAMEBUFFER_INCOMPLETE_ATTACHMENT: vanilla RenderTarget
    // allocates its depth texture with unsized GL_DEPTH_COMPONENT
    // (6402) + GL_FLOAT, which desktop GL accepts and GLES3 does not
    // (glTexImage2D GL_INVALID_ENUM, texture gets no storage, FBO
    // attachment incomplete). Color was already RGBA8 and fine.
    private static int[] glesTexFormat(int internal, int format, int type) {
        if (internal == 0x1902) { // GL_DEPTH_COMPONENT unsized
            int sized = type == GL_UNSIGNED_INT ? 0x81A6   // DEPTH_COMPONENT24
                      : type == GL_UNSIGNED_SHORT ? 0x81A5 // DEPTH_COMPONENT16
                      : 0x8CAC;                            // DEPTH_COMPONENT32F
            return new int[]{sized, 0x1902, type};
        }
        if (internal == 0x84F9) // GL_DEPTH_STENCIL unsized
            return new int[]{0x88F0, 0x84F9, 0x84FA}; // DEPTH24_STENCIL8, UNSIGNED_INT_24_8
        if (internal == 0x1901) // GL_STENCIL_INDEX unsized
            return new int[]{0x8D48, 0x1901, type};   // STENCIL_INDEX8
        if (internal == GL_RGBA) return new int[]{0x8058, format, type}; // RGBA8
        if (internal == GL_RGB) return new int[]{0x8051, format, type};  // RGB8
        if (internal == GL_ALPHA || internal == GL_LUMINANCE)
            return new int[]{0x8229, 0x1903, type}; // R8, format RED (ALPHA/LUMINANCE invalid in GLES3)
        if (internal == GL_LUMINANCE_ALPHA)
            return new int[]{0x822B, 0x8227, type}; // RG8, format RG
        return new int[]{internal, format, type};
    }
    public static void glTexImage2D(int target, int level, int internal, int w, int h,
                                    int border, int format, int type, IntBuffer pixels) {
        if (!GlNative.available) return;
        long ptr = 0;
        if (pixels != null) {
            IntBuffer d = pixels.duplicate();
            int[] data = new int[d.remaining()];
            d.get(data);
            ptr = GlNative.intsPtr(data, 0, data.length);
        }
        int[] f = glesTexFormat(internal, format, type);
        GlNative.glTexImage2D(target, level, f[0], w, h, 0, f[1], f[2], ptr);
    }
    public static void glTexImage2D(int target, int level, int internal, int w, int h,
                                    int border, int format, int type, byte[] pixels) {
        if (!GlNative.available) return;
        int[] f = glesTexFormat(internal, format, type);
        GlNative.glTexImage2D(target, level, f[0], w, h, 0, f[1], f[2],
                pixels == null ? 0 : GlNative.bytesPtr(pixels));
    }
    public static void glTexSubImage2D(int target, int level, int x, int y, int w, int h,
                                       int format, int type, long pixels) {
        if (!GlNative.available) return;
        ByteBuffer buf = MemoryUtil.resolve(pixels);
        long ptr = 0;
        if (buf != null) {
            int off = MemoryUtil.resolveOffset(pixels);
            int bytes = Math.min(buf.capacity() - off,
                    subImageSourceBytes(w, h, format, type));
            byte[] data = new byte[bytes];
            ByteBuffer d = buf.duplicate();
            d.position(off); d.get(data);
            ptr = GlNative.bytesPtr(data);
        }
        GlNative.glTexSubImage2D(target, level, x, y, w, h, format, type, ptr);
    }
    public static void glGetTexImage(int target, int level, int format, int type, long pixels) {}
    public static int glGetTexLevelParameteri(int target, int level, int pname) { return 0; }
    static void setActiveUnit(int unit) { activeUnit = unit - GL_TEXTURE0; }
    // Client-active unit is separate state from the active texture
    // unit; conflating them also made later unit-0 binds get ignored
    // (VertexFormat setup leaves client unit at 2 for lightmap).
    static void setClientActiveUnit(int unit) {
        int u = unit - GL_TEXTURE0;
        clientUnit = u >= 0 && u < texPtrs.length ? u : 0;
    }
    static int boundTextureId() { return boundTexture; }

    // ---- client arrays + draw ----
    public static void glEnableClientState(int array) { pointerFor(array).enabled = true; }
    public static void glDisableClientState(int array) { pointerFor(array).enabled = false; }
    private static PointerState pointerFor(int array) {
        if (array == GL_COLOR_ARRAY) return colorPtr;
        if (array == GL_TEXTURE_COORD_ARRAY) return texPtrs[clientUnit];
        if (array == GL_NORMAL_ARRAY) return normalPtr;
        return vertexPtr;
    }
    public static void glVertexPointer(int size, int type, int stride, long pointer) {
        vertexPtr.size = size; vertexPtr.type = type; vertexPtr.stride = stride; vertexPtr.address = pointer;
    }
    public static void glColorPointer(int size, int type, int stride, long pointer) {
        colorPtr.size = size; colorPtr.type = type; colorPtr.stride = stride; colorPtr.address = pointer;
    }
    public static void glTexCoordPointer(int size, int type, int stride, long pointer) {
        PointerState p = texPtrs[clientUnit];
        p.size = size; p.type = type; p.stride = stride; p.address = pointer;
    }
    public static void glNormalPointer(int type, int stride, long pointer) {
        normalPtr.size = 3; normalPtr.type = type; normalPtr.stride = stride; normalPtr.address = pointer;
    }

    private static int typeSize(int type) {
        if (type == GL_FLOAT || type == GL_INT || type == GL_UNSIGNED_INT) return 4;
        if (type == GL_SHORT || type == GL_UNSIGNED_SHORT) return 2;
        if (type == GL_DOUBLE) return 8;
        return 1;
    }
    // BufferBuilder writes little-endian (native order on x86/arm64).
    // RoboVM ByteBuffer getFloat/getInt honour the buffer's order flag,
    // which is big-endian for buffers vanilla allocated itself, so the
    // XR diag read 107.0f as 7.6861E-41. Assemble LE from raw bytes,
    // independent of buf.order().
    private static int leShort(ByteBuffer buf, int o) {
        return (buf.get(o) & 0xFF) | ((buf.get(o + 1) & 0xFF) << 8);
    }
    private static int leInt(ByteBuffer buf, int o) {
        return (buf.get(o) & 0xFF) | ((buf.get(o + 1) & 0xFF) << 8)
                | ((buf.get(o + 2) & 0xFF) << 16) | ((buf.get(o + 3) & 0xFF) << 24);
    }
    private static long leLong(ByteBuffer buf, int o) {
        return (leInt(buf, o) & 0xffffffffL) | ((long) leInt(buf, o + 4) << 32);
    }
    private static float readComponent(ByteBuffer buf, int offset, int type) {
        if (offset < 0 || offset + typeSize(type) > buf.capacity()) return 0f;
        if (type == GL_FLOAT) return Float.intBitsToFloat(leInt(buf, offset));
        if (type == GL_UNSIGNED_BYTE) return (buf.get(offset) & 0xFF) / 255f;
        if (type == GL_BYTE) return buf.get(offset) / 127f;
        if (type == GL_SHORT) return (short) leShort(buf, offset);
        if (type == GL_UNSIGNED_SHORT) return leShort(buf, offset) & 0xFFFF;
        if (type == GL_INT) return leInt(buf, offset);
        if (type == GL_UNSIGNED_INT) return leInt(buf, offset) & 0xffffffffL;
        if (type == GL_DOUBLE) return (float) Double.longBitsToDouble(leLong(buf, offset));
        return buf.get(offset) & 0xFF;
    }
    private static void readVertex(PointerState p, int index, float[] out, int outOff, int comps, float[] fallback) {
        if (!p.enabled || p.address == 0) {
            for (int i = 0; i < comps; i++) out[outOff + i] = fallback != null && i < fallback.length ? fallback[i] : 0f;
            return;
        }
        ByteBuffer buf = MemoryUtil.resolve(p.address);
        if (buf == null) {
            for (int i = 0; i < comps; i++) out[outOff + i] = fallback != null && i < fallback.length ? fallback[i] : 0f;
            return;
        }
        int stride = p.stride != 0 ? p.stride : p.size * typeSize(p.type);
        int base = MemoryUtil.resolveOffset(p.address) + index * stride;
        for (int i = 0; i < comps; i++) {
            if (i < p.size) out[outOff + i] = readComponent(buf, base + i * typeSize(p.type), p.type);
            else out[outOff + i] = i == 3 ? 1f : 0f;
        }
        // Color pointers of unsigned bytes are already normalized above;
        // float colors pass through. Position shorts/ints are raw values.
        if (p == vertexPtr && (p.type == GL_SHORT || p.type == GL_UNSIGNED_SHORT)) {
            // raw integer positions are correct as-is for GUI/level code
        }
    }

    private static int ffProgram, ffVbo, ffMvpLoc, ffUseTexLoc, ffAlphaRefLoc, ffTexLoc;
    private static boolean ffReady;
    private static String ffDiag = "ff: no draw yet";
    private static String ffError = "";
    public static String ffDiag() { return ffDiag; }
    public static String ffError() { return ffError; }
    private static void ensureFixedFunctionProgram() {
        if (ffReady || !GlNative.available) return;
        String vs = "#version 300 es\n"
            + "layout(location=0) in vec3 aPos;\n"
            + "layout(location=1) in vec4 aColor;\n"
            + "layout(location=2) in vec2 aUv;\n"
            + "uniform mat4 uMvp;\n"
            + "out vec4 vColor; out vec2 vUv;\n"
            + "void main(){ vColor=aColor; vUv=aUv; gl_Position=uMvp*vec4(aPos,1.0); }\n";
        String fs = "#version 300 es\n"
            + "precision mediump float;\n"
            + "in vec4 vColor; in vec2 vUv;\n"
            + "uniform sampler2D uTex; uniform int uUseTex; uniform float uAlphaRef;\n"
            + "out vec4 fragColor;\n"
            + "void main(){ vec4 c=vColor; if(uUseTex==1) c*=texture(uTex,vUv);"
            + " if(c.a<uAlphaRef) discard; fragColor=c; }\n";
        int v = compileShader(0x8B31, vs);
        int f = compileShader(0x8B30, fs);
        ffProgram = GlNative.glCreateProgram();
        GlNative.glAttachShader(ffProgram, v);
        GlNative.glAttachShader(ffProgram, f);
        GlNative.glLinkProgram(ffProgram);
        // Round 2 title was invisible with glErr=0 and no evidence why;
        // never again: record compile/link status for the log.
        if (GlNative.shaderStatus(v) == 0 || GlNative.shaderStatus(f) == 0
                || GlNative.programStatus(ffProgram) == 0) {
            ffError = "ff shader/link failed v=" + GlNative.shaderStatus(v)
                    + " f=" + GlNative.shaderStatus(f)
                    + " link=" + GlNative.programStatus(ffProgram);
        }
        ffMvpLoc = GlNative.glGetUniformLocation(ffProgram, GlNative.asciiZ("uMvp"));
        ffUseTexLoc = GlNative.glGetUniformLocation(ffProgram, GlNative.asciiZ("uUseTex"));
        ffAlphaRefLoc = GlNative.glGetUniformLocation(ffProgram, GlNative.asciiZ("uAlphaRef"));
        ffTexLoc = GlNative.glGetUniformLocation(ffProgram, GlNative.asciiZ("uTex"));
        ffVbo = GlNative.genOne(1);
        ffReady = true;
    }
    private static int compileShader(int type, String src) {
        int shader = GlNative.glCreateShader(type);
        long str = GlNative.asciiZ(src);
        // shaderSource takes char**; build a 1-element pointer array via IntPtr trick:
        // RoboVM Struct allocation is in GlNative helpers; use bytesPtr of the
        // pointer value is wrong on 64-bit, so allocate through VM memory helper.
        long arr = bakecraft.shim.gl.GlNative.pointerArray(str);
        GlNative.glShaderSource(shader, 1, arr, 0L);
        GlNative.glCompileShader(shader);
        return shader;
    }

    public static void glActiveTexture(int unit) { GL13.glActiveTexture(unit); }
    private static int quadIndexBuffer, quadIndexCapacity;
    private static void drawVbo(int mode, int first, int count) {
        vboDraws++;
        vboVerts += count;
        PointerState texPtr = texPtrs[0];
        boolean useTex = texEnabled() && texPtr.enabled
                && boundTexture != 0;
        vboDiag = "vbo draw mode=" + mode + " count=" + count
                + " buf=" + boundArrayBuffer
                + " stride=" + vertexPtr.stride
                + " posOff=" + vertexPtr.address
                + " colOff=" + (colorPtr.enabled
                        ? colorPtr.address : -1)
                + " uvOff=" + (texPtr.enabled
                        ? texPtr.address : -1)
                + " useTex=" + useTex
                + " boundTex=" + boundTexture
                + " texUnits=" + (texEnabledUnits[0] ? 1 : 0)
                + (texEnabledUnits[1] ? 1 : 0)
                + (texEnabledUnits[2] ? 1 : 0)
                + " activeUnit=" + activeUnit;
        if (!GlNative.available) return;
        ensureFixedFunctionProgram();
        float[] mvp = multiply(saneProjection(), modelView.peek());
        // Round 72: chunk pose translation must reach MVP;
        // log modelview translation + projection terms so a
        // lost/transposed chunk offset is visible in logs.
        float[] mv72 = modelView.peek();
        float[] pj72 = projection.peek();
        vboDiag += " mvT=" + mv72[12] + "," + mv72[13]
                + "," + mv72[14]
                + " mvD=" + mv72[0] + "," + mv72[5] + ","
                + mv72[10]
                + " pj=" + pj72[0] + "," + pj72[5] + ","
                + pj72[10] + "," + pj72[14];
        if (rotatedDefault()) mvp = multiply(displayMatrix(), mvp);
        GlNative.glUseProgram(ffProgram);
        GlNative.glUniformMatrix4fv(ffMvpLoc, 1, false,
                GlNative.floatsPtr(mvp, 0, 16));
        GlNative.glUniform1i(ffUseTexLoc, useTex ? 1 : 0);
        GlNative.glUniform1f(ffAlphaRefLoc,
                alphaEnabled && alphaFunc == GL_GREATER
                        ? alphaRef : -1f);
        GlNative.glUniform1i(ffTexLoc, 0);
        if (useTex) {
            GlNative.glActiveTexture(GL_TEXTURE0);
            GlNative.glBindTexture(GL_TEXTURE_2D, boundTexture);
        }
        // Attribs straight from the bound chunk VBO. Lightmap
        // (unit 2) ignored: vertex color carries shading.
        GlNative.glBindBuffer(0x8892, boundArrayBuffer);
        GlNative.glEnableVertexAttribArray(0);
        GlNative.glVertexAttribPointer(0, vertexPtr.size,
                vertexPtr.type, false, vertexPtr.stride,
                vertexPtr.address);
        if (colorPtr.enabled) {
            GlNative.glEnableVertexAttribArray(1);
            GlNative.glVertexAttribPointer(1, colorPtr.size,
                    colorPtr.type,
                    colorPtr.type == GL_UNSIGNED_BYTE,
                    colorPtr.stride, colorPtr.address);
        } else {
            GlNative.glDisableVertexAttribArray(1);
            GlNative.glVertexAttrib4f(1, currentColor[0],
                    currentColor[1], currentColor[2],
                    currentColor[3]);
        }
        if (texPtr.enabled) {
            GlNative.glEnableVertexAttribArray(2);
            GlNative.glVertexAttribPointer(2, texPtr.size,
                    texPtr.type, false, texPtr.stride,
                    texPtr.address);
        } else {
            GlNative.glDisableVertexAttribArray(2);
            GlNative.glVertexAttrib2f(2, 0f, 0f);
        }
        if (mode == GL_QUADS) {
            int quads = count / 4;
            if (quadIndexBuffer == 0)
                quadIndexBuffer = GlNative.genOne(1);
            if (quads > quadIndexCapacity) {
                int cap = Math.max(quads, 16384);
                int[] idx = new int[cap * 6];
                for (int q = 0; q < cap; q++) {
                    int b = q * 4, o = q * 6;
                    idx[o] = b; idx[o + 1] = b + 1;
                    idx[o + 2] = b + 2; idx[o + 3] = b;
                    idx[o + 4] = b + 2; idx[o + 5] = b + 3;
                }
                GlNative.glBindBuffer(0x8893, quadIndexBuffer);
                GlNative.glBufferData(0x8893,
                        (long) idx.length * 4L,
                        GlNative.intsPtr(idx, 0, idx.length),
                        0x88E4);
                quadIndexCapacity = cap;
            } else {
                GlNative.glBindBuffer(0x8893, quadIndexBuffer);
            }
            // Index buffer is built from vertex 0; chunk draws
            // use first=0. Offset into it for nonzero first.
            GlNative.glDrawElements(GL_TRIANGLES, quads * 6,
                    GL_UNSIGNED_INT,
                    (long) (first / 4) * 6L * 4L);
            GlNative.glBindBuffer(0x8893, 0);
        } else {
            GlNative.glDrawArrays(mode, first, count);
        }
        for (int a = 0; a < 3; a++)
            GlNative.glDisableVertexAttribArray(a);
        GlNative.glUseProgram(0);
    }
    public static void glDrawArrays(int mode, int first, int count) {
        drawCalls++;
        verticesDrawn += count;
        if (count <= 0) return;
        if (vertexPtr.enabled && boundArrayBuffer != 0
                && MemoryUtil.resolve(vertexPtr.address) == null) {
            drawVbo(mode, first, count);
            return;
        }
        if (!vertexPtr.enabled) {
            // Direct GLES draw (Step 4 chunk path: vertex attrib arrays,
            // no client arrays). Fixed-function emulation only kicks in
            // for Blaze3D client-array draws.
            if (GlNative.available) GlNative.glDrawArrays(mode, first, count);
            return;
        }
        // Expand indices
        int[] indices;
        int outMode = mode;
        if (mode == GL_QUADS) {
            int quads = count / 4;
            indices = new int[quads * 6];
            for (int q = 0; q < quads; q++) {
                int b = first + q * 4, o = q * 6;
                indices[o] = b; indices[o + 1] = b + 1; indices[o + 2] = b + 2;
                indices[o + 3] = b; indices[o + 4] = b + 2; indices[o + 5] = b + 3;
            }
            outMode = GL_TRIANGLES;
        } else {
            indices = new int[count];
            for (int i = 0; i < count; i++) indices[i] = first + i;
        }
        PointerState texPtr = texPtrs[0]; // FF shader samples unit 0 only
        float[] verts = new float[indices.length * 9];
        for (int i = 0; i < indices.length; i++) {
            int idx = indices[i], o = i * 9;
            readVertex(vertexPtr, idx, verts, o, 3, new float[]{0, 0, 0});
            readVertex(colorPtr, idx, verts, o + 3, 4, currentColor);
            readVertex(texPtr, idx, verts, o + 7, 2, new float[]{0, 0});
        }
        float[] mvp = multiply(saneProjection(), modelView.peek());
        if (rotatedDefault()) mvp = multiply(displayMatrix(), mvp);
        if (GlNative.available) ensureFixedFunctionProgram();
        boolean diagUseTex = texEnabled() && texPtr.enabled && boundTexture != 0;
        if (indices.length > 0) {
            ffDiag = "ff draw mode=" + mode + " count=" + count
                    + " useTex=" + diagUseTex + " texEnabled=" + texEnabled()
                    + " texPtr=" + texPtr.enabled + " boundTex=" + boundTexture
                    + " v0=" + verts[0] + "," + verts[1] + "," + verts[2]
                    + " c0=" + verts[3] + "," + verts[4] + "," + verts[5] + "," + verts[6]
                    + " uv0=" + verts[7] + "," + verts[8]
                    + " mvp00=" + mvp[0] + " mvp11=" + mvp[5]
                    + " mvp12=" + mvp[12] + " mvp13=" + mvp[13] + " mvp14=" + mvp[14]
                    + " rot=" + (rotatedDefault() ? displayRotation : 0)
                    + " alphaOn=" + alphaEnabled + " alphaFunc=" + alphaFunc
                    + " alphaRef=" + alphaRef + " prog=" + ffProgram
                    + (ffError.length() > 0 ? " " + ffError : "");
        }
        if (!GlNative.available) return; // desktop: expanded + counted, not rendered
        int prevProgram = 0;
        GlNative.glUseProgram(ffProgram);
        GlNative.glUniformMatrix4fv(ffMvpLoc, 1, false, GlNative.floatsPtr(mvp, 0, 16));
        boolean useTex = texEnabled() && texPtr.enabled && boundTexture != 0;
        GlNative.glUniform1i(ffUseTexLoc, useTex ? 1 : 0);
        GlNative.glUniform1f(ffAlphaRefLoc, alphaEnabled && alphaFunc == GL_GREATER ? alphaRef : -1f);
        GlNative.glUniform1i(ffTexLoc, 0);
        if (useTex) {
            GlNative.glActiveTexture(GL_TEXTURE0);
            GlNative.glBindTexture(GL_TEXTURE_2D, boundTexture);
        }
        GlNative.glBindBuffer(0x8892, ffVbo);
        GlNative.glBufferData(0x8892, (long) verts.length * 4L,
                GlNative.floatsPtr(verts, 0, verts.length), 0x88E0);
        for (int a = 0; a < 3; a++) GlNative.glEnableVertexAttribArray(a);
        GlNative.glVertexAttribPointer(0, 3, GL_FLOAT, false, 36, 0L);
        GlNative.glVertexAttribPointer(1, 4, GL_FLOAT, false, 36, 12L);
        GlNative.glVertexAttribPointer(2, 2, GL_FLOAT, false, 36, 28L);
        GlNative.glDrawArrays(outMode, 0, indices.length);
        for (int a = 0; a < 3; a++) GlNative.glDisableVertexAttribArray(a);
        GlNative.glBindBuffer(0x8892, 0);
        GlNative.glUseProgram(prevProgram);
    }
    public static void glDrawElements(int mode, int count, int type, long offset) {
        if (GlNative.available) GlNative.glDrawElements(mode, count, type, offset);
    }
}
