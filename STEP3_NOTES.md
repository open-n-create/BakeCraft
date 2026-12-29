# BakeCraft Step 3: fastutil patch + remaining pure-Java 1.16.5 libraries

Step 2 proved gson, guava, commons-lang3, jopt-simple, netty-buffer,
brigadier and DataFixerUpper on Brandon's XR (2026-12-29), with the Java 8
shim layer. Step 3 exercises what was left from the pure-Java list, each in
an isolated on-screen section with stack traces on failure:

- fastutil 8.2.1 (the Step 2 blocker, see below): Long2IntOpenHashMap
  100k entries timed against HashMap, IntArrayList,
  Object2IntOpenHashMap, LongOpenHashSet, Long2IntFunctions
  singleton/EMPTY_FUNCTION/primitive, computeIfAbsent.
- commons-io 2.5, commons-codec 1.10, commons-compress 1.8.1
  (zip roundtrip in memory).
- httpclient 4.3.3 / httpcore 4.3.2 / commons-logging 1.1.3
  (request/response building only, no network).
- log4j-api + log4j-core 2.8.1 (provider discovery is reflective, so
  robovm.xml force-links the core provider entry points).
- icu4j 66.1 (ULocale/currency, Any-Latin transliteration; needs its
  .res data resources at runtime).
- authlib 2.1.28 (GameProfile + properties, UUIDTypeAdapter roundtrip).
- patchy 1.3.9 (LegacyXMLLayout, patched JndiLookup stub).
  BlockedServers is deliberately not touched: its static initializer
  fetches the blocked-servers list over the network. Patchy's patched
  classes are placed first in the fat jar so they win over stock copies.

Support jars (gson, guava, commons-lang3, jsr305) ride along because
authlib/patchy need them. Transitive resolution is off everywhere so no
version silently drifts past what 1.16.5 ships. No game code or assets.

## The fastutil patch: build-time lambda desugaring

Step 2 finding: exercising fastutil made the MobiVM LLVM link fail with
`Long2IntFunctions$$Lambda$1 invalid forward reference`. The fastutil jar
contains no `$$Lambda` classes at all (verified: 0 of 10772 classes);
RoboVM generates them from `invokedynamic` LambdaMetafactory call sites
during AOT, and at least one generated class breaks its linker. 372
fastutil classes carry LambdaMetafactory bootstraps, so avoiding the one
method was never going to scale to vanilla code.

Fix, in step3/build.gradle (`LambdaDesugar`), Android-desugar style,
applied to every library jar and our own classes before the Java 8 shim
remap:

1. Sweep 1 collects every lambda implementation target across all jars.
2. Private/protected impl methods (the synthetic `lambda$...` bodies),
   fields and classes are widened to public so generated classes can
   reach them.
3. Each invokedynamic lambda / method reference is replaced by
   `new Host$BakeLambda$N(captures...)`; the generated final class
   implements the SAM interface, stores captures in fields, and its SAM
   method converts captures + arguments (cast/box/unbox/primitive
   widen-narrow) and delegates to the original impl (static, virtual,
   interface, special, constructor and field handles all handled).
4. Stack-map frames are recomputed for touched classes with
   common-superclass resolution pinned to java/lang/Object, since library
   classes reference types that are not on the build classpath.

No LambdaMetafactory call site reaches RoboVM, so there is no generated
`$$Lambda` class left to break the link. Known limits: serializable
lambdas (altMetafactory) are not special-cased - none exist in the
Step 3 library set (verified by scan); a lambda whose SAM interface is
package-private in another package would need the generated class moved.

## Honesty box

CI green proves the AOT compile + link succeeded on macOS. It does not
prove the XR run: log4j provider discovery, commons-logging discovery,
ICU data resources and httpclient builder reflection are runtime
questions only Brandon's phone answers. Expected screen lines are in the
Step 3 handoff report.
