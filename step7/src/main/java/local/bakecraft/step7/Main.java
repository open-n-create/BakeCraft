package local.bakecraft.step7;

import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL30;

import org.robovm.apple.coregraphics.CGAffineTransform;
import org.robovm.apple.coregraphics.CGPoint;
import org.robovm.apple.coregraphics.CGRect;
import org.robovm.apple.coregraphics.CGSize;
import org.robovm.apple.foundation.NSAutoreleasePool;
import org.robovm.apple.foundation.NSError;
import org.robovm.apple.foundation.NSKeyValueCoder;
import org.robovm.apple.foundation.NSNumber;
import org.robovm.apple.foundation.NSSet;
import org.robovm.apple.glkit.GLKView;
import org.robovm.apple.glkit.GLKViewController;
import org.robovm.apple.glkit.GLKViewControllerDelegateAdapter;
import org.robovm.apple.glkit.GLKViewDelegateAdapter;
import org.robovm.apple.glkit.GLKViewDrawableDepthFormat;
import org.robovm.apple.opengles.EAGLContext;
import org.robovm.apple.opengles.EAGLRenderingAPI;
import org.robovm.apple.uikit.NSTextAlignment;
import org.robovm.apple.uikit.UIApplication;
import org.robovm.apple.uikit.UIApplicationDelegateAdapter;
import org.robovm.apple.uikit.UIApplicationLaunchOptions;
import org.robovm.apple.uikit.UIColor;
import org.robovm.apple.uikit.UIDevice;
import org.robovm.apple.uikit.UIDeviceOrientation;
import org.robovm.apple.uikit.UIEvent;
import org.robovm.apple.uikit.UIInterfaceOrientation;
import org.robovm.apple.uikit.UIInterfaceOrientationMask;
import org.robovm.apple.uikit.UIWindowScene;
import org.robovm.apple.uikit.UIWindowSceneGeometryPreferencesIOS;
import org.robovm.objc.block.VoidBlock1;
import org.robovm.apple.uikit.UIFont;
import org.robovm.apple.uikit.UILabel;
import org.robovm.apple.uikit.UITextView;
import org.robovm.apple.uikit.UITextField;
import org.robovm.apple.uikit.UITextFieldDelegateAdapter;
import org.robovm.apple.uikit.UITextAutocapitalizationType;
import org.robovm.apple.uikit.UITextAutocorrectionType;
import org.robovm.apple.uikit.UIKeyboardType;
import org.robovm.apple.foundation.NSRange;
import org.robovm.apple.uikit.UIButton;
import org.robovm.apple.uikit.UIControl;
import org.robovm.apple.uikit.UIControlState;
import org.robovm.apple.uikit.UIPasteboard;
import org.robovm.apple.uikit.UIScreen;
import org.robovm.apple.uikit.UITouch;
import org.robovm.apple.uikit.UIViewController;
import org.robovm.apple.uikit.UIWindow;
import org.robovm.objc.annotation.CustomClass;

import java.io.File;
import java.io.FileWriter;

/**
 * BakeCraft Step 6: real vanilla 1.16.5 classes AOT + Step 4 graphics.
 *
 * VanillaSections runs actual Mojang game code (SharedConstants, NBT,
 * chat components, Bootstrap registry population, block states, item
 * stacks, data fixers) remapped at build time from the official client
 * jar + mappings, lambda-desugared and Java 8 shim-remapped by the
 * Step 3 pipeline, AOT-compiled by MobiVM. Results scroll in the text
 * overlay (top), each section isolated with its own stack trace.
 *
 * Behind it, the Step 4 scene: LWJGL-shaped GLFW/GL11/GL15/GL20 calls
 * (our shim) over GLKView + EAGLContext GLES, one meshed 16x16 chunk
 * auto-orbiting; drag the visible strip to orbit.
 *
 * This is NOT the Minecraft title screen: no Blaze3D, no assets, no
 * window. It is the bootstrap the real client runs before the window,
 * proven AOT on device (once Brandon's XR run says so).
 */
public class Main extends UIApplicationDelegateAdapter {
    private static Main instance;
    // Round 56: vanilla runTick during doLoadLevel renders
    // LevelLoadingScreen nested inside our GLK draw, which
    // never returns to present. Present renderbuffer
    // directly on glfwSwapBuffers.
    public static void present() {
        if (instance != null && instance.glContext != null) {
            try {
                instance.glContext.presentRenderbuffer(0x8D41);
            } catch (Throwable ignored) {}
        }
    }
    private UIWindow window;
    private ChunkViewController viewController;
    private GLKViewControllerDelegateAdapter updateDelegate;
    private ChunkGLView glView;
    private EAGLContext glContext;
    private GLKViewDelegateAdapter glDelegate;
    private UILabel overlay;
    private UIButton copyButton;
    private UITextField kbField;
    private boolean kbShown;
    private UITextView resultsView;
    private final StringBuilder results = new StringBuilder();
    private volatile int resultsVersion;
    private int shownVersion = -1;
    private volatile boolean sectionsDone;
    private boolean titleDone;
    private boolean realScreenFailed;
    private boolean titleDiagLogged;
    private final java.util.Set<String> failedStages =
            new java.util.HashSet<String>();
    private boolean tickSeen, drawSeen;
    private int lastDrawableW, lastDrawableH;
    // Round 28 virtual landscape: physical drawable may stay
    // portrait in LiveContainer; vanilla sees virtualW x virtualH.
    private int virtualW, virtualH, displayRotation;
    private int orientationRequests;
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
            if (owner == null) return;
            for (UITouch t : touches) {
                CGPoint p = t.getLocationInView(this);
                owner.touchBegan(p.getX(), p.getY());
            }
        }
        @Override
        public void touchesMoved(NSSet<UITouch> touches, UIEvent event) {
            if (owner == null) return;
            for (UITouch t : touches) {
                CGPoint p = t.getLocationInView(this);
                owner.touchMoved(p.getX(), p.getY());
            }
        }
        @Override
        public void touchesEnded(NSSet<UITouch> touches, UIEvent event) {
            if (owner == null) return;
            for (UITouch t : touches) {
                CGPoint p = t.getLocationInView(this);
                owner.touchEnded(p.getX(), p.getY(), false);
            }
        }
        @Override
        public void touchesCancelled(NSSet<UITouch> touches, UIEvent event) {
            if (owner == null) return;
            for (UITouch t : touches) {
                CGPoint p = t.getLocationInView(this);
                owner.touchEnded(p.getX(), p.getY(), true);
            }
        }
    }

    // CADisplayLink listener never ticked on the XR (ticks=0, draws=1:
    // only the manual display() presented). GLKViewController owns its
    // own display link inside UIKit; its delegate update callback is
    // the canonical per-frame tick, so drive frames from there.
    @CustomClass("ChunkViewController")
    public static class ChunkViewController extends GLKViewController {
        Main owner;
        @Override public boolean shouldAutorotate() { return true; }
        @Override public UIInterfaceOrientationMask getSupportedInterfaceOrientations() {
            return UIInterfaceOrientationMask.Landscape;
        }
        @Override public UIInterfaceOrientation
                getPreferredInterfaceOrientationForPresentation() {
            return UIInterfaceOrientation.LandscapeRight;
        }
    }

    // GLSL ES 3.00: the context is GLES3 and GL20.glShaderSource
    // normalizes every shader to "#version 300 es", where the ES 1.00
    // attribute/varying/texture2D/gl_FragColor spellings are invalid
    // ("Invalid storage qualifiers 'attribute'" on the XR, Step 6
    // first run - the chunk program never compiled, FPS 0).
    private static final String VERT =
        "#version 300 es\n" +
        "in vec3 aPos;\n" +
        "in vec3 aColor;\n" +
        "in vec2 aUv;\n" +
        "uniform mat4 uMvp;\n" +
        "out vec3 vColor;\n" +
        "out vec2 vUv;\n" +
        "void main() {\n" +
        "  vColor = aColor;\n" +
        "  vUv = aUv;\n" +
        "  gl_Position = uMvp * vec4(aPos, 1.0);\n" +
        "}\n";

    private static final String FRAG =
        "#version 300 es\n" +
        "precision mediump float;\n" +
        "in vec3 vColor;\n" +
        "in vec2 vUv;\n" +
        "uniform sampler2D uTex;\n" +
        "out vec4 fragColor;\n" +
        "void main() {\n" +
        "  vec4 tex = texture(uTex, vUv);\n" +
        "  fragColor = vec4(vColor * tex.rgb, 1.0);\n" +
        "}\n";

    @Override
    public UIInterfaceOrientationMask getSupportedInterfaceOrientations(
            UIApplication app, UIWindow win) {
        return UIInterfaceOrientationMask.Landscape;
    }

    private UIInterfaceOrientation interfaceOrientation() {
        try {
            UIWindowScene scene = window == null ? null
                    : window.getWindowScene();
            if (scene != null && scene.getInterfaceOrientation() != null)
                return scene.getInterfaceOrientation();
        } catch (Throwable ignored) {}
        try {
            if (viewController != null
                    && viewController.getInterfaceOrientation() != null)
                return viewController.getInterfaceOrientation();
        } catch (Throwable ignored) {}
        return null;
    }

    private String orientationState() {
        Object io = interfaceOrientation();
        Object dev = null;
        try { dev = UIDevice.getCurrentDevice().getOrientation(); }
        catch (Throwable ignored) {}
        return "interface=" + io + " device=" + dev
                + " scene=" + (window != null
                        && window.getWindowScene() != null);
    }

    /** Round 28: ask UIKit every way available to rotate the
     *  host scene landscape. LiveContainer may ignore all of it
     *  (guest plist/VC already ignored round 27); the rotated
     *  render fallback in render() covers that case. */
    private void forceLandscape(String reason) {
        orientationRequests++;
        StringBuilder log = new StringBuilder("orientation request #")
                .append(orientationRequests).append(" ").append(reason)
                .append(" ").append(orientationState());
        try {
            if (viewController != null)
                viewController.setNeedsUpdateOfSupportedInterfaceOrientations();
            UIViewController.attemptRotationToDeviceOrientation();
            log.append(" attemptRotation=ok");
        } catch (Throwable t) { log.append(" attemptRotation=").append(t); }
        try {
            UIWindowScene scene = window == null ? null
                    : window.getWindowScene();
            if (scene != null) {
                scene.requestGeometryUpdate(
                        new UIWindowSceneGeometryPreferencesIOS(
                                UIInterfaceOrientationMask.Landscape),
                        new VoidBlock1<NSError>() {
                            public void invoke(NSError err) {
                                synchronized (results) {
                                    results.append("orientation geometry error=")
                                           .append(err).append("\n");
                                }
                                resultsVersion++;
                            }
                        });
                log.append(" geometry=ok");
            } else log.append(" geometry=no-scene");
        } catch (Throwable t) { log.append(" geometry=").append(t); }
        try {
            // Classic force: UIDevice orientation is read-only in
            // the API, KVC setValue is the known workaround.
            // 3 = UIInterfaceOrientationLandscapeRight raw value.
            new NSKeyValueCoder(UIDevice.getCurrentDevice())
                    .setValue("orientation", NSNumber.valueOf(3));
            log.append(" setValue=ok");
        } catch (Throwable t) { log.append(" setValue=").append(t); }
        synchronized (results) { results.append(log).append("\n"); }
        resultsVersion++;
        flushResults();
    }

    /** Rotation for the fallback: interface LandscapeRight
     *  (camera left) renders +90 into a portrait buffer,
     *  LandscapeLeft -90. Device orientation names are the
     *  opposite of interface names for landscape. Default
     *  +90 (the forced target) when both are portrait/unknown. */
    private int fallbackRotation() {
        UIInterfaceOrientation io = interfaceOrientation();
        if (io == UIInterfaceOrientation.LandscapeRight) return 90;
        if (io == UIInterfaceOrientation.LandscapeLeft) return -90;
        try {
            UIDeviceOrientation dev =
                    UIDevice.getCurrentDevice().getOrientation();
            if (dev == UIDeviceOrientation.LandscapeLeft) return 90;
            if (dev == UIDeviceOrientation.LandscapeRight) return -90;
        } catch (Throwable ignored) {}
        return 90;
    }

    // Round 77 multitouch: match moved/ended to nearest
    // active touch (UITouch peer identity not trusted).
    private static final class ActiveTouch {
        int id; double x, y; boolean routed, legacy;
    }
    private final java.util.List<ActiveTouch> activeTouches =
            new java.util.ArrayList<ActiveTouch>();
    private int nextTouchId = 1;
    private double[] mapVirtual(double pointX, double pointY) {
        CGRect b = glView.getBounds();
        double bw = b.getWidth() > 0 ? b.getWidth() : pointX;
        double bh = b.getHeight() > 0 ? b.getHeight() : pointY;
        double dw = virtualW > 0 ? virtualW
                : bw * UIScreen.getMainScreen().getScale();
        double dh = virtualH > 0 ? virtualH
                : bh * UIScreen.getMainScreen().getScale();
        if (displayRotation == 90)
            return new double[]{(1.0 - pointY / bh) * dw,
                    (pointX / bw) * dh};
        if (displayRotation == -90)
            return new double[]{(pointY / bh) * dw,
                    (1.0 - pointX / bw) * dh};
        return new double[]{pointX / bw * dw,
                pointY / bh * dh};
    }
    void touchBegan(double px, double py) {
        ActiveTouch at = new ActiveTouch();
        at.id = nextTouchId++; at.x = px; at.y = py;
        double[] v = mapVirtual(px, py);
        if (titleDone && Step7Sections.touchControlsActive()) {
            at.routed = true;
            Step7Sections.queueTouch(at.id, 0, v[0], v[1]);
        } else {
            boolean legacyBusy = false;
            for (ActiveTouch o : activeTouches)
                if (o.legacy) legacyBusy = true;
            if (!legacyBusy) {
                at.legacy = true;
                dragging = true;
                lastTouchX = px; lastTouchY = py;
                onTouch(px, py, GLFW.GLFW_PRESS);
            }
        }
        activeTouches.add(at);
    }
    private ActiveTouch nearestTouch(double px, double py) {
        ActiveTouch best = null; double bd = 1e18;
        for (ActiveTouch o : activeTouches) {
            double d = (o.x - px) * (o.x - px)
                    + (o.y - py) * (o.y - py);
            if (d < bd) { bd = d; best = o; }
        }
        return best;
    }
    void touchMoved(double px, double py) {
        ActiveTouch at = nearestTouch(px, py);
        if (at == null) return;
        at.x = px; at.y = py;
        if (at.routed) {
            double[] v = mapVirtual(px, py);
            Step7Sections.queueTouch(at.id, 1, v[0], v[1]);
        } else if (at.legacy) {
            yaw += (float) ((px - lastTouchX) * 0.45);
            pitch += (float) ((py - lastTouchY) * 0.35);
            if (pitch > 80f) pitch = 80f;
            if (pitch < 5f) pitch = 5f;
            lastTouchX = px; lastTouchY = py;
            onTouch(px, py, -1);
        }
    }
    void touchEnded(double px, double py, boolean cancelled) {
        ActiveTouch at = nearestTouch(px, py);
        if (at == null) return;
        activeTouches.remove(at);
        if (at.routed) {
            double[] v = mapVirtual(px, py);
            Step7Sections.queueTouch(at.id, 2, v[0], v[1]);
        } else if (at.legacy) {
            dragging = false;
            onTouch(px, py, GLFW.GLFW_RELEASE);
        }
    }
    // Round 77 iOS keyboard: invisible UITextField is first
    // responder while a vanilla EditBox can consume input;
    // chars/backspace/return inject as GLFW char/key events,
    // vanilla EditBox stays source of truth (field stays empty).
    void pollKeyboard() {
        if (kbField == null) return;
        boolean want = titleDone
                && Step7Sections.keyboardWanted();
        if (want && !kbShown) {
            kbShown = true;
            kbField.setText("");
            window.addSubview(kbField);
            kbField.becomeFirstResponder();
            synchronized (results) {
                results.append("round77 ios keyboard show screen=")
                       .append(Step7Sections.screenName())
                       .append("\n");
            }
            resultsVersion++;
        } else if (!want && kbShown) {
            kbShown = false;
            kbField.resignFirstResponder();
        }
    }
    private boolean earlyTapLogged;
    void onTouch(double pointX, double pointY, int action) {
        // Round 11: no screen clicks until async init settles.
        // Screenshot at crash showed init=light-reload-wait with a
        // tappable-looking fallback title; dispatching that tap
        // into a half-initialized client is a crash suspect.
        if (action != -1 && titleDone && !Step7Sections.initSettled()) {
            if (!earlyTapLogged) {
                earlyTapLogged = true;
                synchronized (results) {
                    results.append("input tap ignored, init stage=")
                           .append(Step7Sections.initStage()).append("\n");
                }
                resultsVersion++;
                flushResults();
            }
            return;
        }
        // Map view points to VIRTUAL landscape pixels. Actual
        // landscape drawable: straight scale. Portrait drawable
        // fallback: inverse of the GL display rotation.
        CGRect b = glView.getBounds();
        double bw = b.getWidth() > 0 ? b.getWidth() : pointX;
        double bh = b.getHeight() > 0 ? b.getHeight() : pointY;
        double dw = virtualW > 0 ? virtualW
                : bw * UIScreen.getMainScreen().getScale();
        double dh = virtualH > 0 ? virtualH
                : bh * UIScreen.getMainScreen().getScale();
        double x, y;
        if (displayRotation == 90) {
            x = (1.0 - pointY / bh) * dw;
            y = (pointX / bw) * dh;
        } else if (displayRotation == -90) {
            x = (pointY / bh) * dw;
            y = (1.0 - pointX / bw) * dh;
        } else {
            x = pointX / bw * dw;
            y = pointY / bh * dh;
        }
        if (action == -1) GLFW.injectCursorPos(x, y);
        else GLFW.injectMouseButton(0, action, x, y);
    }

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
        int rawW = (int) glView.getDrawableWidth();
        int rawH = (int) glView.getDrawableHeight();
        // Round 30: physical size from the actual GL framebuffer
        // attachment, never bounds/drawable guesses. Round 29
        // trusted bounds*scale (landscape 1792x828) while the
        // attachment was portrait: viewport clipped to the left
        // 828px strip, rotated, COPY LOGS placed offscreen right.
        // Attachment portrait = rotated fallback (round 28 path);
        // attachment landscape = direct.
        int[] attach = null;
        try { attach = GL30.queryDefaultAttachmentSize(); }
        catch (Throwable ignored) {}
        int w = attach != null ? attach[0] : rawW;
        int h = attach != null ? attach[1] : rawH;
        if (w <= 0 || h <= 0) {
            overlay.setText("BakeCraft LWJGL-shim GLES no JIT\ndrawable size 0 (" + w + "x" + h + ") glReady=" + glReady
                    + (error != null ? "\nERROR: " + error : "") + "\n");
            return;
        }
        int vw = Math.max(w, h), vh = Math.min(w, h);
        int rot = w >= h ? 0 : fallbackRotation();
        boolean drawableChanged = w != lastDrawableW || h != lastDrawableH
                || vw != virtualW || vh != virtualH
                || rot != displayRotation;
        if (drawableChanged) {
            lastDrawableW = w; lastDrawableH = h;
            virtualW = vw; virtualH = vh; displayRotation = rot;
            GL11.setDisplayTransform(rot, w, h, vw, vh);
            CGRect vb = glView.getBounds();
            CGRect wb = window != null ? window.getBounds() : vb;
            CGRect sb = UIScreen.getMainScreen().getBounds();
            synchronized (results) {
                results.append("dims attach=").append(w).append("x").append(h)
                       .append(" attachFbo=").append(attach != null ? attach[2] : -1)
                       .append(" attachType=0x").append(Integer.toHexString(
                               attach != null ? attach[3] : 0))
                       .append(" attachName=").append(attach != null ? attach[4] : -1)
                       .append(" glViewport=").append(attach != null ? attach[5] : -1)
                       .append("x").append(attach != null ? attach[6] : -1)
                       .append(" drawableRaw=").append(rawW).append("x").append(rawH)
                       .append(" virtual=").append(vw).append("x").append(vh)
                       .append(" rot=").append(rot)
                       .append(" viewBounds=").append((int) vb.getWidth())
                       .append("x").append((int) vb.getHeight())
                       .append(" windowBounds=").append((int) wb.getWidth())
                       .append("x").append((int) wb.getHeight())
                       .append(" screenBounds=").append((int) sb.getWidth())
                       .append("x").append((int) sb.getHeight())
                       .append(" scale=").append(UIScreen.getMainScreen().getScale())
                       .append(" ").append(orientationState())
                       .append("\n");
            }
            resultsVersion++;
            flushResults(); // dims on disk even if button unreachable
            layoutOverlay();
            // Round 26: do NOT force glView frame here. Round 25
            // setFrame inside draw fought rotation, drawable
            // oscillated, screen black, overlay/COPY LOGS gone.
        }
        // Keep asking UIKit to rotate for real while portrait;
        // if it ever lands, rot drops to 0 and direct path runs.
        if (rot != 0 && drawCount % 90 == 0 && orientationRequests < 12)
            forceLandscape("drawable-portrait");
        GLFW.attach(vw, vh);
        if (drawableChanged && titleDone) {
            String sync = Step7Sections.syncWindowSize(vw, vh);
            synchronized (results) {
                results.append("dims window sync ").append(sync).append("\n");
            }
            resultsVersion++;
        }
        GL30.captureDefaultFramebuffer();
        // Round 26: init immediately when sections done, exactly
        // like round 24 working startup. No landscape gate: round
        // 25 gate + frame forcing black-screened the XR with no
        // overlay. If Window starts portrait, syncWindowSize on
        // the later landscape drawable change re-syncs fb/gui.
        if (sectionsDone && !titleDone) {
            titleDone = true;
            try {
                TitleSections.runAll(new VanillaSections.Progress() {
                    public void line(String s) {
                        synchronized (results) { results.append(s); }
                        resultsVersion++;
                        flushResults();
                    }
                });
                Step7Sections.runAll(new VanillaSections.Progress() {
                    public void line(String s) {
                        synchronized (results) { results.append(s); }
                        resultsVersion++;
                        flushResults();
                    }
                });
                synchronized (results) { results.append("title sections done - tap the button\n"); }
            } catch (Throwable t) {
                synchronized (results) {
                    results.append("FAIL title runner\n").append(VanillaSections.trace(t));
                }
            }
            resultsVersion++;
            updateOverlay();
        }

        // Round 10: async light-reload init pumped per frame;
        // never blocks render/main thread (round 9 hard freeze).
        if (titleDone && !Step7Sections.initSettled()) {
            try { Step7Sections.pumpInit(); } catch (Throwable th) {
                renderStageFailed("pump-init", th);
            }
            resultsVersion++;
        }
        // Minecraft-shaped frame: poll, clear, draw, swap
        GLFW.glfwPollEvents();
        pollKeyboard();
        stage = "clear";
        GL11.glViewportPhysical(0, 0, w, h);
        GL11.glClearColor(0f, 0f, 0f, 1f); // launch straight into game: black until title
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
        if (titleDone) {
            // Title path replaces the chunk: vanilla GuiComponent layout.
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0); // -> GLKView default
            GL11.glClearColor(0.1f, 0.1f, 0.1f, 1f);
            GL11.glClear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
            // Direct state reset, bypassing GlStateManager's cache:
            // the chunk path above enables depth+cull directly, so
            // vanilla's cached disableDepthTest() can no-op while the
            // real GL state is still on. Same for scissor/color mask.
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
            GL11.glColorMask(true, true, true, true);
            int guiScale = Math.max(1, Math.min(virtualW / 320, virtualH / 240));
            if (guiScale < 1) guiScale = 1;
            // Each stage isolated: one throwing stage must not kill
            // the frame or leave the Tesselator builder building for
            // the next stage/frame (round 5: font NPE poisoned every
            // following draw). First failure per stage is traced
            // into the copyable log.
            boolean realScreen = false;
            if (!realScreenFailed && Step7Sections.minecraftReady()) {
                // Real client screen (TitleScreen -> SelectWorld
                // on Singleplayer tap). Touches already route
                // through MouseHandler via GLFW.inject*.
                try {
                    realScreen = Step7Sections.renderScreen(t);
                } catch (Throwable th) {
                    realScreenFailed = true;
                    renderStageFailed("screen", th);
                }
            }
            if (!realScreen) {
                try {
                    Step7Sections.renderPanorama(virtualW / guiScale, virtualH / guiScale, t);
                } catch (Throwable th) { renderStageFailed("panorama", th); }
                // Panorama wrote depth; GUI/title/text start from a
                // clean depth buffer like vanilla's GUI pass.
                GL11.glDisable(GL11.GL_DEPTH_TEST);
                GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);
                try {
                    TitleSections.renderTitle(virtualW / guiScale, virtualH / guiScale);
                } catch (Throwable th) { renderStageFailed("title", th); }
                try {
                    Step7Sections.renderText(virtualW / guiScale, virtualH / guiScale, t);
                } catch (Throwable th) { renderStageFailed("text", th); }
            }
            if (!titleDiagLogged) {
                titleDiagLogged = true;
                synchronized (results) {
                    results.append("title first-frame ").append(GL11.ffDiag())
                           .append(" defaultFbo=").append(GL30.defaultFramebuffer())
                           .append(" glErr=0x").append(Integer.toHexString(GL11.glGetError()))
                           .append("\n");
                }
                resultsVersion++;
            }
        } else {
            // Round 27: no floating-chunk test harness. Black
            // until the real title screen is ready.
        }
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

    private void layoutOverlay() {
        // Round 30: COPY LOGS always onscreen. It lives on the
        // window (not glView, whose bounds lied landscape while
        // only a portrait strip was visible round 29, placing
        // the button offscreen right). Visible area = window
        // bounds intersected with screen bounds, whichever is
        // smaller per axis; frame clamped fully inside it.
        if (copyButton == null || window == null) return;
        CGRect wb = window.getBounds();
        CGRect sb = UIScreen.getMainScreen().getBounds();
        double visW = Math.min(wb.getWidth(), sb.getWidth());
        double visH = Math.min(wb.getHeight(), sb.getHeight());
        if (visW <= 0) visW = wb.getWidth();
        if (visH <= 0) visH = wb.getHeight();
        if (visW <= 0 || visH <= 0) return;
        double bw2 = Math.min(104, visW - 16);
        double bh2 = 34;
        copyButton.setTransform(CGAffineTransform.Identity());
        copyButton.setFrame(new CGRect(
                new CGPoint(Math.max(8, visW - bw2 - 8),
                        Math.max(8, visH - bh2 - 8)),
                new CGSize(bw2, bh2)));
        copyButton.setHidden(false);
        copyButton.setAlpha(1.0);
        // Round 78: round 77 launch crash. copyButton is added
        // to window in didFinishLaunching BEFORE layoutOverlay,
        // so superview==window, kbField was never created, and
        // kbField.setAlpha NPE'd on launch. Create/configure
        // the keyboard field exactly once, guarded on itself.
        if (kbField == null) {
            kbField = new UITextField(new CGRect(
                new CGPoint(0, -40), new CGSize(10, 10)));
        kbField.setAlpha(0.01);
        kbField.setAutocorrectionType(
                UITextAutocorrectionType.No);
        kbField.setAutocapitalizationType(
                UITextAutocapitalizationType.None);
        kbField.setKeyboardType(UIKeyboardType.ASCIICapable);
        kbField.setDelegate(new UITextFieldDelegateAdapter() {
            @Override
            public boolean shouldChangeCharacters(
                    UITextField field, NSRange range,
                    String replacement) {
                if (replacement == null
                        || replacement.length() == 0) {
                    GLFW.injectKey(GLFW.GLFW_KEY_BACKSPACE,
                            GLFW.GLFW_PRESS);
                    GLFW.injectKey(GLFW.GLFW_KEY_BACKSPACE,
                            GLFW.GLFW_RELEASE);
                } else {
                    for (int i = 0; i < replacement.length();) {
                        int cp = replacement.codePointAt(i);
                        if (cp == '\n') {
                            GLFW.injectKey(GLFW.GLFW_KEY_ENTER,
                                    GLFW.GLFW_PRESS);
                            GLFW.injectKey(GLFW.GLFW_KEY_ENTER,
                                    GLFW.GLFW_RELEASE);
                        } else {
                            GLFW.injectChar(cp);
                        }
                        i += Character.charCount(cp);
                    }
                }
                return false;
            }
            @Override
            public boolean shouldReturn(UITextField field) {
                GLFW.injectKey(GLFW.GLFW_KEY_ENTER,
                        GLFW.GLFW_PRESS);
                GLFW.injectKey(GLFW.GLFW_KEY_ENTER,
                        GLFW.GLFW_RELEASE);
                return false;
            }
        });
            synchronized (results) {
                results.append("round78 launch kbField created\n");
            }
            resultsVersion++;
        }
        if (copyButton.getSuperview() != window)
            window.addSubview(copyButton);
        window.bringSubviewToFront(copyButton);
    }

    private void renderStageFailed(String stageName, Throwable th) {
        error = stageName + ": " + th;
        // A stage that died mid-batch leaves the shared Tesselator
        // builder in building state; discard it so the next stage
        // can begin cleanly instead of throwing Already building.
        try {
            com.mojang.blaze3d.vertex.BufferBuilder builder =
                    com.mojang.blaze3d.vertex.Tesselator.getInstance()
                            .getBuilder();
            if (builder.building()) builder.discard();
        } catch (Throwable ignored) {}
        // Reset state a half-finished RenderType setup may have left.
        try {
            GL13.glActiveTexture(GL11.GL_TEXTURE0);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_BLEND);
            GL11.glDepthMask(true);
            GL11.glColorMask(true, true, true, true);
        } catch (Throwable ignored) {}
        if (failedStages.add(stageName)) {
            synchronized (results) {
                results.append("FAIL render-").append(stageName).append("\n")
                       .append(VanillaSections.trace(th));
            }
            resultsVersion++;
        }
    }

    private void updateOverlay() {
        String text = "BakeCraft LWJGL-shim GLES no JIT\n"
                + String.format("FPS %.0f  chunk 16x16  blocks %d  tris %d\n", fps, blockCount, vertexCount / 3)
                + "init=" + Step7Sections.initStage() + "\n"
                + "ticks=" + tickCount + " draws=" + drawCount + " stage=" + stage
                + " ctx=" + contextCurrent + "\n"
                + "glErr init=0x" + Integer.toHexString(errInit)
                + " clear=0x" + Integer.toHexString(errClear)
                + " draw=0x" + Integer.toHexString(errDraw)
                + " prog=" + program + " aPos=" + aPos + " uMvp=" + uMvp + "\n"
                + glInfo + "\n"
                + (error != null ? "ERROR: " + error + "\n"
                        : titleDone ? "TITLE PATH - tap Singleplayer, screen="
                                + Step7Sections.screenName()
                                + " taps=" + TitleSections.tapCount() + "\n"
                        : "drag to orbit\n");
        overlay.setText(text);
        // Keep small COPY LOGS visible/front-most after rotation.
        layoutOverlay();
        if (resultsView != null && resultsVersion != shownVersion) {
            shownVersion = resultsVersion;
            String snapshot;
            synchronized (results) { snapshot = results.toString(); }
            resultsView.setText(snapshot);
            writeResult(snapshot);
        }
    }

    // Round 36: watchdog thread dumps (main-thread stall
    // evidence) live in Documents/watchdog.txt, appended by a
    // daemon thread even while UIKit main is frozen. COPY
    // LOGS appends the tail so the dump is retrievable on the
    // next launch without file browsing.
    private String watchdogTail() {
        try {
            File f = new File(new File(
                    System.getProperty("user.home"), "Documents"),
                    "watchdog.txt");
            if (!f.exists()) return "";
            byte[] all = java.nio.file.Files.readAllBytes(
                    f.toPath());
            int from = Math.max(0, all.length - 12000);
            return "\n--- watchdog.txt tail ---\n"
                    + new String(all, from, all.length - from,
                            "UTF-8");
        } catch (Exception e) {
            return "\nwatchdog tail failed: " + e + "\n";
        }
    }

    // Round 11: persistent crash log. Every progress line is
    // flushed to Documents/result.txt immediately, so an instant
    // native close during a screen transition still leaves the
    // last named stage on disk for the next launch / COPY LOGS.
    void flushResults() {
        String snapshot;
        synchronized (results) { snapshot = results.toString(); }
        writeResult(snapshot);
    }

    private void writeResult(String text) {
        try {
            File docs = new File(System.getProperty("user.home"), "Documents");
            docs.mkdirs();
            FileWriter w = new FileWriter(new File(docs, "result.txt"));
            w.write("BakeCraft\n" + text);
            w.close();
        } catch (Exception ignored) {}
    }

    @Override
    public boolean didFinishLaunching(UIApplication app, UIApplicationLaunchOptions opts) {
        instance = this;
        // LWJGL-shaped startup, exactly like Minecraft's MainWindow setup
        GLFW.glfwInit();
        GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MAJOR, 3);
        GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MINOR, 2);
        GLFW.glfwWindowHint(GLFW.GLFW_OPENGL_PROFILE, GLFW.GLFW_OPENGL_CORE_PROFILE);
        long windowHandle = GLFW.glfwCreateWindow(1280, 720, "BakeCraft", 0L, 0L);
        GLFW.glfwMakeContextCurrent(windowHandle);
        GLFW.glfwSwapInterval(1);

        CGRect screenBounds = UIScreen.getMainScreen().getBounds();
        double landW = Math.max(screenBounds.getWidth(), screenBounds.getHeight());
        double landH = Math.min(screenBounds.getWidth(), screenBounds.getHeight());
        CGRect bounds = new CGRect(new CGPoint(0, 0), new CGSize(landW, landH));
        window = new UIWindow(bounds);
        viewController = new ChunkViewController();
        viewController.owner = this;
        ChunkViewController vc = viewController;

        glContext = new EAGLContext(EAGLRenderingAPI.OpenGLES3);
        if (glContext == null) glContext = new EAGLContext(EAGLRenderingAPI.OpenGLES2);
        glView = new ChunkGLView(bounds, glContext);
        glView.owner = this;
        glView.setDrawableDepthFormat(GLKViewDrawableDepthFormat._24);
        glView.setContentScaleFactor(UIScreen.getMainScreen().getScale());
        glView.setMultipleTouchEnabled(true);
        // GLKViewController update delegate drives display() per frame.
        glView.setEnablesSetNeedsDisplay(false);
        glDelegate = new GLKViewDelegateAdapter() {
            @Override
            public void draw(GLKView view, CGRect rect) {
                drawCount++;
                if (!drawSeen) {
                    drawSeen = true;
                    overlay.setText("BakeCraft LWJGL-shim GLES no JIT\ndraw callback fired, drawable "
                            + (int) view.getDrawableWidth() + "x" + (int) view.getDrawableHeight() + "\n");
                }
                try { render(); } catch (Throwable t) {
                    error = stage + ": " + t;
                    if (failedStages.add("render")) {
                        synchronized (results) {
                            results.append("FAIL render stage=")
                                   .append(stage).append("\n")
                                   .append(VanillaSections.trace(t));
                        }
                        resultsVersion++;
                    }
                    writeResult("FAILED render stage=" + stage + ": " + t + "\n");
                    updateOverlay();
                }
            }
        };
        glView.setDelegate(glDelegate);
        vc.setView(glView);

        overlay = new UILabel(new CGRect(new CGPoint(8, 36), new CGSize(bounds.getWidth() - 16, 120)));
        overlay.setText("BakeCraft LWJGL-shim GLES no JIT\nstarting...");
        overlay.setTextColor(UIColor.white());
        overlay.setTextAlignment(NSTextAlignment.Left);
        overlay.setNumberOfLines(0);
        overlay.setFont(UIFont.getFont("Menlo-Bold", 12));
        overlay.setUserInteractionEnabled(false);
        // Round 27: overlay label kept for log header only, not shown.

        // Vanilla section results: scrollable, translucent, bottom
        // strip so the title logo/buttons (top ~40%) stay visible.
        // Round 2 put this over the top 45%, covering the logo and
        // buttons even if they had drawn.
        resultsView = new UITextView(new CGRect(
                new CGPoint(0, bounds.getHeight() * 0.68),
                new CGSize(bounds.getWidth(), bounds.getHeight() * 0.32 - 60)));
        resultsView.setText("BakeCraft: real vanilla 1.16.5 AOT\n"
                + "running sections (bootstrap can take a bit)...\n");
        resultsView.setTextColor(UIColor.green());
        resultsView.setBackgroundColor(new UIColor(0, 0, 0, 0.55));
        resultsView.setFont(UIFont.getFont("Menlo", 9));
        resultsView.setEditable(false);
        // Touches must reach the GL view: real screen buttons
        // (SelectWorld bottom row) sit under this log strip.
        // COPY LOGS is the way to read the full log.
        resultsView.setUserInteractionEnabled(false);
        // Round 27: results strip not shown; COPY LOGS carries the log.

        // COPY LOGS: screenshot-scrolling the overlay is painful
        // (Brandon, Step 6 first run). One tap puts the whole log -
        // overlay header + every section line + error - on the
        // pasteboard so it can be pasted straight into chat.
        copyButton = new UIButton(new CGRect(new CGPoint(bounds.getWidth() - 112,
                bounds.getHeight() - 42), new CGSize(104, 34)));
        copyButton.setTitle("COPY LOGS", UIControlState.Normal);
        copyButton.setTitleColor(UIColor.white(), UIControlState.Normal);
        copyButton.setBackgroundColor(new UIColor(0, 0, 0, 0.45));
        copyButton.getTitleLabel().setFont(UIFont.getFont("Menlo-Bold", 11));
        copyButton.addOnTouchUpInsideListener(new UIControl.OnTouchUpInsideListener() {
            public void onTouchUpInside(UIControl control, UIEvent event) {
                String snapshot;
                synchronized (results) { snapshot = results.toString(); }
                String log = "BakeCraft log\n"
                        + (overlay != null ? overlay.getText() : "")
                        + "\n" + snapshot
                        + (error != null ? "\nERROR: " + error + "\n" : "")
                        + watchdogTail();
                UIPasteboard.getGeneralPasteboard().setString(log);
                writeResult(log);
                copyButton.setTitle("COPIED!", UIControlState.Normal);
            }
        });
        window.addSubview(copyButton);
        layoutOverlay();

        // Bootstrap on a background thread: the GL chunk keeps orbiting
        // and each finished section appears as it lands. The update
        // delegate polls resultsVersion on the main thread.
        Thread worker = new Thread(new Runnable() {
            public void run() {
                synchronized (results) {
                    results.append("BakeCraft: real vanilla 1.16.5 classes, AOT\n")
                           .append("bootstrap + registries, then title path on render thread\n");
                }
                resultsVersion++;
                try {
                    VanillaSections.runAll(new VanillaSections.Progress() {
                        public void line(String s) {
                            synchronized (results) { results.append(s); }
                            resultsVersion++;
                            flushResults();
                        }
                    });
                } catch (Throwable t) {
                    synchronized (results) {
                        results.append("FAIL sections runner\n")
                               .append(VanillaSections.trace(t));
                    }
                    resultsVersion++;
                }
                synchronized (results) { results.append("sections done\n"); }
                sectionsDone = true;
                resultsVersion++;
            }
        }, "bakecraft-step7-vanilla");
        worker.setDaemon(true);
        worker.start();

        window.setRootViewController(vc);
        window.makeKeyAndVisible();
        forceLandscape("launch");

        updateDelegate = new GLKViewControllerDelegateAdapter() {
            @Override
            public void update(GLKViewController controller) {
                tickCount++;
                if (!tickSeen) {
                    tickSeen = true;
                    overlay.setText("BakeCraft LWJGL-shim GLES no JIT\n"
                            + "GLKViewController update ticking, presenting...\n");
                }
                glView.display();
            }
        };
        vc.setDelegate(updateDelegate);
        vc.setPreferredFramesPerSecond(60);
        vc.setPaused(false);
        overlay.setText("BakeCraft LWJGL-shim GLES no JIT\nstarting... GLKViewController 60fps\n");
        glView.display();
        return true;
    }

    public static void main(String[] args) {
        NSAutoreleasePool pool = new NSAutoreleasePool();
        UIApplication.main(args, null, Main.class);
        pool.close();
    }
}
