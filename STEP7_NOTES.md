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

## Round 6: glitchy panorama/logo, render NPE, yggdrasil key

Round 5 XR: resources/textures/font sections green, panorama faces
loaded (nether background visible), but title glitchy (black polygon
over panorama, striped logo right half, missing button, no text),
`ERROR: java.lang.NullPointerException` every frame, and
Minecraft.<init> stopped at `Missing/invalid yggdrasil public key!`.

- **Yggdrasil key**: the DER key is in the fat jar; the failure is
  `KeyFactory.getInstance("RSA")` - RoboVM security providers are
  registered by class name and tree-shaken, same trap as
  MessageDigest (Step 3) and TLS. New `bakecraft.shim
  .BakeRsaProvider`: pure-Java RSA KeyFactory (X.509 SPKI DER parse)
  plus SHA1/SHA256/MD5withRSA PKCS#1 v1.5 verify (BigInteger.modPow
  + Digests hashes), registered next to the TLS provider and
  force-linked. Signing refused (no private key on device).
  Verified locally against the real yggdrasil DER (4096-bit) and
  JDK-signed SHA1/SHA256/MD5 signatures. New `step7-rsa` section
  exercises exactly authlib's key load before the init probe.
- **Render NPE / no text**: RenderStateShard setup lambdas
  dereference `Minecraft.getInstance()` - TextureStateShard binds
  through `getTextureManager()`, Lightmap/Overlay through
  `gameRenderer`, OutputStateShard MAIN_TARGET through
  `getMainRenderTarget()`. Title rendering happens before
  Minecraft.<init> completes, so those fields are null:
  Font.drawShadow -> RenderType.text endBatch -> shard setup NPE,
  leaving the Tesselator BufferBuilder building and poisoning every
  following draw (the glitch cascade). RewriteVisitor now points
  those lambdas at `bakecraft.shim.RenderShards`: texture binds
  through Step7Sections' TextureManager (owns the font atlas),
  lightmap/overlay no-op (FF emulation ignores lightmap UVs),
  output targets (lambda$static$31..44) bind the GLKView default
  FBO. Main also isolates panorama/title/text stages, discards a
  poisoned builder, resets GL state, and traces the first failure
  per stage into the copyable log instead of a bare ERROR line.
- **Panorama black polygon**: cube drawn with depth+cull both off,
  so all six faces painted in draw order and the far face covered
  the near one. Panorama now depth-tests (LEQUAL, mask on) so the
  nearest face wins; Main clears depth before title/text.
- **Logo**: first blit was 256 wide; vanilla TitleScreen blits
  155 + 119 (the sheet splits the 274px logo). Fixed to 155.

Expected on XR: step7-rsa green, Minecraft.<init> past the session
service to wherever it stops next, panorama clean behind logo,
button labels + splash + version text visible, no ERROR line.
Desktop pre-flight exercises the same shard/RSA paths (provider
inserted at position 1, DesktopMain calls renderText), but the XR
run is still the proof.

## Round 7: text white bars (lightmap UV overwrite), File.toPath

Round 6 XR: panorama clean and rotating, but button/splash/version
text drew as solid white/yellow bars; first-frame diag showed
`uv0=240.0,240.0`. 240,240 is the full-bright lightmap coordinate:
vanilla POSITION_COLOR_TEX_LIGHTMAP setup sets texcoord array unit 0
= glyph UV floats, then unit 2 = lightmap shorts, and the FF shim had
one shared texcoord pointer, so the lightmap overwrote the UVs and
every glyph sampled a single white texel. Fix: per-unit texcoord
pointer state (8 units), `glClientActiveTexture` tracked separately
from the active texture unit (conflating them also made later unit-0
texture binds get ignored), FF draw reads unit 0, bound textures
tracked per unit. Desktop pre-flight now asserts the last renderText
draw's uv0 is normalized and exits 1 otherwise.

Minecraft.<init> then stopped at `File.toPath()` NoSuchMethodError
(SourceFile:496) - RoboVM's File has no NIO bridge. Call sites are
rewritten to `bakecraft.shim.Java8.toPath(File)` returning our
`java.nio.file.Paths.get(file.getPath())`, same pattern as the
wrapper hashCode / codePoints rewrites.

Expected on XR: Singleplayer/Multiplayer/Options labels, splash and
version text readable over the panorama, first-frame uv0 within
[0,1], Minecraft.<init> past File.toPath to wherever it stops next.

## Round 8: garbled glyphs (unpack pixel-store), real screen path

Round 7 XR: `Minecraft.<init>` CONSTRUCTED on device
(font/window/resources true, 447ms), panorama clean/rotating,
FPS 59-60, no FAIL - but button/splash/version text was faint
garbled pixels. UVs were normalized, so the atlas texture itself
was wrong: `NativeImage.upload` sets
`glPixelStorei(GL_UNPACK_ROW_LENGTH/SKIP_PIXELS/SKIP_ROWS)` and
passes a pointer to the base of the full atlas image for each
glyph sub-rectangle. The shim `glTexSubImage2D` copied only
`w*h*4` contiguous bytes, ignoring unpack state, so every glyph
upload read the wrong rows. Full-image uploads (logo, panorama,
widgets) looked perfect, matching the screenshot. Fix: track
unpack state in `glPixelStorei`; `glTexSubImage2D` copies from
the base pointer exactly the bytes GLES will read including
skips (`subImageSourceBytes`) and lets GLES3 honour
ROW_LENGTH/SKIP_* itself. Desktop pre-flight asserts the byte
count for a 256-row-length glyph upload.

Real screen/singleplayer: the constructed `Minecraft` is kept
alive (no `mc.stop()`), given the real `TitleScreen` via
`setScreen`, and Main renders `minecraft.screen` per frame
(ortho GUI pass, 20tps screen tick, mouse in GUI coords) with
the fake title layout as fallback if the real screen throws.
GameConfig display size now comes from the GLFW drawable, so
the client window/gui scale match the XR (414x896, scale 2).
UIKit touches already route through MouseHandler via
`GLFW.inject*`, so tapping Singleplayer should open the real
`SelectWorldScreen`; transitions log as `step7 screen -> ...`
in COPY LOGS, and the results log no longer intercepts touches
(bottom-row screen buttons sit under it). RenderType shard
texture binds switch to the client's TextureManager on first
real-screen render. Desktop pre-flight renders the real
TitleScreen and asserts a synthetic Singleplayer tap lands on
SelectWorldScreen.

Expected on XR: readable Singleplayer/Multiplayer/Options +
splash + version text on the real TitleScreen, tap Singleplayer
opens the real world-select screen (empty list, Create New
World). World creation/join, sound and auth remain unproven.

Round 12: listener list-field scoring (XR kept=[] removed=1 vs desktop kept=5 removed=14; field order differs under AOT). Run 53 desktop green, macOS build cancelled in queue; retrigger.

Round 19: proven cube+logo around real TitleScreen (run 71 mac capacity-cancelled, retrigger).

Polish list (Brandon Dec 31, 2026): panorama goes black after ~2s on title; version text bottom corner gains "(modded)" beside 1.16.5. Fix both in polish pass.
Polish: text boxes (world name etc) do not bring up iOS keyboard, cannot name/enter text. Wire EditBox focus to UIKit keyboard / GLFW char input.

Round 62 (Jan 1, 2027): round 61 XR saw dirt only, crashed, no
square/percentage. Logs: font preserved width=78, heavy done
113.7s, dispatch 128.8s, but TextureManager (excluded from
counted completion) reload completed 205s and its apply tasks
kept arriving after dispatch: queue=8 ProgressScreen
memUsedMB=1490, queue=6 LevelLoadingScreen 1532MB, level/player
null, DFU bootstrap still running. TextureManager apply resets
every byPath texture (PreloadedTexture re-decode/re-upload).
Fix: tag TextureManager apply tasks DeferredTextureApply; pump
defers them after dispatch until level+player non-null, then
drains budgeted per frame. Gated Item/Block unblocking kept.
GC after multi-second heavy apply (ModelManager apply 29s).
No second registerProvenTextures in yieldSleep. memUsedMB/
queue/deferredTex logged at dispatch and loading screens.
Font-preserve + mipmaps0 + renderDistance2 kept. XR-unproven.

Round 63 (Jan 1, 2027): round 62 XR square visible, percentage
invisible, crash ~4s later. Logs: heavy done 70.7s, dispatch
1127MB, deferred TextureManager count 240, font width=78,
LevelLoading mem 1368->1541MB, level/player null, DFU
Worker-Bootstrap still burning PointFreeRule/TypeRewriteRule.
Fixes: (1) build.gradle patches DataFixers.createFixerUpper()
to Step7Sections.identityDataFixer() - no DFU builder/
bootstrap tasks; same-version singleplayer needs no fixes,
older-version data passed unfixed + logged once.
(2) TextureManager applies deferred from heavy start (not
just post-dispatch; reset blanks FontTexture, load is no-op),
heavy-done ignores queue-only-deferred. (3) After heavy,
rebuildFontGlyphs closes FontSet textures, clears glyphs,
restitches digits/% offscreen, logs atlas ids before/after.
XR-unproven.

Round 64 (Jan 1, 2027): round 63 XR breakthrough - Create
straight to loading, fast, no crash, heavy done 12.49s,
dispatch 562MB, LevelLoading 682-948MB, no DFU tops,
chunk/light gen ran, percentage still missing (Brandon:
later problem). Then FAIL at 55.6s: NoClassDefFoundError
Could not initialize io.netty.channel.DefaultChannelId at
AbstractChannel.newId -> FailedChannel -> bind ->
ServerConnectionListener.startMemoryChannel ->
doLoadLevel:1891. FailedChannel is fallback, so first
LocalServerChannel already died in that clinit (MAC/
process-id/logger discovery on RoboVM). Fix: build.gradle
patches AbstractChannel.newId() to Step7Sections
.newChannelId() deterministic in-process ChannelId
(singleplayer memory channel), logs seq+mem; world-load
done line logs round64 handoff level/player/mem.
DFU/deferral/font/mipmaps0/render2/vanilla/COPY LOGS kept.
XR-unproven.

Round 65 (Jan 1, 2027): round 64 XR LevelLoadingScreen 100%
with percentage visible first time, sat at 100%, no terrain.
Logs: channel ids seq0-2, server ticking, Netty Local Client
idle takeTask, handoff level=false player=false 925MB rising
1198MB. Cause proven from bytecode: doLoadLevel sends
handshake+login right after async connectToLocalServer;
channel not open, Connection.send queues both; only
Connection.tick() flushQueue sends them, called by vanilla
Minecraft.tick() on pendingConnection. Our render loop never
called minecraft.tick()/connection.tick(), and pumpClientTasks
was gated off once worldLoadThreadStarted. Fix: tick
pendingConnection every frame after dispatch, pump client
tasks unconditionally (game packets reschedule onto Minecraft
executor), round65 join state log (listener/queue/sent/recv/
channel/level/player/screen, on change + 5s), guard screen
null after handleLogin setScreen(null). XR-unproven.

Round 66 (Jan 1, 2027): round 65 XR JOINED - loading closed,
dark gray screen, screen=none, watchdog level=ClientLevel
player=LocalPlayer ~997MB, server ticking. Gray = Main 0.1
clear, render loop only drew screens. Vanilla runTick
(bytecode): timer advance -> minecraft.tick() per 50ms ->
clear/bind mainRenderTarget -> gameRenderer.render(partial,
nanos, true) which draws renderLevel + Gui HUD + overlay +
screen. Fix: inWorld (level+player) -> tick accumulator
20tps cap 3/frame drop backlog (tick also ticks screen/gui/
gameMode/levelRenderer/entities/connection, no double screen
tick), gameRenderer.render straight to default FBO Main bound
(skip mainRenderTarget blit; renderLevel rebinds no targets),
guarded tick/render with FAIL round66 traces, round66 inworld
diag 5s (frames/ticks/fps/pos/chunks/mem/glErr), watchdog
beats while in-world. XR-unproven.
