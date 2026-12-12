#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
if [[ ! -x "${ROOT}/.toolchain/pocketbase/pocketbase" ]]; then
  echo "Run bash scripts/pocketbase-install.sh first." >&2
  exit 1
fi

cd "${ROOT}"
python3 -m unittest discover -s backend/tests -p 'test_slice_*.py' -v
