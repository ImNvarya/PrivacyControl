#!/usr/bin/env bash
# Downloads a HaGeZi adblock-format list into app/src/main/assets/blocklist.txt.
# Usage: scripts/update-blocklist.sh [list]
#   list: file name under dns-blocklists/adblock/ without ".txt"
#         (default: pro.mini; others: light, multi, pro, pro.plus, ultimate, ...)
set -euo pipefail

LIST="${1:-pro.mini}"
URL="https://raw.githubusercontent.com/hagezi/dns-blocklists/main/adblock/${LIST}.txt"
OUT="$(cd "$(dirname "$0")/.." && pwd)/app/src/main/assets/blocklist.txt"
TMP="$(mktemp)"
trap 'rm -f "$TMP"' EXIT

curl -fsSL --retry 3 "$URL" -o "$TMP"

COUNT="$(grep -c '^||' "$TMP" || true)"
if [ "$COUNT" -lt 1000 ]; then
  echo "error: only $COUNT rules in $URL; keeping existing $OUT" >&2
  exit 1
fi

{
  echo "# Source: $URL"
  echo "# Fetched: $(date -u +%Y-%m-%dT%H:%M:%SZ)"
  echo "# License: GPL-3.0 (HaGeZi DNS Blocklists)"
  cat "$TMP"
} > "$OUT"

echo "wrote $COUNT rules to $OUT"
