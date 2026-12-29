# Bake-in mods: give mod before launch, server AOT-compiles game+mod into IPA

Date: 2026-12-28. Brandon's idea: before launching, user hands over the
mod; server compiles it AOT together with the game; phone just runs the
finished native IPA. No JIT needed because nothing is compiled on phone.

## Verdict

The idea is correct, and it is the only shape that makes mods + no-JIT
compatible at all. AOT is closed-world: everything that will ever run
must be known at build time. Moving mod selection to build time (server)
instead of launch time (phone) satisfies that. This does not remove the
earlier walls (game itself AOT-compilable, Java version, LWJGL/GL native
stack — see FEASIBILITY.md). It removes the *additional* wall that mods
were unknown code. Order of difficulty: vanilla AOT first, bake-in mods
second. If vanilla never compiles, bake-in never matters.

## Pipeline (as designed, mock proven)

1. Intake: user uploads mod jar(s) + picks Minecraft version.
   Server never trusts the jar: scan in sandbox, no execution.
2. Compatibility scan (proven in mock): loader manifest
   (fabric.mod.json / mods.toml), class inventory, bytecode markers:
   mixins, reflection, defineClass, scripting, JNI natives, Unsafe.
   Verdict per mod: BAKEABLE / BAKEABLE_WITH_TRANSFORMS / BLOCKED.
3. Offline transforms on server (real JVM there, JIT fine):
   - Apply mixins / access transformers to game bytecode BEFORE AOT.
     Mixin is a bytecode transform; nothing requires it to happen on
     the phone. This is the key unlock: mixin mods are not fatal.
   - Generate reflection/JNI/resource reachability metadata by scanning
     (Graal) or class registration lists (MobiVM).
   - Patch loader (Fabric/Forge) to a static registry: no runtime
     discovery, mod list is compiled in.
4. AOT compile: game + transformed classes + mod classes -> native
   arm64 objects, link with static native stack (GL translation,
   input, audio), package unsigned IPA for LiveContainer.
5. Deliver IPA + report (mods baked, versions, checksum). Changing
   mods = new bake = new IPA. Worlds/saves live in app Documents and
   carry over only if same mod set; removing a content mod can break
   a world that used its blocks, same as desktop.

## Turnaround: toolchain choice decides everything

- MobiVM/RoboVM style (per-class LLVM objects): base game compiled
  ONCE and cached. Per bake, only mod classes + mixin-touched game
  classes recompile, then relink. Minutes. This is the only toolchain
  shape where "give mod, get IPA" feels like a product.
  Cost: Java 8 ceiling -> Minecraft 1.16.5 or older, old mods only.
- GraalVM native-image (whole-image): no incremental reuse. Every
  mod change = full rebuild of game+mods, long and RAM-hungry, needs
  macOS builder. Tens of minutes per bake if it works at all.
  Benefit: modern Java / modern Minecraft in theory.
- Server cost: macOS runners (GitHub) queue + build time; a personal
  bake service for one user is fine, public service is not free.

## Which mods bake, which don't

- Content mods (blocks/items/biomes/recipes): best case. Bakeable.
- Mixin mods: bakeable if transforms apply cleanly offline and the
  transformed code stays closed-world.
- Reflection-heavy mods: bakeable with generated metadata; misses
  crash at runtime, so metadata generation quality is the risk.
- Scripting / runtime-codegen mods (defineClass, JS coremods,
  KubeJS-style runtime scripts): BLOCKED. Code that does not exist
  at bake time cannot be baked. (Mock scanner flags these.)
- Native mods (Sodium/Iris-style rendering, JNI libs): need iOS arm64
  native rebuilds + GL-on-Metal compatibility. Hardest category;
  shader packs are runtime-compiled GLSL, another wall entirely.
- Modpacks: bakeable as one unit, but every conflict is a failed
  bake, and rebuild time scales with pack size.
- Multiplayer: baked client can join a server running the same mod
  set/versions (protocol unchanged). It cannot adapt to a server's
  mod list on the fly; mismatch = new bake.

## Legal / distribution limit

An IPA containing Minecraft code + mod code cannot be publicly
distributed. Personal bake for a user who owns the game, delivered
privately to that user, is the defensible shape; a public
"upload mod, download Minecraft IPA" service is a distribution
problem regardless of the tech. Mod licences vary too.

## What the mock proved (2026-12-28)

`bake/pipeline.py` + `bake/main_bake.c`:
- Intake + scan of 3 sample jars: rubytools BAKEABLE, skyislands
  (mixin+reflection) BAKEABLE_WITH_TRANSFORMS, scriptcraft
  (scripting+defineClass) BLOCKED with reasons.
- Baked registry generated, compiled into native arm64 IPA
  (Mach-O arm64 verified), unsigned for LiveContainer.
- Two combos built: rubytools+skyislands (5 entries, checksum
  04855909) and rubytools alone (3 entries, checksum a12683a2).
  Different mods in -> different native binary out. Host run of the
  same registry logic verifies contents.
- NOT proven: real mod bytecode AOT (no Java toolchain on this
  machine; declared content stands in for compiled classes), mixin
  offline application, loader patch, game itself.
- Phone run proven 2026-12-28: BakeProof (rubytools+skyislands) ran
  on Brandon's iPhone XR in LiveContainer, no JIT: 5 entries,
  checksum 04855909, chunk meshing x2000 in 0.105s
  (18,976 chunks/sec).

## Honest next step if pursued

Stage 0 unchanged: AOT-compile a trivial Java program with chosen
toolchain (MobiVM for 1.16.5) on a macOS runner, run in LiveContainer.
Then vanilla 1.16.5 libraries, then title screen. Bake pipeline sits
on top of that; building the pipeline first (as mocked) is cheap,
but it has nothing real to bake until vanilla compiles.
