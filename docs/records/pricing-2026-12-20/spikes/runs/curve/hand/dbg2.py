import os, sys, duckdb
HERE = os.path.dirname(os.path.abspath(__file__)); sys.path.insert(0, HERE)
sys.path.insert(0, os.path.join(HERE, "..", "..", "..", "pr404-wt", "docs", "records", "pricing-2026-12-20", "spikes", "scripts"))
from curve_setup_tables import setup
import variants
c = duckdb.connect(); c.execute("SET disabled_optimizers = 'projection_pullup'")
setup(c, "/home/user/legend-lite/core/src/test/resources/pricing-spike")
for n, sql in variants.lite():
    c.execute("CREATE TEMP TABLE %s AS %s" % (n, sql))
q = lambda s: c.execute(s).fetchall()
print(q("DESCRIBE __let11")[:40])
print(q("SELECT curve, role, count(*), count(DISTINCT (k, j)), min(j), max(j) FROM __let11 GROUP BY ALL ORDER BY ALL"))
print(q("SELECT curve, k, j, count(*) FROM __let11 GROUP BY ALL HAVING count(*) > 1 ORDER BY ALL LIMIT 12"))
print(q("SELECT curve, k, count(DISTINCT j), count(*) FROM __let11 GROUP BY ALL ORDER BY ALL"))
