"""Run a variant's structural statements and dump the knot rows (kd for EUR_D, k3 for EUR_3M) as JSON, for the
unrolled experiment's literals."""
import os, sys, json, duckdb
HERE = os.path.dirname(os.path.abspath(__file__)); sys.path.insert(0, HERE)
sys.path.insert(0, os.path.join(HERE, "..", "..", "..", "pr404-wt", "docs", "records", "pricing-2026-12-20", "spikes", "scripts"))
from curve_setup_tables import setup
import variants
c = duckdb.connect(); c.execute("SET disabled_optimizers = 'projection_pullup'")
setup(c, "/home/user/legend-lite/core/src/test/resources/pricing-spike")
c.execute("DELETE FROM quotes"); c.execute("INSERT INTO quotes SELECT * FROM quotes_base")
want = {"kd", "k3"}
for tname, sql in variants.lean6n():
    if tname in ("__let15", "__let18", "knots_out"):
        continue
    if tname in ("zl",):
        continue
    c.execute("CREATE TEMP TABLE %s AS %s" % (tname, sql))
out = {}
for t in sorted(want):
    cur = c.execute("SELECT * FROM %s ORDER BY k" % t)
    cols = [d[0] for d in cur.description]
    out[t] = [dict(zip(cols, [v if not hasattr(v, "isoformat") else str(v) for v in r])) for r in cur.fetchall()]
json.dump(out, open(os.path.join(HERE, "struct.json"), "w"), indent=0)
print({t: (len(v), len(v[0])) for t, v in out.items()})
print(out["kd"][0])
print({k: v for k, v in out["k3"][4].items() if v is not None})
