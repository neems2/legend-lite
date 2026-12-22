import os, sys, duckdb
HERE = os.path.dirname(os.path.abspath(__file__)); sys.path.insert(0, HERE)
sys.path.insert(0, os.path.join(HERE, "..", "..", "..", "pr404-wt", "docs", "records", "pricing-2026-12-20", "spikes", "scripts"))
from curve_setup_tables import setup
import variants
c = duckdb.connect(); c.execute("SET disabled_optimizers = 'projection_pullup'")
setup(c, "/home/user/legend-lite/core/src/test/resources/pricing-spike")
for n, sql in variants.lean3():
    c.execute("CREATE TEMP TABLE %s AS %s" % (n, sql))
print(c.execute("SELECT count(*) FROM __let18").fetchall())
print(c.execute("SELECT sid, k, it, u, dl, zp, zs0[1:3], q_1, anp FROM __let18 ORDER BY k, it LIMIT 8").fetchall())
print(c.execute("SELECT count(*) FROM zl").fetchall(), c.execute("SELECT count(*) FROM q4").fetchall(), c.execute("SELECT * FROM q3 LIMIT 3").fetchall())
