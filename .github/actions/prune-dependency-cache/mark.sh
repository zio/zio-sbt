#!/usr/bin/env bash
set -eo pipefail

for dir in "${COURSIER_CACHE:-$HOME/.cache/coursier/v1}" "$HOME/.ivy2/cache"; do
  if [ -d "$dir" ]; then
    find "$dir" -type f -exec touch -a -d '2000-01-01T00:00:00Z' {} +
  fi
done
touch "$RUNNER_TEMP/dependency-cache-marker"
