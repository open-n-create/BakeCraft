# Minecraft Java AOT on iOS, no JIT — feasibility

Date: 2026-12-28. Target: iPhone XR, iOS 18.7.12, LiveContainer, no JIT, no jailbreak.

## Short answer

AOT is the right idea and it is how Java normally gets onto iOS at all.
But AOT-compiling *Minecraft Java Edition itself* is not a weekend port.
It is a multi-month compiler/runtime project with three separate walls:
the Java version, the closed-world assumption, and the native layer
(LWJGL/OpenGL/audio/input). A proof of the mechanism is built
(AOTProof IPA); a playable game is not close.

## Why JIT is the current route

PojavLauncher (discontinued Sept 2025) and its successor Amethyst-iOS
(AngelAuraMC) run a real JVM (OpenJDK port) inside the app and rely on
JIT for usable speed. iOS only allows JIT when a debugger is attached
(get-task-allow), so they need AltStore/SideStore/StikDebug/Jitterbug,
TrollStore, or a jailbreak. In LiveContainer with no JIT, that JVM
falls back to interpretation, which is roughly 10-50x slower on hot
loops — menu maybe, world load effectively no.

## Route 1: GraalVM native-image (via Gluon)

- Real, maintained path for Java on iOS: GluonFX compiles Java/JavaFX
  apps to native iOS arm64 images with GraalVM. No JVM, no JIT.
- Closed-world assumption: classpath fixed at build time, no dynamic
  class loading, no runtime bytecode generation, reflection/JNI/
  resources must be declared in config ahead of time.
- Minecraft fights every one of those: it loads libraries and assets
  dynamically, uses reflection heavily, data-driven registries,
  ServiceLoader, Unsafe, method handles / invokedynamic string concat
  and lambdas, and (with mods) runtime class transformation. Vanilla
  alone would need a huge reachability-metadata effort plus patches
  where it assumes a real JVM (agents, classloaders, JVMTI-ish hooks).
- Native layer does not come free: LWJGL's GLFW/OpenGL/OpenAL natives
  are desktop builds. iOS has no desktop OpenGL (OpenGL ES deprecated,
  Metal is the API), so rendering needs a translation layer like the
  ones Amethyst uses (MobileGlues / ANGLE-style GL-on-Metal) rebuilt
  and linked statically into the native image, plus JNI config for
  every native call.
- Build needs a Mac (Gluon iOS builds run on macOS with Xcode).
  We have no Mac; GitHub macOS runners are the workaround used for
  PC Maker, but native-image builds are long and memory-hungry.
- Verdict: theoretically the strongest route for a modern version,
  practically a research project. Nobody has published Minecraft
  running under native-image on any platform as a playable client.

## Route 2: MobiVM / RoboVM bytecode AOT

- MobiVM (community fork of RoboVM) AOT-compiles JVM bytecode to
  LLVM/native for iOS. Proven for libGDX games on iOS.
- Blocker: Java level. RoboVM-era runtime is Java 8 language level
  with roughly Java 7/8 library APIs; partial Java 11 bytecode support
  is incomplete (nest-based access, reflection limits).
- Minecraft versions by Java: 1.16.5 and older = Java 8;
  1.18-1.20.4 = Java 17; 1.20.5+ = Java 21; newest needs even newer.
  So MobiVM could only target 1.16.5 or older, and even then the
  library API surface (java.nio, concurrency, crypto, networking,
  AWT bits LWJGL touches) would need auditing and shims.
- Same LWJGL/OpenGL native problem as Route 1, plus LWJGL 2 for
  1.12-era versions is old and x86/desktop oriented.
- Verdict: the only route where the compiler already targets iOS,
  but it caps us at old Minecraft and still needs the whole native
  graphics/input/audio stack rebuilt. Large.

## Route 3: Bytecode interpreter, no JIT (Zero-style JVM)

- A JVM with the interpreter only (OpenJDK Zero port style) needs no
  executable memory, so it can run in LiveContainer today in
  principle. This is what Amethyst without JIT already degrades to.
- Performance is the wall: chunk generation/meshing, entity AI and
  lighting are exactly the hot loops interpretation punishes.
  Expect single-digit FPS or worse on XR in a loaded world, if it
  loads. Not playable; maybe a menu/title-screen demo.
- Verdict: possible, pointless for gameplay.

## Route 4: AOT-compile only the hot parts (hybrid)

- Keep an interpreter for the full game, AOT-compile the known hot
  classes (chunk meshing, noise, lighting, pathfinding) to native
  and call them through a shim. This is the same shape as the
  iOS-in-an-app stage-1 shim idea.
- Problem: hot classes are entangled with the rest of the game
  (block states, registries, world access). Extracting them means
  reimplementing their data model natively and syncing state, which
  is effectively rewriting the engine core. Mods break it instantly.
- Verdict: interesting research, not a shortcut.

## Route 5: Transpile bytecode to C (Codename One style)

- Codename One compiles Java bytecode to C for iOS. Same Java-level
  and library-surface limits as MobiVM, plus it is their own
  class library, not OpenJDK. Minecraft would need the same shim
  work. No advantage over Route 2 for this.

## What was built as proof

AOTProof-unsigned.ipa: a native arm64 app (no JVM, no JIT) that runs
a Minecraft-style chunk-meshing loop (16x64x16 voxel chunk, exposed
face counting) 2000 times, shows the result, and writes
Documents/result.txt. It proves the delivery mechanism: AOT native
code in LiveContainer runs at full CPU speed with no JIT entitlement.
It does not prove Minecraft can be AOT-compiled; the gap is the
compiler/runtime/library/native-stack work above, not the concept.

Reference point from this machine: the same meshing loop in an
interpreter (Python, host CPU) ran about 81 chunks/sec. The bake
proof on Brandon's XR (2026-12-28, LiveContainer, no JIT) meshed
2,000 chunks in 0.105s: 18,976 chunks/sec native.

## Realistic plan if we pursue it

1. Pick target version first. 1.16.5 (Java 8, MobiVM route) or
   modern (Java 21+, GraalVM/Gluon route). This decision drives
   everything; modern is far harder.
2. Stage 0: AOT-compile a trivial Java program with the chosen
   toolchain on a GitHub macOS runner, run it in LiveContainer.
   Kill criterion: toolchain cannot produce a loadable IPA.
3. Stage 1: AOT-compile Minecraft's library dependencies only
   (Gson, Guava, Netty, etc.) and run their unit-level smoke tests.
4. Stage 2: native stack — GLFW/input/audio/GL translation layer
   linked statically, triangle on screen from Java code.
5. Stage 3: title screen. Then world load. Each stage is weeks.

Honest expectation: Stage 0-1 are doable. A playable modern
Minecraft via AOT on XR is a multi-month effort with real risk of
hitting a closed-world or library wall that needs upstream patches.
Old-version (1.12.2/1.16.5) via MobiVM is the only version of this
that is even arguably tractable, and it is still big.

## Sources

- Amethyst-iOS README (JIT requirement, methods): https://github.com/AngelAuraMC/Amethyst-iOS
- PojavLauncher iOS README (discontinued, JIT): https://github.com/PojavLauncherTeam/PojavLauncher_iOS/tree/aafdeaf99319a0851f15c3ed17b1a4b4e5718912
- MobiVM (AOT bytecode to iOS): https://mobivm.github.io/
- Gluon docs (GraalVM native iOS): https://docs.gluonhq.com/
- GraalVM native-image closed-world limits: https://docs.spring.io/spring-boot/docs/3.1.6/reference/html/native-image.html
- Minecraft Java version by release: https://wiki.gentoo.org/index.php?title=Minecraft&oldid=1308905
