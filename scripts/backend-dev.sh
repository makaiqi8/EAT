#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
BINARY="${ROOT}/.toolchain/pocketbase/pocketbase"
PORT="${EAT_PB_PORT:-8090}"

if [[ ! "${PORT}" =~ ^[0-9]+$ ]] || (( PORT < 1 || PORT > 65535 )); then
  echo "EAT_PB_PORT must be a valid TCP port." >&2
  exit 1
fi
if [[ ! -x "${BINARY}" ]]; then
  echo "Run bash scripts/pocketbase-install.sh first." >&2
  exit 1
fi

export HOME="${ROOT}/.home"
export XDG_CACHE_HOME="${ROOT}/.tmp/cache"
mkdir -p "${HOME}" "${XDG_CACHE_HOME}" "${ROOT}/backend/pb_data"

cd "${ROOT}"
exec "${BINARY}" serve \
  --http="127.0.0.1:${PORT}" \
  --dir="${ROOT}/backend/pb_data" \
  --hooksDir="${ROOT}/backend/pb_hooks" \
  --hooksWatch=false \
  --migrationsDir="${ROOT}/backend/pb_migrations" \
  --publicDir="${ROOT}/backend/pb_public"
