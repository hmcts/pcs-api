#!/usr/bin/env bash
# Image build step. Boots cftlib once so that everything a pod would otherwise download or
# compile is already in the image: the Gradle cache and compiled classes, the embedded
# postgres binaries, and the XUI checkout with its node_modules and build output.
# The postgres data directory the boot creates (build/cftlib/postgres) is removed so a pod starts empty; the
# extracted binaries under ~/.cftlib/postgres stay. An empty build/cftlib/postgres is left as the mount point
# for the pod's data volume.
set -euo pipefail

cd /app
export RSE_LIB_DEPENDENCY_MODE=process
export PCS_CFTLIB_NO_COMPOSE=true

log=/tmp/warm-boot.log
./gradlew --no-daemon --console=plain bootWithCCD >"$log" 2>&1 &
boot=$!

fail() {
  echo "warm boot failed: $1" >&2
  tail -n 150 "$log" >&2
  kill "$boot" 2>/dev/null || true
  exit 1
}

deadline=$((SECONDS + 2400))
until grep -q 'Cftlib application .* is ready \*\*\*\* 0 remaining' "$log" \
  && grep -q 'xui-manage-cases: listening on port' "$log"; do
  kill -0 "$boot" 2>/dev/null || fail "gradle exited before cftlib was ready"
  (( SECONDS < deadline )) || fail "timed out"
  sleep 5
done

kill -TERM "$boot"
wait "$boot" || true

rm -rf "$HOME"/.cftlib/xui/*.pid "$HOME"/.cftlib/xui/*.lock
rm -rf /app/build/cftlib /tmp/warm-boot.log
mkdir -p /app/build/cftlib/postgres
