"""Where does the narrow fold's EUR_D time go? 100,000 quote sets, one thread: the fold with 0 to 4 Newton steps a knot."""
import sys, time
sys.path.insert(0, "/tmp/claude-0/s/192911261376/scratchpad/spikes/curve/hand")
sys.path.insert(0, "/tmp/claude-0/s/192911261376/scratchpad/pr404-wt/docs/records/pricing-2026-12-20/spikes/scripts")
import duckdb
from curve_setup_tables import setup
import variants, fold2 as F2
c = duckdb.connect(); c.execute("SET disabled_optimizers = 'projection_pullup'"); c.execute("SET threads = 1")
setup(c, "/tmp/claude-0/s/192911261376/scratchpad/pr404-wt/docs/records/pricing-2026-12-20/spikes/data")
c.execute("DELETE FROM quotes"); c.execute("INSERT INTO quotes SELECT * FROM quotes_base")
c.execute("""INSERT INTO quotes SELECT CAST(g AS INT), "qcurve", "qk", "q" + CAST(((g) % 11) - 5 AS DOUBLE) * CAST(0.0001220703125 AS DOUBLE)
      + CAST(((g * 7 + "qk" * 3 + CASE WHEN "qcurve" = 'EUR_D' THEN 0 ELSE 1 END) % 13) - 6 AS DOUBLE) * CAST(0.000030517578125 AS DOUBLE)
      FROM quotes_base, range(1, 100000) gen(g)""")
for n, sql in variants.fold2():
    if n in ("zd", "z3", "knots_out"):
        continue
    c.execute("CREATE TEMP TABLE %s AS %s" % (n, sql))
def t(label, sql):
    best = 1e9
    for _ in range(2):
        t0 = time.perf_counter(); c.execute("CREATE OR REPLACE TEMP TABLE x AS " + sql); best = min(best, time.perf_counter() - t0)
    print("%-44s %.2f s" % (label, best))
for M in (0, 1, 2, 4):
    sql = F2.eur_d(M).replace(F2.NOCONV, "sv.x")   # timing only: fewer steps do not converge
    if M == 0:
        sql = sql.replace("list_reduce(range(0), lambda st, i:", "list_reduce(CAST([] AS INT[]), lambda st, i:")
    t("EUR_D fold, %d Newton steps a knot" % M, sql)
t("EUR_D fold, the state only (no lets)", "SELECT sid, list_reduce(KD, lambda ac, kn: {x: ac.x, zp: ac.x, zpp: ac.zp, ps: ac.ps, qp: qdl[kn.k], zs: list_append(ac.zs, ac.x)}, "
  "{x: qdl[1], zp: 0.0E0, zpp: 0.0E0, ps: 1.0E0, qp: qdl[1], zs: [0.0E0]}).zs AS zs0 FROM qw CROSS JOIN (SELECT list(d ORDER BY d.k) AS KD FROM kdl d)")
t("EUR_D fold, state, no zs list", "SELECT sid, list_reduce(KD, lambda ac, kn: {x: ac.x + 1.0E0, zp: ac.x, zpp: ac.zp, ps: ac.ps, qp: qdl[kn.k]}, "
  "{x: qdl[1], zp: 0.0E0, zpp: 0.0E0, ps: 1.0E0, qp: qdl[1]}).x AS z FROM qw CROSS JOIN (SELECT list(d ORDER BY d.k) AS KD FROM kdl d)")
