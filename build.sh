#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-2.0-or-later
set -euo pipefail
git -C upstream submodule update --init --recursive --depth 1 --jobs 6
git -C upstream submodule status --recursive > submodules.txt
git -C native/evmu submodule status --recursive >> submodules.txt
(
  cd upstream/shell/android-studio
  bash gradlew --max-workers=3 --console=plain :flycast:compileReleaseJavaWithJavac :flycast:assembleRelease
)
mkdir out
cp upstream/shell/android-studio/flycast/build/outputs/apk/release/*unsigned.apk out/Flycast-Duo-unsigned.apk
cp submodules.txt build-info.txt flycast.txt evmu.txt out/
(cd out && sha256sum *.apk > SHA256SUMS)
