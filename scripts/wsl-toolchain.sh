#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"
TOOLS="$ROOT/.toolchain"
export HOME="$ROOT/.home"
export TMPDIR="$ROOT/.tmp"
mkdir -p "$TOOLS" "$HOME" "$TMPDIR" "$ROOT/.gradle-home"
if [ ! -x "$TOOLS/jdk-17/bin/java" ]; then
  mkdir -p "$TOOLS/jdk-17"
  curl -fL --retry 2 -C - "https://mirrors.huaweicloud.com/openjdk/17.0.2/openjdk-17.0.2_linux-x64_bin.tar.gz" -o "$TOOLS/jdk17-huawei.tar.gz"
  tar -xzf "$TOOLS/jdk17-huawei.tar.gz" -C "$TOOLS/jdk-17" --strip-components=1
fi
export JAVA_HOME="$TOOLS/jdk-17"
export ANDROID_HOME="$TOOLS/android-sdk"
export ANDROID_USER_HOME="$ROOT/.android"
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/cmdline-tools/latest/bin:$PATH"
mkdir -p "$ANDROID_HOME/cmdline-tools" "$ANDROID_USER_HOME"
if [ ! -x "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" ]; then
  curl -fL --retry 2 -C - "https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip" -o "$TOOLS/commandline-tools.zip"
  python3 - <<'PY2'
from pathlib import Path
from zipfile import ZipFile
root = Path(__file__).resolve().parent if '__file__' in globals() else Path.cwd()
tools = root / '.toolchain'
target = tools / 'android-sdk' / 'cmdline-tools'
with ZipFile(tools / 'commandline-tools.zip') as archive:
    archive.extractall(target)
source = target / 'cmdline-tools'
if source.exists():
    source.rename(target / 'latest')
PY2
fi
chmod +x "$ANDROID_HOME/cmdline-tools/latest/bin/"* || true
yes | sdkmanager --sdk_root="$ANDROID_HOME" --licenses >/dev/null || true
sdkmanager --sdk_root="$ANDROID_HOME" "platform-tools" "platforms;android-36" "build-tools;36.0.0" "build-tools;35.0.0"
echo "WSL_TOOLCHAIN_READY"
