# BakeCraft Step 6: title-screen path (Blaze3D / LWJGL surface / assets / input)

Step 5 proved Mojang bootstrap/registries AOT on the XR. Step 6 builds
the surface the title screen stands on, with real vanilla code in
isolated sections (same pattern as Step 5), then draws the title
layout every frame through vanilla `GuiComponent`.

**This is the title path, not yet `Minecraft.<init>`.** No resource
manager, font renderer, sound, options or world join. Buttons are
hit-tested through the real input callbacks but launch nothing yet.

## What was built

- **LWJGL shim, real signatures** (237 refs audited from the Blaze3D /
  Window / InputConstants / TitleScreen class set): `GLFW` + all
  callback interfaces/holders, `GLFWVidMode`, `GLFWImage`,
  `MemoryStack`, `MemoryUtil`, `PointerBuffer`, `GL`/`GLCapabilities`,
  `GL11/13/14/15/20/30`, ARB/EXT framebuffer objects, debug-output
  stubs, `STBImage/Resize/Write`, `TinyFileDialogs`.
- **Memory model**: allocations are direct ByteBuffers; "addresses"
  are fake handles `(id << 32) | offset` in a registry, so the GL shim
  resolves a BufferBuilder vertex-pointer address back to the exact
  bytes vanilla wrote. `memGet/memPut/memCopy/memRealloc` (position
  preserving) operate through the registry.
- **Fixed-function emulation**: 1.16.5 Blaze3D is fixed-function
  (matrix stacks, client arrays, GL_QUADS, alpha test). GLES3 has
  none of it. `GL11` keeps the FF state in Java and at `glDrawArrays`
  expands client arrays into an interleaved VBO drawn with one
  internal GLES3 shader; QUADS become triangles. Lighting/fog/texgen
  are recorded no-ops. Direct attrib-array draws (Step 4 chunk) pass
  straight through.
- **Window**: real `com.mojang.blaze3d.platform.Window` construction
  over the GLFW shim (monitor, vidmode, callbacks,
  `GL.createCapabilities`, `GlStateManager._init_fbo`), GUI scale from
  the drawable size.
- **Input**: `InputConstants.setupMouseCallbacks/setupKeyboardCallbacks`
  registered; UIKit touches feed `GLFW.injectMouseButton/injectCursorPos`.
  A synthetic tap in the section proves the callback chain; on device
  tapping the button flips its widgets.png row and counts taps.
- **Assets**: title logo/edition/widgets/options-background/font atlas/
  splashes extracted at build time from the official jar (never
  committed), decoded by a pure-Java PNG decoder behind the
  `STBImage` shim, uploaded through `NativeImage`/`TextureUtil`.
  Panorama in the client jar is a placeholder; the real panorama
  lives in the asset index (later step).
- **BufferBuilder/Tesselator/BufferUploader** quad and a
  `RenderTarget` FBO section; real `TitleScreen` construction.
- **renderTitle()**: vanilla ortho projection + `PoseStack` +
  `GuiComponent.fill/blit` — tiled dirt background, MINECRAFT logo,
  edition strip, three 200x20 buttons from widgets.png.

## Desktop pre-flight (local, manual harness)

All title sections green on the JVM against the Step 5 transformed
fat jar: rendersystem, window (854x480, gui 427x240, scale 2), input
synthetic tap, assets (logo 256x256, ascii 128x128), bufferbuilder
quad, FBO status 0x8cd5, TitleScreen object, renderTitle draw calls.
Desktop GL is recorded no-op (`GlNative.available=false`); the XR run
is the proof for real GLES rendering, texture upload and touch.

Finds along the way: `GlStateManager.<clinit>` reflectively loads
`MemoryManage$DebugAllocator` (static `untrack`) and
`MemoryUtil$LazyInit.ALLOCATOR`; `ScreenManager` needs
`glfwGetMonitors`; `TextureUtil.readResource` returns position at
end-of-data, so the STB shim reads `[0, position)`.

## Next

Font rendering (ascii atlas + Font), resource manager over the asset
index (real panorama), options/saves directories, then
`Minecraft.<init>` itself and a world join. Auth/TLS still placeholder.

## Round 2 (XR first run, Dec 29)

Screenshot verdict: bootstrap green again, chunk FPS 0, title sections
failed. Three root causes, all fixed:

- **Shader compile**: chunk shader was GLSL ES 1.00
  (attribute/varying/texture2D/gl_FragColor) and
  `GL20.glShaderSource` prepended `#version 300 es`, which GLES3
  rejects ("Invalid storage qualifiers 'attribute'"). Chunk shader is
  now ES 3.00 and `GL20.translateShader` translates legacy spellings
  (attribute->in, varying->out/in, texture2D->texture,
  gl_FragColor->out var) instead of only re-heading.
- **MethodHandles.lookup**: `DebugMemoryUntracker.<clinit>` uses it;
  RoboVM's java.lang.invoke is empty stubs. Whole class patched to
  default returns in the remapper (untrack is a no-op in our LWJGL
  shim anyway), same pattern as log4j ContextDataFactory.
- **StandardOpenOption**: RoboVM has no java.nio.file at all.
  Implemented a real File-backed java.nio.file in-tree: Path/UnixPath,
  Paths, Files (read/write/copy/move/list/walk/walkFileTree/streams),
  options enums, FileSystem(s), attributes, DirectoryStream,
  Watch* interfaces (register/newWatchService throw - not yet).
  Zip file systems still throw; that is the resource-pack step.
- **COPY LOGS button** (Brandon's ask): bottom-right, copies overlay
  header + full section log + error to the pasteboard.
- Build now prints an audit of every java.lang.invoke / java.nio.file
  reference in the fat jar (`audit-ref` lines in the CI log) so the
  next missing piece is findable without screenshot archaeology.
