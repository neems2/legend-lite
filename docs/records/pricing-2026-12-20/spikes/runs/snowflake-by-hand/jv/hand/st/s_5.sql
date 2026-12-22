WITH "__let5" AS (SELECT "t76"."curve", "t76"."z", "t78"."interp", "t78"."extrap", (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t76"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) AS "t", "t76"."z" * (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t76"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) AS "y", LAG((CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t76"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE))) OVER (PARTITION BY "t76"."curve" ORDER BY (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t76"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) NULLS LAST) AS "t0", LAG("t76"."z") OVER (PARTITION BY "t76"."curve" ORDER BY (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t76"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) NULLS LAST) AS "z0", LAG("t76"."z" * (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t76"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE))) OVER (PARTITION BY "t76"."curve" ORDER BY (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t76"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) NULLS LAST) AS "y0", LEAD((CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t76"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE))) OVER (PARTITION BY "t76"."curve" ORDER BY (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t76"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) NULLS LAST) AS "tn"
  FROM (
    SELECT "t74"."curve" AS "curve", "t74"."kd" AS "kd", "t74"."z" AS "z"
    FROM "KNOTS" AS "t74"
    UNION ALL
    SELECT "t75"."curve" AS "curve", DATE '2026-12-21' AS "kd", "t75"."z" AS "z"
    FROM "KNOTS" AS "t75"
    WHERE "t75"."pillar" = '1W'
  ) AS "t76"
  JOIN (
    SELECT "t77"."curve" AS "cc", "t77"."interp" AS "interp", "t77"."extrap" AS "extrap"
    FROM "CURVES" AS "t77"
  ) AS "t78" ON "t76"."curve" = "t78"."cc"), "__let6" AS (SELECT "t73"."gkey" AS "gkey", exp(CAST(0.0 AS NUMBER(1,1)) - CASE WHEN "t81"."kind" = 'E' THEN "t81"."ya" + "t81"."sl" * ("t73"."t" - "t81"."a") WHEN "t81"."interp" = 'LINEAR_ZERO' THEN ("t81"."za" + ("t81"."zb" - "t81"."za") * CASE WHEN "t81"."b" - "t81"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t73"."t" - "t81"."a" AS DOUBLE) / CAST("t81"."b" - "t81"."a" AS DOUBLE)) END) * "t73"."t" ELSE "t81"."ya" + ("t81"."yb" - "t81"."ya") * CASE WHEN "t81"."b" - "t81"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t73"."t" - "t81"."a" AS DOUBLE) / CAST("t81"."b" - "t81"."a" AS DOUBLE)) END END) AS "df"
  FROM (
    SELECT "t70"."curve" AS "gc", "t70"."cid" * 100000 + CAST("t72".VALUE AS BIGINT) AS "gkey", (CAST(CAST(CAST("t72".VALUE AS BIGINT) AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) AS "t"
    FROM "CURVES" AS "t70"
    CROSS JOIN LATERAL FLATTEN(INPUT => ARRAY_GENERATE_RANGE(0, 8600)) AS "t72"
  ) AS "t73"
  JOIN (
    SELECT "t79"."curve" AS "sc", "t79"."interp" AS "interp", 'I' AS "kind", "t79"."t0" AS "a", "t79"."t" AS "b", "t79"."z0" AS "za", "t79"."z" AS "zb", "t79"."y0" AS "ya", "t79"."y" AS "yb", CAST(0.0 AS NUMBER(1,1)) AS "sl"
    FROM "__let5" AS "t79"
    WHERE "t79"."t0" IS NOT NULL
    UNION ALL
    SELECT "t80"."curve" AS "sc", "t80"."interp" AS "interp", 'E' AS "kind", "t80"."t" AS "a", CAST(1000000.0 AS NUMBER(8,1)) AS "b", "t80"."z" AS "za", "t80"."z" AS "zb", "t80"."y" AS "ya", "t80"."y" AS "yb", CASE WHEN "t80"."extrap" = 'FLAT_ZERO' THEN "t80"."z" WHEN "t80"."interp" = 'LINEAR_ZERO' THEN "t80"."z" + "t80"."t" * CASE WHEN "t80"."t" - "t80"."t0" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t80"."z" - "t80"."z0" AS DOUBLE) / CAST("t80"."t" - "t80"."t0" AS DOUBLE)) END WHEN "t80"."t" - "t80"."t0" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t80"."y" - "t80"."y0" AS DOUBLE) / CAST("t80"."t" - "t80"."t0" AS DOUBLE)) END AS "sl"
    FROM "__let5" AS "t80"
    WHERE "t80"."tn" IS NULL
  ) AS "t81" ON "t73"."gc" = "t81"."sc" AND "t73"."t" >= "t81"."a" AND "t73"."t" <= "t81"."b" AND ("t73"."t" > "t81"."a" OR "t81"."a" = CAST(0.0 AS NUMBER(1,1)))), "__let7" AS (SELECT "t109"."st", "t109"."sl", "t109"."s", "t109"."e", "t109"."dir", "t109"."notional", "t109"."rate", "t109"."lookback", "t109"."lockout", "t109"."dcid", "t109"."pay", "t109"."yf", "t109"."pcid", "t109"."os_bk", "t109"."n", "t109"."ilo", "t109"."ihi", CASE WHEN "t109"."lookback" = 0 THEN CASE WHEN "t111"."pt" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t109"."p0" AS DOUBLE) / CAST("t111"."pt" AS DOUBLE)) END ELSE CAST(1.0 AS NUMBER(2,1)) END AS "tf"
  FROM (
    SELECT "t106"."st", "t106"."sl", "t106"."s", "t106"."e", "t106"."dir", "t106"."notional", "t106"."rate", "t106"."lookback", "t106"."lockout", "t106"."dcid", "t106"."pay", "t106"."yf", "t106"."pcid", "t106"."os_bk", "t106"."n", "t106"."ilo", "t106"."ihi", "t108"."p0", "t106"."pcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t106"."vt") AS "pt_key"
    FROM (
      SELECT 1 AS "__d106", "t101"."st", "t101"."sl", "t101"."s", "t101"."e", "t101"."dir", "t101"."notional", "t101"."rate", "t101"."lookback", "t101"."lockout", "t101"."dcid", "t101"."pay", "t101"."yf", "t101"."pcid", "t101"."os_bk", "t101"."n", "t101"."ilo", "t101"."ihi", "t105"."vt", "t101"."pcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t103"."v0") AS "p0_key"
      FROM (
        SELECT 1 AS "__d101", "t98"."st", "t98"."sl", "t98"."s", "t98"."e", "t98"."dir", "t98"."notional", "t98"."rate", "t98"."lookback", "t98"."lockout", "t98"."dcid", "t98"."pay", "t98"."yf", "t98"."pcid", "t98"."os_bk", "t100"."oe_bk" + 1 - "t100"."oe_biz" - "t98"."os_bk" AS "n", CASE WHEN "t98"."lookback" = 0 THEN "t98"."os_bk" + ("t100"."oe_bk" + 1 - "t100"."oe_biz" - "t98"."os_bk" - "t98"."lockout") ELSE "t98"."os_bk" END AS "ilo", "t98"."os_bk" + ("t100"."oe_bk" + 1 - "t100"."oe_biz" - "t98"."os_bk" - 1) AS "ihi"
        FROM (
          SELECT "t95"."st", "t95"."sl", "t95"."s", "t95"."e", "t95"."dir", "t95"."notional", "t95"."rate", "t95"."lookback", "t95"."lockout", "t95"."dcid", "t95"."pay", "t95"."yf", "t95"."pcid", "t97"."os_bk", "t95"."ici" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t95"."e") AS "oe_key"
          FROM (
            SELECT 1 AS "__d95", "t88"."st", "t88"."sl", "t88"."s", "t88"."e", "t88"."dir", "t88"."notional", "t88"."rate", "t88"."lookback", "t88"."lockout", "t88"."dcid", "t88"."pay", "t88"."yf", "t94"."ici", "t94"."pcid", "t94"."ici" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t88"."s") AS "os_key"
            FROM (
              SELECT "t87"."st", "t87"."sl", "t87"."s", "t87"."e", "t87"."dir", "t87"."notional", "t87"."rate", "t87"."idx", "t87"."lookback", "t87"."lockout", "t87"."dcid", "t87"."pay", "t87"."yf"
              FROM "S__let4" AS "t87"
              WHERE "t87"."kind" = 'OIS'
            ) AS "t88"
            JOIN (
              SELECT "t89"."idx" AS "ix", "t91"."ici" AS "ici", "t93"."pcid" AS "pcid"
              FROM "INDICES" AS "t89"
              JOIN (
                SELECT "t90"."cal" AS "ixc", "t90"."ci" AS "ici"
                FROM "CALS" AS "t90"
              ) AS "t91" ON "t89"."icl" = "t91"."ixc"
              JOIN (
                SELECT "t92"."curve" AS "ixp", "t92"."cid" AS "pcid"
                FROM "CURVES" AS "t92"
              ) AS "t93" ON "t89"."pcurve" = "t93"."ixp"
            ) AS "t94" ON "t88"."idx" = "t94"."ix"
          ) UNPIVOT ("__o95" FOR "__c95" IN ("__d95")) AS "t95"
          JOIN (
            SELECT "t96"."akey" AS "os_k", "t96"."bk" AS "os_bk"
            FROM "S__let2" AS "t96"
          ) AS "t97" ON "t95"."os_key" = "t97"."os_k"
        ) AS "t98"
        JOIN (
          SELECT "t99"."akey" AS "oe_k", "t99"."bk" AS "oe_bk", "t99"."biz" AS "oe_biz"
          FROM "S__let2" AS "t99"
        ) AS "t100" ON "t98"."oe_key" = "t100"."oe_k"
      ) UNPIVOT ("__o101" FOR "__c101" IN ("__d101")) AS "t101"
      JOIN (
        SELECT "t102"."bkey" AS "v0_n", "t102"."bt" AS "v0"
        FROM "S__let1" AS "t102"
      ) AS "t103" ON "t103"."v0_n" = "t101"."os_bk"
      JOIN (
        SELECT "t104"."bkey" AS "vt_n", "t104"."bt" AS "vt"
        FROM "S__let1" AS "t104"
      ) AS "t105" ON "t105"."vt_n" = "t101"."os_bk" + ("t101"."n" - "t101"."lockout")
    ) UNPIVOT ("__o106" FOR "__c106" IN ("__d106")) AS "t106"
    JOIN (
      SELECT "t107"."gkey" AS "p0_k", "t107"."df" AS "p0"
      FROM "__let6" AS "t107"
    ) AS "t108" ON "t106"."p0_key" = "t108"."p0_k"
  ) AS "t109"
  JOIN (
    SELECT "t110"."gkey" AS "pt_k", "t110"."df" AS "pt"
    FROM "__let6" AS "t110"
  ) AS "t111" ON "t109"."pt_key" = "t111"."pt_k")
SELECT * FROM "__let7"