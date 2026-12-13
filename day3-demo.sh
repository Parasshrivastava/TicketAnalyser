#!/usr/bin/env bash
# Day 3 demo: submit 20 tickets, poll progress every second, optionally cancel.
# Usage:  ./scripts/day3-demo.sh            (let it finish)
#         ./scripts/day3-demo.sh cancel 4   (cancel after 4 seconds)
# Needs: curl and python (for JSON parsing). Run from the project root, app on :8080.
set -euo pipefail
BASE=http://localhost:8080

ID=$(curl -s -X POST "$BASE/api/batches" -H "Content-Type: application/json" \
      -d @samples/batch-20.json | python -c "import sys,json; print(json.load(sys.stdin)['batchId'])")
echo "Submitted batch $ID"

SECONDS_WAITED=0
while true; do
  LINE=$(curl -s "$BASE/api/batches/$ID" | python -c "
import sys,json; s=json.load(sys.stdin)
print(f\"{s['status']:<9} {s['progressPercent']:>3}%  done={s['completed']:>2}/{s['total']}  ok={s['succeeded']}  failed={s['failed']}  cancelled={s['cancelled']}\")")
  echo "[${SECONDS_WAITED}s] $LINE"
  case "$LINE" in COMPLETED*|CANCELLED*) break ;; esac

  if [[ "${1:-}" == "cancel" && "$SECONDS_WAITED" == "${2:-3}" ]]; then
    echo ">>> cancelling"
    curl -s -o /dev/null -w ">>> cancel returned HTTP %{http_code}\n" -X POST "$BASE/api/batches/$ID/cancel"
  fi
  sleep 1; SECONDS_WAITED=$((SECONDS_WAITED + 1))
done
