# BakeCraft Step 7: font text, panorama / resource manager, Minecraft init path

Step 6 proved the title layout on the XR (dirt, MINECRAFT logo,
edition, three buttons, taps) but with no text at all: no resource
manager, no Font. Step 7 builds the real vanilla stack under the
title screen, same isolated-section pattern, then draws button
labels, splash and version strings with the real Font over a real
panorama.

## What was built

- **Resource manager**: `SimpleReloadableResourceManager` +
  `VanillaPackResources` (subclassed only to answer the font/*.json
  listing directly — the stock walk opens a zip FileSystem over the
  jar URL, which RoboVM does not have). Assets baked into the fat jar
  at build time, never committed: font definitions + atlases
  (`assets/minecraft/font/**`, `textures/font/**` now extracted),
  lang, splashes, title art, widgets.
- **Real panorama**: the jar's panorama faces are placeholders. The
  build now downloads the 1.16 asset index (SHA-1 pinned
  `f3c4aa96...`) and the six real `panorama_0..5.png` faces from
  Mojang's resource CDN, each verified against its index hash, and
  merges them into the fat jar. Faces load through the real
  `TextureManager`; `renderPanorama` draws the rotating cube through
  vanilla Tesselator/BufferBuilder into the FF GLES emulation
  (new `glFrustum` in the GL11 shim). `CubeMap.render` itself needs a
  `Minecraft` instance for the window, so cube geometry is ours;
  textures and vertex path are vanilla. Dirt stays as fallback.
- **Font**: `FontManager` reload listener registered on the resource
  manager and reloaded (direct executors, so preparation/apply run
  inline on the render thread), reading `font/default.json` and
  loading the bitmap glyph providers; `createFont()` -> `Font`.
  Section checks `lineHeight` and `width()` of the button labels.
  `renderText` draws Singleplayer/Multiplayer/Options centred on the
  Step 6 buttons, the yellow rotated splash from splashes.txt, and
  the version/copyright strings, all `Font.drawShadow`.
- **Minecraft init path**: `GameConfig`/`User`/`FolderData`
  construction section, then a guarded `new Minecraft(config)` probe
  on a daemon thread with a 25 s timeout. Wherever the real
  constructor stops (sound/OpenAL surface, reload futures, options,
  ...) is named with a trace in the copyable log instead of hanging
  the frame loop; if it is still running, its stack is printed.

## Honest limits

- Desktop pre-flight + CI green prove the sections run on the JVM
  against the transformed fat jar and AOT-compile/link. The XR run
  is the proof for font glyph upload, panorama texture upload and
  the init probe on device.
- Unicode glyph pages are asset-index files not baked in; the
  unicode provider is expected to degrade, ASCII is the proof.
- The init probe is a probe: a constructed `Minecraft` would still
  need its run loop, sound engine (OpenAL shim), options/saves and
  world join. Auth/TLS still placeholder.

## Round 5: XR Step 7 failures

First XR run: title layout still rendered (dirt/logo/buttons, taps
counting) but no text/panorama. Four named failures, all fixed:

- **jar FileSystem** (`step7-resources`): `VanillaPackResources
  .<clinit>` opens `FileSystems.newFileSystem(jar:file:.../
  bakecraft-shimmed.jar!/assets/.mcassetsroot)`; our nio.file shim
  threw UnsupportedOperationException (desktop zipfs hid it in
  pre-flight). Implemented a real read-only jar FileSystem
  (`JarFileSystem`/`JarPath`, ZipFile-backed, directories derived
  from entry prefixes since the fat jar has no directory entries)
  and taught `Files` to dispatch jar paths (exists/walk/list/
  newDirectoryStream/newInputStream/readAttributes/size/time/
  byte channel; writes fail read-only). `Paths.get(jar:...)` and
  `newFileSystem(Path, loader)` (zip packs) open the same view,
  cached per jar.
- **SimpleTexture NPE** (`step7-textures`): cascade - resources
  section died in BakePack construction, so `resources` was null
  and `SimpleTexture.load(null)` NPE'd. Fixed by jarfs above;
  textures/font sections now also fail with a named
  "resources failed earlier" message instead of a bare NPE.
- **Boolean.hashCode** (`step7-font`): Java 8 wrapper
  `hashCode(primitive)` statics are absent from RoboVM's runtime
  (BooleanStateShard during FontManager reload -> RenderType
  .create). All eight wrappers rewritten to exact-value helpers
  in `bakecraft.shim.Java8`, same pattern as sum/max/min.
- **okhttp HttpHandler** (`step7-minecraft-init`): libcore
  `URL.setupStreamHandler` loads `com.android.okhttp.HttpHandler`
  by name; absent/tree-shaken, so `new URL(...)` in `Snooper.<init>`
  threw AssertionError(ClassNotFound) and stopped
  `Minecraft.<init>`. Provided `HttpHandler`/`HttpsHandler` under
  that exact name, force-linked in robovm.xml. HTTP is a real
  socket HTTP/1.1 client; HTTPS construction succeeds but
  connecting fails loudly until SecureTransport TLS is wired
  (placeholder TLS cannot open sockets).

Expected on XR: resources/textures/font sections green, panorama
behind logo, button labels + splash + version text, and
Minecraft.<init> proceeding past Snooper to wherever it stops
next (named in the log). Desktop+CI still do not prove the XR
run; jarfs/okhttp paths only execute on device.
