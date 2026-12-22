"""Profile one statement of a variant: run the statements before it, then EXPLAIN ANALYZE it.
usage: prof1.py <variant> <quote sets> <table> [threads]"""
import os, sys, duckdb, json
HERE = os.path.dirname(os.path.abspath(__file__)); sys.path.insert(0, HERE)
sys.path.insert(0, os.path.join(HERE, "..", "..", "..", "pr404-wt", "docs", "records", "pricing-2026-12-20", "spikes", "scripts"))
from curve_setup_tables import setup
import variants
name, n, target = sys.argv[1], int(sys.argv[2]), sys.argv[3]
T = int(sys.argv[4]) if len(sys.argv) > 4 else 4
c = duckdb.connect(); c.execute("SET disabled_optimizers = 'projection_pullup'"); c.execute("SET threads = %d" % T)
setup(c, "/home/user/legend-lite/core/src/test/resources/pricing-spike")
c.execute("DELETE FROM quotes"); c.execute("INSERT INTO quotes SELECT * FROM quotes_base")
c.execute("""INSERT INTO quotes SELECT CAST(g AS INT), "qcurve", "qk", "q" + CAST(((g) % 11) - 5 AS DOUBLE) * CAST(0.0001220703125 AS DOUBLE)
      + CAST(((g * 7 + "qk" * 3 + CASE WHEN "qcurve" = 'EUR_D' THEN 0 ELSE 1 END) % 13) - 6 AS DOUBLE) * CAST(0.000030517578125 AS DOUBLE)
      FROM quotes_base, range(1, N_) gen(g)""".replace("N_", str(n)))
for tname, sql in getattr(variants, name)():
    if tname == target:
        c.execute("PRAGMA enable_profiling = 'json'"); c.execute("PRAGMA profiling_output = '%s/prof_out.json'" % HERE)
        c.execute("CREATE TEMP TABLE %s AS %s" % (tname, sql))
        c.execute("PRAGMA disable_profiling")
        break
    c.execute("CREATE TEMP TABLE %s AS %s" % (tname, sql))
p = json.load(open(os.path.join(HERE, "prof_out.json")))
ops = []
def walk(node, depth):
    t = node.get("timing", 0.0) or 0.0
    ops.append((t, depth, node.get("name", "?").strip(), node.get("intermediate_rows", 0), node.get("extra_info") or {}))
    for ch in node.get("children", []): walk(ch, depth + 1)
for ch in p["operator"]: walk(ch, 0)
print("total %.2f s, cpu %.2f s, rows through operators %d" % (p["query"]["total_time"], p["query"]["cpu_time"], p["query"]["total_intermediate_rows"]))
for t, d, nm, card, ex in sorted(ops, key=lambda o: -o[0])[:16]:
    info = {k: (v if len(str(v)) < 100 else str(v)[:100] + "...") for k, v in ex.items() if k in ("Join Type", "Conditions", "Groups", "Aggregates", "Estimated Cardinality", "Table", "Function")}
    print("%6.3f s  d%-2d %-22s rows %-10s %s" % (t, d, nm, card, info))
