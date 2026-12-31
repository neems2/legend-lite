#!/bin/bash
# Plays the desk's week (s9.py) against one build of lite, on each database named, at the same time:
#   play.sh <a folder that holds legend_lite | a .whl | CI's artifact .zip> [duckdb] [postgres] [snowflake]
# With no database named: duckdb and postgres. Each line is one thing a person does: PASS, FAIL, BY A COPY where it stands on a copy that
# somebody made by hand, or NOT HERE where that database cannot do it. All four count, so that every database is out of the same 55, and only PASS
# is passed. Exit code 0 where every step passed.
# STORY_WORK (/tmp/legend-lite-story) gets everything made here: the Python environment, the files, <database>.txt. The Postgres cluster is in
# /tmp/legend-lite-story-postgres-<port>, where the postgres user may go; it stays up for the next run (pg_ctl -D <there> stop).
# DuckDB and Postgres take about a minute, Snowflake about 20. Snowflake reads the properties file that LEGENDLITE_PCT_CLOUD_PROPERTIES
# names (tools/cloud-lane-credentials.sh snowflake writes it), works in schemas and roles named LITE_WEEK_..., all inside the test database, and drops
# them at its end.
set -u; here=$(cd "$(dirname "$0")" && pwd); export STORY_WORK=${STORY_WORK:-/tmp/legend-lite-story} STORY_PG_PORT=${STORY_PG_PORT:-15499}; W=$STORY_WORK; mkdir -p "$W"
from=${1:?the package under trial: a folder that holds legend_lite, a .whl, or the artifact .zip of a CI run}; shift
case $from in
  *.zip|*.whl) p=$W/pkg-$(sha256sum "$from" | cut -c1-12)
    if [ ! -d "$p/legend_lite" ]; then mkdir -p "$p"; python3 -I - "$from" "$p" <<'P' || exit 2
import io, sys, zipfile
z = zipfile.ZipFile(sys.argv[1]); inner = [n for n in z.namelist() if n.endswith('.whl')]
(zipfile.ZipFile(io.BytesIO(z.read(inner[0]))) if inner else z).extractall(sys.argv[2])
P
    fi ;;
  *) p=$from ;;
esac
export PACKAGE=$(cd "$p" && pwd); [ -d "$PACKAGE/legend_lite" ] || { echo "no legend_lite in $PACKAGE"; exit 2; }
py=$W/venv/bin/python
[ -x "$py" ] || { python3 -m venv "$W/venv" && "$W/venv/bin/pip" -q install --disable-pip-version-check duckdb==2.0.1 'psycopg[binary]==3.3.11' snowflake-connector-python==5.4.0 || exit 2; }
[ $# = 0 ] && set -- duckdb postgres
for d in "$@"; do [ "$d" = postgres ] || continue
  b=$(ls -d /usr/lib/postgresql/*/bin | sort -V | tail -1); c=/tmp/legend-lite-story-postgres-$STORY_PG_PORT
  "$b/pg_isready" -q -h 127.0.0.1 -p "$STORY_PG_PORT" && continue
  as() { if [ "$(id -u)" = 0 ]; then (cd / && setpriv --reuid=postgres --regid=postgres --init-groups "$@"); else "$@"; fi; }   # Postgres does not run as root
  if [ ! -f "$c/PG_VERSION" ]; then mkdir -p "$c"; [ "$(id -u)" = 0 ] && chown postgres:postgres "$c"
    as "$b/initdb" -D "$c" -U postgres --auth=trust -E UTF8 --locale=C.UTF-8 > "$W/initdb.txt" 2>&1 || { tail -n 5 "$W/initdb.txt"; exit 2; }
    printf "listen_addresses='127.0.0.1'\nport=%s\nunix_socket_directories=''\nfsync=off\nTimeZone='UTC'\n" "$STORY_PG_PORT" | as tee -a "$c/postgresql.conf" > /dev/null; fi
  as "$b/pg_ctl" -D "$c" -l "$c/log" -w start > /dev/null || { tail -n 5 "$c/log"; exit 2; }
done
bad=0; ids=()
for d in "$@"; do (cd "$here" && ON=$d PYTHONDONTWRITEBYTECODE=1 env -u PYTHONPATH "$py" -W ignore s9.py > "$W/$d.txt" 2>&1) & ids+=($!); done
for i in "${ids[@]}"; do wait "$i" || bad=1; done
for d in "$@"; do echo "$W/$d.txt: $(grep -aE ' of [0-9]+ passed' "$W/$d.txt" | tail -n 1)"; done; exit $bad
