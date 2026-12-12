#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
VERSION="0.40.6"
ARCHIVE_NAME="pocketbase_${VERSION}_linux_amd64.zip"
EXPECTED_SHA256="0e1f609158ed945f809f8a02ae012aa0427129c66ebb63c1aee76f2c0309373f"
DOWNLOAD_URL="https://github.com/pocketbase/pocketbase/releases/download/v${VERSION}/${ARCHIVE_NAME}"
TARGET_DIR="${ROOT}/.toolchain/pocketbase"
ARCHIVE="${TARGET_DIR}/${ARCHIVE_NAME}"
BINARY="${TARGET_DIR}/pocketbase"

if [[ "$(uname -m)" != "x86_64" ]]; then
  echo "Only the pinned Linux amd64 artifact is configured; current architecture: $(uname -m)" >&2
  exit 1
fi

mkdir -p "${TARGET_DIR}"
if [[ -x "${BINARY}" ]] && [[ "$("${BINARY}" --version)" == "pocketbase version ${VERSION}" ]]; then
  echo "PocketBase ${VERSION} is already installed in the project."
  exit 0
fi

curl -fsSL --proto '=https' --tlsv1.2 "${DOWNLOAD_URL}" -o "${ARCHIVE}"
echo "${EXPECTED_SHA256}  ${ARCHIVE}" | sha256sum -c -
python3 - "${ARCHIVE}" "${BINARY}" <<'PY'
import sys
import zipfile

archive, binary = sys.argv[1:]
with zipfile.ZipFile(archive) as package:
    data = package.read("pocketbase")
with open(binary, "wb") as output:
    output.write(data)
PY
chmod 700 "${BINARY}"
"${BINARY}" --version
