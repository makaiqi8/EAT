#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"
mkdir -p "$ROOT/.tmp"
LOG="$ROOT/.tmp/gradle-download-retry.log"

if ./gradlew --no-daemon --stacktrace "$@" 2>&1 | tee "$LOG"; then
  exit 0
fi

if grep -Eiq 'could not resolve|could not GET|read timed out|connection reset|failed to download|timeout|MavenArtifactFetcher' "$LOG"; then
  echo "::warning::Gradle dependency download failed; retrying once after 15 seconds."
  sleep 15
  exec ./gradlew --no-daemon --stacktrace "$@"
fi

exit 1
