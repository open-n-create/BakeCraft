# BakeCraft Step 1: trivial Java AOT via MobiVM

Goal: prove the toolchain can AOT-compile a trivial Java program
into a native arm64 iOS app (unsigned IPA for LiveContainer), with
no JVM and no JIT on the phone.

This is not Minecraft. It proves only: Java bytecode -> MobiVM
(RoboVM fork) -> native arm64 -> loadable IPA shape. Vanilla
Minecraft, LWJGL/OpenGL, libraries and mods are later steps.

Build: GitHub Actions workflow `.github/workflows/step1-mobivm.yml`
on a macOS runner, JDK 17, Gradle 7.6.4, MobiVM 2.3.24.
It runs `robovmInstall` (unsigned .app, no signing identity),
packages `Payload/*.app` into an unsigned IPA, verifies the
Mach-O is arm64, and uploads it as a workflow artifact.

On device: import the IPA in LiveContainer, launch, screenshot.
Expected screen: "BakeCraft Step 1 / Java AOT via MobiVM /
No JVM, no JIT" plus a loop sum. It also writes
Documents/result.txt.

Honest limits: CI success does not prove it runs on the XR.
LiveContainer re-signing, RoboVM runtime behaviour on iOS 18,
and launch are unproven until tested on device.
