#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"
mkdir -p "$ROOT/.tmp"
LOG="$ROOT/.tmp/gradle-download-retry.log"

for ATTEMPT in 1 2 3; do
  if ./gradlew --no-daemon --stacktrace "$@" 2>&1 | tee "$LOG"; then
    exit 0
  fi

  if [[ "$ATTEMPT" -eq 3 ]]; then
    SUMMARY="$(grep -Ei -C 3 'could not resolve|could not GET|failed to download|error:|FAILURE:|exception' "$LOG" | tail -n 30 | sed -e 's/%/%25/g' -e 's/\r/%0D/g' | sed ':a;N;$!ba;s/\n/%0A/g' || true)"
    echo "::error::Gradle final failure log: ${SUMMARY}"
    exit 1
  fi

  if grep -Eiq 'could not resolve|could not GET|read timed out|connection reset|failed to download|timeout|MavenArtifactFetcher' "$LOG"; then
    DELAY=$((ATTEMPT * 15))
    echo "::warning::Gradle dependency download failed; retrying attempt $((ATTEMPT + 1)) of 3 after ${DELAY} seconds."
    sleep "$DELAY"
  else
    exit 1
  fi
done
