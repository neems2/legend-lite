import os, sys, re, duckdb
HERE = os.path.dirname(os.path.abspath(__file__)); sys.path.insert(0, HERE)
sys.path.insert(0, os.path.join(HERE, "..", "..", "..", "pr404-wt", "docs", "records", "pricing-2026-12-20", "spikes", "scripts"))
from curve_setup_tables import setup
import variants
c = duckdb.connect(); c.execute("SET disabled_optimizers = 'projection_pullup'")
setup(c, "/home/user/legend-lite/core/src/test/resources/pricing-spike")
st = variants.lean3()
for n, sql in st:
    if n == "__let18":
        rec = sql; break
    c.execute("CREATE TEMP TABLE %s AS %s" % (n, sql))
m = re.search(r"WITH RECURSIVE __WALK0 AS \((SELECT .*?) UNION ALL (SELECT .*)\) SELECT \* FROM __WALK0\)$", rec, re.S)
seed, step = m.group(1), m.group(2)
c.execute("CREATE TEMP TABLE w0 AS " + seed)
r = c.execute(step.replace("__WALK0", "w0")).fetchall()
print(r[0][:9])
# the l0 columns
inner = step[step.index("FROM (") + 6:]
cols = c.execute("SELECT * FROM (" + step.replace("__WALK0", "w0") + ")").description
l0start = rec.index("SELECT *, CASE WHEN tau IS NOT NULL")
l0 = variants.L0_3.replace("__WALK0", "w0")
d = c.execute("SELECT * FROM (%s)" % l0)
names = [x[0] for x in d.description]; row = d.fetchall()[0]
print([(n, v) for n, v in zip(names, row) if v is None][:20])
print({n: v for n, v in zip(names, row) if n in ("k0", "sc", "tau", "q", "x0", "c_1", "c_2", "p_1", "b_1", "an", "f1")})
