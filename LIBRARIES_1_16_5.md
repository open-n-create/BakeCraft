# Vanilla 1.16.5 library audit (BakeCraft Step 2)

Source: Mojang version manifest metadata for 1.16.5 (library names and
versions only; no game code or assets downloaded or shipped).
57 library entries, Java 8, main class net.minecraft.client.main.Main.

## Pure Java, AOT candidates (Step 2 exercises the starred ones)

- * com.google.code.gson:gson:2.8.0
- * com.google.guava:guava:21.0
- * it.unimi.dsi:fastutil:8.2.1
- * org.apache.commons:commons-lang3:3.5
- * net.sf.jopt-simple:jopt-simple:5.0.3
- * io.netty:netty-all:4.1.25.Final (buffer/codec; epoll/kqueue natives excluded)
- * com.mojang:brigadier:1.0.17
- * com.mojang:datafixerupper:4.0.26
- com.mojang:authlib:2.1.28 (needs httpclient; session/auth calls later)
- commons-io:2.5, commons-codec:1.10, commons-compress:1.8.1
- org.apache.httpcomponents:httpclient:4.3.3 / httpcore:4.3.2 / commons-logging:1.1.3
- org.apache.logging.log4j:log4j-api/core:2.8.1 (reflection/plugin loading: risk)
- com.ibm.icu:icu4j:66.1 (big; resource bundles)
- com.mojang:patchy:1.3.9

## Native / platform walls (later steps, not Step 2)

- org.lwjgl:* 3.2.2 (glfw, opengl, openal, stb, jemalloc, tinyfd):
  JNI natives for desktop; iOS needs rebuilt natives + GL-on-Metal.
  This is the biggest single wall.
- net.java.dev.jna:jna:4.4.0 / platform:3.4.0, oshi-core:1.1: JNI.
- net.java.jinput:jinput:2.0.5 / jutils:1.0.0: desktop input natives.
- com.mojang:text2speech:1.11.3, javabridge:1.0.22,
  ca.weblite:java-objc-bridge:1.0.0: platform natives.

## Verdict

Roughly two thirds of the library list is pure Java and should AOT
with MobiVM if reflection/resource use is declared. The game itself
plus LWJGL natives remain the hard part. Step 2 proves the pure-Java
subset compiles and runs; it does not prove the game.

## Step 2 CI findings (2026-12-28)

- fastutil 8.2.1: AOT link fails in MobiVM LLVM:
  Long2IntFunctions$$Lambda$1 invalid forward reference. Isolated
  out of Step 2; needs a patched/shaded fastutil or compiler fix.
- MobiVM runtime lacks java.util.function / java.util.stream /
  Optional (phantom class warnings). Brigadier/DataFixerUpper use
  them, so a shim layer is required before vanilla code.
  Brandon's XR run confirmed it: NoClassDefFoundError
  java.util.function.Predicate.

## Java 8 shim layer (2026-12-28, XR retest pending)

Android-desugar style, done at build time in step2/build.gradle:

- streamsupport 1.7.4 (Java 8 API backport) is bytecode-renamed
  java8.* -> bakecraft.shim.* (function, stream, Optional,
  Spliterator, CompletableFuture, ForkJoin, ...).
- Every library jar and our own classes are ASM-remapped so
  java.util.function / stream / Optional / Spliterator references
  point at bakecraft.shim.*. Original jars never reach RoboVM;
  only the remapped fat jar does.
- Calls to Java 8 default/static methods on JDK classes
  (Map.getOrDefault/computeIfAbsent/..., Collection.stream,
  Iterable.forEach, List.sort/replaceAll, Comparator.comparing/
  thenComparing, Map.Entry.comparingBy*, String.join,
  Arrays.stream/setAll/parallelSort, Objects.isNull/nonNull,
  Integer/Long/Double.sum, Math.addExact/floorDiv, ...) are
  rewritten to static helpers (bakecraft.shim.Maps / Comparators /
  Objects from streamsupport, plus hand-written bakecraft.shim.Java8).
- Main exercises the shim on screen (Predicate, Optional, Stream
  collect, Collection.stream, String.join, Map defaults) so the XR
  run proves the shim, not just class loading.
- Not shimmed: java.time (needs a ThreeTen-style backport if vanilla
  code reaches it), java.util.Base64, CharSequence.chars/codePoints.
- CI green alone is not proof; Brandon's XR run is.
