#!/usr/bin/env bash
# Image build step. Boots cftlib once so that everything a pod would otherwise download or
# compile is already in the image: the Gradle cache and compiled classes, the embedded
# postgres binaries, and the XUI checkout with its node_modules and build output. It then writes the
# Service Bus emulator's Config.json, which the pod's init container copies into the emulator.
# The postgres data directory the boot creates (build/cftlib/postgres) is removed so a pod starts empty; the
# extracted binaries under ~/.cftlib/postgres stay. An empty build/cftlib/postgres is left as the mount point
# for the pod's data volume.
#
# The pod runs with AAT's IDAM and S2S, which an image build cannot reach, so the boot here uses the simulators. The
# Gradle and node caches do not depend on the auth mode, and the compiled classes are the same. The hearings
# feature is left out of the boot, as it needs a running Service Bus emulator, which an image build has no docker for;
# its service jars are resolved by the same manifests as the others, and its emulator config is written separately.
set -euo pipefail

cd /app
features=${CFTLIB_FEATURES:-wa,hmc,localServices,camunda}
export RSE_LIB_DEPENDENCY_MODE=process
export PCS_CFTLIB_NO_COMPOSE=true
export RSE_LIB_AUTH_MODE=local
export RSE_LIB_FEATURES=$(tr ',' '\n' <<<"$features" | grep -vx -e hmc -e servicebus | paste -sd, -)

# The single-use daemon a --no-daemon build forks gets 512 MiB by default, which compiling the service outgrows.
gradle=(./gradlew --no-daemon --console=plain -Dorg.gradle.jvmargs="-Xmx2g -XX:MaxMetaspaceSize=768m")

log=/tmp/warm-boot.log
"${gradle[@]}" bootWithCCD >"$log" 2>&1 &
boot=$!

fail() {
  echo "warm boot failed: $1" >&2
  tail -n 150 "$log" >&2
  for xui_log in /app/build/cftlib/logs/xui*.log; do
    [[ -f $xui_log ]] || continue
    echo "--- $xui_log" >&2
    tail -n 100 "$xui_log" >&2
  done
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

descendants() {
  local parent=$1 child
  for child in $(pgrep -P "$parent" || true); do
    echo "$child"
    descendants "$child"
  done
}

alive() {
  local state
  state=$(ps -o stat= -p "$1" 2>/dev/null) || return 1
  [[ -n $state && $state != Z* ]]
}

# The forked cftlib JVM stops its embedded postgres and XUI from a shutdown hook, which SIGTERM runs; postgres and
# node are descendants of that JVM, so they are collected before the tree is signalled and waited on afterwards.
# The postmaster is sent SIGINT, a fast shutdown: SIGTERM is a smart shutdown that waits for every client session to
# end, which under load outlasts the wait below.
stop_boot() {
  local pids waiting pid remaining postmasters=
  pids="$boot $(descendants "$boot")"
  waiting="$pids $(pgrep -u "$(id -u)" -x postgres || true)"
  for pid in $(pgrep -u "$(id -u)" -x postgres || true); do
    [[ $(ps -o comm= -p "$(ps -o ppid= -p "$pid" | tr -d " ")") == postgres ]] || postmasters="$postmasters $pid"
  done
  for pid in $pids; do kill -TERM "$pid" 2>/dev/null || true; done
  for pid in $postmasters; do kill -INT "$pid" 2>/dev/null || true; done
  for _ in $(seq 1 60); do
    remaining=
    for pid in $waiting; do alive "$pid" && remaining="$remaining $pid"; done
    [[ -z $remaining ]] && return 0
    sleep 1
  done
  echo "warm boot processes did not exit within 60s:$remaining" >&2
  ps -eo pid,ppid,stat,etime,args >&2
  for pid in $remaining; do kill -KILL "$pid" 2>/dev/null || true; done
  exit 1
}

stop_boot
wait "$boot" || true

rm -rf "$HOME"/.cftlib/xui/*.pid "$HOME"/.cftlib/xui/*.lock
rm -rf /app/build/cftlib /tmp/warm-boot.log

# The pod's full features. The hearings services' jars are resolved by manifest tasks that only a boot with the hearings
# feature runs, so they are run here, for the pod's --offline boot to find them in the Gradle cache. The emulator's
# entities follow the features and the hearings services the boot configurers declare.
hearing_manifests=()
if [[ ,$features, == *,hmc,* ]]; then
  hearing_manifests=(writeManifesthmc-cft-hearing-service writeManifesthmc-hmi-inbound-adapter writeManifesthmc-hmi-outbound-adapter)
fi
RSE_LIB_FEATURES="$features" "${gradle[@]}" "${hearing_manifests[@]}" writeServiceBusConfig
mkdir -p /app/build/cftlib/postgres
