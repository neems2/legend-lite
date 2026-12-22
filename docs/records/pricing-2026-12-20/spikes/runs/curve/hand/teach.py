import os, sys, duckdb
HERE = os.path.dirname(os.path.abspath(__file__)); sys.path.insert(0, HERE)
sys.path.insert(0, os.path.join(HERE, "..", "..", "..", "pr404-wt", "docs", "records", "pricing-2026-12-20", "spikes", "scripts"))
from curve_setup_tables import setup
import variants
c = duckdb.connect(); c.execute("SET disabled_optimizers = 'projection_pullup'")
setup(c, "/home/user/legend-lite/core/src/test/resources/pricing-spike")
for n, sql in variants.lite():
    c.execute("CREATE TEMP TABLE %s AS %s" % (n, sql))
print(c.execute("SELECT ik, ilabel FROM __let4 WHERE icurve = 'EUR_D' ORDER BY ik").fetchall())
print(c.execute("SELECT qk, q FROM quotes WHERE sid = 0 AND qcurve = 'EUR_D' ORDER BY qk").fetchall())
for r in c.execute("SELECT k, it, u - dl AS x, dl FROM __let15 WHERE sid = 0 AND k IN (6, 7) ORDER BY k, it").fetchall():
    print(r)
print(c.execute("SELECT count(*) FROM __let15 WHERE sid = 0").fetchall())
