# BakeCraft

Minecraft Java Edition on iOS with no JIT, by AOT-compiling the game
and its mods on a server before launch and delivering a native IPA.

The idea (Brandon's): AOT compilation is closed-world, meaning every
piece of code that will ever run has to be known at build time. Mods
normally break that because they are unknown code loaded at launch.
So move mod selection to build time: you hand over the mod jar(s)
before launching, the server applies mixin transforms offline,
AOT-compiles game + mods together, and the phone just runs the
finished native app. Nothing is compiled on the phone, so no JIT
entitlement, debugger, pairing file, or jailbreak is needed.

## Honest status

This is a research project, not a playable game. Read this part
before getting excited:

- **Proven:** the delivery mechanism and the bake pipeline shape.
  A native arm64 proof app with two sample mods baked in ran on an
  iPhone XR in LiveContainer with no JIT on 2026-12-28, meshing
  2,000 chunks in 0.105s (18,976 chunks/sec). Different mods in
  produced a different native binary out.
- **Not proven:** AOT-compiling real Minecraft or real mod bytecode.
  The proof pipeline scans mod jars, gives a bakeability verdict,
  and compiles the mod's declared content in as native data. That
  stands in for real per-class AOT objects; it is not the same thing.
- **The hard part is vanilla, not mods.** AOT-compiling Minecraft
  itself is a multi-month compiler/runtime project: Java version
  walls, closed-world/dynamic-loading fights, and the whole
  LWJGL/OpenGL native stack rebuilt for iOS. Bake-in mods is step
  two. If vanilla never compiles, the pipeline has nothing to bake.
- **Likely target if pursued:** Minecraft 1.16.5 or older via
  MobiVM/RoboVM-style bytecode AOT (Java 8 ceiling, per-class
  objects, so the base game caches once and each bake only
  recompiles mod classes). Modern versions via GraalVM native-image
  are far harder and mean a full rebuild per mod change.
- **Mods that can never bake:** scripting / runtime-codegen mods
  (KubeJS-style, JS coremods, defineClass). Code that does not
  exist at bake time cannot be baked. Content mods are the best
  case; mixin mods should work with offline transforms; native
  rendering mods (Sodium/Iris) and shader packs are the hardest.
- **Changing mods = new bake = new IPA.** A baked client can join a
  server running the same mod set and versions, but it cannot adapt
  to a server's mod list on the fly.
- **Legal limit:** an IPA containing Minecraft + mod code cannot be
  publicly distributed. Personal bake for someone who owns the game,
  delivered privately, is the defensible shape. No game code, assets,
  or real mods are in this repo.

## What's in here

- `FEASIBILITY.md` - routes to Java-on-iOS without JIT (GraalVM/
  Gluon, MobiVM, interpreter, hybrid, transpile), why each is hard,
  and a staged plan with kill criteria.
- `BAKE_PIPELINE.md` - the bake-in-mods design: intake, compatibility
  scan, offline transforms, AOT compile, delivery, turnaround and
  which mods bake or block.
- `src/main.c` + `build.sh` - AOTProof: native arm64 app running a
  Minecraft-style chunk-meshing loop, no JVM/JIT. Builds an unsigned
  IPA for LiveContainer using the stub frameworks in `stubs/`.
- `bake/pipeline.py` + `bake/main_bake.c` - BakeProof pipeline: scans
  mod jars (manifest, classes, bytecode markers), verdict per mod
  (BAKEABLE / BAKEABLE_WITH_TRANSFORMS / BLOCKED), generates a
  closed-world registry, compiles it into a native arm64 IPA.
- `bake/samples/` - three tiny sample mod jars used by the proof:
  rubytools (bakeable), skyislands (mixin + reflection, needs
  transforms), scriptcraft (scripting + defineClass, blocked).

Build outputs (IPAs, objects, `build/`, `bake/out/`) are gitignored;
rebuild them with `build.sh` and `bake/pipeline.py`.

## Next step if pursued

Stage 0: AOT-compile a trivial Java program with the chosen toolchain
(MobiVM for 1.16.5) on a macOS runner and run it in LiveContainer.
Kill criterion: the toolchain cannot produce a loadable IPA. Then
vanilla libraries, then a title screen. Each stage is weeks, and
there is real risk of hitting a closed-world or library wall that
needs upstream patches.

Not affiliated with Mojang or Microsoft. Minecraft is a trademark of
Mojang Synergies AB.
