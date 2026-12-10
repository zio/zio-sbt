#!/usr/bin/env bash
set -eo pipefail

marker="$RUNNER_TEMP/dependency-cache-marker"
[ -f "$marker" ] || exit 0
for dir in "${COURSIER_CACHE:-$HOME/.cache/coursier/v1}" "$HOME/.ivy2/cache"; do
  [ -d "$dir" ] || continue
  used="$(mktemp)"
  find "$dir" -type f -anewer "$marker" -printf '%h\n' | sort -u > "$used"
  if [ ! -s "$used" ]; then
    echo "No file in $dir was read (or access times aren't tracked), so nothing is pruned there."
    continue
  fi
  before="$(du -sh "$dir" | cut -f1)"
  find "$dir" -type f ! -anewer "$marker" -printf '%h\n' | sort -u | comm -23 - "$used" |
    while IFS= read -r unused; do find "$unused" -maxdepth 1 -type f -delete; done
  find "$dir" -mindepth 1 -type d -empty -delete
  echo "Pruned $dir: $before -> $(du -sh "$dir" | cut -f1)"
done
