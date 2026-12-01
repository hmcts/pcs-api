#!/usr/bin/env bash
# Entrypoint of the single-pod preview image: pcs-api running under cftlib, with embedded postgres,
# the elasticsearch stub, the IDAM and S2S simulators and XUI, all in this container. Camunda,
# wa-workflow-api and wa-task-monitor run as sibling containers in the same pod and are reached
# on localhost.
set -euo pipefail
cd /app

export RSE_LIB_DEPENDENCY_MODE=process
export PCS_CFTLIB_NO_COMPOSE=true

pod_ip=${POD_IP:-$(hostname -I | awk '{print $1}')}

# The simulator answers OIDC discovery with its public URLs only to callers outside its own network,
# decided by comparing the first octet of the caller with that of the hostname's address. XUI needs the
# public URLs for the browser redirect while every service inside the cftlib JVM needs the internal
# ones, so XUI is pointed at the simulator through the pod address rather than loopback.
export RSE_LIB_XUI_ENV_SERVICES_IDAM_API_URL=${RSE_LIB_XUI_ENV_SERVICES_IDAM_API_URL:-http://${pod_ip}:5062}

export FEATURE_WORKALLOCATION_ENABLED=${FEATURE_WORKALLOCATION_ENABLED:-true}
export XUI_DOCUMENTS_API_V2=${XUI_DOCUMENTS_API_V2:-http://localhost:4455}
export CAMUNDA_URL=${CAMUNDA_URL:-http://localhost:8999/engine-rest}
export SIMULATOR_LOGIN_SINGLE_SIGN_ON=${SIMULATOR_LOGIN_SINGLE_SIGN_ON:-false}

# No Docmosis or document store is available in the pod, so document generation is answered by the wiremock stubs
# in /app/wiremock. The cftlib doc assembly service would need both.
export DOC_ASSEMBLY_URL=${DOC_ASSEMBLY_URL:-http://localhost:8083}

java -Xmx128m -jar /opt/wiremock/wiremock-standalone.jar --port 8083 --root-dir /app/wiremock \
  --global-response-templating >/tmp/wiremock.log 2>&1 &

/app/bin/cftlib-pod/wa-bootstrap.sh &

exec ./gradlew --offline --no-daemon --console=plain bootWithCCD
