#!/bin/bash
# The rights between teams on lite's own DuckDB server, with three people who sign in to it (duckserver.py): about a minute.
#   duckserver.sh <a checkout of the repository> <the package that play.sh was given>
# It plays the desk's week on a DuckDB file (play.sh has made the Python environment), keeps the file, starts the server on it with Bazel, asks, and stops it.
set -u; here=$(cd "$(dirname "$0")" && pwd); at=$(cd "${1:?a checkout}" && pwd); from=${2:?the package}; W=${STORY_WORK:-/tmp/legend-lite-story}
case $from in *.zip|*.whl) from=$W/pkg-$(sha256sum "$from" | cut -c1-12) ;; esac   # where play.sh unpacked it
export PACKAGE=$(cd "$from" && pwd); py=$W/venv/bin/python; port=${WAREHOUSE_PORT:-18765}; [ -x "$py" ] || { echo "run play.sh first: it makes $py"; exit 2; }
export STORY_WORK=$W/duckserver PYTHONDONTWRITEBYTECODE=1; mkdir -p "$STORY_WORK/data"; cd "$here"
KEEP=1 ON=duckdb env -u PYTHONPATH "$py" -W ignore s9.py > "$STORY_WORK/week.txt" 2>&1; mv "$STORY_WORK/files/week.duckdb" "$STORY_WORK/data/lake.duckdb" || exit 2
people=(--user platform:p1 --user risk_bob:p2 --user fin_cat:p3 --user risk_load:p4 --owner platform)
(cd "$at" && bazel run --noshow_progress --script_path="$STORY_WORK/start.sh" //warehouse:server > "$STORY_WORK/build.txt" 2>&1) || { tail -n 5 "$STORY_WORK/build.txt"; exit 2; }
"$STORY_WORK/start.sh" --port "$port" --data "$STORY_WORK/data" --catalog lake "${people[@]}" > "$STORY_WORK/server.txt" 2>&1 & its=$!
for _ in $(seq 90); do grep -q 'warehouse listening' "$STORY_WORK/server.txt" && break; kill -0 $its 2>/dev/null || break; sleep 1; done
env -u PYTHONPATH "$py" -W ignore duckserver.py; kill $its; wait $its 2>/dev/null; rm -rf "$STORY_WORK/data"
