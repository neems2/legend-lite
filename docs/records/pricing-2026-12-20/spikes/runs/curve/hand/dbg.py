import os, sys, duckdb
HERE = os.path.dirname(os.path.abspath(__file__)); sys.path.insert(0, HERE)
sys.path.insert(0, os.path.join(HERE, "..", "..", "..", "pr404-wt", "docs", "records", "pricing-2026-12-20", "spikes", "scripts"))
from curve_setup_tables import setup
import variants
c = duckdb.connect(); c.execute("SET disabled_optimizers = 'projection_pullup'"); c.execute("SET threads = 4")
setup(c, "/home/user/legend-lite/core/src/test/resources/pricing-spike")
c.execute("""INSERT INTO quotes SELECT CAST(g AS INT), "qcurve", "qk", "q" + CAST(((g) % 11) - 5 AS DOUBLE) * CAST(0.0001220703125 AS DOUBLE)
      + CAST(((g * 7 + "qk" * 3 + CASE WHEN "qcurve" = 'EUR_D' THEN 0 ELSE 1 END) % 13) - 6 AS DOUBLE) * CAST(0.000030517578125 AS DOUBLE)
      FROM quotes_base, range(1, 1000) gen(g)""")
for n, sql in variants.lite():
    c.execute("CREATE TEMP TABLE %s AS %s" % (("L" + n) if n in ("__let15", "__let18", "knots_out") else n, sql.replace("__let15", "L__let15").replace("__let18", "L__let18") if n not in ("__let15",) else sql))
c.execute("CREATE TEMP TABLE F15 AS " + variants.fat_rec("__let13", "__let14", 4))
c.execute("CREATE TEMP TABLE F15b AS " + variants.fat_rec("__let13", "__let14", 1))
print(c.execute("""SELECT a.k, a.zp, b.zp, a.zp - b.zp FROM (SELECT * FROM L__let15 WHERE it = 0) a JOIN (SELECT * FROM F15 WHERE it = 0) b USING (sid, curve, k)
  WHERE a.zp <> b.zp ORDER BY a.k LIMIT 8""").fetchall())
print(c.execute("SELECT k, max(it) FROM L__let15 GROUP BY k ORDER BY k").fetchall())
c.execute("CREATE TEMP TABLE F18 AS " + variants.fat_rec("__let17", "__let14", 4))
print("EUR_3M", c.execute("""SELECT count(*), max(abs(a.zp - b.zp)) FROM (SELECT * FROM L__let18 WHERE it = 0) a JOIN (SELECT * FROM F18 WHERE it = 0) b USING (sid, curve, k) WHERE a.zp <> b.zp""").fetchall())
print("EUR_D", c.execute("""SELECT count(*), max(abs(a.zp - b.zp)) FROM (SELECT * FROM L__let15 WHERE it = 0) a JOIN (SELECT * FROM F15 WHERE it = 0) b USING (sid, curve, k) WHERE a.zp <> b.zp""").fetchall())
print(c.execute("SELECT count(*) FROM L__let15").fetchall(), c.execute("SELECT count(*) FROM F15").fetchall(), c.execute("SELECT count(*) FROM F15b").fetchall())
