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
#
# "base" (Dockerfile.cftlib-base) does all of that and then empties /app, keeping the caches in $HOME, so the image only
# changes when the build files or the features do. "app" (Dockerfile.cftlib, on top of the base) compiles the commit
# offline from those caches and writes what depends on its code.
set -euo pipefail

mode=${1:-base}
cd /app
# Set by Jenkinsfile_CNP through the Dockerfile; the default is a fallback that must match it.
features=${CFTLIB_FEATURES:-wa,hmc,localServices,camunda}
hearing_manifests=()
if [[ ,$features, == *,hmc,* ]]; then
  hearing_manifests=(writeManifesthmc-cft-hearing-service writeManifesthmc-hmi-inbound-adapter writeManifesthmc-hmi-outbound-adapter)
fi

if [[ $mode == app ]]; then
  RSE_LIB_FEATURES="$features" ./gradlew --offline --no-daemon --console=plain \
    -Dorg.gradle.jvmargs="-Xmx1536m -XX:MaxMetaspaceSize=768m" \
    classes cftlibClasses cftlibTestClasses writeManifestRuntime "${hearing_manifests[@]}" writeServiceBusConfig
  mkdir -p /app/build/cftlib/postgres
  exit 0
fi
export RSE_LIB_DEPENDENCY_MODE=process
export PCS_CFTLIB_NO_COMPOSE=true
export RSE_LIB_AUTH_MODE=local
warm_features=$(tr ',' '\n' <<<"$features" | grep -vx -e hmc -e servicebus | paste -sd, -)

# The agent building this image has little memory, so nothing here runs together that need not. Compiling is done on
# its own, as it is what outgrows the 512 MiB a single-use daemon gets by default. The boots then give the daemon
# little, and cap the cftlib JVM's heap and node's, so that XUI's yarn install (the biggest consumer) fits alongside.
export CFTLIB_MAX_HEAP=${WARM_JVM_HEAP:-1280m}
export NODE_OPTIONS=--max-old-space-size=${WARM_NODE_HEAP:-1024}
gradle=(./gradlew --no-daemon --console=plain -Dorg.gradle.jvmargs="-Xmx1536m -XX:MaxMetaspaceSize=768m")
boot_gradle=(./gradlew --no-daemon --console=plain -Dorg.gradle.jvmargs="-Xmx512m -XX:MaxMetaspaceSize=512m")

"${gradle[@]}" classes cftlibClasses cftlibTestClasses writeManifestRuntime

# XUI's yarn install and Angular build are the biggest memory users, and the cftlib JVM running the services would hold
# several GB beside them. cftlib's own XUI build is run here on its own, in a JVM with just that, and stops once the build
# is recorded; the boot below then reuses it, as it would any existing build, and only starts XUI.
mkdir -p /tmp/xui-build
cat >/tmp/xui-build/XuiBuild.java <<'JAVA'
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

public class XuiBuild {
    public static void main(String[] args) throws Exception {
        var marker = Path.of(System.getProperty("user.home"), ".cftlib", "xui");
        var builder = new Thread(() -> {
            try {
                uk.gov.hmcts.rse.ccd.lib.Xui.manageCases().start();
            } catch (Exception e) {
                // Once built it waits for an auth server that is not running and gives up, which the marker below tells apart.
                e.printStackTrace();
            }
        });
        builder.setDaemon(true);
        builder.start();
        while (true) {
            if (Files.isDirectory(marker)) {
                try (Stream<Path> files = Files.list(marker)) {
                    if (files.anyMatch(file -> file.toString().endsWith(".built"))) {
                        System.exit(0);
                    }
                }
            }
            if (!builder.isAlive()) {
                System.exit(1);
            }
            Thread.sleep(2000);
        }
    }
}
JAVA
xui_classpath=$(tail -n +2 build/cftlib/runtime | tr '\n' ':')
if ! RSE_LIB_LOG_FOLDER=/tmp/xui-build java -Xmx256m -cp "$xui_classpath" /tmp/xui-build/XuiBuild.java; then
  echo "XUI build failed" >&2
  tail -n 100 /tmp/xui-build/*.log >&2 || true
  exit 1
fi
rm -rf /tmp/xui-build

log=/tmp/warm-boot.log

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


# Boots cftlib with the features given, waits for it, and stops it. $2 is whether XUI is wanted.
warm_boot() {
  export RSE_LIB_FEATURES=$1
  if [[ $2 == xui ]]; then
    unset RSE_LIB_XUI RSE_LIB_XUI_MO
  else
    export RSE_LIB_XUI=off RSE_LIB_XUI_MO=off
  fi
  "${boot_gradle[@]}" bootWithCCD >"$log" 2>&1 &
  boot=$!

  local deadline=$((SECONDS + 2400))
  until grep -q 'Cftlib application .* is ready \*\*\*\* 0 remaining' "$log" \
    && { [[ $2 != xui ]] || grep -q 'xui-manage-cases: listening on port' "$log"; }; do
    kill -0 "$boot" 2>/dev/null || fail "gradle exited before cftlib was ready"
    (( SECONDS < deadline )) || fail "timed out"
    sleep 5
  done

  stop_boot
  wait "$boot" || true
}

warm_boot "$warm_features" xui

rm -rf "$HOME"/.cftlib/xui/*.pid "$HOME"/.cftlib/xui/*.lock
rm -rf /app/build/cftlib /tmp/warm-boot.log

# The hearings services' jars are resolved by manifest tasks that only a boot with the hearings feature runs, and the
# emulator config resolves the test runtime classpath, so both run here for the app image's --offline build.
RSE_LIB_FEATURES="$features" "${boot_gradle[@]}" "${hearing_manifests[@]}" writeServiceBusConfig

# Only the caches in $HOME are kept; the app image copies its own commit in.
find /app -mindepth 1 -delete
