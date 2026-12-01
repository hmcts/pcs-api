#!/usr/bin/env bash
# Runs beside cftlib in the preview pod: loads PCS's DMNs and the WA BPMN into Camunda once it is
# up, then keeps the WA termination job running, which nothing else triggers outside the
# cron-driven environments. Nothing restarts this script, so it waits for each dependency
# indefinitely instead of giving up.
set -uo pipefail

CAMUNDA=${CAMUNDA_BASE_URL:-http://localhost:8999}
S2S=${S2S_URL_BASE:-http://localhost:8489}
MONITOR=${TASK_MONITOR_URL:-http://localhost:8077}
INTERVAL=${WA_TERMINATION_INTERVAL_SECONDS:-60}
export CAMUNDA_BASE_URL=$CAMUNDA S2S_URL_BASE=$S2S

log() { echo "[wa-bootstrap] $*"; }

wait_for() {
  local name=$1 url=$2 waited=0
  until curl -sf -o /dev/null "$url"; do
    sleep 5
    waited=$((waited + 5))
    if (( waited % 60 == 0 )); then
      log "still waiting for $name at $url (${waited}s)"
    fi
  done
  log "$name is up"
}

s2s_token() {
  curl -sf -X POST "$S2S/testing-support/lease" -H 'Content-Type: application/json' \
    -d "{\"microservice\":\"$1\"}"
}

wait_for "camunda" "$CAMUNDA/engine-rest/version"
wait_for "s2s simulator" "$S2S/health"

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

wait_for "task monitor" "$MONITOR/health"

while true; do
  if token=$(s2s_token wa_task_management_api) && [[ -n $token ]]; then
    curl -s -o /dev/null -X POST "$MONITOR/monitor/tasks/jobs" \
      -H "ServiceAuthorization: Bearer $token" -H 'Content-Type: application/json' \
      -d '{"job_details":{"name":"TERMINATION"}}' || log "termination job request failed"
  else
    log "could not lease an s2s token for the termination job"
  fi
  sleep "$INTERVAL"
done
