# BakeCraft Step 5: real vanilla 1.16.5 classes AOT

Steps 1-4 proved the toolchain, the 1.16.5 libraries and the LWJGL/GLES
graphics path. Step 5 AOT-compiles actual Mojang game classes and runs
the bootstrap the real client runs before it opens a window:
`SharedConstants`, NBT, chat components, `Bootstrap.bootStrap()`
registry population (blocks/items/entities/sounds/effects/...),
registry lookups, block states, item stacks, data fixers and
`Bootstrap.validate()`. Each runs as an isolated on-screen section with
its own stack trace, over the Step 4 orbiting chunk.

**This is not the title screen.** No Blaze3D, no assets, no vanilla
window/GLFW. It is the game-code foundation the title screen stands on.

## Where the game code comes from (and where it never goes)

The official client jar is obfuscated, so at build time CI:

1. `fetchVanilla` downloads the official 1.16.5 client jar + official
   client mappings from Mojang's piston servers, cross-checks both
   SHA-1s against Mojang's version manifest and against pinned values
   (client `37fd3c90...`, mappings `374c6b78...`), and fails the build
   on any mismatch.
2. `remapVanilla` remaps obfuscated -> official names with ASM
   (5,445 classes; member lookup walks the hierarchy; invokedynamic
   SAM names remapped too), keeping only classes + `version.json` +
   the one `assets/minecraft/lang/en_us.json` language file
   (`Language.loadDefault` NPEs without it; item hover names need it).
   All other assets, data (3,649 entries) and `log4j2.xml` are left
   behind deliberately.
3. The named vanilla jar joins the Step 3 fat jar: lambda desugar
   (9,673 invokedynamic sites across vanilla + libraries) and the
   Java 8 shim remap apply to game code exactly as to libraries.
4. RoboVM tree-shakes from `local.bakecraft.step5.Main` and
   AOT-compiles only what the sections reach. Vanilla is **not**
   force-linked as a whole, so Blaze3D/title-screen code stays out
   until its LWJGL surface exists - that boundary is honest, not
   hidden.

The game jar, classes and assets are never committed to this repo.
The IPA is a personal test build for Brandon's XR, not a distribution
of Minecraft.

## Pipeline fixes Step 5 needed (found by desktop pre-flight)

CI runs `runVanillaDesktop` before AOT: the identical sections on a
desktop JVM against the identical transformed fat jar. It caught, and
the build now fixes:

- Sweep 1 (lambda-impl widening) must include the vanilla jar, or
  private `lambda$...` bodies in game classes stay private and the
  generated SAM classes hit `IllegalAccessError`.
- Stack-map frame merging to `java/lang/Object` (Step 3) fails JVM
  verification when the merged value is returned as a subtype (guava
  `ImmutableMap.createKeySet`). Frames now merge via a sweep-1
  hierarchy index of every class in the fat jar.
- Lambda bodies declared in interfaces (`FormattedText`, DFU `DSL`)
  need InterfaceMethodref invokes, not plain Methodref.
- `ThreadLocal.withInitial` (Java 8, used by vanilla `Block.<clinit>`)
  rewritten to a `bakecraft.shim.Java8` helper, like the other Java 8
  default/static methods.
- `Collector.of` factories (absent from streamsupport's Java 7
  `Collector`) rewritten to `bakecraft.shim.Java8.collectorOf`, and
  `ForkJoinWorkerThread` added to the concurrent shim remap (its
  absence broke the generated `ForkJoinWorkerThreadFactory` lambda).
- Java 8 default methods called through concrete classes
  (`ImmutableList.stream()` in vanilla `FireBlock`) now rewrite by
  exact descriptor + hierarchy check, not just interface owner.
- Private instance lambda bodies (1,121 in vanilla) and private method
  refs (138) arrive as `H_INVOKESPECIAL` handles; `invokespecial` from
  a generated class fails verification (LambdaMetafactory would spin a
  nestmate). The impl is widened to public and dispatched virtually -
  private methods are not overridable, so the same body runs.

## Libraries

Exact 1.16.5 versions, transitive resolution off: the Step 2 + Step 3
union plus the remaining libraries vanilla references (javabridge,
text2speech, java-objc-bridge, oshi, jna, jinput) so reachable
references resolve at link time. Real LWJGL is deliberately absent -
the Step 4 shim provides `org.lwjgl.glfw/opengl` over GLES, and
vanilla Blaze3D calling real LWJGL signatures (NIO buffers,
`org.lwjgl.system.*`) is the documented blocker for the title screen,
along with GLSL 150 -> GLSL ES 3.00 translation, FBO/VAO coverage,
asset/resource loading and input.

## Honesty box

Desktop pre-flight green proves the remapped+desugared+shimmed vanilla
code executes on a JVM. CI green additionally proves MobiVM AOT
compile + link on macOS. Neither proves the XR run: RoboVM runtime
gaps (reflection, executors, log4j discovery) are exactly what
Brandon's phone test answers, section by section.

## XR round 1: java.time missing (Dec 29, 2026)

First XR run: chunk at 60 FPS, math/NBT/chat sections green, but
`vanilla-version` failed with `NoClassDefFoundError:
java/time/Duration` at `SharedConstants.<clinit>`, and bootstrap /
registry / blockstate / itemstack / datafixer / validate all cascaded
from the uninitialized `SharedConstants`/`Registry`. RoboVM's runtime
has no `java.time` at all.

Audit of the transformed fat jar (vanilla + libraries): 13 classes
reference 10 `java.time` types, 26 distinct members - `Duration`
(ofMillis/ofSeconds/toMillis/toNanos), `Instant`
(now/plusSeconds/isAfter/toEpochMilli), `LocalDate`
(now/get MONTH_OF_YEAR/DAY_OF_MONTH, Halloween checks),
`LocalDateTime` (now/format, backup folder names), `ZonedDateTime`
(parse/toInstant, version.json build_time), `ChronoField` fields,
`TemporalField`, `DateTimeFormatter`, `DateTimeFormatterBuilder`
(appendValue/appendLiteral/toFormatter) and `SignStyle.EXCEEDS_PAD`.

Fix, same pattern as the function/stream shim: the remapper rewrites
`java/time/*` (class refs, descriptors, string literals, resource
text) to `bakecraft/shim/time/*`, implemented in
`step5/src/main/java/bakecraft/shim/time/` with real semantics
(Calendar-backed local now(), exact ISO offset parse for
build_time, zero-padded formatter). A `vanilla-time-shim` section
exercises the surface on screen; because the section's own
`java.time` calls are remapped too, desktop pre-flight tests the
shim rather than the JDK's java.time.

## AOT round 2: phantom trap types (run 52573563483)

First macOS run: desktop pre-flight green in CI too, `robovmInstall`
failed with Soot's "Exception reference used other than as the first
statement of an exception handler" and no class name. Scanning the
transformed fat jar through robovm-soot locally named exactly two
methods: `VanillaPackResources.getResources` and
`MinecraftServerStatistics.registerJmxMonitoring`. Both are multi-catch
handlers whose trap types (`java.nio.file.NoSuchFileException`,
`javax.management.*`) are phantom classes in RoboVM's runtime; Soot
cannot build the handler. Fix: stub exception classes for all 20
phantom trap types in the fat jar (nio.file, javax.management, jms,
mail, xml.stream, swing.text, awt.dnd, disruptor, lz4, gss, xz),
verified locally to make both methods convert cleanly. The stubs only
need to exist as Throwable subtypes; the APIs that would throw them
are absent on iOS.
