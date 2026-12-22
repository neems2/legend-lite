WITH __let0 AS (SELECT t4.cal AS cal, t4.d AS d, CASE WHEN date_part('isodow', t4.d) <= 5 AND t5."hd" IS NULL THEN 1 ELSE 0 END AS biz, SUM(CASE WHEN date_part('isodow', t4.d) <= 5 AND t5."hd" IS NULL THEN 1 ELSE 0 END) OVER (PARTITION BY t4.cal ORDER BY t4.d NULLS LAST) AS bn, date_part('year', t4.d) * 12 + date_part('month', t4.d) AS ym
  FROM (
    SELECT t1."cal" AS cal, CAST(DATE '2026-12-01' + to_days(t3.k) AS DATE) AS d
    FROM cals AS t1
    CROSS JOIN LATERAL (
      SELECT UNNEST(range(0, 8500)) AS k
    ) AS t3
  ) AS t4
  LEFT OUTER JOIN holiday AS t5 ON t4.cal = t5."hcal" AND t4.d = t5."hd"), __let1 AS (SELECT t8.cal AS bc, t8.bn AS bb, t8.d AS bt
  FROM __let0 AS t8
  WHERE t8.biz = 1), __let2 AS (SELECT t15.cal AS ac, t15.d AS ad, t15.biz AS biz, t15.bn AS bn, t15.fol AS fol, t15.pre AS pre, CASE WHEN date_part('month', t15.fol) = date_part('month', t15.d) THEN t15.fol ELSE t15.pre END AS mf, t15.eomb AS eomb, CASE WHEN t15.nf IS NULL THEN 0 WHEN date_part('month', t15.nf) = date_part('month', t15.d) THEN 0 ELSE 1 END AS beom
  FROM (
    SELECT *, LEAD(t10.fol) OVER (PARTITION BY t7.cal ORDER BY t7.d NULLS LAST) AS nf
    FROM (
      SELECT t6.*, MAX(t6.bn) OVER (PARTITION BY t6.cal, t6.ym) AS mbn
      FROM __let0 AS t6
    ) AS t7
    JOIN (
      SELECT t9.bc AS fc, t9.bb AS fb, t9.bt AS fol
      FROM __let1 AS t9
    ) AS t10 ON t7.cal = t10.fc AND t10.fb = t7.bn + 1 - t7.biz
    JOIN (
      SELECT t11.bc AS pc, t11.bb AS pb, t11.bt AS pre
      FROM __let1 AS t11
    ) AS t12 ON t7.cal = t12.pc AND t12.pb = t7.bn
    JOIN (
      SELECT t13.bc AS ec, t13.bb AS eb, t13.bt AS eomb
      FROM __let1 AS t13
    ) AS t14 ON t7.cal = t14.ec AND t14.eb = t7.mbn
  ) AS t15), __let3 AS (SELECT t0."trade" AS trade, t0."leg" AS leg, t0."dir" AS dir, t0."kind" AS kind, t0."ccy" AS ccy, t0."notional" AS notional, t0."start_d" AS start_d, t0."end_d" AS end_d, t0."months" AS months, t0."cal" AS cal, t0."bdc" AS bdc, t0."eom" AS eom, t0."paycal" AS paycal, t0."paylag" AS paylag, t0."dc" AS dc, t0."rate" AS rate, t0."idx" AS idx, t0."lookback" AS lookback, t0."lockout" AS lockout, CASE WHEN t0."bdc" = 'F' THEN t17.s_fol WHEN t0."bdc" = 'P' THEN t17.s_pre ELSE t17.s_mf END AS sa, CASE WHEN t0."bdc" = 'F' THEN t19.t_fol WHEN t0."bdc" = 'P' THEN t19.t_pre ELSE t19.t_mf END AS ta, t19.t_beom AS tbeom, CASE WHEN date_part('month', CAST(t0."end_d" + to_days(1) AS DATE)) = date_part('month', t0."end_d") THEN 0 ELSE 1 END AS ceom
  FROM legs AS t0
  JOIN (
    SELECT t16.ac AS s_c, t16.ad AS s_d, t16.fol AS s_fol, t16.pre AS s_pre, t16.mf AS s_mf
    FROM __let2 AS t16
  ) AS t17 ON t0."cal" = t17.s_c AND t0."start_d" = t17.s_d
  JOIN (
    SELECT t18.ac AS t_c, t18.ad AS t_d, t18.fol AS t_fol, t18.pre AS t_pre, t18.mf AS t_mf, t18.beom AS t_beom
    FROM __let2 AS t18
  ) AS t19 ON t0."cal" = t19.t_c AND t0."end_d" = t19.t_d), __let4 AS (SELECT *, CASE WHEN t34.paylag = 0 THEN CASE WHEN t34.bdc = 'F' THEN t36.p_fol WHEN t34.bdc = 'P' THEN t36.p_pre ELSE t36.p_mf END ELSE t38.pl END AS pay, CASE WHEN t34.dc = 'ACT_360' THEN (CAST(CAST(date_diff('day', t33.s, t33.e) AS DOUBLE) AS DOUBLE) / 360.0E0) WHEN t34.dc = 'ACT_365F' THEN (CAST(CAST(date_diff('day', t33.s, t33.e) AS DOUBLE) AS DOUBLE) / 365.0E0) WHEN t34.dc = '30_360' THEN (CAST(CAST(360 * (date_part('year', t33.e) - date_part('year', t33.s)) + 30 * (date_part('month', t33.e) - date_part('month', t33.s)) + (CASE WHEN date_part('day', t33.e) = 31 AND CASE WHEN date_part('day', t33.s) = 31 THEN 30 ELSE date_part('day', t33.s) END = 30 THEN 30 ELSE date_part('day', t33.e) END - CASE WHEN date_part('day', t33.s) = 31 THEN 30 ELSE date_part('day', t33.s) END) AS DOUBLE) AS DOUBLE) / 360.0E0) WHEN t34.dc = '30E_360' THEN (CAST(CAST(360 * (date_part('year', t33.e) - date_part('year', t33.s)) + 30 * (date_part('month', t33.e) - date_part('month', t33.s)) + (CASE WHEN date_part('day', t33.e) = 31 THEN 30 ELSE date_part('day', t33.e) END - CASE WHEN date_part('day', t33.s) = 31 THEN 30 ELSE date_part('day', t33.s) END) AS DOUBLE) AS DOUBLE) / 360.0E0) ELSE CAST(date_part('year', t33.e) - date_part('year', t33.s) - 1 AS DOUBLE) + CASE WHEN CAST(date_diff('day', make_date(date_part('year', t33.s), 1, 1), make_date(date_part('year', t33.s) + 1, 1, 1)) AS DOUBLE) = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(CAST(date_diff('day', t33.s, make_date(date_part('year', t33.s) + 1, 1, 1)) AS DOUBLE) AS DOUBLE) / CAST(CAST(date_diff('day', make_date(date_part('year', t33.s), 1, 1), make_date(date_part('year', t33.s) + 1, 1, 1)) AS DOUBLE) AS DOUBLE)) END + CASE WHEN CAST(date_diff('day', make_date(date_part('year', t33.e), 1, 1), make_date(date_part('year', t33.e) + 1, 1, 1)) AS DOUBLE) = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(CAST(date_diff('day', make_date(date_part('year', t33.e), 1, 1), t33.e) AS DOUBLE) AS DOUBLE) / CAST(CAST(date_diff('day', make_date(date_part('year', t33.e), 1, 1), make_date(date_part('year', t33.e) + 1, 1, 1)) AS DOUBLE) AS DOUBLE)) END END AS yf, CASE WHEN t34.ccy = 'EUR' THEN 'EUR_D' ELSE 'USD_D' END AS dcurve
  FROM (
    SELECT t32.trade AS st, t32.leg AS sl, t32.sd AS s, t32.ed AS e
    FROM (
      SELECT t31.*, LEAD(t31.sd) OVER (PARTITION BY t31.trade, t31.leg ORDER BY t31.sd NULLS LAST) AS ed
      FROM (
        SELECT t28.trade AS trade, t28.leg AS leg, t28.sd AS sd
        FROM (
          SELECT *, CASE WHEN t23.bdc = 'F' THEN t25.r_fol WHEN t23.bdc = 'P' THEN t25.r_pre ELSE t25.r_mf END AS ra, CASE WHEN t23.eom = 1 AND t23.tbeom = 1 THEN CASE WHEN t23.bdc = 'F' THEN t27.q_fol WHEN t23.bdc = 'P' THEN t27.q_pre ELSE t27.q_mf END WHEN t23.bdc = 'F' THEN t25.r_fol WHEN t23.bdc = 'P' THEN t25.r_pre ELSE t25.r_mf END AS sd, MAX(t23.kk) OVER (PARTITION BY t23.trade, t23.leg) AS km
          FROM (
            SELECT *, t22.k AS kk, CAST(t20.end_d + to_months(0 - t22.k * t20.months) AS DATE) AS r0, CASE WHEN t20.eom = 1 AND t20.ceom = 1 THEN CAST(CAST(CAST(date_trunc('month', CAST(t20.end_d + to_months(0 - t22.k * t20.months) AS DATE)) AS DATE) + to_months(1) AS DATE) + to_days(-1) AS DATE) ELSE CAST(t20.end_d + to_months(0 - t22.k * t20.months) AS DATE) END AS rd, CAST(CAST(CAST(date_trunc('month', CASE WHEN t20.eom = 1 AND t20.ceom = 1 THEN CAST(CAST(CAST(date_trunc('month', CAST(t20.end_d + to_months(0 - t22.k * t20.months) AS DATE)) AS DATE) + to_months(1) AS DATE) + to_days(-1) AS DATE) ELSE CAST(t20.end_d + to_months(0 - t22.k * t20.months) AS DATE) END) AS DATE) + to_months(1) AS DATE) + to_days(-1) AS DATE) AS re
            FROM __let3 AS t20
            CROSS JOIN LATERAL (
              SELECT UNNEST(range(1, 131)) AS k
            ) AS t22
            WHERE CASE WHEN t20.eom = 1 AND t20.ceom = 1 THEN CAST(CAST(CAST(date_trunc('month', CAST(t20.end_d + to_months(0 - t22.k * t20.months) AS DATE)) AS DATE) + to_months(1) AS DATE) + to_days(-1) AS DATE) ELSE CAST(t20.end_d + to_months(0 - t22.k * t20.months) AS DATE) END >= t20.start_d
          ) AS t23
          JOIN (
            SELECT t24.ac AS r_c, t24.ad AS r_d, t24.fol AS r_fol, t24.pre AS r_pre, t24.mf AS r_mf
            FROM __let2 AS t24
          ) AS t25 ON t23.cal = t25.r_c AND t23.rd = t25.r_d
          JOIN (
            SELECT t26.ac AS q_c, t26.ad AS q_d, t26.fol AS q_fol, t26.pre AS q_pre, t26.mf AS q_mf
            FROM __let2 AS t26
          ) AS t27 ON t23.cal = t27.q_c AND t23.re = t27.q_d
        ) AS t28
        WHERE t28.kk < t28.km OR (t28.ra IS DISTINCT FROM t28.sa)
        UNION ALL
        SELECT t29.trade AS trade, t29.leg AS leg, t29.ta AS sd
        FROM __let3 AS t29
        UNION ALL
        SELECT t30.trade AS trade, t30.leg AS leg, t30.sa AS sd
        FROM __let3 AS t30
      ) AS t31
      QUALIFY LEAD(t31.sd) OVER (PARTITION BY t31.trade, t31.leg ORDER BY t31.sd NULLS LAST) IS NOT NULL
    ) AS t32
  ) AS t33
  JOIN __let3 AS t34 ON t33.st = t34.trade AND t33.sl = t34.leg
  JOIN (
    SELECT t35.ac AS p_c, t35.ad AS p_d, t35.bn AS p_bn, t35.fol AS p_fol, t35.pre AS p_pre, t35.mf AS p_mf
    FROM __let2 AS t35
  ) AS t36 ON t34.paycal = t36.p_c AND t33.e = t36.p_d
  JOIN (
    SELECT t37.bc AS pl_c, t37.bb AS pl_n, t37.bt AS pl
    FROM __let1 AS t37
  ) AS t38 ON t34.paycal = t38.pl_c AND t38.pl_n = t36.p_bn + t34.paylag), __let5 AS (SELECT *, (CAST(CAST(date_diff('day', DATE '2026-12-21', t58.kd) AS DOUBLE) AS DOUBLE) / 365.0E0) AS t, t58.z * (CAST(CAST(date_diff('day', DATE '2026-12-21', t58.kd) AS DOUBLE) AS DOUBLE) / 365.0E0) AS y, LAG((CAST(CAST(date_diff('day', DATE '2026-12-21', t58.kd) AS DOUBLE) AS DOUBLE) / 365.0E0)) OVER (PARTITION BY t58.curve ORDER BY (CAST(CAST(date_diff('day', DATE '2026-12-21', t58.kd) AS DOUBLE) AS DOUBLE) / 365.0E0) NULLS LAST) AS t0, LAG(t58.z) OVER (PARTITION BY t58.curve ORDER BY (CAST(CAST(date_diff('day', DATE '2026-12-21', t58.kd) AS DOUBLE) AS DOUBLE) / 365.0E0) NULLS LAST) AS z0, LAG(t58.z * (CAST(CAST(date_diff('day', DATE '2026-12-21', t58.kd) AS DOUBLE) AS DOUBLE) / 365.0E0)) OVER (PARTITION BY t58.curve ORDER BY (CAST(CAST(date_diff('day', DATE '2026-12-21', t58.kd) AS DOUBLE) AS DOUBLE) / 365.0E0) NULLS LAST) AS y0, LEAD((CAST(CAST(date_diff('day', DATE '2026-12-21', t58.kd) AS DOUBLE) AS DOUBLE) / 365.0E0)) OVER (PARTITION BY t58.curve ORDER BY (CAST(CAST(date_diff('day', DATE '2026-12-21', t58.kd) AS DOUBLE) AS DOUBLE) / 365.0E0) NULLS LAST) AS tn
  FROM (
    SELECT t56."curve" AS curve, t56."kd" AS kd, t56."z" AS z
    FROM knots AS t56
    UNION ALL
    SELECT t57."curve" AS curve, DATE '2026-12-21' AS kd, t57."z" AS z
    FROM knots AS t57
    WHERE t57."pillar" = '1W'
  ) AS t58
  JOIN (
    SELECT t59."curve" AS cc, t59."interp" AS interp, t59."extrap" AS extrap
    FROM curves AS t59
  ) AS t60 ON t58.curve = t60.cc), __let6 AS (SELECT t55.gc AS gc, t55.gd AS gd, exp(0.0E0 - CASE WHEN t63.kind = 'E' THEN t63.ya + t63.sl * (t55.t - t63.a) WHEN t63.interp = 'LINEAR_ZERO' THEN (t63.za + (t63.zb - t63.za) * CASE WHEN t63.b - t63.a = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(t55.t - t63.a AS DOUBLE) / CAST(t63.b - t63.a AS DOUBLE)) END) * t55.t ELSE t63.ya + (t63.yb - t63.ya) * CASE WHEN t63.b - t63.a = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(t55.t - t63.a AS DOUBLE) / CAST(t63.b - t63.a AS DOUBLE)) END END) AS df
  FROM (
    SELECT t52."curve" AS gc, CAST(DATE '2026-12-21' + to_days(t54.k) AS DATE) AS gd, (CAST(CAST(t54.k AS DOUBLE) AS DOUBLE) / 365.0E0) AS t
    FROM curves AS t52
    CROSS JOIN LATERAL (
      SELECT UNNEST(range(0, 8200)) AS k
    ) AS t54
  ) AS t55
  JOIN (
    SELECT t61.curve AS sc, t61.interp AS interp, 'I' AS kind, t61.t0 AS a, t61.t AS b, t61.z0 AS za, t61.z AS zb, t61.y0 AS ya, t61.y AS yb, 0.0E0 AS sl
    FROM __let5 AS t61
    WHERE t61.t0 IS NOT NULL
    UNION ALL
    SELECT t62.curve AS sc, t62.interp AS interp, 'E' AS kind, t62.t AS a, 1000000.0E0 AS b, t62.z AS za, t62.z AS zb, t62.y AS ya, t62.y AS yb, CASE WHEN t62.extrap = 'FLAT_ZERO' THEN t62.z WHEN t62.interp = 'LINEAR_ZERO' THEN t62.z + t62.t * CASE WHEN t62.t - t62.t0 = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(t62.z - t62.z0 AS DOUBLE) / CAST(t62.t - t62.t0 AS DOUBLE)) END WHEN t62.t - t62.t0 = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(t62.y - t62.y0 AS DOUBLE) / CAST(t62.t - t62.t0 AS DOUBLE)) END AS sl
    FROM __let5 AS t62
    WHERE t62.tn IS NULL
  ) AS t63 ON t55.gc = t63.sc AND t55.t >= t63.a AND t55.t <= t63.b AND (t55.t > t63.a OR t63.a = 0.0E0)), __let7 AS (SELECT *, CASE WHEN t76.lookback = 0 THEN CASE WHEN t84.pt = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(t82.p0 AS DOUBLE) / CAST(t84.pt AS DOUBLE)) END ELSE 1.0E0 END AS tf
  FROM (
    SELECT *, t75.oe_bn + 1 - t75.oe_biz - t73.os_bn AS n, CASE WHEN t69.lookback = 0 THEN t73.os_bn + (t75.oe_bn + 1 - t75.oe_biz - t73.os_bn - t69.lockout) ELSE t73.os_bn END AS ilo, t73.os_bn + (t75.oe_bn + 1 - t75.oe_biz - t73.os_bn - 1) AS ihi
    FROM (
      SELECT *
      FROM __let4 AS t68
      WHERE t68.kind = 'OIS'
    ) AS t69
    JOIN (
      SELECT t70."idx" AS ix, t70."tenor" AS tenor, t70."icl" AS icl, t70."ibdc" AS ibdc, t70."ieom" AS ieom, t70."pcurve" AS pcurve
      FROM indices AS t70
    ) AS t71 ON t69.idx = t71.ix
    JOIN (
      SELECT t72.ac AS os_c, t72.ad AS os_d, t72.bn AS os_bn
      FROM __let2 AS t72
    ) AS t73 ON t71.icl = t73.os_c AND t69.s = t73.os_d
    JOIN (
      SELECT t74.ac AS oe_c, t74.ad AS oe_d, t74.bn AS oe_bn, t74.biz AS oe_biz
      FROM __let2 AS t74
    ) AS t75 ON t71.icl = t75.oe_c AND t69.e = t75.oe_d
  ) AS t76
  JOIN (
    SELECT t77.bc AS v0_c, t77.bb AS v0_n, t77.bt AS v0
    FROM __let1 AS t77
  ) AS t78 ON t76.icl = t78.v0_c AND t78.v0_n = t76.os_bn
  JOIN (
    SELECT t79.bc AS vt_c, t79.bb AS vt_n, t79.bt AS vt
    FROM __let1 AS t79
  ) AS t80 ON t76.icl = t80.vt_c AND t80.vt_n = t76.os_bn + (t76.n - t76.lockout)
  JOIN (
    SELECT t81.gc AS p0_c, t81.gd AS p0_d, t81.df AS p0
    FROM __let6 AS t81
  ) AS t82 ON t76.pcurve = t82.p0_c AND t78.v0 = t82.p0_d
  JOIN (
    SELECT t83.gc AS pt_c, t83.gd AS pt_d, t83.df AS pt
    FROM __let6 AS t83
  ) AS t84 ON t76.pcurve = t84.pt_c AND t80.vt = t84.pt_d)
SELECT t103.trade AS trade, t103.leg AS leg, t103.s AS s, t103.e AS e, t103.pay AS pay, t103.amount AS amount, t105.pd AS df
FROM (
  SELECT t39.st AS trade, t39.sl AS leg, t39.s AS s, t39.e AS e, t39.pay AS pay, t39.dcurve AS dcurve, t39.notional * t39.rate * t39.yf AS amount
  FROM __let4 AS t39
  WHERE t39.kind = 'FIXED'
  UNION ALL
  SELECT t51.st AS trade, t51.sl AS leg, t51.s AS s, t51.e AS e, t51.pay AS pay, t51.dcurve AS dcurve, t51.notional * (CASE WHEN (CAST(CAST(date_diff('day', t51.v, t51.mat) AS DOUBLE) AS DOUBLE) / 360.0E0) = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(CASE WHEN t67.qm = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(t65.qv AS DOUBLE) / CAST(t67.qm AS DOUBLE)) END - 1.0E0 AS DOUBLE) / CAST((CAST(CAST(date_diff('day', t51.v, t51.mat) AS DOUBLE) AS DOUBLE) / 360.0E0) AS DOUBLE)) END + t51.rate) * t51.yf AS amount
  FROM (
    SELECT *, CASE WHEN t46.ieom = 1 AND t48.j_beom = 1 THEN t50.m_eomb WHEN t46.ibdc = 'F' THEN t50.m_fol WHEN t46.ibdc = 'P' THEN t50.m_pre ELSE t50.m_mf END AS mat
    FROM (
      SELECT *, t45.i_fol AS v, CAST(t45.i_fol + to_months(t43.tenor) AS DATE) AS v3
      FROM (
        SELECT *
        FROM __let4 AS t40
        WHERE t40.kind = 'IBOR'
      ) AS t41
      JOIN (
        SELECT t42."idx" AS ix, t42."tenor" AS tenor, t42."icl" AS icl, t42."ibdc" AS ibdc, t42."ieom" AS ieom, t42."pcurve" AS pcurve
        FROM indices AS t42
      ) AS t43 ON t41.idx = t43.ix
      JOIN (
        SELECT t44.ac AS i_c, t44.ad AS i_d, t44.fol AS i_fol
        FROM __let2 AS t44
      ) AS t45 ON t43.icl = t45.i_c AND t41.s = t45.i_d
    ) AS t46
    JOIN (
      SELECT t47.ac AS j_c, t47.ad AS j_d, t47.beom AS j_beom
      FROM __let2 AS t47
    ) AS t48 ON t46.icl = t48.j_c AND t46.v = t48.j_d
    JOIN (
      SELECT t49.ac AS m_c, t49.ad AS m_d, t49.fol AS m_fol, t49.pre AS m_pre, t49.mf AS m_mf, t49.eomb AS m_eomb
      FROM __let2 AS t49
    ) AS t50 ON t46.icl = t50.m_c AND t46.v3 = t50.m_d
  ) AS t51
  JOIN (
    SELECT t64.gc AS qv_c, t64.gd AS qv_d, t64.df AS qv
    FROM __let6 AS t64
  ) AS t65 ON t51.pcurve = t65.qv_c AND t51.v = t65.qv_d
  JOIN (
    SELECT t66.gc AS qm_c, t66.gd AS qm_d, t66.df AS qm
    FROM __let6 AS t66
  ) AS t67 ON t51.pcurve = t67.qm_c AND t51.mat = t67.qm_d
  UNION ALL
  SELECT t85.st AS trade, t85.sl AS leg, t85.s AS s, t85.e AS e, t85.pay AS pay, t85.dcurve AS dcurve, t85.notional * (CASE WHEN (CAST(CAST(date_diff('day', t85.s, t85.e) AS DOUBLE) AS DOUBLE) / 360.0E0) = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(t85.tf * exp(CASE WHEN t102.gs IS NULL THEN 0.0E0 ELSE t102.gs END) - 1.0E0 AS DOUBLE) / CAST((CAST(CAST(date_diff('day', t85.s, t85.e) AS DOUBLE) AS DOUBLE) / 360.0E0) AS DOUBLE)) END + t85.rate) * t85.yf AS amount
  FROM __let7 AS t85
  LEFT OUTER JOIN (
    SELECT t92.st AS gt, t92.sl AS gl, t92.s AS gss, SUM(CASE WHEN CAST(1.0E0 + CASE WHEN (CAST(CAST(date_diff('day', t94.fd, t96.fn) AS DOUBLE) AS DOUBLE) / 360.0E0) = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(CASE WHEN t100.pfn = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(t98.pfd AS DOUBLE) / CAST(t100.pfn AS DOUBLE)) END - 1.0E0 AS DOUBLE) / CAST((CAST(CAST(date_diff('day', t94.fd, t96.fn) AS DOUBLE) AS DOUBLE) / 360.0E0) AS DOUBLE)) END * (CAST(CAST(date_diff('day', CASE WHEN t92.i = 0 THEN t92.s ELSE t92.dv END, CASE WHEN t92.i + 1 = t92.n THEN t92.e ELSE t92.dn END) AS DOUBLE) AS DOUBLE) / 360.0E0) AS DOUBLE) <= 0 THEN error(chr(31) || ('LG#2') || chr(31)) ELSE ln(1.0E0 + CASE WHEN (CAST(CAST(date_diff('day', t94.fd, t96.fn) AS DOUBLE) AS DOUBLE) / 360.0E0) = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(CASE WHEN t100.pfn = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(t98.pfd AS DOUBLE) / CAST(t100.pfn AS DOUBLE)) END - 1.0E0 AS DOUBLE) / CAST((CAST(CAST(date_diff('day', t94.fd, t96.fn) AS DOUBLE) AS DOUBLE) / 360.0E0) AS DOUBLE)) END * (CAST(CAST(date_diff('day', CASE WHEN t92.i = 0 THEN t92.s ELSE t92.dv END, CASE WHEN t92.i + 1 = t92.n THEN t92.e ELSE t92.dn END) AS DOUBLE) AS DOUBLE) / 360.0E0)) END) AS gs
    FROM (
      SELECT *, t89.os_bn + CASE WHEN t89.i < t89.n - 1 - t89.lockout THEN t89.i ELSE t89.n - 1 - t89.lockout END - t89.lookback AS fi
      FROM (
        SELECT *, t88.di - t86.os_bn AS i
        FROM __let7 AS t86
        JOIN (
          SELECT t87.bc AS dcl, t87.bb AS di, t87.bt AS dv
          FROM __let1 AS t87
        ) AS t88 ON t86.icl = t88.dcl AND t88.di >= t86.ilo AND t88.di <= t86.ihi
      ) AS t89
      JOIN (
        SELECT t90.bc AS dn_c, t90.bb AS dn_n, t90.bt AS dn
        FROM __let1 AS t90
      ) AS t91 ON t89.icl = t91.dn_c AND t91.dn_n = t89.di + 1
    ) AS t92
    JOIN (
      SELECT t93.bc AS fd_c, t93.bb AS fd_n, t93.bt AS fd
      FROM __let1 AS t93
    ) AS t94 ON t92.icl = t94.fd_c AND t94.fd_n = t92.fi
    JOIN (
      SELECT t95.bc AS fn_c, t95.bb AS fn_n, t95.bt AS fn
      FROM __let1 AS t95
    ) AS t96 ON t92.icl = t96.fn_c AND t96.fn_n = t92.fi + 1
    JOIN (
      SELECT t97.gc AS pfd_c, t97.gd AS pfd_d, t97.df AS pfd
      FROM __let6 AS t97
    ) AS t98 ON t92.pcurve = t98.pfd_c AND t94.fd = t98.pfd_d
    JOIN (
      SELECT t99.gc AS pfn_c, t99.gd AS pfn_d, t99.df AS pfn
      FROM __let6 AS t99
    ) AS t100 ON t92.pcurve = t100.pfn_c AND t96.fn = t100.pfn_d
    GROUP BY t92.st, t92.sl, t92.s
  ) AS t102 ON t85.st = t102.gt AND t85.sl = t102.gl AND t85.s = t102.gss
) AS t103
JOIN (
  SELECT t104.gc AS pd_c, t104.gd AS pd_d, t104.df AS pd
  FROM __let6 AS t104
) AS t105 ON t103.dcurve = t105.pd_c AND t103.pay = t105.pd_d
ORDER BY t103.trade NULLS LAST, t103.leg NULLS LAST, t103.s NULLS LAST
