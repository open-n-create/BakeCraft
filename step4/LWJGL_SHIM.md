# Step 4 — LWJGL / native graphics proof (iOS, no JIT)

## What this proves (once it runs on the XR)

Java code written against the LWJGL 3.2.2 API shape
(`org.lwjgl.glfw.GLFW`, `org.lwjgl.opengl.GL11/GL15/GL20`) AOT-compiled by
MobiVM/RoboVM to a native arm64 binary, rendering a real GPU scene on iOS:
a meshed 16x16 chunk (heightmap, exposed faces only, per-face shading,
procedural noise texture, depth test, backface culling), auto-orbit +
drag-to-orbit, FPS overlay, GL renderer/version read back from the device.

Underneath the shim: `GLKView` + `EAGLContext` (OpenGL ES 3, ES 2 fallback)
from robovm-cocoatouch, `CADisplayLink` pacing, and RoboVM `@Bridge` calls
directly into `OpenGLES.framework` C functions. There is no JNI, no `.dylib`
loading, no JVM and no JIT anywhere in the path. That is the whole point:
desktop LWJGL natives (`.dll/.so/.dylib` loaded by JNI) can never load in a
no-JIT iOS app, so the LWJGL *Java API* has to be re-implemented over iOS
graphics, with the game calling the same names.

## Shimmed (real, backed by GLES)

GLFW: `glfwInit`, `glfwTerminate`, `glfwWindowHint`, `glfwCreateWindow`
(fake handle; real surface is the GLKView), `glfwMakeContextCurrent`,
`glfwSwapInterval`, `glfwWindowShouldClose`, `glfwSetWindowShouldClose`,
`glfwPollEvents`, `glfwSwapBuffers` (marker; GLKView presents after the
draw callback), `glfwDestroyWindow`, `glfwGetTime`, framebuffer size.

GL11: `glClearColor`, `glClear`, `glViewport`, `glEnable`, `glDisable`,
`glCullFace`, `glDrawArrays`, `glDrawElements`, `glGetError`, `glFinish`,
`glFlush`, `glGenTextures`, `glBindTexture`, `glActiveTexture`,
`glTexParameteri`, `glTexImage2D` (byte[]), `glDeleteTextures`, `glGetString`.

GL15: `glGenBuffers`, `glBindBuffer`, `glBufferData` (float[] / int[] /
size-only), `glBufferSubData` (float[]), `glDeleteBuffers`.

GL20: `glCreateShader`, `glShaderSource`, `glCompileShader`,
`glGetShaderi`, `glGetShaderInfoLog`, `glCreateProgram`, `glAttachShader`,
`glLinkProgram`, `glGetProgrami`, `glGetProgramInfoLog`, `glUseProgram`,
`glDeleteShader`, `glGetAttribLocation`, `glGetUniformLocation`,
`glEnableVertexAttribArray`, `glDisableVertexAttribArray`,
`glVertexAttribPointer`, `glUniformMatrix4fv`, `glUniform1i/1f/3f/4f`.

Signature differences from real LWJGL (deliberate, documented): buffer and
texture uploads take `float[]`/`int[]`/`byte[]` instead of NIO buffers;
`glVertexAttribPointer`/`glDrawElements` offsets are `long` instead of
buffer/pointer overloads; single-object `glGen*` returns `int`. Minecraft's
Blaze3D layer would need a thin adapter (or these overloads added) — the
GL call sequence itself is unchanged.

## Missing (not stubbed — absent, so use fails at compile time)

- Everything else in GL11–GL45: framebuffers (GL30 `glGenFramebuffers`,
  renderbuffers — Minecraft uses FBOs heavily), VAOs (GL30), instancing,
  `glMapBuffer`, pixel readback (`glReadPixels`), mipmaps
  (`glGenerateMipmap` is GLES3-available, just not wrapped yet), blend
  funcs, stencil, `glTexSubImage2D`, compressed textures, queries,
  transform feedback, compute (does not exist in GLES3 at all).
- GLFW input/windowing: key/mouse callbacks, cursor, clipboard, monitors,
  fullscreen, icons. iOS equivalent is UITouch + on-screen controls.
- OpenAL (sound), STB (image loading / font), Jemalloc, TinyFD, Nuklear —
  the other LWJGL 3.2.2 native modules Minecraft 1.16.5 ships. Each needs
  its own iOS backing (OpenAL.framework exists on iOS; STB image decode
  can be pure Java or ImageIO).
- `org.lwjgl.system.*` (MemoryUtil, Pointer, JNI machinery): meaningless
  under AOT; any game/mod code touching it needs rewriting, not shimming.

## The real gap: OpenGL 3.2 core vs iOS

Minecraft 1.16.5 requests an OpenGL 3.2 core context and its shaders are
GLSL 150 (`#version 150`, `in`/`out`, `texture()`), using VAOs, FBOs and
uniform buffers in places. iOS has never shipped desktop OpenGL:

- OpenGL ES 3.0 (XR supports it) is the closest match: GLSL ES 3.00 is
  similar but not identical — shaders need mechanical translation
  (`#version 300 es`, precision qualifiers, `texture2D`->`texture` is
  already ES3 style, attribute/varying names, no `gl_FragColor`).
  This proof deliberately uses ES 1.00-style shaders, which an ES3 context
  also accepts, to keep the proof simple; real MC shaders need the
  150 -> 300 es translation pass.
- VAOs exist in ES3 (`glGenVertexArrays`), FBOs exist, UBOs exist — most
  of Blaze3D's GL usage maps. Desktop-only bits (geometry shaders,
  tessellation, compute, `GL_ARB_*` extensions, double-precision,
  `glPolygonMode`, immediate mode leftovers) do not.
- Apple deprecated OpenGL ES in iOS 12 in favour of Metal. It still works
  on iOS 18 (this proof is the test), but it is frozen: no new features,
  and a future iOS could remove it. The long-term path is a Metal backend
  behind the same LWJGL-shaped API, or a GL-on-Metal translation layer
  (ANGLE's Metal backend is the known option; embedding ANGLE in a
  no-JIT AOT app is its own project).
- Performance: every shim call is a direct native call, so call overhead
  is comparable to JNI LWJGL. The risk is not the shim, it is ES3 driver
  quality on A12 and Minecraft's draw-call count.

## Path to real LWJGL coverage

1. Grow the shim by demand: compile Blaze3D-equivalent code against it and
   add each missing call with its GLES3 equivalent (FBO/VAO/mipmap/blend
   first). Absent-not-stubbed keeps the missing list honest.
2. Shader translation: GLSL 150 -> GLSL ES 3.00 pass at load time.
3. Input: GLFW key/mouse callbacks -> touch controls layer.
4. OpenAL shim over iOS OpenAL.framework; STB image over pure-Java PNG.
5. Decide GLES3-vs-Metal/ANGLE before investing in full Blaze3D coverage.

## Honest limits of this step

- One chunk, one shader, one texture, no FBO/VAO/lighting model beyond
  per-face shading. It proves the graphics *path*, not Minecraft rendering.
- CI build + Mach-O check prove it compiles/links; only the XR run proves
  GLKView/EAGL presentation, touch and FPS on device.
- Overlay text is a UIKit label (like Step 2), not GL text rendering.
