#!/usr/bin/env bash
# Runs on the sandbox VM: analyses /tmp/paper-scan-<name>.pdf with prebuilt-layout and prints the full result JSON.
# The token comes from IMDS for the VM's user-assigned identity and is never printed.
set -euo pipefail

name="$1"
endpoint="${DI_ENDPOINT:-https://pcs-paper-scan-di-sbox.cognitiveservices.azure.com}"
client_id="${DI_CLIENT_ID:-f2842997-5cf3-4f9f-b1d5-c1ff7d0f824f}"
api_version="2024-11-30"
pdf="/tmp/paper-scan-$name.pdf"
work="$(mktemp -d)"
trap 'rm -rf "$work" "$pdf"' EXIT

token="$(curl -sf -H Metadata:true \
  "http://169.254.169.254/metadata/identity/oauth2/token?api-version=2018-02-01&resource=https://cognitiveservices.azure.com&client_id=$client_id" \
  | jq -r .access_token)"
[[ -n "$token" && "$token" != null ]] || { echo "no token from IMDS" >&2; exit 1; }

{ printf '{"base64Source":"'; base64 -w0 "$pdf"; printf '"}'; } > "$work/body.json"

status="$(curl -sS -o "$work/start.json" -D "$work/headers" -w '%{http_code}' -X POST \
  "$endpoint/documentintelligence/documentModels/prebuilt-layout:analyze?api-version=$api_version&features=keyValuePairs" \
  -H "Authorization: Bearer $token" -H 'Content-Type: application/json' --data-binary "@$work/body.json")"
if [[ "$status" != 202 ]]; then
  echo "analyze returned $status: $(cat "$work/start.json")" >&2
  exit 1
fi
location="$(grep -i '^operation-location:' "$work/headers" | cut -d' ' -f2- | tr -d '\r')"

for _ in $(seq 1 150); do
  sleep 2
  curl -sS -o "$work/result.json" -H "Authorization: Bearer $token" "$location"
  state="$(jq -r .status "$work/result.json")"
  case "$state" in
    succeeded) cat "$work/result.json"; exit 0 ;;
    failed) echo "analysis failed: $(jq -c .error "$work/result.json")" >&2; exit 1 ;;
  esac
done
echo "analysis still $state after 5 minutes" >&2
exit 1
