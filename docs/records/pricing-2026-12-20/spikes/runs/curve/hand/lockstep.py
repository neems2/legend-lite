"""Are the quote sets in step? Per curve, rows by (k, it) in the recursion's output: one count per pair means every quote
set took the same rounds for every knot."""
import os, sys, duckdb
HERE = os.path.dirname(os.path.abspath(__file__)); sys.path.insert(0, HERE)
sys.path.insert(0, os.path.join(HERE, "..", "..", "..", "pr404-wt", "docs", "records", "pricing-2026-12-20", "spikes", "scripts"))
from curve_setup_tables import setup
import variants
n = int(sys.argv[2]); c = duckdb.connect(); c.execute("SET disabled_optimizers = 'projection_pullup'")
setup(c, "/home/user/legend-lite/core/src/test/resources/pricing-spike")
c.execute("DELETE FROM quotes"); c.execute("INSERT INTO quotes SELECT * FROM quotes_base")
c.execute("""INSERT INTO quotes SELECT CAST(g AS INT), "qcurve", "qk", "q" + CAST(((g) % 11) - 5 AS DOUBLE) * CAST(0.0001220703125 AS DOUBLE)
      + CAST(((g * 7 + "qk" * 3 + CASE WHEN "qcurve" = 'EUR_D' THEN 0 ELSE 1 END) % 13) - 6 AS DOUBLE) * CAST(0.000030517578125 AS DOUBLE)
      FROM quotes_base, range(1, N_) gen(g)""".replace("N_", str(n)))
for tname, sql in getattr(variants, sys.argv[1])():
    c.execute("CREATE TEMP TABLE %s AS %s" % (tname, sql))
for t in ("__let15", "__let18"):
    print(t, c.execute("SELECT k, it, count(*) FROM %s GROUP BY k, it ORDER BY k, it" % t).fetchall())
