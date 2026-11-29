#!/bin/sh
# Release packaging requires the exact tag dispatch commit.
set -eu
cd "$(dirname "$0")/.."
case "${GITHUB_REF:-}" in
  refs/tags/*) ;;
  *) echo 'Dispatch from a release tag only' >&2; exit 1 ;;
esac
[ -n "${GITHUB_SHA:-}" ] || { echo 'Dispatch SHA required' >&2; exit 1; }
exec sh scripts/git-version.sh
