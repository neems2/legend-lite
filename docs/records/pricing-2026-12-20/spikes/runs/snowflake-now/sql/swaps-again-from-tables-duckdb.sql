WITH nodes AS (SELECT c.cid, c.interp, c.extrap, n.t, n.z, n.z * n.t AS y, n.pillar, row_number() OVER w AS r, lag(n.pillar) OVER w AS p0,
    lag(n.t) OVER w AS t0, lag(n.z) OVER w AS z0, lag(n.z * n.t) OVER w AS y0, lead(n.t) OVER w AS tn
  FROM (SELECT curve, pillar, (kd - DATE '2026-12-21') / 365.0E0 AS t, z FROM knots
        UNION ALL SELECT curve, pillar, 0.0E0, z FROM knots WHERE pillar = '1W') n
  JOIN curves c USING (curve) WINDOW w AS (PARTITION BY c.cid ORDER BY n.t)),
segs AS (SELECT cid, cid * 100 + r AS sg, p0 AS pa, pillar AS pb, extrap, NULL AS ta, interp, 'I' AS kind, t0 AS a, t AS b, z0 AS za, z AS zb, y0 AS ya, y AS yb, 0.0E0 AS sl
  FROM nodes WHERE t0 IS NOT NULL
  UNION ALL SELECT cid, cid * 100 + r + 1, p0, pillar, extrap, t0, interp, 'E', t, 1.0E6, z, z, y, y, CASE WHEN extrap = 'FLAT_ZERO' THEN z
      WHEN interp = 'LINEAR_ZERO' THEN z + t * ((z - z0) / (t - t0)) ELSE (y - y0) / (t - t0) END
  FROM nodes WHERE tn IS NULL),
grid AS (SELECT cid * 100000 + k AS gkey, cid, k, exp(-(CASE WHEN kind = 'E' THEN ya + sl * (g.t - a)
      WHEN interp = 'LINEAR_ZERO' THEN (za + (zb - za) * ((g.t - a) / (b - a))) * g.t
      ELSE ya + (yb - ya) * ((g.t - a) / (b - a)) END)) AS df, sg,
    nullif(CASE WHEN kind = 'I' THEN CASE WHEN interp = 'LINEAR_ZERO' THEN (1.0E0 - (g.t - a) / (b - a)) * g.t ELSE a * (1.0E0 - (g.t - a) / (b - a)) END
      WHEN extrap = 'FLAT_ZERO' THEN 0.0E0 WHEN interp = 'LINEAR_ZERO' THEN -((g.t - a) * (a / (a - ta))) ELSE -((g.t - a) * (ta / (a - ta))) END, 0.0E0) AS sa,
    nullif(CASE WHEN kind = 'I' THEN CASE WHEN interp = 'LINEAR_ZERO' THEN (g.t - a) / (b - a) * g.t ELSE b * ((g.t - a) / (b - a)) END
      WHEN extrap = 'FLAT_ZERO' THEN g.t WHEN interp = 'LINEAR_ZERO' THEN a + (g.t - a) * (1.0E0 + a / (a - ta)) ELSE a + (g.t - a) * (a / (a - ta)) END, 0.0E0) AS sb
  FROM (SELECT cid, k, k / 365.0E0 AS t FROM curves, range(0, 8600) r(k)) g JOIN segs USING (cid)
  WHERE g.t >= a AND g.t <= b AND (g.t > a OR a = 0.0E0)),
fwds AS (SELECT q.xi, q.k, q.fixd, (v.df / m.df - 1.0E0) / ((q.mat - q.v) / 360.0E0) AS fwd,
    v.df / m.df / ((q.mat - q.v) / 360.0E0) AS r, v.gkey AS vk, m.gkey AS mk
  FROM fdates q
  JOIN grid v ON v.gkey = q.pcid * 100000 + (q.v - DATE '2026-12-21')
  JOIN grid m ON m.gkey = q.pcid * 100000 + (q.mat - DATE '2026-12-21')),
pays AS (SELECT p.ri * 100000 + p.k AS pkey, g.df, g.sg, g.sa, g.sb FROM paydays p
  JOIN grid g ON g.gkey = p.cid * 100000 + (p.pay - DATE '2026-12-21') WHERE p.pay > DATE '2026-12-21'),
overnight AS (SELECT CAST((xi * 1000 + lb) * 100000 + n AS BIGINT) AS okey, dv, dn, f, r, sk, tk, r * ((dn - dv) / 360.0E0) / (1.0E0 + f * ((dn - dv) / 360.0E0)) AS u, g, coalesce(sum(g) OVER (PARTITION BY xi, lb ORDER BY n ROWS BETWEEN UNBOUNDED PRECEDING AND 1 PRECEDING), 0.0E0) AS before
  FROM (SELECT *, coalesce(ln(1.0E0 + f * ((dn - dv) / 360.0E0)), 0.0E0) AS g FROM (SELECT x.*, (p.df / q.df - 1.0E0) / x.be AS f, p.df / q.df / x.be AS r
    FROM odays x LEFT JOIN grid p ON p.gkey = x.sk LEFT JOIN grid q ON q.gkey = x.tk))),
-- the days whose rate is their own, by two running totals, their first and last days' own dates put right; without a lookback, by two discount factors
own AS (SELECT o.*, v.gkey AS vk, t.gkey AS tk, (o.e - o.s) / 360.0E0 AS tau, CASE WHEN o.lookback = 0 THEN ln(v.df / t.df)
      WHEN o.n = 1 THEN ln(1.0E0 + a.f * ((o.e - o.s) / 360.0E0))
      ELSE z.before + z.g - a.before + CASE WHEN o.s <> a.dv THEN ln(1.0E0 + a.f * ((a.dn - o.s) / 360.0E0)) - a.g ELSE 0.0E0 END
        + CASE WHEN o.lockout = 0 AND o.e <> z.dn THEN ln(1.0E0 + z.f * ((o.e - z.dv) / 360.0E0)) - z.g ELSE 0.0E0 END END AS g
  FROM ocp o JOIN overnight a ON a.okey = o.os JOIN overnight z ON z.okey = o.os + o.n - 1 - o.lockout
  JOIN bdays v0 ON v0.bk = o.o0 JOIN bdays vt ON vt.bk = o.o0 + o.n - o.lockout
  JOIN grid v ON v.gkey = o.pcid * 100000 + (v0.bt - DATE '2026-12-21') JOIN grid t ON t.gkey = o.pcid * 100000 + (vt.bt - DATE '2026-12-21')),
-- the lockout days repeat the last own day's rate
locked AS (SELECT o.trade, o.s, sum(ln(1.0E0 + z.f * ((CASE WHEN o.i = o.n - 1 THEN o.e ELSE d.dn END - d.dv) / 360.0E0))) AS g
  FROM (SELECT *, unnest(range(n - lockout, n)) AS i FROM ocp WHERE lockout > 0) o JOIN overnight d ON d.okey = o.os + o.i JOIN overnight z ON z.okey = o.os + o.n - 1 - o.lockout GROUP BY ALL),
fra AS (SELECT a.trade, a.notional * a.dir * (f - a.k) * tt / (1.0E0 + f * tt) * d.df AS pv, a.notional * a.dir * d.df * (1.0E0 + a.k * tt) / a.r AS kk, a.vk, a.mk, d.gkey AS dk
  FROM (SELECT f.*, v.gkey AS vk, m.gkey AS mk, v.df / m.df AS r, (j.a - f.fv) / 360.0E0 AS tt, (v.df / m.df - 1.0E0) / ((j.a - f.fv) / 360.0E0) AS f
    FROM fras f JOIN ixs x ON x.idx = f.fidx JOIN adjd j ON j.akey = (x.ci * 10 + x.bi) * 100000 + (f.fm - DATE '2026-12-01')
    JOIN grid v ON v.gkey = x.pcid * 100000 + (f.fv - DATE '2026-12-21') JOIN grid m ON m.gkey = x.pcid * 100000 + (j.a - DATE '2026-12-21')) a
  JOIN curves c ON c.curve = 'EUR_D' JOIN grid d ON d.gkey = c.cid * 100000 + (a.fv - DATE '2026-12-21')),
dep AS (SELECT p.trade, p.notional * (1.0E0 + p.k * ((p.de - p.ds) / 360.0E0)) * e.df AS ae, p.notional * s.df AS bs, s.gkey AS sk, e.gkey AS ek FROM deposits p JOIN curves c ON c.curve = CASE WHEN p.ccy = 'EUR' THEN 'EUR_D' ELSE 'USD_D' END
  JOIN grid s ON s.gkey = c.cid * 100000 + (p.ds - DATE '2026-12-21') JOIN grid e ON e.gkey = c.cid * 100000 + (p.de - DATE '2026-12-21'))
SELECT trade, sum(pv) AS npv FROM (
  SELECT c.trade, c.n0 * y.df * CASE WHEN c.kind = 'FIXED' THEN c.rate ELSE f.fwd + c.rate END AS pv FROM cpn c JOIN pays y ON y.pkey = c.pk LEFT JOIN fwds f ON f.xi * 100000 + f.k = c.fk
  UNION ALL SELECT o.trade, o.n0 * y.df * ((exp(o.g + coalesce(l.g, 0.0E0)) - 1.0E0) / o.tau + o.rate) FROM own o JOIN pays y ON y.pkey = o.pk LEFT JOIN locked l USING (trade, s)
  UNION ALL SELECT trade, pv FROM fra UNION ALL SELECT trade, ae - bs FROM dep)
GROUP BY trade ORDER BY trade