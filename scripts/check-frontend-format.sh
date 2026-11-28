#!/usr/bin/env bash
# Check changed frontend sources without reformatting the historical baseline.
set -euo pipefail
cd "$(dirname "$0")/.."
base=${PR_BASE_SHA:-}
if [[ -z "$base" ]]; then
  base=$(git merge-base HEAD origin/main)
  if [[ "$base" == "$(git rev-parse HEAD)" ]]; then
    base=$(git rev-parse HEAD^)
  fi
fi
git diff --name-only --diff-filter=ACMRT -z "$base" -- frontend/src frontend/vite.config.ts frontend/package.json frontend/tsconfig.json |
  while IFS= read -r -d '' file; do
    case "$file" in
      *.ts|*.tsx|*.css|*.json|*.js|*.jsx|*.html)
        frontend/node_modules/.bin/prettier --check "$file"
        ;;
    esac
  done
