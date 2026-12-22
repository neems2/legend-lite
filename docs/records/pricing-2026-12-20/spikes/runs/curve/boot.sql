WITH __let0 AS (SELECT t12.ci, t12.k, t12.d, CASE WHEN date_part('isodow', t12.d) <= 5 AND t13."hd" IS NULL THEN 1 ELSE 0 END AS biz, date_part('year', t12.d) * 12 + date_part('month', t12.d) AS ym, t12.ci * 100000 + t12.k AS dk, t12.ci * 100000 + SUM(CASE WHEN date_part('isodow', t12.d) <= 5 AND t13."hd" IS NULL THEN 1 ELSE 0 END) OVER (PARTITION BY t12.ci ORDER BY t12.k NULLS LAST) AS bk
  FROM (
    SELECT t9."cal" AS cal, t9."ci" AS ci, t11.k AS k, CAST(DATE '2026-12-01' + to_days(t11.k) AS DATE) AS d
    FROM cals AS t9
    CROSS JOIN LATERAL (
      SELECT UNNEST(range(0, 9000)) AS k
    ) AS t11
  ) AS t12
  LEFT OUTER JOIN holiday AS t13 ON t12.cal = t13."hcal" AND t12.d = t13."hd"), __let1 AS (SELECT t17.bk AS bkey, t17.d AS bt
  FROM __let0 AS t17
  WHERE t17.biz = 1), __let2 AS (SELECT t24.dk AS akey, t24.bk AS bk, t24.fol AS fol, t24.pre AS pre, CASE WHEN date_part('month', t24.fol) = date_part('month', t24.d) THEN t24.fol ELSE t24.pre END AS mf, t24.eomb AS eomb, CASE WHEN t24.nf IS NULL THEN 0 WHEN date_part('month', t24.nf) = date_part('month', t24.d) THEN 0 ELSE 1 END AS beom
  FROM (
    SELECT *, LEAD(t19.fol) OVER (PARTITION BY t16.ci ORDER BY t16.k NULLS LAST) AS nf
    FROM (
      SELECT t15.*, MAX(t15.bk) OVER (PARTITION BY t15.ci, t15.ym) AS mbk
      FROM __let0 AS t15
    ) AS t16
    JOIN (
      SELECT t18.bkey AS fkey, t18.bt AS fol
      FROM __let1 AS t18
    ) AS t19 ON t19.fkey = t16.bk + 1 - t16.biz
    JOIN (
      SELECT t20.bkey AS pkey, t20.bt AS pre
      FROM __let1 AS t20
    ) AS t21 ON t21.pkey = t16.bk
    JOIN (
      SELECT t22.bkey AS ekey, t22.bt AS eomb
      FROM __let1 AS t22
    ) AS t23 ON t23.ekey = t16.mbk
  ) AS t24), __let3 AS (SELECT t27."trade" AS trade, t27."leg" AS leg, t27."dir" AS dir, t27."kind" AS kind, t27."ccy" AS ccy, t27."notional" AS notional, t27."start_d" AS start_d, t27."end_d" AS end_d, t27."months" AS months, t27.ci AS ci, t27."bdc" AS bdc, t27."eom" AS eom, t27.pci AS pci, t27."paylag" AS paylag, t27."dc" AS dc, t27."rate" AS rate, t27."idx" AS idx, t27."lookback" AS lookback, t27."lockout" AS lockout, t27.dcid AS dcid, CASE WHEN t27."bdc" = 'F' THEN t27.s_fol WHEN t27."bdc" = 'P' THEN t27.s_pre ELSE t27.s_mf END AS sa, CASE WHEN t27."bdc" = 'F' THEN t29.t_fol WHEN t27."bdc" = 'P' THEN t29.t_pre ELSE t29.t_mf END AS ta, t29.t_beom AS tbeom, CASE WHEN date_part('month', CAST(t27."end_d" + to_days(1) AS DATE)) = date_part('month', t27."end_d") THEN 0 ELSE 1 END AS ceom
  FROM (
    SELECT *, t8.ci * 100000 + date_diff('day', DATE '2026-12-01', t8."end_d") AS t_key
    FROM (
      SELECT *, t3.ci * 100000 + date_diff('day', DATE '2026-12-01', t1."start_d") AS s_key
      FROM (
        SELECT *
        FROM legs AS t0
        WHERE t0."trade" > 1000
      ) AS t1
      JOIN (
        SELECT t2."cal" AS lc1, t2."ci" AS ci
        FROM cals AS t2
      ) AS t3 ON t1."cal" = t3.lc1
      JOIN (
        SELECT t4."cal" AS lc2, t4."ci" AS pci
        FROM cals AS t4
      ) AS t5 ON t1."paycal" = t5.lc2
      JOIN (
        SELECT t6."curve" AS dcn, t6."cid" AS dcid
        FROM curves AS t6
      ) AS t7 ON t7.dcn = CASE WHEN t1."ccy" = 'EUR' THEN 'EUR_D' ELSE 'USD_D' END
    ) AS t8
    JOIN (
      SELECT t25.akey AS s_k, t25.fol AS s_fol, t25.pre AS s_pre, t25.mf AS s_mf
      FROM __let2 AS t25
    ) AS t26 ON t8.s_key = t26.s_k
  ) AS t27
  JOIN (
    SELECT t28.akey AS t_k, t28.fol AS t_fol, t28.pre AS t_pre, t28.mf AS t_mf, t28.beom AS t_beom
    FROM __let2 AS t28
  ) AS t29 ON t27.t_key = t29.t_k), __let4 AS (SELECT t53."curve" AS icurve, t53."k" AS ik, t53."kind" AS ikind, t53."trade" AS itrade, t53."label" AS ilabel
  FROM cinst AS t53), __let5 AS (SELECT t54.icurve AS curve, t54.ik AS k, t54.ikind AS ikind, t52.kind AS kind, t52.s AS s, t52.e AS e, t52.pay AS pay, t52.yf AS yf, t52.idx AS idx
  FROM (
    SELECT *, CASE WHEN t47.paylag = 0 THEN CASE WHEN t47.bdc = 'F' THEN t49.p_fol WHEN t47.bdc = 'P' THEN t49.p_pre ELSE t49.p_mf END ELSE t51.pl END AS pay, CASE WHEN t47.dc = 'ACT_360' THEN (CAST(CAST(date_diff('day', t47.s, t47.e) AS DOUBLE) AS DOUBLE) / 360.0E0) WHEN t47.dc = 'ACT_365F' THEN (CAST(CAST(date_diff('day', t47.s, t47.e) AS DOUBLE) AS DOUBLE) / 365.0E0) WHEN t47.dc = '30_360' THEN (CAST(CAST(360 * (date_part('year', t47.e) - date_part('year', t47.s)) + 30 * (date_part('month', t47.e) - date_part('month', t47.s)) + (CASE WHEN date_part('day', t47.e) = 31 AND CASE WHEN date_part('day', t47.s) = 31 THEN 30 ELSE date_part('day', t47.s) END = 30 THEN 30 ELSE date_part('day', t47.e) END - CASE WHEN date_part('day', t47.s) = 31 THEN 30 ELSE date_part('day', t47.s) END) AS DOUBLE) AS DOUBLE) / 360.0E0) WHEN t47.dc = '30E_360' THEN (CAST(CAST(360 * (date_part('year', t47.e) - date_part('year', t47.s)) + 30 * (date_part('month', t47.e) - date_part('month', t47.s)) + (CASE WHEN date_part('day', t47.e) = 31 THEN 30 ELSE date_part('day', t47.e) END - CASE WHEN date_part('day', t47.s) = 31 THEN 30 ELSE date_part('day', t47.s) END) AS DOUBLE) AS DOUBLE) / 360.0E0) ELSE CAST(date_part('year', t47.e) - date_part('year', t47.s) - 1 AS DOUBLE) + CASE WHEN CAST(date_diff('day', make_date(date_part('year', t47.s), 1, 1), make_date(date_part('year', t47.s) + 1, 1, 1)) AS DOUBLE) = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(CAST(date_diff('day', t47.s, make_date(date_part('year', t47.s) + 1, 1, 1)) AS DOUBLE) AS DOUBLE) / CAST(CAST(date_diff('day', make_date(date_part('year', t47.s), 1, 1), make_date(date_part('year', t47.s) + 1, 1, 1)) AS DOUBLE) AS DOUBLE)) END + CASE WHEN CAST(date_diff('day', make_date(date_part('year', t47.e), 1, 1), make_date(date_part('year', t47.e) + 1, 1, 1)) AS DOUBLE) = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(CAST(date_diff('day', make_date(date_part('year', t47.e), 1, 1), t47.e) AS DOUBLE) AS DOUBLE) / CAST(CAST(date_diff('day', make_date(date_part('year', t47.e), 1, 1), make_date(date_part('year', t47.e) + 1, 1, 1)) AS DOUBLE) AS DOUBLE)) END END AS yf
    FROM (
      SELECT *, t46.pci * 100000 + date_diff('day', DATE '2026-12-01', t45.e) AS p_key
      FROM (
        SELECT t44.trade AS st, t44.leg AS sl, t44.sd AS s, t44.ed AS e
        FROM (
          SELECT t43.*, LEAD(t43.sd) OVER (PARTITION BY t43.trade, t43.leg ORDER BY t43.sd NULLS LAST) AS ed
          FROM (
            SELECT t40.trade AS trade, t40.leg AS leg, t40.sd AS sd
            FROM (
              SELECT *, CASE WHEN t37.bdc = 'F' THEN t37.r_fol WHEN t37.bdc = 'P' THEN t37.r_pre ELSE t37.r_mf END AS ra, CASE WHEN t37.eom = 1 AND t37.tbeom = 1 THEN CASE WHEN t37.bdc = 'F' THEN t39.q_fol WHEN t37.bdc = 'P' THEN t39.q_pre ELSE t39.q_mf END WHEN t37.bdc = 'F' THEN t37.r_fol WHEN t37.bdc = 'P' THEN t37.r_pre ELSE t37.r_mf END AS sd, MAX(t37.kk) OVER (PARTITION BY t37.trade, t37.leg) AS km
              FROM (
                SELECT *, t34.ci * 100000 + date_diff('day', DATE '2026-12-01', t34.re) AS q_key
                FROM (
                  SELECT *, t33.k AS kk, CAST(t31.end_d + to_months(0 - t33.k * t31.months) AS DATE) AS r0, CASE WHEN t31.eom = 1 AND t31.ceom = 1 THEN CAST(CAST(CAST(date_trunc('month', CAST(t31.end_d + to_months(0 - t33.k * t31.months) AS DATE)) AS DATE) + to_months(1) AS DATE) + to_days(-1) AS DATE) ELSE CAST(t31.end_d + to_months(0 - t33.k * t31.months) AS DATE) END AS rd, CAST(CAST(CAST(date_trunc('month', CASE WHEN t31.eom = 1 AND t31.ceom = 1 THEN CAST(CAST(CAST(date_trunc('month', CAST(t31.end_d + to_months(0 - t33.k * t31.months) AS DATE)) AS DATE) + to_months(1) AS DATE) + to_days(-1) AS DATE) ELSE CAST(t31.end_d + to_months(0 - t33.k * t31.months) AS DATE) END) AS DATE) + to_months(1) AS DATE) + to_days(-1) AS DATE) AS re, t31.ci * 100000 + date_diff('day', DATE '2026-12-01', CASE WHEN t31.eom = 1 AND t31.ceom = 1 THEN CAST(CAST(CAST(date_trunc('month', CAST(t31.end_d + to_months(0 - t33.k * t31.months) AS DATE)) AS DATE) + to_months(1) AS DATE) + to_days(-1) AS DATE) ELSE CAST(t31.end_d + to_months(0 - t33.k * t31.months) AS DATE) END) AS r_key
                  FROM (
                    SELECT t30.*, CAST(floor(CASE WHEN CAST(t30.months AS DOUBLE) = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(CAST((date_part('year', t30.end_d) - date_part('year', t30.start_d)) * 12 + (date_part('month', t30.end_d) - date_part('month', t30.start_d)) AS DOUBLE) AS DOUBLE) / CAST(CAST(t30.months AS DOUBLE) AS DOUBLE)) END) AS BIGINT) + 2 AS nk
                    FROM __let3 AS t30
                  ) AS t31
                  CROSS JOIN LATERAL (
                    SELECT UNNEST(range(1, t31.nk + 1)) AS k
                  ) AS t33
                  WHERE CASE WHEN t31.eom = 1 AND t31.ceom = 1 THEN CAST(CAST(CAST(date_trunc('month', CAST(t31.end_d + to_months(0 - t33.k * t31.months) AS DATE)) AS DATE) + to_months(1) AS DATE) + to_days(-1) AS DATE) ELSE CAST(t31.end_d + to_months(0 - t33.k * t31.months) AS DATE) END >= t31.start_d
                ) AS t34
                JOIN (
                  SELECT t35.akey AS r_k, t35.fol AS r_fol, t35.pre AS r_pre, t35.mf AS r_mf
                  FROM __let2 AS t35
                ) AS t36 ON t34.r_key = t36.r_k
              ) AS t37
              JOIN (
                SELECT t38.akey AS q_k, t38.fol AS q_fol, t38.pre AS q_pre, t38.mf AS q_mf
                FROM __let2 AS t38
              ) AS t39 ON t37.q_key = t39.q_k
            ) AS t40
            WHERE t40.kk < t40.km OR (t40.ra IS DISTINCT FROM t40.sa)
            UNION ALL
            SELECT t41.trade AS trade, t41.leg AS leg, t41.ta AS sd
            FROM __let3 AS t41
            UNION ALL
            SELECT t42.trade AS trade, t42.leg AS leg, t42.sa AS sd
            FROM __let3 AS t42
          ) AS t43
          QUALIFY LEAD(t43.sd) OVER (PARTITION BY t43.trade, t43.leg ORDER BY t43.sd NULLS LAST) IS NOT NULL
        ) AS t44
      ) AS t45
      JOIN __let3 AS t46 ON t45.st = t46.trade AND t45.sl = t46.leg
    ) AS t47
    JOIN (
      SELECT t48.akey AS p_k, t48.bk AS p_bk, t48.fol AS p_fol, t48.pre AS p_pre, t48.mf AS p_mf
      FROM __let2 AS t48
    ) AS t49 ON t47.p_key = t49.p_k
    JOIN (
      SELECT t50.bkey AS pl_n, t50.bt AS pl
      FROM __let1 AS t50
    ) AS t51 ON t51.pl_n = t49.p_bk + t47.paylag
  ) AS t52
  JOIN __let4 AS t54 ON t52.st = t54.itrade), __let6 AS (SELECT t73.curve AS curve, t73.k AS k, t73.pay AS pay, t73.v AS v, CASE WHEN t73.ieom = 1 AND t73.j_beom = 1 THEN t75.m_eomb WHEN t73.ibdc = 'F' THEN t75.m_fol WHEN t73.ibdc = 'P' THEN t75.m_pre ELSE t75.m_mf END AS mat, t73.yf AS yf
  FROM (
    SELECT *, t70.ici * 100000 + date_diff('day', DATE '2026-12-01', t70.v3) AS m_key
    FROM (
      SELECT *, t69.i_fol AS v, CAST(t69.i_fol + to_months(t67.tenor) AS DATE) AS v3, t67.ici * 100000 + date_diff('day', DATE '2026-12-01', t69.i_fol) AS j_key
      FROM (
        SELECT *, t66.ici * 100000 + date_diff('day', DATE '2026-12-01', t60.s) AS i_key
        FROM (
          SELECT *
          FROM __let5 AS t59
          WHERE t59.kind = 'IBOR'
        ) AS t60
        JOIN (
          SELECT t61."idx" AS ix, t61."tenor" AS tenor, t63.ici AS ici, t61."ibdc" AS ibdc, t61."ieom" AS ieom, t65.pcid AS pcid
          FROM indices AS t61
          JOIN (
            SELECT t62."cal" AS ixc, t62."ci" AS ici
            FROM cals AS t62
          ) AS t63 ON t61."icl" = t63.ixc
          JOIN (
            SELECT t64."curve" AS ixp, t64."cid" AS pcid
            FROM curves AS t64
          ) AS t65 ON t61."pcurve" = t65.ixp
        ) AS t66 ON t60.idx = t66.ix
      ) AS t67
      JOIN (
        SELECT t68.akey AS i_k, t68.fol AS i_fol
        FROM __let2 AS t68
      ) AS t69 ON t67.i_key = t69.i_k
    ) AS t70
    JOIN (
      SELECT t71.akey AS j_k, t71.beom AS j_beom
      FROM __let2 AS t71
    ) AS t72 ON t70.j_key = t72.j_k
  ) AS t73
  JOIN (
    SELECT t74.akey AS m_k, t74.fol AS m_fol, t74.pre AS m_pre, t74.mf AS m_mf, t74.eomb AS m_eomb
    FROM __let2 AS t74
  ) AS t75 ON t73.m_key = t75.m_k), __let7 AS (SELECT t88.icurve AS curve, t88.ik AS k, t88.fy_fol AS v, CASE WHEN t88.ibdc = 'F' THEN t90.fz_fol WHEN t88.ibdc = 'P' THEN t90.fz_pre ELSE t90.fz_mf END AS mat
  FROM (
    SELECT *, t85.ici * 100000 + date_diff('day', DATE '2026-12-01', t85."fm") AS fz_key
    FROM (
      SELECT *, t84.ici * 100000 + date_diff('day', DATE '2026-12-01', t77."fv") AS fy_key
      FROM fras AS t77
      JOIN __let4 AS t78 ON t77."trade" = t78.itrade
      JOIN (
        SELECT t79."idx" AS ix, t79."tenor" AS tenor, t81.ici AS ici, t79."ibdc" AS ibdc, t79."ieom" AS ieom, t83.pcid AS pcid
        FROM indices AS t79
        JOIN (
          SELECT t80."cal" AS ixc, t80."ci" AS ici
          FROM cals AS t80
        ) AS t81 ON t79."icl" = t81.ixc
        JOIN (
          SELECT t82."curve" AS ixp, t82."cid" AS pcid
          FROM curves AS t82
        ) AS t83 ON t79."pcurve" = t83.ixp
      ) AS t84 ON t77."fidx" = t84.ix
    ) AS t85
    JOIN (
      SELECT t86.akey AS fy_k, t86.fol AS fy_fol
      FROM __let2 AS t86
    ) AS t87 ON t85.fy_key = t87.fy_k
  ) AS t88
  JOIN (
    SELECT t89.akey AS fz_k, t89.fol AS fz_fol, t89.pre AS fz_pre, t89.mf AS fz_mf
    FROM __let2 AS t89
  ) AS t90 ON t88.fz_key = t90.fz_k), __let8 AS (SELECT t96.curve AS pc, t96.k AS pk, t96.interp AS interp, t96.pdate AS pdate, t96.tk AS tk, CASE WHEN t96.pp0 IS NULL THEN DATE '2026-12-21' ELSE t96.pp0 END AS pp, CASE WHEN t96.tp0 IS NULL THEN 0.0E0 ELSE t96.tp0 END AS tp, CASE WHEN t96.k = 1 THEN -1.0E0 WHEN t96.tpp0 IS NULL THEN 0.0E0 ELSE t96.tpp0 END AS tpp
  FROM (
    SELECT t93.curve AS curve, t93.k AS k, t95.interp AS interp, t93.d AS pdate, (CAST(CAST(date_diff('day', DATE '2026-12-21', t93.d) AS DOUBLE) AS DOUBLE) / 365.0E0) AS tk, LAG(t93.d) OVER (PARTITION BY t93.curve ORDER BY t93.k NULLS LAST) AS pp0, LAG((CAST(CAST(date_diff('day', DATE '2026-12-21', t93.d) AS DOUBLE) AS DOUBLE) / 365.0E0)) OVER (PARTITION BY t93.curve ORDER BY t93.k NULLS LAST) AS tp0, LAG((CAST(CAST(date_diff('day', DATE '2026-12-21', t93.d) AS DOUBLE) AS DOUBLE) / 365.0E0), 2) OVER (PARTITION BY t93.curve ORDER BY t93.k NULLS LAST) AS tpp0
    FROM (
      SELECT t92.*, ROW_NUMBER() OVER (PARTITION BY t92.curve, t92.k ORDER BY t92.d DESC NULLS FIRST) AS rn
      FROM (
        SELECT t57.curve AS curve, t57.k AS k, t57.e AS d
        FROM __let5 AS t57
        UNION ALL
        SELECT t58.curve AS curve, t58.k AS k, t58.pay AS d
        FROM __let5 AS t58
        UNION ALL
        SELECT t76.curve AS curve, t76.k AS k, t76.mat AS d
        FROM __let6 AS t76
        UNION ALL
        SELECT t91.curve AS curve, t91.k AS k, t91.mat AS d
        FROM __let7 AS t91
      ) AS t92
      QUALIFY ROW_NUMBER() OVER (PARTITION BY t92.curve, t92.k ORDER BY t92.d DESC NULLS FIRST) = 1
    ) AS t93
    JOIN (
      SELECT t94."curve" AS cname, t94."interp" AS interp
      FROM curves AS t94
    ) AS t95 ON t93.curve = t95.cname
  ) AS t96), __let9 AS (SELECT *
  FROM (
    SELECT *
    FROM __let5 AS t55
    WHERE t55.ikind = 'OIS'
  ) AS t56
  JOIN __let8 AS t97 ON t56.curve = t97.pc AND t56.k = t97.pk), __let10 AS (SELECT t100.curve AS curve, t100.k AS k, t100.s AS s, t100.e AS e, ROW_NUMBER() OVER (PARTITION BY t100.curve, t100.k ORDER BY t100.s NULLS LAST) AS ra, ROW_NUMBER() OVER (PARTITION BY t100.curve, t100.k ORDER BY t100.e DESC NULLS FIRST) AS rb
  FROM __let9 AS t100
  WHERE t100.kind = 'OIS'), __let11 AS (SELECT t108.curve AS curve, t108.k AS k, t108.role AS role, t108.j AS j, t108.dp AS dp, t108.fa AS fa, t108.t1 AS t1, CASE WHEN t108.d1 >= t108.pp THEN 0.0E0 WHEN t108.k = 2 THEN 0.0E0 WHEN t108.interp = 'LINEAR_ZERO' THEN (1.0E0 - CASE WHEN t108.tp - t108.tpp = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(t108.t1 - t108.tpp AS DOUBLE) / CAST(t108.tp - t108.tpp AS DOUBLE)) END) * t108.t1 ELSE (1.0E0 - CASE WHEN t108.tp - t108.tpp = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(t108.t1 - t108.tpp AS DOUBLE) / CAST(t108.tp - t108.tpp AS DOUBLE)) END) * t108.tpp END - t108.rt * CASE WHEN t108.d2 >= t108.pp THEN 0.0E0 WHEN t108.k = 2 THEN 0.0E0 WHEN t108.interp = 'LINEAR_ZERO' THEN (1.0E0 - CASE WHEN t108.tp - t108.tpp = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(t108.t2 - t108.tpp AS DOUBLE) / CAST(t108.tp - t108.tpp AS DOUBLE)) END) * t108.t2 ELSE (1.0E0 - CASE WHEN t108.tp - t108.tpp = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(t108.t2 - t108.tpp AS DOUBLE) / CAST(t108.tp - t108.tpp AS DOUBLE)) END) * t108.tpp END AS ca2, CASE WHEN t108.d1 >= t108.pp THEN CASE WHEN t108.k = 1 THEN 0.0E0 WHEN t108.interp = 'LINEAR_ZERO' THEN (1.0E0 - CASE WHEN t108.tk - t108.tp = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(t108.t1 - t108.tp AS DOUBLE) / CAST(t108.tk - t108.tp AS DOUBLE)) END) * t108.t1 ELSE (1.0E0 - CASE WHEN t108.tk - t108.tp = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(t108.t1 - t108.tp AS DOUBLE) / CAST(t108.tk - t108.tp AS DOUBLE)) END) * t108.tp END WHEN t108.k = 2 THEN t108.t1 WHEN t108.interp = 'LINEAR_ZERO' THEN CASE WHEN t108.tp - t108.tpp = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(t108.t1 - t108.tpp AS DOUBLE) / CAST(t108.tp - t108.tpp AS DOUBLE)) END * t108.t1 ELSE CASE WHEN t108.tp - t108.tpp = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(t108.t1 - t108.tpp AS DOUBLE) / CAST(t108.tp - t108.tpp AS DOUBLE)) END * t108.tp END - t108.rt * CASE WHEN t108.d2 >= t108.pp THEN CASE WHEN t108.k = 1 THEN 0.0E0 WHEN t108.interp = 'LINEAR_ZERO' THEN (1.0E0 - CASE WHEN t108.tk - t108.tp = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(t108.t2 - t108.tp AS DOUBLE) / CAST(t108.tk - t108.tp AS DOUBLE)) END) * t108.t2 ELSE (1.0E0 - CASE WHEN t108.tk - t108.tp = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(t108.t2 - t108.tp AS DOUBLE) / CAST(t108.tk - t108.tp AS DOUBLE)) END) * t108.tp END WHEN t108.k = 2 THEN t108.t2 WHEN t108.interp = 'LINEAR_ZERO' THEN CASE WHEN t108.tp - t108.tpp = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(t108.t2 - t108.tpp AS DOUBLE) / CAST(t108.tp - t108.tpp AS DOUBLE)) END * t108.t2 ELSE CASE WHEN t108.tp - t108.tpp = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(t108.t2 - t108.tpp AS DOUBLE) / CAST(t108.tp - t108.tpp AS DOUBLE)) END * t108.tp END AS ca, CASE WHEN t108.d1 >= t108.pp THEN CASE WHEN t108.k = 1 THEN t108.t1 WHEN t108.interp = 'LINEAR_ZERO' THEN CASE WHEN t108.tk - t108.tp = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(t108.t1 - t108.tp AS DOUBLE) / CAST(t108.tk - t108.tp AS DOUBLE)) END * t108.t1 ELSE CASE WHEN t108.tk - t108.tp = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(t108.t1 - t108.tp AS DOUBLE) / CAST(t108.tk - t108.tp AS DOUBLE)) END * t108.tk END ELSE 0.0E0 END - t108.rt * CASE WHEN t108.d2 >= t108.pp THEN CASE WHEN t108.k = 1 THEN t108.t2 WHEN t108.interp = 'LINEAR_ZERO' THEN CASE WHEN t108.tk - t108.tp = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(t108.t2 - t108.tp AS DOUBLE) / CAST(t108.tk - t108.tp AS DOUBLE)) END * t108.t2 ELSE CASE WHEN t108.tk - t108.tp = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(t108.t2 - t108.tp AS DOUBLE) / CAST(t108.tk - t108.tp AS DOUBLE)) END * t108.tk END ELSE 0.0E0 END AS cb
  FROM (
    SELECT *, (CAST(CAST(date_diff('day', DATE '2026-12-21', t106.d1) AS DOUBLE) AS DOUBLE) / 365.0E0) AS t1, (CAST(CAST(date_diff('day', DATE '2026-12-21', t106.d2) AS DOUBLE) AS DOUBLE) / 365.0E0) AS t2, ROW_NUMBER() OVER (PARTITION BY t106.curve, t106.k ORDER BY t106.role NULLS LAST, t106.d1 NULLS LAST, t106.d2 NULLS LAST) AS j
    FROM (
      SELECT t98.curve AS curve, t98.k AS k, 'FIX' AS role, t98.pay AS d1, t98.pay AS d2, t98.pay AS dp, t98.yf AS fa, 0.0E0 AS rt
      FROM __let9 AS t98
      WHERE t98.kind = 'FIXED' AND t98.pay > t98.pp
      UNION ALL
      SELECT t99.curve AS curve, t99.k AS k, 'PREV' AS role, t99.pp AS d1, t99.pp AS d2, t99.pp AS dp, 1.0E0 AS fa, 0.0E0 AS rt
      FROM __let9 AS t99
      WHERE t99.kind = 'FIXED' AND t99.pay <= t99.pp
      GROUP BY t99.curve, t99.k, t99.pp
      UNION ALL
      SELECT t101.curve AS curve, t101.k AS k, 'END' AS role, t101.e AS d1, t101.e AS d2, t101.e AS dp, -1.0E0 AS fa, 0.0E0 AS rt
      FROM __let10 AS t101
      WHERE t101.rb = 1
      UNION ALL
      SELECT t102.curve AS curve, t102.k AS k, 'PS' AS role, t102.s AS d1, t102.s AS d2, t102.s AS dp, 1.0E0 AS fa, 0.0E0 AS rt
      FROM __let10 AS t102
      WHERE t102.ra = 1 AND t102.k = 1
      UNION ALL
      SELECT t103.curve AS curve, t103.k AS k, 'RAT' AS role, t103.v AS d1, t103.mat AS d2, t103.v AS dp, 1.0E0 AS fa, 1.0E0 AS rt
      FROM __let7 AS t103
      UNION ALL
      SELECT t104.curve AS curve, t104.k AS k, 'FLT' AS role, t104.v AS d1, t104.mat AS d2, t104.pay AS dp, CASE WHEN (CAST(CAST(date_diff('day', t104.v, t104.mat) AS DOUBLE) AS DOUBLE) / 360.0E0) = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(t104.yf AS DOUBLE) / CAST((CAST(CAST(date_diff('day', t104.v, t104.mat) AS DOUBLE) AS DOUBLE) / 360.0E0) AS DOUBLE)) END AS fa, 1.0E0 AS rt
      FROM __let6 AS t104
      JOIN __let8 AS t105 ON t104.curve = t105.pc AND t104.k = t105.pk
      WHERE t104.mat > t105.pp
    ) AS t106
    JOIN __let8 AS t107 ON t106.curve = t107.pc AND t106.k = t107.pk
  ) AS t108), __let12 AS (SELECT t112.sid AS sid, t112.qcurve AS qcurve, t112.qk AS qk, t112.q AS q, CASE WHEN t112.qp0 IS NULL THEN t112.q ELSE t112.qp0 END AS qp
  FROM (
    SELECT t111."sid" AS sid, t111."qcurve" AS qcurve, t111."qk" AS qk, t111."q" AS q, LAG(t111."q") OVER (PARTITION BY t111."sid", t111."qcurve" ORDER BY t111."qk" NULLS LAST) AS qp0
    FROM quotes AS t111
  ) AS t112), __let13 AS (SELECT t114.sid AS csid, t114.curve AS ccurve, t114.k AS ck, t114.g AS g, 0.0E0 AS k0, CASE WHEN t114.k = 1 THEN 0.0E0 ELSE 1.0E0 - t114.kp END AS k1, t114.c_1 AS c_1, t114.c_2 AS c_2, t114.c_3 AS c_3, t114.c_4 AS c_4, t114.c_5 AS c_5, t114.c_6 AS c_6, t114.c_7 AS c_7, t114.c_8 AS c_8, t114.c_9 AS c_9, t114.c_10 AS c_10, t114.c_11 AS c_11, t114.c_12 AS c_12, t114.c_13 AS c_13, t114.c_14 AS c_14, t114.c_15 AS c_15, t114.c_16 AS c_16, t114.c_17 AS c_17, t114.c_18 AS c_18, t114.c_19 AS c_19, t114.c_20 AS c_20
  FROM (
    SELECT t113.sid, t110.curve, t110.k, MAX(t113.q) AS g, SUM(CASE WHEN t110.role = 'PREV' THEN CASE WHEN t110.role = 'FIX' THEN 0.0E0 - t113.q * t110.fa WHEN t110.role = 'PREV' THEN CASE WHEN t113.qp = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(t113.q AS DOUBLE) / CAST(t113.qp AS DOUBLE)) END ELSE t110.fa END ELSE 0.0E0 END) AS kp, SUM(CASE WHEN t110.j = 1 THEN CASE WHEN t110.role = 'FIX' THEN 0.0E0 - t113.q * t110.fa WHEN t110.role = 'PREV' THEN CASE WHEN t113.qp = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(t113.q AS DOUBLE) / CAST(t113.qp AS DOUBLE)) END ELSE t110.fa END ELSE 0.0E0 END) AS c_1, SUM(CASE WHEN t110.j = 2 THEN CASE WHEN t110.role = 'FIX' THEN 0.0E0 - t113.q * t110.fa WHEN t110.role = 'PREV' THEN CASE WHEN t113.qp = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(t113.q AS DOUBLE) / CAST(t113.qp AS DOUBLE)) END ELSE t110.fa END ELSE 0.0E0 END) AS c_2, SUM(CASE WHEN t110.j = 3 THEN CASE WHEN t110.role = 'FIX' THEN 0.0E0 - t113.q * t110.fa WHEN t110.role = 'PREV' THEN CASE WHEN t113.qp = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(t113.q AS DOUBLE) / CAST(t113.qp AS DOUBLE)) END ELSE t110.fa END ELSE 0.0E0 END) AS c_3, SUM(CASE WHEN t110.j = 4 THEN CASE WHEN t110.role = 'FIX' THEN 0.0E0 - t113.q * t110.fa WHEN t110.role = 'PREV' THEN CASE WHEN t113.qp = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(t113.q AS DOUBLE) / CAST(t113.qp AS DOUBLE)) END ELSE t110.fa END ELSE 0.0E0 END) AS c_4, SUM(CASE WHEN t110.j = 5 THEN CASE WHEN t110.role = 'FIX' THEN 0.0E0 - t113.q * t110.fa WHEN t110.role = 'PREV' THEN CASE WHEN t113.qp = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(t113.q AS DOUBLE) / CAST(t113.qp AS DOUBLE)) END ELSE t110.fa END ELSE 0.0E0 END) AS c_5, SUM(CASE WHEN t110.j = 6 THEN CASE WHEN t110.role = 'FIX' THEN 0.0E0 - t113.q * t110.fa WHEN t110.role = 'PREV' THEN CASE WHEN t113.qp = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(t113.q AS DOUBLE) / CAST(t113.qp AS DOUBLE)) END ELSE t110.fa END ELSE 0.0E0 END) AS c_6, SUM(CASE WHEN t110.j = 7 THEN CASE WHEN t110.role = 'FIX' THEN 0.0E0 - t113.q * t110.fa WHEN t110.role = 'PREV' THEN CASE WHEN t113.qp = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(t113.q AS DOUBLE) / CAST(t113.qp AS DOUBLE)) END ELSE t110.fa END ELSE 0.0E0 END) AS c_7, SUM(CASE WHEN t110.j = 8 THEN CASE WHEN t110.role = 'FIX' THEN 0.0E0 - t113.q * t110.fa WHEN t110.role = 'PREV' THEN CASE WHEN t113.qp = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(t113.q AS DOUBLE) / CAST(t113.qp AS DOUBLE)) END ELSE t110.fa END ELSE 0.0E0 END) AS c_8, SUM(CASE WHEN t110.j = 9 THEN CASE WHEN t110.role = 'FIX' THEN 0.0E0 - t113.q * t110.fa WHEN t110.role = 'PREV' THEN CASE WHEN t113.qp = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(t113.q AS DOUBLE) / CAST(t113.qp AS DOUBLE)) END ELSE t110.fa END ELSE 0.0E0 END) AS c_9, SUM(CASE WHEN t110.j = 10 THEN CASE WHEN t110.role = 'FIX' THEN 0.0E0 - t113.q * t110.fa WHEN t110.role = 'PREV' THEN CASE WHEN t113.qp = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(t113.q AS DOUBLE) / CAST(t113.qp AS DOUBLE)) END ELSE t110.fa END ELSE 0.0E0 END) AS c_10, SUM(CASE WHEN t110.j = 11 THEN CASE WHEN t110.role = 'FIX' THEN 0.0E0 - t113.q * t110.fa WHEN t110.role = 'PREV' THEN CASE WHEN t113.qp = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(t113.q AS DOUBLE) / CAST(t113.qp AS DOUBLE)) END ELSE t110.fa END ELSE 0.0E0 END) AS c_11, SUM(CASE WHEN t110.j = 12 THEN CASE WHEN t110.role = 'FIX' THEN 0.0E0 - t113.q * t110.fa WHEN t110.role = 'PREV' THEN CASE WHEN t113.qp = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(t113.q AS DOUBLE) / CAST(t113.qp AS DOUBLE)) END ELSE t110.fa END ELSE 0.0E0 END) AS c_12, SUM(CASE WHEN t110.j = 13 THEN CASE WHEN t110.role = 'FIX' THEN 0.0E0 - t113.q * t110.fa WHEN t110.role = 'PREV' THEN CASE WHEN t113.qp = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(t113.q AS DOUBLE) / CAST(t113.qp AS DOUBLE)) END ELSE t110.fa END ELSE 0.0E0 END) AS c_13, SUM(CASE WHEN t110.j = 14 THEN CASE WHEN t110.role = 'FIX' THEN 0.0E0 - t113.q * t110.fa WHEN t110.role = 'PREV' THEN CASE WHEN t113.qp = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(t113.q AS DOUBLE) / CAST(t113.qp AS DOUBLE)) END ELSE t110.fa END ELSE 0.0E0 END) AS c_14, SUM(CASE WHEN t110.j = 15 THEN CASE WHEN t110.role = 'FIX' THEN 0.0E0 - t113.q * t110.fa WHEN t110.role = 'PREV' THEN CASE WHEN t113.qp = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(t113.q AS DOUBLE) / CAST(t113.qp AS DOUBLE)) END ELSE t110.fa END ELSE 0.0E0 END) AS c_15, SUM(CASE WHEN t110.j = 16 THEN CASE WHEN t110.role = 'FIX' THEN 0.0E0 - t113.q * t110.fa WHEN t110.role = 'PREV' THEN CASE WHEN t113.qp = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(t113.q AS DOUBLE) / CAST(t113.qp AS DOUBLE)) END ELSE t110.fa END ELSE 0.0E0 END) AS c_16, SUM(CASE WHEN t110.j = 17 THEN CASE WHEN t110.role = 'FIX' THEN 0.0E0 - t113.q * t110.fa WHEN t110.role = 'PREV' THEN CASE WHEN t113.qp = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(t113.q AS DOUBLE) / CAST(t113.qp AS DOUBLE)) END ELSE t110.fa END ELSE 0.0E0 END) AS c_17, SUM(CASE WHEN t110.j = 18 THEN CASE WHEN t110.role = 'FIX' THEN 0.0E0 - t113.q * t110.fa WHEN t110.role = 'PREV' THEN CASE WHEN t113.qp = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(t113.q AS DOUBLE) / CAST(t113.qp AS DOUBLE)) END ELSE t110.fa END ELSE 0.0E0 END) AS c_18, SUM(CASE WHEN t110.j = 19 THEN CASE WHEN t110.role = 'FIX' THEN 0.0E0 - t113.q * t110.fa WHEN t110.role = 'PREV' THEN CASE WHEN t113.qp = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(t113.q AS DOUBLE) / CAST(t113.qp AS DOUBLE)) END ELSE t110.fa END ELSE 0.0E0 END) AS c_19, SUM(CASE WHEN t110.j = 20 THEN CASE WHEN t110.role = 'FIX' THEN 0.0E0 - t113.q * t110.fa WHEN t110.role = 'PREV' THEN CASE WHEN t113.qp = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(t113.q AS DOUBLE) / CAST(t113.qp AS DOUBLE)) END ELSE t110.fa END ELSE 0.0E0 END) AS c_20
    FROM (
      SELECT t109.curve AS curve, t109.k AS k, t109.role AS role, t109.j AS j, t109.fa AS fa
      FROM __let11 AS t109
      WHERE t109.curve = 'EUR_D'
    ) AS t110
    JOIN __let12 AS t113 ON t110.curve = t113.qcurve AND t110.k = t113.qk
    GROUP BY t113.sid, t110.curve, t110.k
  ) AS t114), __let14 AS (SELECT t119.curve AS sc, t119.k AS sk, SUM(CASE WHEN t119.role = 'PS' THEN t119.t1 ELSE 0.0E0 END) AS pst, SUM(CASE WHEN t119.j = 1 THEN t119.ca2 ELSE 0.0E0 END) AS a2_1, SUM(CASE WHEN t119.j = 2 THEN t119.ca2 ELSE 0.0E0 END) AS a2_2, SUM(CASE WHEN t119.j = 3 THEN t119.ca2 ELSE 0.0E0 END) AS a2_3, SUM(CASE WHEN t119.j = 4 THEN t119.ca2 ELSE 0.0E0 END) AS a2_4, SUM(CASE WHEN t119.j = 5 THEN t119.ca2 ELSE 0.0E0 END) AS a2_5, SUM(CASE WHEN t119.j = 6 THEN t119.ca2 ELSE 0.0E0 END) AS a2_6, SUM(CASE WHEN t119.j = 7 THEN t119.ca2 ELSE 0.0E0 END) AS a2_7, SUM(CASE WHEN t119.j = 8 THEN t119.ca2 ELSE 0.0E0 END) AS a2_8, SUM(CASE WHEN t119.j = 9 THEN t119.ca2 ELSE 0.0E0 END) AS a2_9, SUM(CASE WHEN t119.j = 10 THEN t119.ca2 ELSE 0.0E0 END) AS a2_10, SUM(CASE WHEN t119.j = 11 THEN t119.ca2 ELSE 0.0E0 END) AS a2_11, SUM(CASE WHEN t119.j = 12 THEN t119.ca2 ELSE 0.0E0 END) AS a2_12, SUM(CASE WHEN t119.j = 13 THEN t119.ca2 ELSE 0.0E0 END) AS a2_13, SUM(CASE WHEN t119.j = 14 THEN t119.ca2 ELSE 0.0E0 END) AS a2_14, SUM(CASE WHEN t119.j = 15 THEN t119.ca2 ELSE 0.0E0 END) AS a2_15, SUM(CASE WHEN t119.j = 16 THEN t119.ca2 ELSE 0.0E0 END) AS a2_16, SUM(CASE WHEN t119.j = 17 THEN t119.ca2 ELSE 0.0E0 END) AS a2_17, SUM(CASE WHEN t119.j = 18 THEN t119.ca2 ELSE 0.0E0 END) AS a2_18, SUM(CASE WHEN t119.j = 19 THEN t119.ca2 ELSE 0.0E0 END) AS a2_19, SUM(CASE WHEN t119.j = 20 THEN t119.ca2 ELSE 0.0E0 END) AS a2_20, SUM(CASE WHEN t119.j = 1 THEN t119.ca ELSE 0.0E0 END) AS a_1, SUM(CASE WHEN t119.j = 2 THEN t119.ca ELSE 0.0E0 END) AS a_2, SUM(CASE WHEN t119.j = 3 THEN t119.ca ELSE 0.0E0 END) AS a_3, SUM(CASE WHEN t119.j = 4 THEN t119.ca ELSE 0.0E0 END) AS a_4, SUM(CASE WHEN t119.j = 5 THEN t119.ca ELSE 0.0E0 END) AS a_5, SUM(CASE WHEN t119.j = 6 THEN t119.ca ELSE 0.0E0 END) AS a_6, SUM(CASE WHEN t119.j = 7 THEN t119.ca ELSE 0.0E0 END) AS a_7, SUM(CASE WHEN t119.j = 8 THEN t119.ca ELSE 0.0E0 END) AS a_8, SUM(CASE WHEN t119.j = 9 THEN t119.ca ELSE 0.0E0 END) AS a_9, SUM(CASE WHEN t119.j = 10 THEN t119.ca ELSE 0.0E0 END) AS a_10, SUM(CASE WHEN t119.j = 11 THEN t119.ca ELSE 0.0E0 END) AS a_11, SUM(CASE WHEN t119.j = 12 THEN t119.ca ELSE 0.0E0 END) AS a_12, SUM(CASE WHEN t119.j = 13 THEN t119.ca ELSE 0.0E0 END) AS a_13, SUM(CASE WHEN t119.j = 14 THEN t119.ca ELSE 0.0E0 END) AS a_14, SUM(CASE WHEN t119.j = 15 THEN t119.ca ELSE 0.0E0 END) AS a_15, SUM(CASE WHEN t119.j = 16 THEN t119.ca ELSE 0.0E0 END) AS a_16, SUM(CASE WHEN t119.j = 17 THEN t119.ca ELSE 0.0E0 END) AS a_17, SUM(CASE WHEN t119.j = 18 THEN t119.ca ELSE 0.0E0 END) AS a_18, SUM(CASE WHEN t119.j = 19 THEN t119.ca ELSE 0.0E0 END) AS a_19, SUM(CASE WHEN t119.j = 20 THEN t119.ca ELSE 0.0E0 END) AS a_20, SUM(CASE WHEN t119.j = 1 THEN t119.cb ELSE 0.0E0 END) AS b_1, SUM(CASE WHEN t119.j = 2 THEN t119.cb ELSE 0.0E0 END) AS b_2, SUM(CASE WHEN t119.j = 3 THEN t119.cb ELSE 0.0E0 END) AS b_3, SUM(CASE WHEN t119.j = 4 THEN t119.cb ELSE 0.0E0 END) AS b_4, SUM(CASE WHEN t119.j = 5 THEN t119.cb ELSE 0.0E0 END) AS b_5, SUM(CASE WHEN t119.j = 6 THEN t119.cb ELSE 0.0E0 END) AS b_6, SUM(CASE WHEN t119.j = 7 THEN t119.cb ELSE 0.0E0 END) AS b_7, SUM(CASE WHEN t119.j = 8 THEN t119.cb ELSE 0.0E0 END) AS b_8, SUM(CASE WHEN t119.j = 9 THEN t119.cb ELSE 0.0E0 END) AS b_9, SUM(CASE WHEN t119.j = 10 THEN t119.cb ELSE 0.0E0 END) AS b_10, SUM(CASE WHEN t119.j = 11 THEN t119.cb ELSE 0.0E0 END) AS b_11, SUM(CASE WHEN t119.j = 12 THEN t119.cb ELSE 0.0E0 END) AS b_12, SUM(CASE WHEN t119.j = 13 THEN t119.cb ELSE 0.0E0 END) AS b_13, SUM(CASE WHEN t119.j = 14 THEN t119.cb ELSE 0.0E0 END) AS b_14, SUM(CASE WHEN t119.j = 15 THEN t119.cb ELSE 0.0E0 END) AS b_15, SUM(CASE WHEN t119.j = 16 THEN t119.cb ELSE 0.0E0 END) AS b_16, SUM(CASE WHEN t119.j = 17 THEN t119.cb ELSE 0.0E0 END) AS b_17, SUM(CASE WHEN t119.j = 18 THEN t119.cb ELSE 0.0E0 END) AS b_18, SUM(CASE WHEN t119.j = 19 THEN t119.cb ELSE 0.0E0 END) AS b_19, SUM(CASE WHEN t119.j = 20 THEN t119.cb ELSE 0.0E0 END) AS b_20
  FROM __let11 AS t119
  GROUP BY t119.curve, t119.k), __let15 AS (SELECT *
  FROM (
    WITH RECURSIVE __WALK0 AS (SELECT t115.csid AS sid, t115.ccurve AS curve, 1 AS k, 0 AS it, t115.g AS u, 0.0E0 AS dl, 0.0E0 AS zp, 0.0E0 AS zpp, 1.0E0 AS ps
      FROM __let13 AS t115
      WHERE t115.ck = 1
      UNION ALL
      SELECT t117.sid AS sid, t117.curve AS curve, CASE WHEN t117.it > 0 AND abs(t117.dl) <= 1.0E-10 THEN t117.k + 1 ELSE t117.k END AS k, CASE WHEN t117.it > 0 AND abs(t117.dl) <= 1.0E-10 THEN 0 ELSE t117.it + 1 END AS it, t117.u - t117.dl AS u, CASE WHEN t117.it > 0 AND abs(t117.dl) <= 1.0E-10 THEN 0.0E0 WHEN 0.0E0 - t121.b_1 * (t118.c_1 * exp(0.0E0 - (t121.a2_1 * t117.zpp + t121.a_1 * t117.zp + t121.b_1 * (t117.u - t117.dl)))) + (0.0E0 - t121.b_2 * (t118.c_2 * exp(0.0E0 - (t121.a2_2 * t117.zpp + t121.a_2 * t117.zp + t121.b_2 * (t117.u - t117.dl))))) + (0.0E0 - t121.b_3 * (t118.c_3 * exp(0.0E0 - (t121.a2_3 * t117.zpp + t121.a_3 * t117.zp + t121.b_3 * (t117.u - t117.dl))))) + (0.0E0 - t121.b_4 * (t118.c_4 * exp(0.0E0 - (t121.a2_4 * t117.zpp + t121.a_4 * t117.zp + t121.b_4 * (t117.u - t117.dl))))) + (0.0E0 - t121.b_5 * (t118.c_5 * exp(0.0E0 - (t121.a2_5 * t117.zpp + t121.a_5 * t117.zp + t121.b_5 * (t117.u - t117.dl))))) + (0.0E0 - t121.b_6 * (t118.c_6 * exp(0.0E0 - (t121.a2_6 * t117.zpp + t121.a_6 * t117.zp + t121.b_6 * (t117.u - t117.dl))))) + (0.0E0 - t121.b_7 * (t118.c_7 * exp(0.0E0 - (t121.a2_7 * t117.zpp + t121.a_7 * t117.zp + t121.b_7 * (t117.u - t117.dl))))) + (0.0E0 - t121.b_8 * (t118.c_8 * exp(0.0E0 - (t121.a2_8 * t117.zpp + t121.a_8 * t117.zp + t121.b_8 * (t117.u - t117.dl))))) + (0.0E0 - t121.b_9 * (t118.c_9 * exp(0.0E0 - (t121.a2_9 * t117.zpp + t121.a_9 * t117.zp + t121.b_9 * (t117.u - t117.dl))))) + (0.0E0 - t121.b_10 * (t118.c_10 * exp(0.0E0 - (t121.a2_10 * t117.zpp + t121.a_10 * t117.zp + t121.b_10 * (t117.u - t117.dl))))) + (0.0E0 - t121.b_11 * (t118.c_11 * exp(0.0E0 - (t121.a2_11 * t117.zpp + t121.a_11 * t117.zp + t121.b_11 * (t117.u - t117.dl))))) + (0.0E0 - t121.b_12 * (t118.c_12 * exp(0.0E0 - (t121.a2_12 * t117.zpp + t121.a_12 * t117.zp + t121.b_12 * (t117.u - t117.dl))))) + (0.0E0 - t121.b_13 * (t118.c_13 * exp(0.0E0 - (t121.a2_13 * t117.zpp + t121.a_13 * t117.zp + t121.b_13 * (t117.u - t117.dl))))) + (0.0E0 - t121.b_14 * (t118.c_14 * exp(0.0E0 - (t121.a2_14 * t117.zpp + t121.a_14 * t117.zp + t121.b_14 * (t117.u - t117.dl))))) + (0.0E0 - t121.b_15 * (t118.c_15 * exp(0.0E0 - (t121.a2_15 * t117.zpp + t121.a_15 * t117.zp + t121.b_15 * (t117.u - t117.dl))))) + (0.0E0 - t121.b_16 * (t118.c_16 * exp(0.0E0 - (t121.a2_16 * t117.zpp + t121.a_16 * t117.zp + t121.b_16 * (t117.u - t117.dl))))) + (0.0E0 - t121.b_17 * (t118.c_17 * exp(0.0E0 - (t121.a2_17 * t117.zpp + t121.a_17 * t117.zp + t121.b_17 * (t117.u - t117.dl))))) + (0.0E0 - t121.b_18 * (t118.c_18 * exp(0.0E0 - (t121.a2_18 * t117.zpp + t121.a_18 * t117.zp + t121.b_18 * (t117.u - t117.dl))))) + (0.0E0 - t121.b_19 * (t118.c_19 * exp(0.0E0 - (t121.a2_19 * t117.zpp + t121.a_19 * t117.zp + t121.b_19 * (t117.u - t117.dl))))) + (0.0E0 - t121.b_20 * (t118.c_20 * exp(0.0E0 - (t121.a2_20 * t117.zpp + t121.a_20 * t117.zp + t121.b_20 * (t117.u - t117.dl))))) = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(t118.k0 + t118.k1 * t117.ps + t118.c_1 * exp(0.0E0 - (t121.a2_1 * t117.zpp + t121.a_1 * t117.zp + t121.b_1 * (t117.u - t117.dl))) + t118.c_2 * exp(0.0E0 - (t121.a2_2 * t117.zpp + t121.a_2 * t117.zp + t121.b_2 * (t117.u - t117.dl))) + t118.c_3 * exp(0.0E0 - (t121.a2_3 * t117.zpp + t121.a_3 * t117.zp + t121.b_3 * (t117.u - t117.dl))) + t118.c_4 * exp(0.0E0 - (t121.a2_4 * t117.zpp + t121.a_4 * t117.zp + t121.b_4 * (t117.u - t117.dl))) + t118.c_5 * exp(0.0E0 - (t121.a2_5 * t117.zpp + t121.a_5 * t117.zp + t121.b_5 * (t117.u - t117.dl))) + t118.c_6 * exp(0.0E0 - (t121.a2_6 * t117.zpp + t121.a_6 * t117.zp + t121.b_6 * (t117.u - t117.dl))) + t118.c_7 * exp(0.0E0 - (t121.a2_7 * t117.zpp + t121.a_7 * t117.zp + t121.b_7 * (t117.u - t117.dl))) + t118.c_8 * exp(0.0E0 - (t121.a2_8 * t117.zpp + t121.a_8 * t117.zp + t121.b_8 * (t117.u - t117.dl))) + t118.c_9 * exp(0.0E0 - (t121.a2_9 * t117.zpp + t121.a_9 * t117.zp + t121.b_9 * (t117.u - t117.dl))) + t118.c_10 * exp(0.0E0 - (t121.a2_10 * t117.zpp + t121.a_10 * t117.zp + t121.b_10 * (t117.u - t117.dl))) + t118.c_11 * exp(0.0E0 - (t121.a2_11 * t117.zpp + t121.a_11 * t117.zp + t121.b_11 * (t117.u - t117.dl))) + t118.c_12 * exp(0.0E0 - (t121.a2_12 * t117.zpp + t121.a_12 * t117.zp + t121.b_12 * (t117.u - t117.dl))) + t118.c_13 * exp(0.0E0 - (t121.a2_13 * t117.zpp + t121.a_13 * t117.zp + t121.b_13 * (t117.u - t117.dl))) + t118.c_14 * exp(0.0E0 - (t121.a2_14 * t117.zpp + t121.a_14 * t117.zp + t121.b_14 * (t117.u - t117.dl))) + t118.c_15 * exp(0.0E0 - (t121.a2_15 * t117.zpp + t121.a_15 * t117.zp + t121.b_15 * (t117.u - t117.dl))) + t118.c_16 * exp(0.0E0 - (t121.a2_16 * t117.zpp + t121.a_16 * t117.zp + t121.b_16 * (t117.u - t117.dl))) + t118.c_17 * exp(0.0E0 - (t121.a2_17 * t117.zpp + t121.a_17 * t117.zp + t121.b_17 * (t117.u - t117.dl))) + t118.c_18 * exp(0.0E0 - (t121.a2_18 * t117.zpp + t121.a_18 * t117.zp + t121.b_18 * (t117.u - t117.dl))) + t118.c_19 * exp(0.0E0 - (t121.a2_19 * t117.zpp + t121.a_19 * t117.zp + t121.b_19 * (t117.u - t117.dl))) + t118.c_20 * exp(0.0E0 - (t121.a2_20 * t117.zpp + t121.a_20 * t117.zp + t121.b_20 * (t117.u - t117.dl))) AS DOUBLE) / CAST(0.0E0 - t121.b_1 * (t118.c_1 * exp(0.0E0 - (t121.a2_1 * t117.zpp + t121.a_1 * t117.zp + t121.b_1 * (t117.u - t117.dl)))) + (0.0E0 - t121.b_2 * (t118.c_2 * exp(0.0E0 - (t121.a2_2 * t117.zpp + t121.a_2 * t117.zp + t121.b_2 * (t117.u - t117.dl))))) + (0.0E0 - t121.b_3 * (t118.c_3 * exp(0.0E0 - (t121.a2_3 * t117.zpp + t121.a_3 * t117.zp + t121.b_3 * (t117.u - t117.dl))))) + (0.0E0 - t121.b_4 * (t118.c_4 * exp(0.0E0 - (t121.a2_4 * t117.zpp + t121.a_4 * t117.zp + t121.b_4 * (t117.u - t117.dl))))) + (0.0E0 - t121.b_5 * (t118.c_5 * exp(0.0E0 - (t121.a2_5 * t117.zpp + t121.a_5 * t117.zp + t121.b_5 * (t117.u - t117.dl))))) + (0.0E0 - t121.b_6 * (t118.c_6 * exp(0.0E0 - (t121.a2_6 * t117.zpp + t121.a_6 * t117.zp + t121.b_6 * (t117.u - t117.dl))))) + (0.0E0 - t121.b_7 * (t118.c_7 * exp(0.0E0 - (t121.a2_7 * t117.zpp + t121.a_7 * t117.zp + t121.b_7 * (t117.u - t117.dl))))) + (0.0E0 - t121.b_8 * (t118.c_8 * exp(0.0E0 - (t121.a2_8 * t117.zpp + t121.a_8 * t117.zp + t121.b_8 * (t117.u - t117.dl))))) + (0.0E0 - t121.b_9 * (t118.c_9 * exp(0.0E0 - (t121.a2_9 * t117.zpp + t121.a_9 * t117.zp + t121.b_9 * (t117.u - t117.dl))))) + (0.0E0 - t121.b_10 * (t118.c_10 * exp(0.0E0 - (t121.a2_10 * t117.zpp + t121.a_10 * t117.zp + t121.b_10 * (t117.u - t117.dl))))) + (0.0E0 - t121.b_11 * (t118.c_11 * exp(0.0E0 - (t121.a2_11 * t117.zpp + t121.a_11 * t117.zp + t121.b_11 * (t117.u - t117.dl))))) + (0.0E0 - t121.b_12 * (t118.c_12 * exp(0.0E0 - (t121.a2_12 * t117.zpp + t121.a_12 * t117.zp + t121.b_12 * (t117.u - t117.dl))))) + (0.0E0 - t121.b_13 * (t118.c_13 * exp(0.0E0 - (t121.a2_13 * t117.zpp + t121.a_13 * t117.zp + t121.b_13 * (t117.u - t117.dl))))) + (0.0E0 - t121.b_14 * (t118.c_14 * exp(0.0E0 - (t121.a2_14 * t117.zpp + t121.a_14 * t117.zp + t121.b_14 * (t117.u - t117.dl))))) + (0.0E0 - t121.b_15 * (t118.c_15 * exp(0.0E0 - (t121.a2_15 * t117.zpp + t121.a_15 * t117.zp + t121.b_15 * (t117.u - t117.dl))))) + (0.0E0 - t121.b_16 * (t118.c_16 * exp(0.0E0 - (t121.a2_16 * t117.zpp + t121.a_16 * t117.zp + t121.b_16 * (t117.u - t117.dl))))) + (0.0E0 - t121.b_17 * (t118.c_17 * exp(0.0E0 - (t121.a2_17 * t117.zpp + t121.a_17 * t117.zp + t121.b_17 * (t117.u - t117.dl))))) + (0.0E0 - t121.b_18 * (t118.c_18 * exp(0.0E0 - (t121.a2_18 * t117.zpp + t121.a_18 * t117.zp + t121.b_18 * (t117.u - t117.dl))))) + (0.0E0 - t121.b_19 * (t118.c_19 * exp(0.0E0 - (t121.a2_19 * t117.zpp + t121.a_19 * t117.zp + t121.b_19 * (t117.u - t117.dl))))) + (0.0E0 - t121.b_20 * (t118.c_20 * exp(0.0E0 - (t121.a2_20 * t117.zpp + t121.a_20 * t117.zp + t121.b_20 * (t117.u - t117.dl))))) AS DOUBLE)) END AS dl, CASE WHEN t117.it > 0 AND abs(t117.dl) <= 1.0E-10 THEN t117.u - t117.dl ELSE t117.zp END AS zp, CASE WHEN t117.it > 0 AND abs(t117.dl) <= 1.0E-10 THEN t117.zp ELSE t117.zpp END AS zpp, CASE WHEN t117.it > 0 AND abs(t117.dl) <= 1.0E-10 AND t117.k = 1 THEN exp(0.0E0 - t121.pst * (t117.u - t117.dl)) ELSE t117.ps END AS ps
      FROM (
        SELECT *
        FROM __WALK0 AS t116
        WHERE t116.it < 30
      ) AS t117
      JOIN __let13 AS t118 ON t117.sid = t118.csid AND t117.curve = t118.ccurve AND t117.k = t118.ck
      JOIN __let14 AS t121 ON t117.curve = t121.sc AND t117.k = t121.sk)
    SELECT *
    FROM __WALK0 AS t122
  ) AS t123), __let16 AS (SELECT t134.dsid AS xsid, t132.dpay AS xpay, exp(0.0E0 - (t132.da * t134.dzq + t132.db * t134.dz)) AS dv
  FROM (
    SELECT t129.dpay AS dpay, t131.pk AS seg, CASE WHEN t129.dpay >= t131.pp THEN CASE WHEN t131.pk = 1 THEN 0.0E0 WHEN t131.interp = 'LINEAR_ZERO' THEN (1.0E0 - CASE WHEN t131.tk - t131.tp = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST((CAST(CAST(date_diff('day', DATE '2026-12-21', t129.dpay) AS DOUBLE) AS DOUBLE) / 365.0E0) - t131.tp AS DOUBLE) / CAST(t131.tk - t131.tp AS DOUBLE)) END) * (CAST(CAST(date_diff('day', DATE '2026-12-21', t129.dpay) AS DOUBLE) AS DOUBLE) / 365.0E0) ELSE (1.0E0 - CASE WHEN t131.tk - t131.tp = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST((CAST(CAST(date_diff('day', DATE '2026-12-21', t129.dpay) AS DOUBLE) AS DOUBLE) / 365.0E0) - t131.tp AS DOUBLE) / CAST(t131.tk - t131.tp AS DOUBLE)) END) * t131.tp END WHEN t131.pk = 2 THEN (CAST(CAST(date_diff('day', DATE '2026-12-21', t129.dpay) AS DOUBLE) AS DOUBLE) / 365.0E0) WHEN t131.interp = 'LINEAR_ZERO' THEN CASE WHEN t131.tp - t131.tpp = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST((CAST(CAST(date_diff('day', DATE '2026-12-21', t129.dpay) AS DOUBLE) AS DOUBLE) / 365.0E0) - t131.tpp AS DOUBLE) / CAST(t131.tp - t131.tpp AS DOUBLE)) END * (CAST(CAST(date_diff('day', DATE '2026-12-21', t129.dpay) AS DOUBLE) AS DOUBLE) / 365.0E0) ELSE CASE WHEN t131.tp - t131.tpp = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST((CAST(CAST(date_diff('day', DATE '2026-12-21', t129.dpay) AS DOUBLE) AS DOUBLE) / 365.0E0) - t131.tpp AS DOUBLE) / CAST(t131.tp - t131.tpp AS DOUBLE)) END * t131.tp END AS da, CASE WHEN t129.dpay >= t131.pp THEN CASE WHEN t131.pk = 1 THEN (CAST(CAST(date_diff('day', DATE '2026-12-21', t129.dpay) AS DOUBLE) AS DOUBLE) / 365.0E0) WHEN t131.interp = 'LINEAR_ZERO' THEN CASE WHEN t131.tk - t131.tp = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST((CAST(CAST(date_diff('day', DATE '2026-12-21', t129.dpay) AS DOUBLE) AS DOUBLE) / 365.0E0) - t131.tp AS DOUBLE) / CAST(t131.tk - t131.tp AS DOUBLE)) END * (CAST(CAST(date_diff('day', DATE '2026-12-21', t129.dpay) AS DOUBLE) AS DOUBLE) / 365.0E0) ELSE CASE WHEN t131.tk - t131.tp = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST((CAST(CAST(date_diff('day', DATE '2026-12-21', t129.dpay) AS DOUBLE) AS DOUBLE) / 365.0E0) - t131.tp AS DOUBLE) / CAST(t131.tk - t131.tp AS DOUBLE)) END * t131.tk END ELSE 0.0E0 END AS db
    FROM (
      SELECT DISTINCT t128.pay AS dpay
      FROM __let5 AS t128
      WHERE t128.ikind = 'SWAP'
    ) AS t129
    JOIN (
      SELECT *
      FROM __let8 AS t130
      WHERE t130.pc = 'EUR_D'
    ) AS t131 ON t129.dpay > t131.pp AND t129.dpay <= t131.pdate
  ) AS t132
  JOIN (
    SELECT t133.sid AS dsid, t133.k - 1 AS dk, t133.zp AS dz, t133.zpp AS dzq
    FROM __let15 AS t133
    WHERE t133.it = 0 AND t133.k >= 2
  ) AS t134 ON t132.seg = t134.dk), __let17 AS (SELECT t140.sid AS csid, t140.curve AS ccurve, t140.k AS ck, t140.g AS g, t160.k0f - t140.sc AS k0, 0.0E0 AS k1, t140.c_1 AS c_1, t140.c_2 AS c_2, t140.c_3 AS c_3, t140.c_4 AS c_4, t140.c_5 AS c_5, t140.c_6 AS c_6, t140.c_7 AS c_7, t140.c_8 AS c_8, t140.c_9 AS c_9, t140.c_10 AS c_10, t140.c_11 AS c_11, t140.c_12 AS c_12, t140.c_13 AS c_13, t140.c_14 AS c_14, t140.c_15 AS c_15, t140.c_16 AS c_16, t140.c_17 AS c_17, t140.c_18 AS c_18, t140.c_19 AS c_19, t140.c_20 AS c_20
  FROM (
    SELECT t139.sid, t139.curve, t139.k, MAX(t139.q) AS g, SUM(CASE WHEN t139.role = 'FLT' THEN t139.c ELSE 0.0E0 END) AS sc, SUM(CASE WHEN t139.j = 1 THEN t139.c ELSE 0.0E0 END) AS c_1, SUM(CASE WHEN t139.j = 2 THEN t139.c ELSE 0.0E0 END) AS c_2, SUM(CASE WHEN t139.j = 3 THEN t139.c ELSE 0.0E0 END) AS c_3, SUM(CASE WHEN t139.j = 4 THEN t139.c ELSE 0.0E0 END) AS c_4, SUM(CASE WHEN t139.j = 5 THEN t139.c ELSE 0.0E0 END) AS c_5, SUM(CASE WHEN t139.j = 6 THEN t139.c ELSE 0.0E0 END) AS c_6, SUM(CASE WHEN t139.j = 7 THEN t139.c ELSE 0.0E0 END) AS c_7, SUM(CASE WHEN t139.j = 8 THEN t139.c ELSE 0.0E0 END) AS c_8, SUM(CASE WHEN t139.j = 9 THEN t139.c ELSE 0.0E0 END) AS c_9, SUM(CASE WHEN t139.j = 10 THEN t139.c ELSE 0.0E0 END) AS c_10, SUM(CASE WHEN t139.j = 11 THEN t139.c ELSE 0.0E0 END) AS c_11, SUM(CASE WHEN t139.j = 12 THEN t139.c ELSE 0.0E0 END) AS c_12, SUM(CASE WHEN t139.j = 13 THEN t139.c ELSE 0.0E0 END) AS c_13, SUM(CASE WHEN t139.j = 14 THEN t139.c ELSE 0.0E0 END) AS c_14, SUM(CASE WHEN t139.j = 15 THEN t139.c ELSE 0.0E0 END) AS c_15, SUM(CASE WHEN t139.j = 16 THEN t139.c ELSE 0.0E0 END) AS c_16, SUM(CASE WHEN t139.j = 17 THEN t139.c ELSE 0.0E0 END) AS c_17, SUM(CASE WHEN t139.j = 18 THEN t139.c ELSE 0.0E0 END) AS c_18, SUM(CASE WHEN t139.j = 19 THEN t139.c ELSE 0.0E0 END) AS c_19, SUM(CASE WHEN t139.j = 20 THEN t139.c ELSE 0.0E0 END) AS c_20
    FROM (
      SELECT t127.sid AS sid, t126.curve AS curve, t126.k AS k, t126.j AS j, t126.role AS role, t127.q AS q, t126.fa * t135.dv AS c
      FROM (
        SELECT t125.curve AS curve, t125.k AS k, t125.role AS role, t125.j AS j, t125.dp AS dp, t125.fa AS fa
        FROM __let11 AS t125
        WHERE t125.role = 'FLT'
      ) AS t126
      JOIN __let12 AS t127 ON t126.curve = t127.qcurve AND t126.k = t127.qk
      JOIN __let16 AS t135 ON t127.sid = t135.xsid AND t126.dp = t135.xpay
      UNION ALL
      SELECT t138.sid AS sid, t137.curve AS curve, t137.k AS k, t137.j AS j, t137.role AS role, t138.q AS q, t137.fa AS c
      FROM (
        SELECT t136.curve AS curve, t136.k AS k, t136.role AS role, t136.j AS j, t136.fa AS fa
        FROM __let11 AS t136
        WHERE t136.role = 'RAT'
      ) AS t137
      JOIN __let12 AS t138 ON t137.curve = t138.qcurve AND t137.k = t138.qk
    ) AS t139
    GROUP BY t139.sid, t139.curve, t139.k
  ) AS t140
  JOIN (
    SELECT t142.sid AS ksid, t142.qk AS kk, CASE WHEN t144.tau IS NOT NULL THEN 0.0E0 - (1.0E0 + t142.q * t144.tau) ELSE CASE WHEN t150.anp IS NULL THEN t159.f1 ELSE t142.qp * t150.anp END - t142.q * t150.an END AS k0f
    FROM (
      SELECT *
      FROM __let12 AS t141
      WHERE t141.qcurve = 'EUR_3M'
    ) AS t142
    LEFT OUTER JOIN (
      SELECT t143.k AS rk, (CAST(CAST(date_diff('day', t143.v, t143.mat) AS DOUBLE) AS DOUBLE) / 360.0E0) AS tau
      FROM __let7 AS t143
    ) AS t144 ON t142.qk = t144.rk
    LEFT OUTER JOIN (
      SELECT t148.xsid AS asid, t148.k AS ak, t148.an, LAG(t148.an) OVER (PARTITION BY t148.xsid ORDER BY t148.k NULLS LAST) AS anp
      FROM (
        SELECT t147.xsid, t146.k, SUM(t146.yf * t147.dv) AS an
        FROM (
          SELECT *
          FROM __let5 AS t145
          WHERE t145.ikind = 'SWAP' AND t145.kind = 'FIXED'
        ) AS t146
        JOIN __let16 AS t147 ON t146.pay = t147.xpay
        GROUP BY t147.xsid, t146.k
      ) AS t148
    ) AS t150 ON t142.sid = t150.asid AND t142.qk = t150.ak
    LEFT OUTER JOIN (
      SELECT t156.sid AS fsid, t153.k AS fk1, SUM(t153.yf * t156.q * t157.dv) AS f1
      FROM (
        SELECT *
        FROM __let6 AS t151
        JOIN __let8 AS t152 ON t151.curve = t152.pc AND t151.k = t152.pk
        WHERE t151.mat <= t152.pp
      ) AS t153
      JOIN (
        SELECT t154.curve AS fc, t154.k AS fk, t154.v AS fv, t154.mat AS fmat
        FROM __let7 AS t154
      ) AS t155 ON t153.curve = t155.fc AND t153.v = t155.fv AND t153.mat = t155.fmat
      JOIN __let12 AS t156 ON t155.fc = t156.qcurve AND t155.fk = t156.qk
      JOIN __let16 AS t157 ON t156.sid = t157.xsid AND t153.pay = t157.xpay
      GROUP BY t156.sid, t153.k
    ) AS t159 ON t142.sid = t159.fsid AND t142.qk = t159.fk1
  ) AS t160 ON t140.sid = t160.ksid AND t140.k = t160.kk)
SELECT t182.sid AS sid, t182.curve AS curve, t182.k AS k, t182.label AS label, t182.kd AS kd, t182.z AS z
FROM (
  SELECT t169.sid AS sid, t169.curve AS curve, t169.kk AS k, t170.ilabel AS label, t171.pdate AS kd, t169.z AS z
  FROM (
    SELECT *
    FROM (
      SELECT t124.sid AS sid, t124.curve AS curve, t124.k - 1 AS kk, t124.zp AS z
      FROM __let15 AS t124
      WHERE t124.it = 0 AND t124.k >= 2
      UNION ALL
      SELECT t167.sid AS sid, t167.curve AS curve, t167.k - 1 AS kk, t167.zp AS z
      FROM (
        WITH RECURSIVE __WALK0 AS (SELECT t161.csid AS sid, t161.ccurve AS curve, 1 AS k, 0 AS it, t161.g AS u, 0.0E0 AS dl, 0.0E0 AS zp, 0.0E0 AS zpp, 1.0E0 AS ps
          FROM __let17 AS t161
          WHERE t161.ck = 1
          UNION ALL
          SELECT t163.sid AS sid, t163.curve AS curve, CASE WHEN t163.it > 0 AND abs(t163.dl) <= 1.0E-10 THEN t163.k + 1 ELSE t163.k END AS k, CASE WHEN t163.it > 0 AND abs(t163.dl) <= 1.0E-10 THEN 0 ELSE t163.it + 1 END AS it, t163.u - t163.dl AS u, CASE WHEN t163.it > 0 AND abs(t163.dl) <= 1.0E-10 THEN 0.0E0 WHEN 0.0E0 - t165.b_1 * (t164.c_1 * exp(0.0E0 - (t165.a2_1 * t163.zpp + t165.a_1 * t163.zp + t165.b_1 * (t163.u - t163.dl)))) + (0.0E0 - t165.b_2 * (t164.c_2 * exp(0.0E0 - (t165.a2_2 * t163.zpp + t165.a_2 * t163.zp + t165.b_2 * (t163.u - t163.dl))))) + (0.0E0 - t165.b_3 * (t164.c_3 * exp(0.0E0 - (t165.a2_3 * t163.zpp + t165.a_3 * t163.zp + t165.b_3 * (t163.u - t163.dl))))) + (0.0E0 - t165.b_4 * (t164.c_4 * exp(0.0E0 - (t165.a2_4 * t163.zpp + t165.a_4 * t163.zp + t165.b_4 * (t163.u - t163.dl))))) + (0.0E0 - t165.b_5 * (t164.c_5 * exp(0.0E0 - (t165.a2_5 * t163.zpp + t165.a_5 * t163.zp + t165.b_5 * (t163.u - t163.dl))))) + (0.0E0 - t165.b_6 * (t164.c_6 * exp(0.0E0 - (t165.a2_6 * t163.zpp + t165.a_6 * t163.zp + t165.b_6 * (t163.u - t163.dl))))) + (0.0E0 - t165.b_7 * (t164.c_7 * exp(0.0E0 - (t165.a2_7 * t163.zpp + t165.a_7 * t163.zp + t165.b_7 * (t163.u - t163.dl))))) + (0.0E0 - t165.b_8 * (t164.c_8 * exp(0.0E0 - (t165.a2_8 * t163.zpp + t165.a_8 * t163.zp + t165.b_8 * (t163.u - t163.dl))))) + (0.0E0 - t165.b_9 * (t164.c_9 * exp(0.0E0 - (t165.a2_9 * t163.zpp + t165.a_9 * t163.zp + t165.b_9 * (t163.u - t163.dl))))) + (0.0E0 - t165.b_10 * (t164.c_10 * exp(0.0E0 - (t165.a2_10 * t163.zpp + t165.a_10 * t163.zp + t165.b_10 * (t163.u - t163.dl))))) + (0.0E0 - t165.b_11 * (t164.c_11 * exp(0.0E0 - (t165.a2_11 * t163.zpp + t165.a_11 * t163.zp + t165.b_11 * (t163.u - t163.dl))))) + (0.0E0 - t165.b_12 * (t164.c_12 * exp(0.0E0 - (t165.a2_12 * t163.zpp + t165.a_12 * t163.zp + t165.b_12 * (t163.u - t163.dl))))) + (0.0E0 - t165.b_13 * (t164.c_13 * exp(0.0E0 - (t165.a2_13 * t163.zpp + t165.a_13 * t163.zp + t165.b_13 * (t163.u - t163.dl))))) + (0.0E0 - t165.b_14 * (t164.c_14 * exp(0.0E0 - (t165.a2_14 * t163.zpp + t165.a_14 * t163.zp + t165.b_14 * (t163.u - t163.dl))))) + (0.0E0 - t165.b_15 * (t164.c_15 * exp(0.0E0 - (t165.a2_15 * t163.zpp + t165.a_15 * t163.zp + t165.b_15 * (t163.u - t163.dl))))) + (0.0E0 - t165.b_16 * (t164.c_16 * exp(0.0E0 - (t165.a2_16 * t163.zpp + t165.a_16 * t163.zp + t165.b_16 * (t163.u - t163.dl))))) + (0.0E0 - t165.b_17 * (t164.c_17 * exp(0.0E0 - (t165.a2_17 * t163.zpp + t165.a_17 * t163.zp + t165.b_17 * (t163.u - t163.dl))))) + (0.0E0 - t165.b_18 * (t164.c_18 * exp(0.0E0 - (t165.a2_18 * t163.zpp + t165.a_18 * t163.zp + t165.b_18 * (t163.u - t163.dl))))) + (0.0E0 - t165.b_19 * (t164.c_19 * exp(0.0E0 - (t165.a2_19 * t163.zpp + t165.a_19 * t163.zp + t165.b_19 * (t163.u - t163.dl))))) + (0.0E0 - t165.b_20 * (t164.c_20 * exp(0.0E0 - (t165.a2_20 * t163.zpp + t165.a_20 * t163.zp + t165.b_20 * (t163.u - t163.dl))))) = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(t164.k0 + t164.k1 * t163.ps + t164.c_1 * exp(0.0E0 - (t165.a2_1 * t163.zpp + t165.a_1 * t163.zp + t165.b_1 * (t163.u - t163.dl))) + t164.c_2 * exp(0.0E0 - (t165.a2_2 * t163.zpp + t165.a_2 * t163.zp + t165.b_2 * (t163.u - t163.dl))) + t164.c_3 * exp(0.0E0 - (t165.a2_3 * t163.zpp + t165.a_3 * t163.zp + t165.b_3 * (t163.u - t163.dl))) + t164.c_4 * exp(0.0E0 - (t165.a2_4 * t163.zpp + t165.a_4 * t163.zp + t165.b_4 * (t163.u - t163.dl))) + t164.c_5 * exp(0.0E0 - (t165.a2_5 * t163.zpp + t165.a_5 * t163.zp + t165.b_5 * (t163.u - t163.dl))) + t164.c_6 * exp(0.0E0 - (t165.a2_6 * t163.zpp + t165.a_6 * t163.zp + t165.b_6 * (t163.u - t163.dl))) + t164.c_7 * exp(0.0E0 - (t165.a2_7 * t163.zpp + t165.a_7 * t163.zp + t165.b_7 * (t163.u - t163.dl))) + t164.c_8 * exp(0.0E0 - (t165.a2_8 * t163.zpp + t165.a_8 * t163.zp + t165.b_8 * (t163.u - t163.dl))) + t164.c_9 * exp(0.0E0 - (t165.a2_9 * t163.zpp + t165.a_9 * t163.zp + t165.b_9 * (t163.u - t163.dl))) + t164.c_10 * exp(0.0E0 - (t165.a2_10 * t163.zpp + t165.a_10 * t163.zp + t165.b_10 * (t163.u - t163.dl))) + t164.c_11 * exp(0.0E0 - (t165.a2_11 * t163.zpp + t165.a_11 * t163.zp + t165.b_11 * (t163.u - t163.dl))) + t164.c_12 * exp(0.0E0 - (t165.a2_12 * t163.zpp + t165.a_12 * t163.zp + t165.b_12 * (t163.u - t163.dl))) + t164.c_13 * exp(0.0E0 - (t165.a2_13 * t163.zpp + t165.a_13 * t163.zp + t165.b_13 * (t163.u - t163.dl))) + t164.c_14 * exp(0.0E0 - (t165.a2_14 * t163.zpp + t165.a_14 * t163.zp + t165.b_14 * (t163.u - t163.dl))) + t164.c_15 * exp(0.0E0 - (t165.a2_15 * t163.zpp + t165.a_15 * t163.zp + t165.b_15 * (t163.u - t163.dl))) + t164.c_16 * exp(0.0E0 - (t165.a2_16 * t163.zpp + t165.a_16 * t163.zp + t165.b_16 * (t163.u - t163.dl))) + t164.c_17 * exp(0.0E0 - (t165.a2_17 * t163.zpp + t165.a_17 * t163.zp + t165.b_17 * (t163.u - t163.dl))) + t164.c_18 * exp(0.0E0 - (t165.a2_18 * t163.zpp + t165.a_18 * t163.zp + t165.b_18 * (t163.u - t163.dl))) + t164.c_19 * exp(0.0E0 - (t165.a2_19 * t163.zpp + t165.a_19 * t163.zp + t165.b_19 * (t163.u - t163.dl))) + t164.c_20 * exp(0.0E0 - (t165.a2_20 * t163.zpp + t165.a_20 * t163.zp + t165.b_20 * (t163.u - t163.dl))) AS DOUBLE) / CAST(0.0E0 - t165.b_1 * (t164.c_1 * exp(0.0E0 - (t165.a2_1 * t163.zpp + t165.a_1 * t163.zp + t165.b_1 * (t163.u - t163.dl)))) + (0.0E0 - t165.b_2 * (t164.c_2 * exp(0.0E0 - (t165.a2_2 * t163.zpp + t165.a_2 * t163.zp + t165.b_2 * (t163.u - t163.dl))))) + (0.0E0 - t165.b_3 * (t164.c_3 * exp(0.0E0 - (t165.a2_3 * t163.zpp + t165.a_3 * t163.zp + t165.b_3 * (t163.u - t163.dl))))) + (0.0E0 - t165.b_4 * (t164.c_4 * exp(0.0E0 - (t165.a2_4 * t163.zpp + t165.a_4 * t163.zp + t165.b_4 * (t163.u - t163.dl))))) + (0.0E0 - t165.b_5 * (t164.c_5 * exp(0.0E0 - (t165.a2_5 * t163.zpp + t165.a_5 * t163.zp + t165.b_5 * (t163.u - t163.dl))))) + (0.0E0 - t165.b_6 * (t164.c_6 * exp(0.0E0 - (t165.a2_6 * t163.zpp + t165.a_6 * t163.zp + t165.b_6 * (t163.u - t163.dl))))) + (0.0E0 - t165.b_7 * (t164.c_7 * exp(0.0E0 - (t165.a2_7 * t163.zpp + t165.a_7 * t163.zp + t165.b_7 * (t163.u - t163.dl))))) + (0.0E0 - t165.b_8 * (t164.c_8 * exp(0.0E0 - (t165.a2_8 * t163.zpp + t165.a_8 * t163.zp + t165.b_8 * (t163.u - t163.dl))))) + (0.0E0 - t165.b_9 * (t164.c_9 * exp(0.0E0 - (t165.a2_9 * t163.zpp + t165.a_9 * t163.zp + t165.b_9 * (t163.u - t163.dl))))) + (0.0E0 - t165.b_10 * (t164.c_10 * exp(0.0E0 - (t165.a2_10 * t163.zpp + t165.a_10 * t163.zp + t165.b_10 * (t163.u - t163.dl))))) + (0.0E0 - t165.b_11 * (t164.c_11 * exp(0.0E0 - (t165.a2_11 * t163.zpp + t165.a_11 * t163.zp + t165.b_11 * (t163.u - t163.dl))))) + (0.0E0 - t165.b_12 * (t164.c_12 * exp(0.0E0 - (t165.a2_12 * t163.zpp + t165.a_12 * t163.zp + t165.b_12 * (t163.u - t163.dl))))) + (0.0E0 - t165.b_13 * (t164.c_13 * exp(0.0E0 - (t165.a2_13 * t163.zpp + t165.a_13 * t163.zp + t165.b_13 * (t163.u - t163.dl))))) + (0.0E0 - t165.b_14 * (t164.c_14 * exp(0.0E0 - (t165.a2_14 * t163.zpp + t165.a_14 * t163.zp + t165.b_14 * (t163.u - t163.dl))))) + (0.0E0 - t165.b_15 * (t164.c_15 * exp(0.0E0 - (t165.a2_15 * t163.zpp + t165.a_15 * t163.zp + t165.b_15 * (t163.u - t163.dl))))) + (0.0E0 - t165.b_16 * (t164.c_16 * exp(0.0E0 - (t165.a2_16 * t163.zpp + t165.a_16 * t163.zp + t165.b_16 * (t163.u - t163.dl))))) + (0.0E0 - t165.b_17 * (t164.c_17 * exp(0.0E0 - (t165.a2_17 * t163.zpp + t165.a_17 * t163.zp + t165.b_17 * (t163.u - t163.dl))))) + (0.0E0 - t165.b_18 * (t164.c_18 * exp(0.0E0 - (t165.a2_18 * t163.zpp + t165.a_18 * t163.zp + t165.b_18 * (t163.u - t163.dl))))) + (0.0E0 - t165.b_19 * (t164.c_19 * exp(0.0E0 - (t165.a2_19 * t163.zpp + t165.a_19 * t163.zp + t165.b_19 * (t163.u - t163.dl))))) + (0.0E0 - t165.b_20 * (t164.c_20 * exp(0.0E0 - (t165.a2_20 * t163.zpp + t165.a_20 * t163.zp + t165.b_20 * (t163.u - t163.dl))))) AS DOUBLE)) END AS dl, CASE WHEN t163.it > 0 AND abs(t163.dl) <= 1.0E-10 THEN t163.u - t163.dl ELSE t163.zp END AS zp, CASE WHEN t163.it > 0 AND abs(t163.dl) <= 1.0E-10 THEN t163.zp ELSE t163.zpp END AS zpp, CASE WHEN t163.it > 0 AND abs(t163.dl) <= 1.0E-10 AND t163.k = 1 THEN exp(0.0E0 - t165.pst * (t163.u - t163.dl)) ELSE t163.ps END AS ps
          FROM (
            SELECT *
            FROM __WALK0 AS t162
            WHERE t162.it < 30
          ) AS t163
          JOIN __let17 AS t164 ON t163.sid = t164.csid AND t163.curve = t164.ccurve AND t163.k = t164.ck
          JOIN __let14 AS t165 ON t163.curve = t165.sc AND t163.k = t165.sk)
        SELECT *
        FROM __WALK0 AS t166
      ) AS t167
      WHERE t167.it = 0 AND t167.k >= 2
    ) AS t168
    WHERE t168.sid <= 20 OR coalesce(t168.sid IN (97, 1000, 9999, 99999), FALSE)
  ) AS t169
  JOIN __let4 AS t170 ON t169.curve = t170.icurve AND t169.kk = t170.ik
  JOIN __let8 AS t171 ON t169.curve = t171.pc AND t169.kk = t171.pk
  UNION ALL
  SELECT -1 AS sid, t180.curve, COUNT(t180.kk) AS k, '' AS label, CAST(DATE '2026-12-21' + to_days(0) AS DATE) AS kd, 0.0E0 AS z
  FROM (
    SELECT t172.curve AS curve, t172.k - 1 AS kk
    FROM __let15 AS t172
    WHERE t172.it = 0 AND t172.k >= 2
    UNION ALL
    SELECT t179.curve AS curve, t179.k - 1 AS kk
    FROM (
      WITH RECURSIVE __WALK0 AS (SELECT t173.csid AS sid, t173.ccurve AS curve, 1 AS k, 0 AS it, t173.g AS u, 0.0E0 AS dl, 0.0E0 AS zp, 0.0E0 AS zpp, 1.0E0 AS ps
        FROM __let17 AS t173
        WHERE t173.ck = 1
        UNION ALL
        SELECT t175.sid AS sid, t175.curve AS curve, CASE WHEN t175.it > 0 AND abs(t175.dl) <= 1.0E-10 THEN t175.k + 1 ELSE t175.k END AS k, CASE WHEN t175.it > 0 AND abs(t175.dl) <= 1.0E-10 THEN 0 ELSE t175.it + 1 END AS it, t175.u - t175.dl AS u, CASE WHEN t175.it > 0 AND abs(t175.dl) <= 1.0E-10 THEN 0.0E0 WHEN 0.0E0 - t177.b_1 * (t176.c_1 * exp(0.0E0 - (t177.a2_1 * t175.zpp + t177.a_1 * t175.zp + t177.b_1 * (t175.u - t175.dl)))) + (0.0E0 - t177.b_2 * (t176.c_2 * exp(0.0E0 - (t177.a2_2 * t175.zpp + t177.a_2 * t175.zp + t177.b_2 * (t175.u - t175.dl))))) + (0.0E0 - t177.b_3 * (t176.c_3 * exp(0.0E0 - (t177.a2_3 * t175.zpp + t177.a_3 * t175.zp + t177.b_3 * (t175.u - t175.dl))))) + (0.0E0 - t177.b_4 * (t176.c_4 * exp(0.0E0 - (t177.a2_4 * t175.zpp + t177.a_4 * t175.zp + t177.b_4 * (t175.u - t175.dl))))) + (0.0E0 - t177.b_5 * (t176.c_5 * exp(0.0E0 - (t177.a2_5 * t175.zpp + t177.a_5 * t175.zp + t177.b_5 * (t175.u - t175.dl))))) + (0.0E0 - t177.b_6 * (t176.c_6 * exp(0.0E0 - (t177.a2_6 * t175.zpp + t177.a_6 * t175.zp + t177.b_6 * (t175.u - t175.dl))))) + (0.0E0 - t177.b_7 * (t176.c_7 * exp(0.0E0 - (t177.a2_7 * t175.zpp + t177.a_7 * t175.zp + t177.b_7 * (t175.u - t175.dl))))) + (0.0E0 - t177.b_8 * (t176.c_8 * exp(0.0E0 - (t177.a2_8 * t175.zpp + t177.a_8 * t175.zp + t177.b_8 * (t175.u - t175.dl))))) + (0.0E0 - t177.b_9 * (t176.c_9 * exp(0.0E0 - (t177.a2_9 * t175.zpp + t177.a_9 * t175.zp + t177.b_9 * (t175.u - t175.dl))))) + (0.0E0 - t177.b_10 * (t176.c_10 * exp(0.0E0 - (t177.a2_10 * t175.zpp + t177.a_10 * t175.zp + t177.b_10 * (t175.u - t175.dl))))) + (0.0E0 - t177.b_11 * (t176.c_11 * exp(0.0E0 - (t177.a2_11 * t175.zpp + t177.a_11 * t175.zp + t177.b_11 * (t175.u - t175.dl))))) + (0.0E0 - t177.b_12 * (t176.c_12 * exp(0.0E0 - (t177.a2_12 * t175.zpp + t177.a_12 * t175.zp + t177.b_12 * (t175.u - t175.dl))))) + (0.0E0 - t177.b_13 * (t176.c_13 * exp(0.0E0 - (t177.a2_13 * t175.zpp + t177.a_13 * t175.zp + t177.b_13 * (t175.u - t175.dl))))) + (0.0E0 - t177.b_14 * (t176.c_14 * exp(0.0E0 - (t177.a2_14 * t175.zpp + t177.a_14 * t175.zp + t177.b_14 * (t175.u - t175.dl))))) + (0.0E0 - t177.b_15 * (t176.c_15 * exp(0.0E0 - (t177.a2_15 * t175.zpp + t177.a_15 * t175.zp + t177.b_15 * (t175.u - t175.dl))))) + (0.0E0 - t177.b_16 * (t176.c_16 * exp(0.0E0 - (t177.a2_16 * t175.zpp + t177.a_16 * t175.zp + t177.b_16 * (t175.u - t175.dl))))) + (0.0E0 - t177.b_17 * (t176.c_17 * exp(0.0E0 - (t177.a2_17 * t175.zpp + t177.a_17 * t175.zp + t177.b_17 * (t175.u - t175.dl))))) + (0.0E0 - t177.b_18 * (t176.c_18 * exp(0.0E0 - (t177.a2_18 * t175.zpp + t177.a_18 * t175.zp + t177.b_18 * (t175.u - t175.dl))))) + (0.0E0 - t177.b_19 * (t176.c_19 * exp(0.0E0 - (t177.a2_19 * t175.zpp + t177.a_19 * t175.zp + t177.b_19 * (t175.u - t175.dl))))) + (0.0E0 - t177.b_20 * (t176.c_20 * exp(0.0E0 - (t177.a2_20 * t175.zpp + t177.a_20 * t175.zp + t177.b_20 * (t175.u - t175.dl))))) = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(t176.k0 + t176.k1 * t175.ps + t176.c_1 * exp(0.0E0 - (t177.a2_1 * t175.zpp + t177.a_1 * t175.zp + t177.b_1 * (t175.u - t175.dl))) + t176.c_2 * exp(0.0E0 - (t177.a2_2 * t175.zpp + t177.a_2 * t175.zp + t177.b_2 * (t175.u - t175.dl))) + t176.c_3 * exp(0.0E0 - (t177.a2_3 * t175.zpp + t177.a_3 * t175.zp + t177.b_3 * (t175.u - t175.dl))) + t176.c_4 * exp(0.0E0 - (t177.a2_4 * t175.zpp + t177.a_4 * t175.zp + t177.b_4 * (t175.u - t175.dl))) + t176.c_5 * exp(0.0E0 - (t177.a2_5 * t175.zpp + t177.a_5 * t175.zp + t177.b_5 * (t175.u - t175.dl))) + t176.c_6 * exp(0.0E0 - (t177.a2_6 * t175.zpp + t177.a_6 * t175.zp + t177.b_6 * (t175.u - t175.dl))) + t176.c_7 * exp(0.0E0 - (t177.a2_7 * t175.zpp + t177.a_7 * t175.zp + t177.b_7 * (t175.u - t175.dl))) + t176.c_8 * exp(0.0E0 - (t177.a2_8 * t175.zpp + t177.a_8 * t175.zp + t177.b_8 * (t175.u - t175.dl))) + t176.c_9 * exp(0.0E0 - (t177.a2_9 * t175.zpp + t177.a_9 * t175.zp + t177.b_9 * (t175.u - t175.dl))) + t176.c_10 * exp(0.0E0 - (t177.a2_10 * t175.zpp + t177.a_10 * t175.zp + t177.b_10 * (t175.u - t175.dl))) + t176.c_11 * exp(0.0E0 - (t177.a2_11 * t175.zpp + t177.a_11 * t175.zp + t177.b_11 * (t175.u - t175.dl))) + t176.c_12 * exp(0.0E0 - (t177.a2_12 * t175.zpp + t177.a_12 * t175.zp + t177.b_12 * (t175.u - t175.dl))) + t176.c_13 * exp(0.0E0 - (t177.a2_13 * t175.zpp + t177.a_13 * t175.zp + t177.b_13 * (t175.u - t175.dl))) + t176.c_14 * exp(0.0E0 - (t177.a2_14 * t175.zpp + t177.a_14 * t175.zp + t177.b_14 * (t175.u - t175.dl))) + t176.c_15 * exp(0.0E0 - (t177.a2_15 * t175.zpp + t177.a_15 * t175.zp + t177.b_15 * (t175.u - t175.dl))) + t176.c_16 * exp(0.0E0 - (t177.a2_16 * t175.zpp + t177.a_16 * t175.zp + t177.b_16 * (t175.u - t175.dl))) + t176.c_17 * exp(0.0E0 - (t177.a2_17 * t175.zpp + t177.a_17 * t175.zp + t177.b_17 * (t175.u - t175.dl))) + t176.c_18 * exp(0.0E0 - (t177.a2_18 * t175.zpp + t177.a_18 * t175.zp + t177.b_18 * (t175.u - t175.dl))) + t176.c_19 * exp(0.0E0 - (t177.a2_19 * t175.zpp + t177.a_19 * t175.zp + t177.b_19 * (t175.u - t175.dl))) + t176.c_20 * exp(0.0E0 - (t177.a2_20 * t175.zpp + t177.a_20 * t175.zp + t177.b_20 * (t175.u - t175.dl))) AS DOUBLE) / CAST(0.0E0 - t177.b_1 * (t176.c_1 * exp(0.0E0 - (t177.a2_1 * t175.zpp + t177.a_1 * t175.zp + t177.b_1 * (t175.u - t175.dl)))) + (0.0E0 - t177.b_2 * (t176.c_2 * exp(0.0E0 - (t177.a2_2 * t175.zpp + t177.a_2 * t175.zp + t177.b_2 * (t175.u - t175.dl))))) + (0.0E0 - t177.b_3 * (t176.c_3 * exp(0.0E0 - (t177.a2_3 * t175.zpp + t177.a_3 * t175.zp + t177.b_3 * (t175.u - t175.dl))))) + (0.0E0 - t177.b_4 * (t176.c_4 * exp(0.0E0 - (t177.a2_4 * t175.zpp + t177.a_4 * t175.zp + t177.b_4 * (t175.u - t175.dl))))) + (0.0E0 - t177.b_5 * (t176.c_5 * exp(0.0E0 - (t177.a2_5 * t175.zpp + t177.a_5 * t175.zp + t177.b_5 * (t175.u - t175.dl))))) + (0.0E0 - t177.b_6 * (t176.c_6 * exp(0.0E0 - (t177.a2_6 * t175.zpp + t177.a_6 * t175.zp + t177.b_6 * (t175.u - t175.dl))))) + (0.0E0 - t177.b_7 * (t176.c_7 * exp(0.0E0 - (t177.a2_7 * t175.zpp + t177.a_7 * t175.zp + t177.b_7 * (t175.u - t175.dl))))) + (0.0E0 - t177.b_8 * (t176.c_8 * exp(0.0E0 - (t177.a2_8 * t175.zpp + t177.a_8 * t175.zp + t177.b_8 * (t175.u - t175.dl))))) + (0.0E0 - t177.b_9 * (t176.c_9 * exp(0.0E0 - (t177.a2_9 * t175.zpp + t177.a_9 * t175.zp + t177.b_9 * (t175.u - t175.dl))))) + (0.0E0 - t177.b_10 * (t176.c_10 * exp(0.0E0 - (t177.a2_10 * t175.zpp + t177.a_10 * t175.zp + t177.b_10 * (t175.u - t175.dl))))) + (0.0E0 - t177.b_11 * (t176.c_11 * exp(0.0E0 - (t177.a2_11 * t175.zpp + t177.a_11 * t175.zp + t177.b_11 * (t175.u - t175.dl))))) + (0.0E0 - t177.b_12 * (t176.c_12 * exp(0.0E0 - (t177.a2_12 * t175.zpp + t177.a_12 * t175.zp + t177.b_12 * (t175.u - t175.dl))))) + (0.0E0 - t177.b_13 * (t176.c_13 * exp(0.0E0 - (t177.a2_13 * t175.zpp + t177.a_13 * t175.zp + t177.b_13 * (t175.u - t175.dl))))) + (0.0E0 - t177.b_14 * (t176.c_14 * exp(0.0E0 - (t177.a2_14 * t175.zpp + t177.a_14 * t175.zp + t177.b_14 * (t175.u - t175.dl))))) + (0.0E0 - t177.b_15 * (t176.c_15 * exp(0.0E0 - (t177.a2_15 * t175.zpp + t177.a_15 * t175.zp + t177.b_15 * (t175.u - t175.dl))))) + (0.0E0 - t177.b_16 * (t176.c_16 * exp(0.0E0 - (t177.a2_16 * t175.zpp + t177.a_16 * t175.zp + t177.b_16 * (t175.u - t175.dl))))) + (0.0E0 - t177.b_17 * (t176.c_17 * exp(0.0E0 - (t177.a2_17 * t175.zpp + t177.a_17 * t175.zp + t177.b_17 * (t175.u - t175.dl))))) + (0.0E0 - t177.b_18 * (t176.c_18 * exp(0.0E0 - (t177.a2_18 * t175.zpp + t177.a_18 * t175.zp + t177.b_18 * (t175.u - t175.dl))))) + (0.0E0 - t177.b_19 * (t176.c_19 * exp(0.0E0 - (t177.a2_19 * t175.zpp + t177.a_19 * t175.zp + t177.b_19 * (t175.u - t175.dl))))) + (0.0E0 - t177.b_20 * (t176.c_20 * exp(0.0E0 - (t177.a2_20 * t175.zpp + t177.a_20 * t175.zp + t177.b_20 * (t175.u - t175.dl))))) AS DOUBLE)) END AS dl, CASE WHEN t175.it > 0 AND abs(t175.dl) <= 1.0E-10 THEN t175.u - t175.dl ELSE t175.zp END AS zp, CASE WHEN t175.it > 0 AND abs(t175.dl) <= 1.0E-10 THEN t175.zp ELSE t175.zpp END AS zpp, CASE WHEN t175.it > 0 AND abs(t175.dl) <= 1.0E-10 AND t175.k = 1 THEN exp(0.0E0 - t177.pst * (t175.u - t175.dl)) ELSE t175.ps END AS ps
        FROM (
          SELECT *
          FROM __WALK0 AS t174
          WHERE t174.it < 30
        ) AS t175
        JOIN __let17 AS t176 ON t175.sid = t176.csid AND t175.curve = t176.ccurve AND t175.k = t176.ck
        JOIN __let14 AS t177 ON t175.curve = t177.sc AND t175.k = t177.sk)
      SELECT *
      FROM __WALK0 AS t178
    ) AS t179
    WHERE t179.it = 0 AND t179.k >= 2
  ) AS t180
  GROUP BY t180.curve
) AS t182
ORDER BY t182.sid NULLS LAST, t182.curve NULLS LAST, t182.k NULLS LAST
