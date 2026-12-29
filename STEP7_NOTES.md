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
