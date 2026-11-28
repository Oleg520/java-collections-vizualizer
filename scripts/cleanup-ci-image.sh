#!/usr/bin/env bash
# Remove only this job's disposable smoke resources and exact JCV outputs.
set -euo pipefail
cd "$(dirname "$0")/.."
[[ "${GITHUB_RUN_ID:-}" =~ ^[0-9]+$ ]]
[[ "${GITHUB_RUN_ATTEMPT:-}" =~ ^[0-9]+$ ]]
[[ "${GITHUB_SHA:-}" =~ ^[0-9a-f]{40}$ ]]
label="dev.collectionsviz.ci-run=$GITHUB_RUN_ID-$GITHUB_RUN_ATTEMPT"
containers=$(docker ps -aq --filter "label=$label")
if [[ -n "$containers" ]]; then
  xargs -r docker rm -f <<< "$containers"
fi
networks=$(docker network ls -q --filter "label=$label")
if [[ -n "$networks" ]]; then
  xargs -r docker network rm <<< "$networks"
fi
rm -rf -- release-bundle image-bundle
if docker image inspect "jcv-backend:$GITHUB_SHA" >/dev/null 2>&1; then
  docker image rm "jcv-backend:$GITHUB_SHA"
fi
