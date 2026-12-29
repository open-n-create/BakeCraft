package local.bakecraft.step4;

import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;

import org.robovm.apple.coreanimation.CADisplayLink;
import org.robovm.apple.coregraphics.CGPoint;
import org.robovm.apple.coregraphics.CGRect;
import org.robovm.apple.coregraphics.CGSize;
import org.robovm.apple.foundation.NSAutoreleasePool;
import org.robovm.apple.foundation.NSRunLoop;
import org.robovm.apple.foundation.NSRunLoopMode;
import org.robovm.apple.foundation.NSSet;
import org.robovm.apple.glkit.GLKView;
import org.robovm.apple.glkit.GLKViewDelegateAdapter;
import org.robovm.apple.glkit.GLKViewDrawableDepthFormat;
import org.robovm.apple.opengles.EAGLContext;
import org.robovm.apple.opengles.EAGLRenderingAPI;
import org.robovm.apple.uikit.NSTextAlignment;
import org.robovm.apple.uikit.UIApplication;
import org.robovm.apple.uikit.UIApplicationDelegateAdapter;
import org.robovm.apple.uikit.UIApplicationLaunchOptions;
import org.robovm.apple.uikit.UIColor;
import org.robovm.apple.uikit.UIEvent;
import org.robovm.apple.uikit.UIFont;
import org.robovm.apple.uikit.UILabel;
import org.robovm.apple.uikit.UIScreen;
import org.robovm.apple.uikit.UITouch;
import org.robovm.apple.uikit.UIViewController;
import org.robovm.apple.uikit.UIWindow;
import org.robovm.objc.annotation.CustomClass;

import java.io.File;
import java.io.FileWriter;

/**
 * BakeCraft Step 4: LWJGL-shim graphics proof.
 *
 * Game-side code below is written against the LWJGL 3.2.2 API shape
 * (org.lwjgl.glfw.GLFW + org.lwjgl.opengl.GL11/GL15/GL20, our shim).
 * Underneath: GLKView + EAGLContext (OpenGL ES 3, falling back to ES 2)
 * and @Bridge calls straight into OpenGLES.framework. Real GPU rendering,
 * AOT native code, no JVM, no JIT.
 *
 * Scene: one meshed 16x16 chunk (heightmap, exposed faces only, per-face
 * shading, procedural noise texture), auto-orbiting; drag to orbit.
 */
public class Main extends UIApplicationDelegateAdapter {
    private UIWindow window;
    private UIViewController viewController;
    private ChunkGLView glView;
    private EAGLContext glContext;
    private GLKViewDelegateAdapter glDelegate;
    private CADisplayLink.OnUpdateListener displayListener;
    private UILabel overlay;
    private CADisplayLink displayLink;
    private boolean tickSeen, drawSeen;
    private int tickCount, drawCount;
    private String stage = "launch";
    private int errClear, errDraw, errInit;
    private boolean contextCurrent;

    // GL state
    private int program, vbo, texture, vertexCount, blockCount;
    private int aPos, aColor, aUv, uMvp, uTex;
    private boolean glReady;
    private String glInfo = "";
    private String error = null;

    // camera / input
    private float yaw = 35f, pitch = 32f;
    private boolean dragging;
    private double lastTouchX, lastTouchY;

    // fps
    private int frames;
    private long fpsWindowStart = System.nanoTime();
    private double fps;
    private long startNanos = System.nanoTime();

    @CustomClass("ChunkGLView")
    public static class ChunkGLView extends GLKView {
        Main owner;
        public ChunkGLView(CGRect frame, EAGLContext context) {
            super(frame, context);
        }
        @Override
        public void touchesBegan(NSSet<UITouch> touches, UIEvent event) {
            UITouch t = touches.isEmpty() ? null : touches.iterator().next();
            if (t != null && owner != null) {
                CGPoint p = t.getLocationInView(this);
                owner.dragging = true;
                owner.lastTouchX = p.getX();
                owner.lastTouchY = p.getY();
            }
        }
        @Override
        public void touchesMoved(NSSet<UITouch> touches, UIEvent event) {
            UITouch t = touches.isEmpty() ? null : touches.iterator().next();
            if (t != null && owner != null && owner.dragging) {
                CGPoint p = t.getLocationInView(this);
                owner.yaw += (float) ((p.getX() - owner.lastTouchX) * 0.45);
                owner.pitch += (float) ((p.getY() - owner.lastTouchY) * 0.35);
                if (owner.pitch > 80f) owner.pitch = 80f;
                if (owner.pitch < 5f) owner.pitch = 5f;
                owner.lastTouchX = p.getX();
                owner.lastTouchY = p.getY();
            }
        }
        @Override
        public void touchesEnded(NSSet<UITouch> touches, UIEvent event) {
            if (owner != null) owner.dragging = false;
        }
        @Override
        public void touchesCancelled(NSSet<UITouch> touches, UIEvent event) {
            if (owner != null) owner.dragging = false;
        }
    }

    private static final String VERT =
        "attribute vec3 aPos;\n" +
        "attribute vec3 aColor;\n" +
        "attribute vec2 aUv;\n" +
        "uniform mat4 uMvp;\n" +
        "varying vec3 vColor;\n" +
        "varying vec2 vUv;\n" +
        "void main() {\n" +
        "  vColor = aColor;\n" +
        "  vUv = aUv;\n" +
        "  gl_Position = uMvp * vec4(aPos, 1.0);\n" +
        "}\n";

    private static final String FRAG =
        "precision mediump float;\n" +
        "varying vec3 vColor;\n" +
        "varying vec2 vUv;\n" +
        "uniform sampler2D uTex;\n" +
        "void main() {\n" +
        "  vec4 tex = texture2D(uTex, vUv);\n" +
        "  gl_FragColor = vec4(vColor * tex.rgb, 1.0);\n" +
        "}\n";

    private int compileShader(int type, String source) {
        int shader = GL20.glCreateShader(type);
        GL20.glShaderSource(shader, source);
        GL20.glCompileShader(shader);
        if (GL20.glGetShaderi(shader, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
            throw new RuntimeException("shader compile failed: " + GL20.glGetShaderInfoLog(shader));
        }
        return shader;
    }

    private void initGL() {
        stage = "initGL";
        glInfo = GL11.glGetString(GL11.GL_RENDERER) + " | " + GL11.glGetString(GL11.GL_VERSION)
               + " | GLSL " + GL11.glGetString(GL11.GL_SHADING_LANGUAGE_VERSION);

        int vs = compileShader(GL20.GL_VERTEX_SHADER, VERT);
        int fs = compileShader(GL20.GL_FRAGMENT_SHADER, FRAG);
        program = GL20.glCreateProgram();
        GL20.glAttachShader(program, vs);
        GL20.glAttachShader(program, fs);
        GL20.glLinkProgram(program);
        if (GL20.glGetProgrami(program, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) {
            throw new RuntimeException("program link failed: " + GL20.glGetProgramInfoLog(program));
        }
        aPos = GL20.glGetAttribLocation(program, "aPos");
        aColor = GL20.glGetAttribLocation(program, "aColor");
        aUv = GL20.glGetAttribLocation(program, "aUv");
        uMvp = GL20.glGetUniformLocation(program, "uMvp");
        uTex = GL20.glGetUniformLocation(program, "uTex");

        ChunkMesh mesh = ChunkMesh.build();
        vertexCount = mesh.vertexCount;
        blockCount = mesh.blockCount;
        vbo = GL15.glGenBuffers();
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, mesh.vertices, GL15.GL_STATIC_DRAW);

        texture = GL11.glGenTextures();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_REPEAT);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA, 16, 16, 0,
                GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, ChunkMesh.noiseTexture());

        int err = GL11.glGetError();
        errInit = err;
        if (err != 0) throw new RuntimeException("glGetError after init: 0x" + Integer.toHexString(err)
                + " prog=" + program + " aPos=" + aPos + " aColor=" + aColor + " aUv=" + aUv
                + " uMvp=" + uMvp + " uTex=" + uTex + " vbo=" + vbo + " tex=" + texture);
        glReady = true;
        writeResult("init ok\n" + glInfo + "\nverts=" + vertexCount + " blocks=" + blockCount + "\n");
    }

    private void render() {
        stage = "render-start";
        // GLKView normally makes its context current before the delegate
        // draw, but in LiveContainer that apparently is not happening (draw
        // fired, screen stayed black, no error shown). Set it explicitly.
        contextCurrent = EAGLContext.setCurrentContext(glContext);
        if (!glReady) {
            try { initGL(); } catch (Throwable t) {
                error = String.valueOf(t);
                writeResult("FAILED init: " + t + "\n");
                glReady = true; // don't retry every frame; overlay shows error
                program = 0;
            }
        }
        int w = (int) glView.getDrawableWidth();
        int h = (int) glView.getDrawableHeight();
        if (w <= 0 || h <= 0) {
            overlay.setText("BakeCraft Step4 LWJGL-shim GLES no JIT\ndrawable size 0 (" + w + "x" + h + ") glReady=" + glReady
                    + (error != null ? "\nERROR: " + error : "") + "\n");
            return;
        }
        GLFW.attach(w, h);

        // Minecraft-shaped frame: poll, clear, draw, swap
        GLFW.glfwPollEvents();
        stage = "clear";
        GL11.glViewport(0, 0, w, h);
        GL11.glClearColor(0.47f, 0.65f, 0.95f, 1f); // sky
        GL11.glClear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
        errClear = GL11.glGetError();
        if (program == 0) { stage = "no-program"; updateOverlay(); GLFW.glfwSwapBuffers(1L); return; }

        double t = (System.nanoTime() - startNanos) / 1.0e9;
        float autoYaw = dragging ? 0f : (float) (t * 14.0);
        float[] proj = Mat4.perspective(62f, (float) w / (float) h, 0.1f, 200f);
        float[] view = Mat4.multiply(
                Mat4.translate(0f, -3.2f, -30f),
                Mat4.multiply(Mat4.rotateX(pitch), Mat4.rotateY(yaw + autoYaw)));
        float[] mvp = Mat4.multiply(proj, view);

        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glEnable(GL11.GL_CULL_FACE);
        GL11.glCullFace(GL11.GL_BACK);
        GL20.glUseProgram(program);
        GL20.glUniformMatrix4fv(uMvp, false, mvp);
        GL11.glActiveTexture(GL11.GL_TEXTURE0);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
        GL20.glUniform1i(uTex, 0);

        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);
        int stride = 8 * 4;
        GL20.glEnableVertexAttribArray(aPos);
        GL20.glVertexAttribPointer(aPos, 3, GL11.GL_FLOAT, false, stride, 0L);
        GL20.glEnableVertexAttribArray(aColor);
        GL20.glVertexAttribPointer(aColor, 3, GL11.GL_FLOAT, false, stride, 12L);
        GL20.glEnableVertexAttribArray(aUv);
        GL20.glVertexAttribPointer(aUv, 2, GL11.GL_FLOAT, false, stride, 24L);

        stage = "drawArrays";
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, vertexCount);
        errDraw = GL11.glGetError();
        stage = "presented";
        GLFW.glfwSwapBuffers(1L); // GLKView presents on return from draw

        frames++;
        long now = System.nanoTime();
        if (drawCount <= 2) updateOverlay(); // first frames: don't wait 500ms
        if (now - fpsWindowStart >= 500000000L) {
            fps = frames * 1.0e9 / (now - fpsWindowStart);
            frames = 0;
            fpsWindowStart = now;
            updateOverlay();
        }
    }

    private void updateOverlay() {
        String text = "BakeCraft Step4 LWJGL-shim GLES no JIT\n"
                + String.format("FPS %.0f  chunk 16x16  blocks %d  tris %d\n", fps, blockCount, vertexCount / 3)
                + "ticks=" + tickCount + " draws=" + drawCount + " stage=" + stage
                + " ctx=" + contextCurrent + "\n"
                + "glErr init=0x" + Integer.toHexString(errInit)
                + " clear=0x" + Integer.toHexString(errClear)
                + " draw=0x" + Integer.toHexString(errDraw)
                + " prog=" + program + " aPos=" + aPos + " uMvp=" + uMvp + "\n"
                + glInfo + "\n"
                + (error != null ? "ERROR: " + error + "\n" : "drag to orbit\n");
        overlay.setText(text);
    }

    private void writeResult(String text) {
        try {
            File docs = new File(System.getProperty("user.home"), "Documents");
            docs.mkdirs();
            FileWriter w = new FileWriter(new File(docs, "result.txt"));
            w.write("BakeCraft Step4\n" + text);
            w.close();
        } catch (Exception ignored) {}
    }

    @Override
    public boolean didFinishLaunching(UIApplication app, UIApplicationLaunchOptions opts) {
        // LWJGL-shaped startup, exactly like Minecraft's MainWindow setup
        GLFW.glfwInit();
        GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MAJOR, 3);
        GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MINOR, 2);
        GLFW.glfwWindowHint(GLFW.GLFW_OPENGL_PROFILE, GLFW.GLFW_OPENGL_CORE_PROFILE);
        long windowHandle = GLFW.glfwCreateWindow(1280, 720, "BakeCraft Step4", 0L, 0L);
        GLFW.glfwMakeContextCurrent(windowHandle);
        GLFW.glfwSwapInterval(1);

        CGRect bounds = UIScreen.getMainScreen().getBounds();
        window = new UIWindow(bounds);
        viewController = new UIViewController();
        UIViewController vc = viewController;

        glContext = new EAGLContext(EAGLRenderingAPI.OpenGLES3);
        if (glContext == null) glContext = new EAGLContext(EAGLRenderingAPI.OpenGLES2);
        glView = new ChunkGLView(bounds, glContext);
        glView.owner = this;
        glView.setDrawableDepthFormat(GLKViewDrawableDepthFormat._24);
        glView.setContentScaleFactor(UIScreen.getMainScreen().getScale());
        glView.setMultipleTouchEnabled(false);
        // We drive presentation ourselves via CADisplayLink -> display().
        glView.setEnablesSetNeedsDisplay(false);
        glDelegate = new GLKViewDelegateAdapter() {
            @Override
            public void draw(GLKView view, CGRect rect) {
                drawCount++;
                if (!drawSeen) {
                    drawSeen = true;
                    overlay.setText("BakeCraft Step4 LWJGL-shim GLES no JIT\ndraw callback fired, drawable "
                            + (int) view.getDrawableWidth() + "x" + (int) view.getDrawableHeight() + "\n");
                }
                try { render(); } catch (Throwable t) {
                    error = String.valueOf(t);
                    writeResult("FAILED render stage=" + stage + ": " + t + "\n");
                    updateOverlay();
                }
            }
        };
        glView.setDelegate(glDelegate);
        vc.getView().addSubview(glView);

        overlay = new UILabel(new CGRect(new CGPoint(8, 36), new CGSize(bounds.getWidth() - 16, 170)));
        overlay.setText("BakeCraft Step4 LWJGL-shim GLES no JIT\nstarting...");
        overlay.setTextColor(UIColor.white());
        overlay.setTextAlignment(NSTextAlignment.Left);
        overlay.setNumberOfLines(0);
        overlay.setFont(UIFont.getFont("Menlo-Bold", 12));
        overlay.setUserInteractionEnabled(false);
        vc.getView().addSubview(overlay);

        window.setRootViewController(vc);
        window.makeKeyAndVisible();

        displayListener = new CADisplayLink.OnUpdateListener() {
            public void onUpdate(CADisplayLink link) {
                tickCount++;
                if (!tickSeen) {
                    tickSeen = true;
                    overlay.setText("BakeCraft Step4 LWJGL-shim GLES no JIT\ndisplay link ticking, presenting...\n");
                }
                glView.display();
            }
        };
        displayLink = new CADisplayLink(displayListener);
        // BUG FIX (XR black screen, stuck on "starting..."): the old code passed
        // NSRunLoopMode.Default.toString(), which is the Java enum name "Default",
        // NOT the run-loop mode string. The display link was registered in a mode
        // named "Default" that the main run loop never runs in, so onUpdate never
        // fired, glView.display() was never called, and GLKView never drew.
        // The real mode string lives in the enum's NSString value
        // (kCFRunLoopCommonModes / kCFRunLoopDefaultMode).
        // Use the NSRunLoopMode enum overload directly (verified in the
        // robovm-cocoatouch 2.3.24 jar) instead of hand-building the mode
        // string from the enum's NSString value.
        displayLink.addToRunLoop(NSRunLoop.getMain(), NSRunLoopMode.Common);
        overlay.setText("BakeCraft Step4 LWJGL-shim GLES no JIT\nstarting... link added mode=Common\n");
        glView.display();
        return true;
    }

    public static void main(String[] args) {
        NSAutoreleasePool pool = new NSAutoreleasePool();
        UIApplication.main(args, null, Main.class);
        pool.close();
    }
}
