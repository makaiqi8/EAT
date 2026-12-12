#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "${ROOT}"

bash scripts/backend-test.sh
bash scripts/wsl-build.sh :app:testDebugUnitTest :app:assembleDebug :app:lintDebug
python3 scripts/package_deliverables.py

export ANDROID_HOME="${ROOT}/.toolchain/android-sdk"
"${ANDROID_HOME}/build-tools/36.0.0/apksigner" verify "${ROOT}/deliverables/EAT-debug.apk"
(
  cd "${ROOT}/deliverables"
  sha256sum -c SHA256SUMS.txt
)
