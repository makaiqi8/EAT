#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"
export HOME="$ROOT/.home"
export TMPDIR="$ROOT/.tmp"
export GRADLE_USER_HOME="$ROOT/.gradle-home"
export JAVA_HOME="$ROOT/.toolchain/jdk-17"
export ANDROID_HOME="$ROOT/.toolchain/android-sdk"
export ANDROID_USER_HOME="$ROOT/.android"
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/platform-tools:$PATH"
mkdir -p "$HOME" "$TMPDIR" "$GRADLE_USER_HOME" "$ANDROID_USER_HOME"
exec ./gradlew --no-daemon "$@"
