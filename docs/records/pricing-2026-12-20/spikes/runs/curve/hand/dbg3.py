import os, sys, duckdb
HERE = os.path.dirname(os.path.abspath(__file__)); sys.path.insert(0, HERE)
sys.path.insert(0, os.path.join(HERE, "..", "..", "..", "pr404-wt", "docs", "records", "pricing-2026-12-20", "spikes", "scripts"))
from curve_setup_tables import setup
import variants
c = duckdb.connect(); c.execute("SET disabled_optimizers = 'projection_pullup'")
setup(c, "/home/user/legend-lite/core/src/test/resources/pricing-spike")
d = dict(variants.PARTS)
for n, sql in variants.lite():
    c.execute("CREATE TEMP TABLE %s AS %s" % (n, sql))
q = lambda s: c.execute(s).fetchall()
for t in ("__let5", "__let6", "__let7", "__let8", "__let11", "__let12"):
    print(t, [x[0] + ":" + x[1] for x in q("DESCRIBE " + t)])
print("FIXED coupons per swap k:", q("SELECT k, count(*) FROM __let5 WHERE ikind = 'SWAP' AND kind = 'FIXED' GROUP BY k ORDER BY k"))
print("__let5 kinds:", q("SELECT curve, ikind, kind, count(*) FROM __let5 GROUP BY ALL ORDER BY ALL"))
print("__let7:", q("SELECT * FROM __let7 ORDER BY ALL"))
print("f1 terms:", q("""SELECT t152.k, t154.fk, count(*) FROM (SELECT * FROM __let6 t150 JOIN __let8 t151 ON t150.curve = t151.pc AND t150.k = t151.pk WHERE t150.mat <= t151.pp) t152
   JOIN (SELECT curve AS fc, k AS fk, v AS fv, mat AS fmat FROM __let7) t154 ON t152.curve = t154.fc AND t152.v = t154.fv AND t152.mat = t154.fmat GROUP BY ALL ORDER BY ALL"""))
print("__let8 EUR_D:", q("SELECT pc, pk, interp, pdate, tk, pp, tp, tpp FROM __let8 WHERE pc = 'EUR_D' ORDER BY pk")[:3])
print("distinct DF dates:", q("SELECT count(DISTINCT pay) FROM __let5 WHERE ikind = 'SWAP'"))
print("FLT terms dates in pay set:", q("SELECT count(*), count(DISTINCT dp) FROM __let11 WHERE role = 'FLT'"))
