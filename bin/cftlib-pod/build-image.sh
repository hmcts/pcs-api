#!/usr/bin/env bash
# Builds the cftlib preview image in ACR: the base (Dockerfile.cftlib-base) when its tag is missing, then this commit's
# image on top of it. Run by Jenkinsfile_CNP in the background while the production image builds.
# Usage: build-image.sh <registry> <resource-group> <subscription> <image-tag> <features>
set -euo pipefail
registry=$1 group=$2 subscription=$3 tag=$4 features=$5
repository=pcs/api

base_key=$( { git ls-files -s -- build.gradle settings.gradle gradle.properties gradle Dockerfile.cftlib-base \
  bin/cftlib-pod/warm.sh; echo "$features"; } | sha256sum | cut -c1-16)
base_tag=cftlib-base-$base_key
base_image=$registry.azurecr.io/$repository:$base_tag

# The context is the commit itself, so the production build's own .dockerignore and the workspace's Gradle home are
# never involved.
context=$(mktemp -d)
trap 'rm -rf "$context"' EXIT
git archive HEAD | tar -x -C "$context"
cp Dockerfile.cftlib.dockerignore "$context/.dockerignore"

acr_build() {
  az acr build --no-format -r "$registry" -g "$group" --subscription "$subscription" "$@" "$context"
}

if az acr repository show -n "$registry" --subscription "$subscription" --image "$repository:$base_tag" >/dev/null 2>&1; then
  echo "cftlib base $base_tag exists"
else
  echo "building cftlib base $base_tag"
  acr_build -t "$repository:$base_tag" --build-arg "CFTLIB_FEATURES=$features" -f Dockerfile.cftlib-base
fi

echo "building $repository:$tag on $base_tag"
acr_build -t "$repository:$tag" --build-arg "CFTLIB_BASE=$base_image" --build-arg "CFTLIB_FEATURES=$features" \
  -f Dockerfile.cftlib
