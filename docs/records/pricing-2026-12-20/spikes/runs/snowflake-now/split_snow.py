"""split_snow.py: 100,004 trades priced again on Snowflake when the curves have moved, from the book's dates and amounts kept in tables
(the hand-written split of duckdb_speed/stored.py, in Snowflake's SQL). Answers compared with DuckDB's, trade by trade."""
import sys, re, uuid, time, json
sys.argv = ['x', '1', '100', '1']
S = '/tmp/claude-0/s/192911261376/scratchpad'; P = S + '/better/split'
exec(open(S + '/probe/sfb/bench.py').read().rsplit('main()', 1)[0])
types = json.load(open(P + '/types.json')); want = dict((a, b) for a, b in json.load(open(P + '/answer.json')))
W = "OVER (PARTITION BY c.cid ORDER BY n.t)"
def wall(sql): return "SELECT * EXCLUDE (o_, c_) FROM (SELECT x.*, 1 AS d_ FROM (" + sql + ") AS x) UNPIVOT INCLUDE NULLS (o_ FOR c_ IN (d_))"
def again(walls):
    w = wall if walls else (lambda s: s)
    return "WITH nodes AS (" + w("""SELECT c.cid, c.interp, c.extrap, n.t, n.z, n.z * n.t AS y, lag(n.t) {W} AS t0, lag(n.z) {W} AS z0, lag(n.z * n.t) {W} AS y0, lead(n.t) {W} AS tn
  FROM (SELECT curve, pillar, (kd - DATE '2026-12-21') / 365.0E0 AS t, z FROM knots UNION ALL SELECT curve, pillar, 0.0E0, z FROM knots WHERE pillar = '1W') n JOIN curves c ON c.curve = n.curve""".replace("{W}", W)) + """),
segs AS (SELECT cid, interp, 'I' AS kind, t0 AS a, t AS b, z0 AS za, z AS zb, y0 AS ya, y AS yb, 0.0E0 AS sl FROM nodes WHERE t0 IS NOT NULL
  UNION ALL SELECT cid, interp, 'E', t, 1.0E6, z, z, y, y, CASE WHEN extrap = 'FLAT_ZERO' THEN z WHEN interp = 'LINEAR_ZERO' THEN z + t * ((z - z0) / (t - t0)) ELSE (y - y0) / (t - t0) END FROM nodes WHERE tn IS NULL),
grid AS (""" + w("""SELECT g.cid * 100000 + g.k AS gkey, exp(-(CASE WHEN kind = 'E' THEN ya + sl * (g.t - a) WHEN interp = 'LINEAR_ZERO' THEN (za + (zb - za) * ((g.t - a) / (b - a))) * g.t ELSE ya + (yb - ya) * ((g.t - a) / (b - a)) END)) AS df
  FROM (SELECT c.cid, r.k, r.k / 365.0E0 AS t FROM curves c CROSS JOIN (SELECT ROW_NUMBER() OVER (ORDER BY SEQ4()) - 1 AS k FROM TABLE(GENERATOR(ROWCOUNT => 8600))) r) g JOIN segs ON segs.cid = g.cid WHERE g.t >= a AND g.t <= b AND (g.t > a OR a = 0.0E0)""") + """),
fwds AS (""" + w("""SELECT q.xi * 100000 + q.k AS fk, (v.df / m.df - 1.0E0) / ((q.mat - q.v) / 360.0E0) AS fwd FROM fdates q JOIN grid v ON v.gkey = q.pcid * 100000 + (q.v - DATE '2026-12-21') JOIN grid m ON m.gkey = q.pcid * 100000 + (q.mat - DATE '2026-12-21')""") + """),
pays AS (""" + w("""SELECT p.ri * 100000 + p.k AS pkey, g.df FROM paydays p JOIN grid g ON g.gkey = p.cid * 100000 + (p.pay - DATE '2026-12-21') WHERE p.pay > DATE '2026-12-21'""") + """),
overnight AS (""" + w("""SELECT (xi * 1000 + lb) * 100000 + n AS okey, dv, dn, f, g, coalesce(sum(g) OVER (PARTITION BY xi, lb ORDER BY n ROWS BETWEEN UNBOUNDED PRECEDING AND 1 PRECEDING), 0.0E0) AS bef
  FROM (SELECT y.*, coalesce(ln(1.0E0 + f * ((dn - dv) / 360.0E0)), 0.0E0) AS g FROM (""" + w("""SELECT x.xi, x.lb, x.n, x.dv, x.dn, (p.df / q.df - 1.0E0) / x.be AS f FROM odays x LEFT JOIN grid p ON p.gkey = x.sk LEFT JOIN grid q ON q.gkey = x.tk""") + """) y) z""") + """),
own AS (""" + w("""SELECT o.trade, o.s, o.n0, o.pk, o.rate, (o.e - o.s) / 360.0E0 AS tau, CASE WHEN o.lookback = 0 THEN ln(v.df / t.df) WHEN o.n = 1 THEN ln(1.0E0 + a.f * ((o.e - o.s) / 360.0E0))
      ELSE z.bef + z.g - a.bef + CASE WHEN o.s <> a.dv THEN ln(1.0E0 + a.f * ((a.dn - o.s) / 360.0E0)) - a.g ELSE 0.0E0 END + CASE WHEN o.lockout = 0 AND o.e <> z.dn THEN ln(1.0E0 + z.f * ((o.e - z.dv) / 360.0E0)) - z.g ELSE 0.0E0 END END AS g
  FROM ocp o JOIN overnight a ON a.okey = o.os JOIN overnight z ON z.okey = o.os + o.n - 1 - o.lockout JOIN bdays v0 ON v0.bk = o.o0 JOIN bdays vt ON vt.bk = o.o0 + o.n - o.lockout
  JOIN grid v ON v.gkey = o.pcid * 100000 + (v0.bt - DATE '2026-12-21') JOIN grid t ON t.gkey = o.pcid * 100000 + (vt.bt - DATE '2026-12-21')""") + """),
locked AS (SELECT o.trade, o.s, sum(ln(1.0E0 + z.f * ((CASE WHEN o.i = o.n - 1 THEN o.e ELSE d.dn END - d.dv) / 360.0E0))) AS g
  FROM (SELECT c.trade, c.s, c.e, c.n, c.os, c.lockout, u.VALUE::INT AS i FROM ocp c, LATERAL FLATTEN(INPUT => ARRAY_GENERATE_RANGE(c.n - c.lockout, c.n)) u WHERE c.lockout > 0) o JOIN overnight d ON d.okey = o.os + o.i JOIN overnight z ON z.okey = o.os + o.n - 1 - o.lockout GROUP BY o.trade, o.s),
fra AS (SELECT a.trade, a.notional * a.dir * (f - a.k) * tt / (1.0E0 + f * tt) * d.df AS pv FROM (SELECT f.trade, f.notional, f.dir, f.k, f.fv, (j.a - f.fv) / 360.0E0 AS tt, (v.df / m.df - 1.0E0) / ((j.a - f.fv) / 360.0E0) AS f
    FROM fras f JOIN ixs x ON x.idx = f.fidx JOIN adjd j ON j.akey = (x.ci * 10 + x.bi) * 100000 + (f.fm - DATE '2026-12-01') JOIN grid v ON v.gkey = x.pcid * 100000 + (f.fv - DATE '2026-12-21') JOIN grid m ON m.gkey = x.pcid * 100000 + (j.a - DATE '2026-12-21')) a
  JOIN curves c ON c.curve = 'EUR_D' JOIN grid d ON d.gkey = c.cid * 100000 + (a.fv - DATE '2026-12-21')),
dep AS (SELECT p.trade, p.notional * (1.0E0 + p.k * ((p.de - p.ds) / 360.0E0)) * e.df - p.notional * s.df AS pv FROM deposits p JOIN curves c ON c.curve = CASE WHEN p.ccy = 'EUR' THEN 'EUR_D' ELSE 'USD_D' END
  JOIN grid s ON s.gkey = c.cid * 100000 + (p.ds - DATE '2026-12-21') JOIN grid e ON e.gkey = c.cid * 100000 + (p.de - DATE '2026-12-21'))
SELECT trade, sum(pv) AS npv FROM (
  SELECT c.trade, c.n0 * y.df * CASE WHEN c.kind = 'FIXED' THEN c.rate ELSE f.fwd + c.rate END AS pv FROM cpn c JOIN pays y ON y.pkey = c.pk LEFT JOIN fwds f ON f.fk = c.fk
  UNION ALL SELECT o.trade, o.n0 * y.df * ((exp(o.g + coalesce(l.g, 0.0E0)) - 1.0E0) / o.tau + o.rate) FROM own o JOIN pays y ON y.pkey = o.pk LEFT JOIN locked l ON l.trade = o.trade AND l.s = o.s
  UNION ALL SELECT trade, pv FROM fra UNION ALL SELECT trade, pv FROM dep) GROUP BY trade ORDER BY trade"""
_again = again
def again(walls): return re.sub(r'(\d+\.\d+)E(\d+)', r"CAST('\1E\2' AS DOUBLE)", _again(walls))
con = connect(); cur = con.cursor(); sc = 'LITE_PROBE_' + uuid.uuid4().hex[:12].upper(); cur.execute('CREATE TRANSIENT SCHEMA ' + sc); cur.execute('USE SCHEMA ' + sc); T0 = time.time()
try:
    for t, cols in types.items():
        cur.execute('CREATE TRANSIENT TABLE %s (%s)' % (t, ', '.join('%s %s' % (a, b) for a, b in cols)))
        cur.execute("PUT 'file://%s/%s.parquet' @%%%s AUTO_COMPRESS = FALSE" % (P, t, t))
        cur.execute("COPY INTO %s FROM @%%%s FILE_FORMAT = (TYPE = PARQUET) MATCH_BY_COLUMN_NAME = CASE_INSENSITIVE" % (t, t))
    cur.execute('SELECT COUNT(*) FROM cpn'); print('tables loaded in %.0f s, coupons %s' % (time.time() - T0, cur.fetchone()), flush=True)
    cur.execute('ALTER SESSION SET USE_CACHED_RESULT = FALSE')
    for n in range(3):
        for walls in (False, True):
            t = time.time()
            try:
                cur.execute(again(walls)); qid = cur.sfqid; r = cur.fetchall()
                cur.execute('SELECT COMPILATION_TIME, EXECUTION_TIME FROM TABLE(INFORMATION_SCHEMA.QUERY_HISTORY_BY_SESSION(RESULT_LIMIT => 50)) WHERE QUERY_ID = %s', (qid,)); a, e = cur.fetchone()
                off = max(abs(v - want[k]) / max(1.0, abs(want[k])) for k, v in r)
                print('%-14s compile %5.1f s, run %5.1f s  %d rows, furthest from DuckDB %.1e' % ('with walls' if walls else 'plain', a / 1000, e / 1000, len(r), off), flush=True)
            except Exception as x: print('walls' if walls else 'plain', 'after %.0f s:' % (time.time() - t), re.sub(r'\s+', ' ', str(x))[:260], flush=True)
finally: cur.execute('DROP SCHEMA ' + sc + ' CASCADE'); print('dropped', sc); con.close()
