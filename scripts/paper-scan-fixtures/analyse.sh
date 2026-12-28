#!/usr/bin/env bash
# Gets the real Document Intelligence (prebuilt-layout) result for each fixture scan, through the sandbox VM, which
# is the only machine that can reach the account's private endpoint.
#
#   ./analyse.sh                         every PDF in src/test/resources/paper-scans
#   ./analyse.sh handwritten             one scan, by name
#   ./analyse.sh --file x.pdf --name y   any PDF, saved as y.json
#
# Results go to wiremock/__files/document-intelligence/<name>.json, untrimmed.
set -euo pipefail

here="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
repo="$(cd "$here/../.." && pwd)"
scans="$repo/src/test/resources/paper-scans"
results="$repo/wiremock/__files/document-intelligence"
vm="${SANDBOX_VM_NAME:-pcs-paper-scan}"
sandbox_vm="${SANDBOX_VM:-$(command -v sandbox-vm || true)}"
[[ -x "$sandbox_vm" ]] || { echo "set SANDBOX_VM to the path of apps/pcs/.claude/scripts/sandbox-vm" >&2; exit 1; }

analyse() {
  local pdf="$1" name="$2"
  echo "$name: uploading $(du -k "$pdf" | cut -f1) KB" >&2
  "$sandbox_vm" ssh "$vm" "cat > /tmp/paper-scan-$name.pdf" < "$pdf"
  "$sandbox_vm" ssh "$vm" "bash -s -- $name" < "$here/remote-analyse.sh" > "$results/$name.json.part"
  jq -e '.status == "succeeded"' "$results/$name.json.part" > /dev/null
  mv "$results/$name.json.part" "$results/$name.json"
  echo "$name: $(jq '.analyzeResult | "\(.pages | length) pages, \(.tables | length) tables, \(.keyValuePairs | length) key-value pairs"' -r "$results/$name.json")" >&2
}

mkdir -p "$results"
if [[ "${1:-}" == --file ]]; then
  [[ "${3:-}" == --name && -n "${4:-}" ]] || { echo "usage: $0 --file <pdf> --name <name>" >&2; exit 2; }
  analyse "$2" "$4"
  exit 0
fi

names=("$@")
if [[ ${#names[@]} -eq 0 ]]; then
  for f in "$scans"/*.pdf; do names+=("$(basename "$f" .pdf)"); done
fi
for name in "${names[@]}"; do analyse "$scans/$name.pdf" "$name"; done
