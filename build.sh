#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
LLVM=/usr/lib/llvm-23/bin
mkdir -p build
clang -target arm64-apple-ios15.0 -nostdinc -fno-stack-protector -O2 -c src/main.c -o build/main.o
$LLVM/ld64.lld -arch arm64 -platform_version ios 15.0 15.0 -o build/AOTProof build/main.o \
  -F stubs -L stubs \
  -needed_framework UIKit -needed_framework Foundation \
  -needed_framework QuartzCore -needed_framework CoreGraphics \
  -lobjc -lSystem -e _main
file build/AOTProof || true
rm -rf build/Payload && mkdir -p build/Payload/AOTProof.app
cp build/AOTProof build/Payload/AOTProof.app/
cp src/Info.plist build/Payload/AOTProof.app/
chmod +x build/Payload/AOTProof.app/AOTProof
rm -f build/AOTProof-unsigned.ipa
(cd build && zip -qr AOTProof-unsigned.ipa Payload)
ls -l build/AOTProof-unsigned.ipa; sha256sum build/AOTProof-unsigned.ipa; unzip -l build/AOTProof-unsigned.ipa
