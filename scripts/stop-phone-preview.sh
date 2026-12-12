#!/usr/bin/env bash
set -euo pipefail
PIDS=$(pgrep -f 'verification/mcp_stream.py|tools/scrcpy-mcp/dist/index.js|verification/preview_page.py' || true)
if [ -n "$PIDS" ]; then
  kill $PIDS || true
fi
