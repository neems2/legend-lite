#!/bin/bash
# lite's Python tests of a checkout, by a package that is built already, without Bazel. At the root of a checkout or worktree:
#   python-tests.sh <a folder that holds legend_lite | a .whl | CI's artifact .zip> test_teams [test_graphs_postgres.<Class>.<test> ...]
# The package must be of the same commit as the tests, or of one with the same code. The tests with _postgres in their name start a Postgres
# of their own as the machine's postgres user. A live Snowflake test: LEGENDLITE_PCT_CLOUD_PROPERTIES=<the properties file> before it.
set -u; W=${PYTHON_TESTS_WORK:-/tmp/legend-lite-python-tests}; mkdir -p "$W"; from=${1:?the package}; shift; wt=$(pwd)
case $from in
  *.zip|*.whl) p=$W/pkg-$(sha256sum "$from" | cut -c1-12)
    [ -d "$p/legend_lite" ] || { mkdir -p "$p"; python3 -I - "$from" "$p" <<'P' || exit 2
import io, sys, zipfile
z = zipfile.ZipFile(sys.argv[1]); inner = [n for n in z.namelist() if n.endswith('.whl')]
(zipfile.ZipFile(io.BytesIO(z.read(inner[0]))) if inner else z).extractall(sys.argv[2])
P
    } ;;
  *) p=$(cd "$from" && pwd) ;;
esac
py=$W/venv/bin/python
[ -x "$py" ] || { python3 -m venv "$W/venv" && "$W/venv/bin/pip" -q install --disable-pip-version-check duckdb==2.0.1 'psycopg[binary]==3.3.11' snowflake-connector-python==5.4.0 pandas pyarrow anywidget || exit 2; }
mkdir -p "$W/stub"; cat > "$W/stub/postgres_server.py" <<'P'
"""What Bazel's own postgres_server.py gives the tests: a fresh cluster, run as the machine's postgres user."""
import contextlib, glob, os, shutil, socket, subprocess, tempfile
USER = "postgres"
BIN = sorted(glob.glob("/usr/lib/postgresql/*/bin"))[-1]
AS = ["setpriv", "--reuid=postgres", "--regid=postgres", "--init-groups"] if os.getuid() == 0 else []
@contextlib.contextmanager
def postgres():
    folder = tempfile.mkdtemp(prefix="pgt", dir="/tmp"); c = f"{folder}/c"
    if AS: shutil.chown(folder, "postgres", "postgres")
    run = lambda *a, **k: subprocess.run([*AS, *a], stdout=subprocess.DEVNULL, cwd="/tmp", **k)
    run(f"{BIN}/initdb", "-D", c, "-U", USER, "-A", "trust", "-E", "UTF8", "--no-locale", "--no-sync", check=True)
    with socket.create_server(("127.0.0.1", 0)) as free: port = free.getsockname()[1]
    subprocess.run([*AS, "tee", "-a", f"{c}/postgresql.conf"], input=f"listen_addresses='127.0.0.1'\nunix_socket_directories=''\nfsync=off\nTimeZone='UTC'\nport={port}\n".encode(), stdout=subprocess.DEVNULL, cwd="/tmp", check=True)
    run(f"{BIN}/pg_ctl", "-D", c, "-l", f"{folder}/log", "-w", "start", check=True)
    try: yield port
    finally: run(f"{BIN}/pg_ctl", "-D", c, "-m", "immediate", "stop"); shutil.rmtree(folder, ignore_errors=True)
P
export PYTHONDONTWRITEBYTECODE=1 LEGEND_LITE_TYPED_ANSWERS=$wt/engine-client/test/fixtures/typed-answers.json
cd "$wt/python/tests" && PYTHONPATH=$W/stub:$p:$wt/python/tests exec "$py" -P -W ignore -m unittest "$@"
