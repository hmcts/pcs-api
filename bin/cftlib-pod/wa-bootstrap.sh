#!/usr/bin/env bash
# Runs beside cftlib in the preview pod: loads PCS's DMNs and the WA BPMN into Camunda once it is
# up, then keeps the WA termination job running, which nothing else triggers outside the
# cron-driven environments.
set -uo pipefail

CAMUNDA=${CAMUNDA_BASE_URL:-http://localhost:8999}
S2S=${S2S_URL_BASE:-http://localhost:8489}
MONITOR=${TASK_MONITOR_URL:-http://localhost:8077}
INTERVAL=${WA_TERMINATION_INTERVAL_SECONDS:-60}
export CAMUNDA_BASE_URL=$CAMUNDA S2S_URL_BASE=$S2S

log() { echo "[wa-bootstrap] $*"; }

wait_for() {
  local name=$1 url=$2 attempts=${3:-360}
  until curl -sf -o /dev/null "$url"; do
    attempts=$((attempts - 1))
    if (( attempts <= 0 )); then
      log "gave up waiting for $name at $url"
      return 1
    fi
    sleep 5
  done
  log "$name is up"
}

s2s_token() {
  curl -sf -X POST "$S2S/testing-support/lease" -H 'Content-Type: application/json' \
    -d "{\"microservice\":\"$1\"}"
}

wait_for "camunda" "$CAMUNDA/engine-rest/version" || exit 1
wait_for "s2s simulator" "$S2S/health" || exit 1

until /app/bin/wa/import-dmn-diagrams.sh /app local pcs pcs >/tmp/wa-dmn-import.log 2>&1; do
  log "DMN import failed, retrying"
  sleep 10
done
log "DMNs deployed"

until /app/bin/wa/import-wa-bpmn-diagram.sh /opt/wa-bpmn >/tmp/wa-bpmn-import.log 2>&1; do
  log "BPMN import failed, retrying"
  sleep 10
done
log "BPMN deployed"

wait_for "task monitor" "$MONITOR/health" || exit 1

while true; do
  token=$(s2s_token wa_task_management_api) || token=
  if [[ -n $token ]]; then
    curl -s -o /dev/null -X POST "$MONITOR/monitor/tasks/jobs" \
      -H "ServiceAuthorization: Bearer $token" -H 'Content-Type: application/json' \
      -d '{"job_details":{"name":"TERMINATION"}}' || true
  fi
  sleep "$INTERVAL"
done
