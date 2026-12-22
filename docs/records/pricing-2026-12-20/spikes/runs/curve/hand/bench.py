"""Hand-written SQL variants of spike 5's bootstrap on DuckDB: time each statement, check every knot against lite's.
usage: bench.py <variant> <quote sets> [threads] [repeat]
  variant: a function name in variants.py; 'lite' is lite's own SQL, each let stored as a table first."""
import os, sys, time
import duckdb
HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
sys.path.insert(0, os.path.join(HERE, "..", "..", "..", "pr404-wt", "docs", "records", "pricing-2026-12-20", "spikes", "scripts"))
from curve_setup_tables import setup
import variants

DATA = "/home/user/legend-lite/core/src/test/resources/pricing-spike"
name, n = sys.argv[1], int(sys.argv[2])
T = int(sys.argv[3]) if len(sys.argv) > 3 else 4
repeat = int(sys.argv[4]) if len(sys.argv) > 4 else 1
c = duckdb.connect()
c.execute("SET disabled_optimizers = 'projection_pullup'")   # as lite's DuckDB sessions run
c.execute("SET threads = %d" % T)
setup(c, DATA)
c.execute("DELETE FROM quotes")
c.execute("INSERT INTO quotes SELECT * FROM quotes_base")
if n > 1:
    c.execute("""INSERT INTO quotes SELECT CAST(g AS INT), "qcurve", "qk", "q" + CAST(((g) % 11) - 5 AS DOUBLE) * CAST(0.0001220703125 AS DOUBLE)
      + CAST(((g * 7 + "qk" * 3 + CASE WHEN "qcurve" = 'EUR_D' THEN 0 ELSE 1 END) % 13) - 6 AS DOUBLE) * CAST(0.000030517578125 AS DOUBLE)
      FROM quotes_base, range(1, N_) gen(g)""".replace("N_", str(n)))
stmts = getattr(variants, name)()
best = None
cpus = []
for rep in range(repeat):
    times = []
    c0 = time.process_time()
    t0 = time.perf_counter()
    for tname, sql in stmts:
        t1 = time.perf_counter()
        c.execute("CREATE OR REPLACE TEMP TABLE %s AS %s" % (tname, sql))
        times.append((tname, time.perf_counter() - t1))
    wall = time.perf_counter() - t0
    cpu = time.process_time() - c0
    cpus.append(cpu)
    if best is None or wall < best[0]:
        best = (wall, times)
    for tname, _ in stmts:
        if tname != "knots_out":
            c.execute("DROP TABLE IF EXISTS %s" % tname)
    if rep < repeat - 1:
        c.execute("DROP TABLE knots_out")
wall, times = best
rows = c.execute("SELECT count(*), sum(z) FROM knots_out").fetchone()
ref = os.path.join(HERE, "ref_%d.parquet" % n)
if name == "lite" and not os.path.exists(ref):
    c.execute("COPY (SELECT * FROM knots_out ORDER BY sid, curve, k) TO '%s' (FORMAT parquet)" % ref)
cmp = "no reference"
if os.path.exists(ref):
    d = c.execute("""SELECT count(*), max(abs(a.z - b.z)), count(*) FILTER (WHERE a.z IS DISTINCT FROM b.z)
        FROM read_parquet('%s') a FULL JOIN knots_out b USING (sid, curve, k)""" % ref).fetchone()
    cmp = "vs lite: %d knots, max |diff| %.3g, %d differ" % d
print("%s, %d quote sets, %d threads: %.2f s (best of %d; cpu best %.2f s); %d knots, sum %.12f; %s" % (name, n, T, wall, repeat, min(cpus), rows[0], rows[1], cmp))
for tname, t in times:
    if t >= 0.05:
        print("   %-12s %6.2f s" % (tname, t))
