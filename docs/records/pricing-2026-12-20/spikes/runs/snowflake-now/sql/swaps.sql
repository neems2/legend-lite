WITH "__let0" AS (SELECT "t12"."ci" AS "ci", "t12"."k" AS "k", "t12"."d" AS "d", CASE WHEN DAYOFWEEKISO("t12"."d") <= 5 AND "t13"."hd" IS NULL THEN 1 ELSE 0 END AS "biz", DATE_PART(YEAR, "t12"."d") * 12 + DATE_PART(MONTH, "t12"."d") AS "ym", "t12"."ci" * 100000 + "t12"."k" AS "dk", "t12"."ci" * 100000 + SUM(CASE WHEN DAYOFWEEKISO("t12"."d") <= 5 AND "t13"."hd" IS NULL THEN 1 ELSE 0 END) OVER (PARTITION BY "t12"."ci" ORDER BY "t12"."k" NULLS LAST) AS "bk"
  FROM (
    SELECT "t9"."cal" AS "cal", "t9"."ci" AS "ci", CAST("t11".VALUE AS BIGINT) AS "k", CAST(CAST(DATEADD(DAY, CAST("t11".VALUE AS BIGINT), DATE '2026-12-01') AS TIMESTAMP_NTZ) AS DATE) AS "d"
    FROM "CALS" AS "t9"
    CROSS JOIN LATERAL FLATTEN(INPUT => ARRAY_GENERATE_RANGE(0, 9000)) AS "t11"
  ) AS "t12"
  LEFT OUTER JOIN "HOLIDAY" AS "t13" ON "t12"."cal" = "t13"."hcal" AND "t12"."d" = "t13"."hd"), "__let1" AS (SELECT "t17"."bk" AS "bkey", "t17"."d" AS "bt"
  FROM "__let0" AS "t17"
  WHERE "t17"."biz" = 1), "__let2" AS (SELECT "t24"."dk" AS "akey", "t24"."biz" AS "biz", "t24"."bk" AS "bk", "t24"."fol" AS "fol", "t24"."pre" AS "pre", CASE WHEN DATE_PART(MONTH, "t24"."fol") = DATE_PART(MONTH, "t24"."d") THEN "t24"."fol" ELSE "t24"."pre" END AS "mf", "t24"."eomb" AS "eomb", CASE WHEN "t24"."nf" IS NULL THEN 0 WHEN DATE_PART(MONTH, "t24"."nf") = DATE_PART(MONTH, "t24"."d") THEN 0 ELSE 1 END AS "beom", CAST(floor((CAST(CAST("t24"."dk" AS DOUBLE) AS DOUBLE) / CAST(CAST(100000.0 AS NUMBER(7,1)) AS DOUBLE))) AS BIGINT) AS "ci", "t24"."dk" - CAST(floor((CAST(CAST("t24"."dk" AS DOUBLE) AS DOUBLE) / CAST(CAST(100000.0 AS NUMBER(7,1)) AS DOUBLE))) AS BIGINT) * 100000 AS "k"
  FROM (
    SELECT "t16"."d" AS "d", "t16"."biz" AS "biz", "t16"."dk" AS "dk", "t16"."bk" AS "bk", "t19"."fol" AS "fol", "t21"."pre" AS "pre", "t23"."eomb" AS "eomb", LEAD("t19"."fol") OVER (PARTITION BY "t16"."ci" ORDER BY "t16"."k" NULLS LAST) AS "nf"
    FROM (
      SELECT "t15"."ci" AS "ci", "t15"."k" AS "k", "t15"."d" AS "d", "t15"."biz" AS "biz", "t15"."dk" AS "dk", "t15"."bk" AS "bk", MAX("t15"."bk") OVER (PARTITION BY "t15"."ci", "t15"."ym") AS "mbk"
      FROM "__let0" AS "t15"
    ) AS "t16"
    JOIN (
      SELECT "t18"."bkey" AS "fkey", "t18"."bt" AS "fol"
      FROM "__let1" AS "t18"
    ) AS "t19" ON "t19"."fkey" = "t16"."bk" + 1 - "t16"."biz"
    JOIN (
      SELECT "t20"."bkey" AS "pkey", "t20"."bt" AS "pre"
      FROM "__let1" AS "t20"
    ) AS "t21" ON "t21"."pkey" = "t16"."bk"
    JOIN (
      SELECT "t22"."bkey" AS "ekey", "t22"."bt" AS "eomb"
      FROM "__let1" AS "t22"
    ) AS "t23" ON "t23"."ekey" = "t16"."mbk"
  ) AS "t24"), "__let3" AS (SELECT "t36"."trade" AS "trade", "t36"."kind" AS "kind", "t36"."notional" * CAST("t36"."dir" AS DOUBLE) AS "nd", "t36"."rate" AS "rate", "t36"."dc" AS "dc", "t36"."idx" AS "idx", "t36"."lookback" AS "lookback", "t36"."lockout" AS "lockout", "t36"."pci" AS "pci", "t36"."bi" AS "bi", "t36"."paylag" AS "paylag", "t36"."dcid" AS "dcid", (("t36"."pci" * 10 + "t36"."bi") * 10 + "t36"."paylag") * 10 + "t36"."dcid" AS "rule", "t36"."months" * 32 AS "ms", ("t36"."ci" * 10 + "t36"."bi") * 12800 + ((DATE_PART(YEAR, "t36"."end_d") * 12 + DATE_PART(MONTH, "t36"."end_d") - 24300) * 32 + CASE WHEN "t36"."ends" OR "t36"."eom" = 1 AND "t36"."t_beom" = 1 THEN 31 ELSE DATE_PART(DAY, "t36"."end_d") END) AS "mk", ("t36"."ci" * 10 + "t36"."bi") * 12800 + ((DATE_PART(YEAR, "t36"."end_d") * 12 + DATE_PART(MONTH, "t36"."end_d") - 24300) * 32 + DATE_PART(DAY, "t36"."end_d")) AS "ek", ("t36"."ci" * 10 + "t36"."bi") * 12800 + ((DATE_PART(YEAR, "t36"."start_d") * 12 + DATE_PART(MONTH, "t36"."start_d") - 24300) * 32 + DATE_PART(DAY, "t36"."start_d")) AS "sk", CASE WHEN "t36"."km" = 0 THEN 1 ELSE "t36"."km" + CASE WHEN ("t41"."r_a" IS DISTINCT FROM "t36"."s_a") THEN 1 ELSE 0 END END AS "np"
  FROM (
    SELECT "t30"."trade" AS "trade", "t30"."dir" AS "dir", "t30"."kind" AS "kind", "t30"."notional" AS "notional", "t30"."start_d" AS "start_d", "t30"."end_d" AS "end_d", "t30"."months" AS "months", "t30"."eom" AS "eom", "t30"."paylag" AS "paylag", "t30"."dc" AS "dc", "t30"."rate" AS "rate", "t30"."idx" AS "idx", "t30"."lookback" AS "lookback", "t30"."lockout" AS "lockout", "t30"."ci" AS "ci", "t30"."pci" AS "pci", "t30"."dcid" AS "dcid", "t30"."bi" AS "bi", "t30"."ends" AS "ends", "t30"."km" AS "km", "t30"."s_a" AS "s_a", "t35"."t_beom" AS "t_beom", ("t30"."ci" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t30"."rm")) * 10 + "t30"."bi" AS "r_key"
    FROM (
      SELECT "t8"."trade" AS "trade", "t8"."dir" AS "dir", "t8"."kind" AS "kind", "t8"."notional" AS "notional", "t8"."start_d" AS "start_d", "t8"."end_d" AS "end_d", "t8"."months" AS "months", "t8"."eom" AS "eom", "t8"."paylag" AS "paylag", "t8"."dc" AS "dc", "t8"."rate" AS "rate", "t8"."idx" AS "idx", "t8"."lookback" AS "lookback", "t8"."lockout" AS "lockout", "t8"."ci" AS "ci", "t8"."pci" AS "pci", "t8"."dcid" AS "dcid", "t8"."bi" AS "bi", "t8"."ends" AS "ends", "t8"."km" AS "km", "t8"."rm" AS "rm", "t29"."s_a" AS "s_a", ("t8"."ci" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t8"."end_d")) * 10 + "t8"."bi" AS "t_key"
      FROM (
        SELECT 1 AS "__d", "t7"."trade" AS "trade", "t7"."dir" AS "dir", "t7"."kind" AS "kind", "t7"."notional" AS "notional", "t7"."start_d" AS "start_d", "t7"."end_d" AS "end_d", "t7"."months" AS "months", "t7"."eom" AS "eom", "t7"."paylag" AS "paylag", "t7"."dc" AS "dc", "t7"."rate" AS "rate", "t7"."idx" AS "idx", "t7"."lookback" AS "lookback", "t7"."lockout" AS "lockout", "t7"."ci" AS "ci", "t7"."pci" AS "pci", "t7"."dcid" AS "dcid", "t7"."bi" AS "bi", "t7"."ends" AS "ends", "t7"."k0" - CASE WHEN CASE WHEN "t7"."ends" THEN CAST(CAST(DATEADD(DAY, -1, CAST(CAST(DATEADD(MONTH, 1, CAST(DATE_TRUNC('month', "t7"."r0") AS DATE)) AS TIMESTAMP_NTZ) AS DATE)) AS TIMESTAMP_NTZ) AS DATE) ELSE "t7"."r0" END < "t7"."start_d" THEN 1 ELSE 0 END AS "km", CASE WHEN "t7"."ends" THEN CAST(CAST(DATEADD(DAY, -1, CAST(CAST(DATEADD(MONTH, 1, CAST(DATE_TRUNC('month', CAST(CAST(DATEADD(MONTH, 0 - ("t7"."k0" - CASE WHEN CASE WHEN "t7"."ends" THEN CAST(CAST(DATEADD(DAY, -1, CAST(CAST(DATEADD(MONTH, 1, CAST(DATE_TRUNC('month', "t7"."r0") AS DATE)) AS TIMESTAMP_NTZ) AS DATE)) AS TIMESTAMP_NTZ) AS DATE) ELSE "t7"."r0" END < "t7"."start_d" THEN 1 ELSE 0 END) * "t7"."months", "t7"."end_d") AS TIMESTAMP_NTZ) AS DATE)) AS DATE)) AS TIMESTAMP_NTZ) AS DATE)) AS TIMESTAMP_NTZ) AS DATE) ELSE CAST(CAST(DATEADD(MONTH, 0 - ("t7"."k0" - CASE WHEN CASE WHEN "t7"."ends" THEN CAST(CAST(DATEADD(DAY, -1, CAST(CAST(DATEADD(MONTH, 1, CAST(DATE_TRUNC('month', "t7"."r0") AS DATE)) AS TIMESTAMP_NTZ) AS DATE)) AS TIMESTAMP_NTZ) AS DATE) ELSE "t7"."r0" END < "t7"."start_d" THEN 1 ELSE 0 END) * "t7"."months", "t7"."end_d") AS TIMESTAMP_NTZ) AS DATE) END AS "rm", ("t7"."ci" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t7"."start_d")) * 10 + "t7"."bi" AS "s_key"
        FROM (
          SELECT 1 AS "__d", "t0"."trade" AS "trade", "t0"."dir" AS "dir", "t0"."kind" AS "kind", "t0"."notional" AS "notional", "t0"."start_d" AS "start_d", "t0"."end_d" AS "end_d", "t0"."months" AS "months", "t0"."eom" AS "eom", "t0"."paylag" AS "paylag", "t0"."dc" AS "dc", "t0"."rate" AS "rate", "t0"."idx" AS "idx", "t0"."lookback" AS "lookback", "t0"."lockout" AS "lockout", "t2"."ci" AS "ci", "t4"."pci" AS "pci", "t6"."dcid" AS "dcid", CASE WHEN "t0"."bdc" = 'F' THEN 0 WHEN "t0"."bdc" = 'P' THEN 1 ELSE 2 END AS "bi", "t0"."eom" = 1 AND (DATE_PART(MONTH, CAST(CAST(DATEADD(DAY, 1, "t0"."end_d") AS TIMESTAMP_NTZ) AS DATE)) IS DISTINCT FROM DATE_PART(MONTH, "t0"."end_d")) AS "ends", CAST(floor(CASE WHEN CAST("t0"."months" AS DOUBLE) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CAST((DATE_PART(YEAR, "t0"."end_d") - DATE_PART(YEAR, "t0"."start_d")) * 12 + (DATE_PART(MONTH, "t0"."end_d") - DATE_PART(MONTH, "t0"."start_d")) AS DOUBLE) AS DOUBLE) / CAST(CAST("t0"."months" AS DOUBLE) AS DOUBLE)) END) AS BIGINT) AS "k0", CAST(CAST(DATEADD(MONTH, 0 - CAST(floor(CASE WHEN CAST("t0"."months" AS DOUBLE) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CAST((DATE_PART(YEAR, "t0"."end_d") - DATE_PART(YEAR, "t0"."start_d")) * 12 + (DATE_PART(MONTH, "t0"."end_d") - DATE_PART(MONTH, "t0"."start_d")) AS DOUBLE) AS DOUBLE) / CAST(CAST("t0"."months" AS DOUBLE) AS DOUBLE)) END) AS BIGINT) * "t0"."months", "t0"."end_d") AS TIMESTAMP_NTZ) AS DATE) AS "r0"
          FROM "LEGS" AS "t0"
          JOIN (
            SELECT "t1"."cal" AS "lc1", "t1"."ci" AS "ci"
            FROM "CALS" AS "t1"
          ) AS "t2" ON "t0"."cal" = "t2"."lc1"
          JOIN (
            SELECT "t3"."cal" AS "lc2", "t3"."ci" AS "pci"
            FROM "CALS" AS "t3"
          ) AS "t4" ON "t0"."paycal" = "t4"."lc2"
          JOIN (
            SELECT "t5"."curve" AS "dcn", "t5"."cid" AS "dcid"
            FROM "CURVES" AS "t5"
          ) AS "t6" ON "t6"."dcn" = CASE WHEN "t0"."ccy" = 'EUR' THEN 'EUR_D' ELSE 'USD_D' END
        ) UNPIVOT INCLUDE NULLS ("__o" FOR "__c" IN ("__d")) AS "t7"
      ) UNPIVOT INCLUDE NULLS ("__o" FOR "__c" IN ("__d")) AS "t8"
      JOIN (
        SELECT "t28"."ckey" AS "s_k", "t28"."a" AS "s_a"
        FROM (
          SELECT "t25"."akey" * 10 + 0 AS "ckey", "t25"."fol" AS "a"
          FROM "__let2" AS "t25"
          UNION ALL
          SELECT "t26"."akey" * 10 + 1 AS "ckey", "t26"."pre" AS "a"
          FROM "__let2" AS "t26"
          UNION ALL
          SELECT "t27"."akey" * 10 + 2 AS "ckey", "t27"."mf" AS "a"
          FROM "__let2" AS "t27"
        ) AS "t28"
      ) AS "t29" ON "t8"."s_key" = "t29"."s_k"
    ) AS "t30"
    JOIN (
      SELECT "t34"."ckey" AS "t_k", "t34"."beom" AS "t_beom"
      FROM (
        SELECT "t31"."akey" * 10 + 0 AS "ckey", "t31"."beom" AS "beom"
        FROM "__let2" AS "t31"
        UNION ALL
        SELECT "t32"."akey" * 10 + 1 AS "ckey", "t32"."beom" AS "beom"
        FROM "__let2" AS "t32"
        UNION ALL
        SELECT "t33"."akey" * 10 + 2 AS "ckey", "t33"."beom" AS "beom"
        FROM "__let2" AS "t33"
      ) AS "t34"
    ) AS "t35" ON "t30"."t_key" = "t35"."t_k"
  ) AS "t36"
  JOIN (
    SELECT "t40"."ckey" AS "r_k", "t40"."a" AS "r_a"
    FROM (
      SELECT "t37"."akey" * 10 + 0 AS "ckey", "t37"."fol" AS "a"
      FROM "__let2" AS "t37"
      UNION ALL
      SELECT "t38"."akey" * 10 + 1 AS "ckey", "t38"."pre" AS "a"
      FROM "__let2" AS "t38"
      UNION ALL
      SELECT "t39"."akey" * 10 + 2 AS "ckey", "t39"."mf" AS "a"
      FROM "__let2" AS "t39"
    ) AS "t40"
  ) AS "t41" ON "t36"."r_key" = "t41"."r_k"), "__let4" AS (SELECT ("t51"."ci" * 10 + "t51"."bi") * 12800 + ((DATE_PART(YEAR, "t51"."d") * 12 + DATE_PART(MONTH, "t51"."d") - 24300) * 32 + CAST("t53".VALUE AS BIGINT)) AS "mkey", "t51"."a" AS "ma", DATEDIFF(DAY, DATE '2026-12-01', "t51"."a") AS "mk"
  FROM (
    SELECT "t50"."ci" AS "ci", "t50"."bi" AS "bi", "t50"."a" AS "a", CAST(CAST(DATEADD(DAY, "t50"."k", DATE '2026-12-01') AS TIMESTAMP_NTZ) AS DATE) AS "d", DATE_PART(DAY, CAST(CAST(DATEADD(DAY, "t50"."k", DATE '2026-12-01') AS TIMESTAMP_NTZ) AS DATE)) AS "dd", CASE WHEN DATE_PART(MONTH, CAST(CAST(DATEADD(DAY, 1, CAST(CAST(DATEADD(DAY, "t50"."k", DATE '2026-12-01') AS TIMESTAMP_NTZ) AS DATE)) AS TIMESTAMP_NTZ) AS DATE)) = DATE_PART(MONTH, CAST(CAST(DATEADD(DAY, "t50"."k", DATE '2026-12-01') AS TIMESTAMP_NTZ) AS DATE)) THEN DATE_PART(DAY, CAST(CAST(DATEADD(DAY, "t50"."k", DATE '2026-12-01') AS TIMESTAMP_NTZ) AS DATE)) + 1 ELSE 32 END AS "to"
    FROM (
      SELECT "t47"."ci" AS "ci", 0 AS "bi", "t47"."k" AS "k", "t47"."fol" AS "a"
      FROM "__let2" AS "t47"
      UNION ALL
      SELECT "t48"."ci" AS "ci", 1 AS "bi", "t48"."k" AS "k", "t48"."pre" AS "a"
      FROM "__let2" AS "t48"
      UNION ALL
      SELECT "t49"."ci" AS "ci", 2 AS "bi", "t49"."k" AS "k", "t49"."mf" AS "a"
      FROM "__let2" AS "t49"
    ) AS "t50"
  ) AS "t51"
  CROSS JOIN LATERAL FLATTEN(INPUT => ARRAY_GENERATE_RANGE("t51"."dd", "t51"."to")) AS "t53"), "__let5" AS (SELECT "t74"."curve" AS "curve", "t74"."z" AS "z", "t76"."interp" AS "interp", "t76"."extrap" AS "extrap", (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t74"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) AS "t", "t74"."z" * (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t74"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) AS "y", LAG((CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t74"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE))) OVER (PARTITION BY "t74"."curve" ORDER BY (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t74"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) NULLS LAST) AS "t0", LAG("t74"."z") OVER (PARTITION BY "t74"."curve" ORDER BY (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t74"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) NULLS LAST) AS "z0", LAG("t74"."z" * (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t74"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE))) OVER (PARTITION BY "t74"."curve" ORDER BY (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t74"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) NULLS LAST) AS "y0", LEAD((CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t74"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE))) OVER (PARTITION BY "t74"."curve" ORDER BY (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t74"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) NULLS LAST) AS "tn"
  FROM (
    SELECT "t72"."curve" AS "curve", "t72"."kd" AS "kd", "t72"."z" AS "z"
    FROM "KNOTS" AS "t72"
    UNION ALL
    SELECT "t73"."curve" AS "curve", DATE '2026-12-21' AS "kd", "t73"."z" AS "z"
    FROM "KNOTS" AS "t73"
    WHERE "t73"."pillar" = '1W'
  ) AS "t74"
  JOIN (
    SELECT "t75"."curve" AS "cc", "t75"."interp" AS "interp", "t75"."extrap" AS "extrap"
    FROM "CURVES" AS "t75"
  ) AS "t76" ON "t74"."curve" = "t76"."cc"), "__let6" AS (SELECT "t71"."gkey" AS "gkey", exp(CAST(0.0 AS NUMBER(1,1)) - CASE WHEN "t79"."kind" = 'E' THEN "t79"."ya" + "t79"."sl" * ("t71"."t" - "t79"."a") WHEN "t79"."interp" = 'LINEAR_ZERO' THEN ("t79"."za" + ("t79"."zb" - "t79"."za") * CASE WHEN "t79"."b" - "t79"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t71"."t" - "t79"."a" AS DOUBLE) / CAST("t79"."b" - "t79"."a" AS DOUBLE)) END) * "t71"."t" ELSE "t79"."ya" + ("t79"."yb" - "t79"."ya") * CASE WHEN "t79"."b" - "t79"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t71"."t" - "t79"."a" AS DOUBLE) / CAST("t79"."b" - "t79"."a" AS DOUBLE)) END END) AS "df"
  FROM (
    SELECT "t68"."curve" AS "gc", "t68"."cid" * 100000 + CAST("t70".VALUE AS BIGINT) AS "gkey", (CAST(CAST(CAST("t70".VALUE AS BIGINT) AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) AS "t"
    FROM "CURVES" AS "t68"
    CROSS JOIN LATERAL FLATTEN(INPUT => ARRAY_GENERATE_RANGE(0, 8600)) AS "t70"
  ) AS "t71"
  JOIN (
    SELECT "t77"."curve" AS "sc", "t77"."interp" AS "interp", 'I' AS "kind", "t77"."t0" AS "a", "t77"."t" AS "b", "t77"."z0" AS "za", "t77"."z" AS "zb", "t77"."y0" AS "ya", "t77"."y" AS "yb", CAST(0.0 AS NUMBER(1,1)) AS "sl"
    FROM "__let5" AS "t77"
    WHERE "t77"."t0" IS NOT NULL
    UNION ALL
    SELECT "t78"."curve" AS "sc", "t78"."interp" AS "interp", 'E' AS "kind", "t78"."t" AS "a", CAST(1000000.0 AS NUMBER(8,1)) AS "b", "t78"."z" AS "za", "t78"."z" AS "zb", "t78"."y" AS "ya", "t78"."y" AS "yb", CASE WHEN "t78"."extrap" = 'FLAT_ZERO' THEN "t78"."z" WHEN "t78"."interp" = 'LINEAR_ZERO' THEN "t78"."z" + "t78"."t" * CASE WHEN "t78"."t" - "t78"."t0" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t78"."z" - "t78"."z0" AS DOUBLE) / CAST("t78"."t" - "t78"."t0" AS DOUBLE)) END WHEN "t78"."t" - "t78"."t0" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t78"."y" - "t78"."y0" AS DOUBLE) / CAST("t78"."t" - "t78"."t0" AS DOUBLE)) END AS "sl"
    FROM "__let5" AS "t78"
    WHERE "t78"."tn" IS NULL
  ) AS "t79" ON "t71"."gc" = "t79"."sc" AND "t71"."t" >= "t79"."a" AND "t71"."t" <= "t79"."b" AND ("t71"."t" > "t79"."a" OR "t79"."a" = CAST(0.0 AS NUMBER(1,1)))), "__let7" AS (SELECT "t67"."rule" * 100000 + "t67"."k" AS "pkey", "t81"."pd" AS "pd"
  FROM (
    SELECT 1 AS "__d", "__j1"."rule" AS "rule", "__j1"."k" AS "k", "__j1"."dcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', CASE WHEN "__j1"."paylag" = 0 THEN "__j1"."a" ELSE "t66"."lagged" END) AS "pd_key"
    FROM (
      SELECT 1 AS "__d", "t64"."bk" + "t59"."paylag" AS "__k", "t59"."rule" AS "rule", "t64"."k" AS "k", "t59"."dcid" AS "dcid", "t59"."paylag" AS "paylag", "t64"."a" AS "a"
      FROM (
        SELECT DISTINCT "t58"."rule" AS "rule", "t58"."pci" AS "pci", "t58"."bi" AS "bi", "t58"."paylag" AS "paylag", "t58"."dcid" AS "dcid"
        FROM "__let3" AS "t58"
      ) AS "t59"
      JOIN (
        SELECT "t63"."ci" AS "aci", "t63"."bi" AS "abi", "t63"."k" AS "k", "t63"."a" AS "a", "t63"."bk" AS "bk"
        FROM (
          SELECT "t60"."ci" AS "ci", 0 AS "bi", "t60"."k" AS "k", "t60"."fol" AS "a", "t60"."bk" AS "bk"
          FROM "__let2" AS "t60"
          UNION ALL
          SELECT "t61"."ci" AS "ci", 1 AS "bi", "t61"."k" AS "k", "t61"."pre" AS "a", "t61"."bk" AS "bk"
          FROM "__let2" AS "t61"
          UNION ALL
          SELECT "t62"."ci" AS "ci", 2 AS "bi", "t62"."k" AS "k", "t62"."mf" AS "a", "t62"."bk" AS "bk"
          FROM "__let2" AS "t62"
        ) AS "t63"
      ) AS "t64" ON "t59"."pci" = "t64"."aci" AND "t59"."bi" = "t64"."abi"
    ) UNPIVOT INCLUDE NULLS ("__o" FOR "__c" IN ("__d")) AS "__j1"
    JOIN (
      SELECT "t65"."bkey" AS "lagged_n", "t65"."bt" AS "lagged"
      FROM "__let1" AS "t65"
    ) AS "t66" ON "t66"."lagged_n" = "__j1"."__k"
    WHERE CASE WHEN "__j1"."paylag" = 0 THEN "__j1"."a" ELSE "t66"."lagged" END > DATE '2026-12-21'
  ) UNPIVOT INCLUDE NULLS ("__o" FOR "__c" IN ("__d")) AS "t67"
  JOIN (
    SELECT "t80"."gkey" AS "pd_k", "t80"."df" AS "pd"
    FROM "__let6" AS "t80"
  ) AS "t81" ON "t67"."pd_key" = "t81"."pd_k"), "__let8" AS (SELECT "t85"."idx" AS "ix", "t89"."pcid" * 10 + "t87"."ici" AS "xi", "t85"."tenor" AS "tenor", "t87"."ici" AS "ici", CASE WHEN "t85"."ibdc" = 'F' THEN 0 WHEN "t85"."ibdc" = 'P' THEN 1 ELSE 2 END AS "ibi", "t85"."ieom" AS "ieom", "t89"."pcid" AS "pcid"
  FROM "INDICES" AS "t85"
  JOIN (
    SELECT "t86"."cal" AS "ixc", "t86"."ci" AS "ici"
    FROM "CALS" AS "t86"
  ) AS "t87" ON "t85"."icl" = "t87"."ixc"
  JOIN (
    SELECT "t88"."curve" AS "ixp", "t88"."cid" AS "pcid"
    FROM "CURVES" AS "t88"
  ) AS "t89" ON "t85"."pcurve" = "t89"."ixp"), "__let9" AS (SELECT "t143"."trade" AS "trade", "t143"."s" AS "s", "t143"."e" AS "e", "t143"."nq" AS "nq", "t143"."rate" AS "rate", "t143"."lookback" AS "lookback", "t143"."lockout" AS "lockout", "t148"."oe_bk" + 1 - "t148"."oe_biz" - "t143"."os_bk" AS "n", "t143"."pcid" AS "pcid", "t143"."os_bk" AS "os", ("t143"."xi" * 10 + "t143"."lookback") * 1000000 + "t143"."os_bk" AS "night"
  FROM (
    SELECT "t137"."trade" AS "trade", "t137"."rate" AS "rate", "t137"."lookback" AS "lookback", "t137"."lockout" AS "lockout", "t137"."xi" AS "xi", "t137"."pcid" AS "pcid", "t137"."e" AS "e", "t137"."s" AS "s", "t137"."nq" AS "nq", "t142"."os_bk" AS "os_bk", ("t137"."ici" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t137"."e")) * 10 + 0 AS "oe_key"
    FROM (
      SELECT "__j3"."trade" AS "trade", "__j3"."rate" AS "rate", "__j3"."lookback" AS "lookback", "__j3"."lockout" AS "lockout", "__j3"."xi" AS "xi", "__j3"."ici" AS "ici", "__j3"."pcid" AS "pcid", "__j3"."e" AS "e", "__j3"."s" AS "s", "__j3"."nd" * CASE WHEN "__j3"."dc" = 'ACT_360' THEN (CAST(CAST(DATEDIFF(DAY, "__j3"."s", "__j3"."e") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) WHEN "__j3"."dc" = 'ACT_365F' THEN (CAST(CAST(DATEDIFF(DAY, "__j3"."s", "__j3"."e") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) WHEN "__j3"."dc" = '30_360' THEN (CAST(CAST(360 * (DATE_PART(YEAR, "__j3"."e") - DATE_PART(YEAR, "__j3"."s")) + 30 * (DATE_PART(MONTH, "__j3"."e") - DATE_PART(MONTH, "__j3"."s")) + (CASE WHEN DATE_PART(DAY, "__j3"."e") = 31 AND CASE WHEN DATE_PART(DAY, "__j3"."s") = 31 THEN 30 ELSE DATE_PART(DAY, "__j3"."s") END = 30 THEN 30 ELSE DATE_PART(DAY, "__j3"."e") END - CASE WHEN DATE_PART(DAY, "__j3"."s") = 31 THEN 30 ELSE DATE_PART(DAY, "__j3"."s") END) AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) WHEN "__j3"."dc" = '30E_360' THEN (CAST(CAST(360 * (DATE_PART(YEAR, "__j3"."e") - DATE_PART(YEAR, "__j3"."s")) + 30 * (DATE_PART(MONTH, "__j3"."e") - DATE_PART(MONTH, "__j3"."s")) + (CASE WHEN DATE_PART(DAY, "__j3"."e") = 31 THEN 30 ELSE DATE_PART(DAY, "__j3"."e") END - CASE WHEN DATE_PART(DAY, "__j3"."s") = 31 THEN 30 ELSE DATE_PART(DAY, "__j3"."s") END) AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) ELSE CAST(DATE_PART(YEAR, "__j3"."e") - DATE_PART(YEAR, "__j3"."s") - 1 AS DOUBLE) + CASE WHEN CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "__j3"."s"), 1, 1), date_from_parts(DATE_PART(YEAR, "__j3"."s") + 1, 1, 1)) AS DOUBLE) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CAST(DATEDIFF(DAY, "__j3"."s", date_from_parts(DATE_PART(YEAR, "__j3"."s") + 1, 1, 1)) AS DOUBLE) AS DOUBLE) / CAST(CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "__j3"."s"), 1, 1), date_from_parts(DATE_PART(YEAR, "__j3"."s") + 1, 1, 1)) AS DOUBLE) AS DOUBLE)) END + CASE WHEN CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "__j3"."e"), 1, 1), date_from_parts(DATE_PART(YEAR, "__j3"."e") + 1, 1, 1)) AS DOUBLE) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "__j3"."e"), 1, 1), "__j3"."e") AS DOUBLE) AS DOUBLE) / CAST(CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "__j3"."e"), 1, 1), date_from_parts(DATE_PART(YEAR, "__j3"."e") + 1, 1, 1)) AS DOUBLE) AS DOUBLE)) END END * "t136"."pd" AS "nq", ("__j3"."ici" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "__j3"."s")) * 10 + 0 AS "os_key"
      FROM (
        SELECT 1 AS "__d", "t131"."rule" * 100000 + "t133"."e_d" AS "__k", "t131"."trade" AS "trade", "t131"."rate" AS "rate", "t131"."lookback" AS "lookback", "t131"."lockout" AS "lockout", "t131"."xi" AS "xi", "t131"."ici" AS "ici", "t131"."pcid" AS "pcid", "t133"."e" AS "e", "t135"."s" AS "s", "t131"."nd" AS "nd", "t131"."dc" AS "dc"
        FROM (
          SELECT "t127"."trade" AS "trade", "t127"."nd" AS "nd", "t127"."rate" AS "rate", "t127"."dc" AS "dc", "t127"."lookback" AS "lookback", "t127"."lockout" AS "lockout", "t127"."rule" AS "rule", "t128"."xi" AS "xi", "t128"."ici" AS "ici", "t128"."pcid" AS "pcid", CASE WHEN CAST("t130".VALUE AS BIGINT) = 0 THEN "t127"."ek" ELSE "t127"."mk" - CAST("t130".VALUE AS BIGINT) * "t127"."ms" END AS "ek1", CASE WHEN CAST("t130".VALUE AS BIGINT) = "t127"."np" - 1 THEN "t127"."sk" ELSE "t127"."mk" - (CAST("t130".VALUE AS BIGINT) + 1) * "t127"."ms" END AS "sk1"
          FROM (
            SELECT "t126"."trade" AS "trade", "t126"."nd" AS "nd", "t126"."rate" AS "rate", "t126"."dc" AS "dc", "t126"."idx" AS "idx", "t126"."lookback" AS "lookback", "t126"."lockout" AS "lockout", "t126"."rule" AS "rule", "t126"."ms" AS "ms", "t126"."mk" AS "mk", "t126"."ek" AS "ek", "t126"."sk" AS "sk", "t126"."np" AS "np"
            FROM "__let3" AS "t126"
            WHERE "t126"."kind" = 'OIS'
          ) AS "t127"
          JOIN "__let8" AS "t128" ON "t127"."idx" = "t128"."ix"
          CROSS JOIN LATERAL FLATTEN(INPUT => ARRAY_GENERATE_RANGE(0, "t127"."np")) AS "t130"
        ) AS "t131"
        JOIN (
          SELECT "t132"."mkey" AS "e_k", "t132"."ma" AS "e", "t132"."mk" AS "e_d"
          FROM "__let4" AS "t132"
        ) AS "t133" ON "t133"."e_k" = "t131"."ek1"
        JOIN (
          SELECT "t134"."mkey" AS "s_k", "t134"."ma" AS "s"
          FROM "__let4" AS "t134"
        ) AS "t135" ON "t135"."s_k" = "t131"."sk1"
      ) UNPIVOT INCLUDE NULLS ("__o" FOR "__c" IN ("__d")) AS "__j3"
      JOIN "__let7" AS "t136" ON "t136"."pkey" = "__j3"."__k"
    ) AS "t137"
    JOIN (
      SELECT "t141"."ckey" AS "os_k", "t141"."bk" AS "os_bk"
      FROM (
        SELECT "t138"."akey" * 10 + 0 AS "ckey", "t138"."bk" AS "bk"
        FROM "__let2" AS "t138"
        UNION ALL
        SELECT "t139"."akey" * 10 + 1 AS "ckey", "t139"."bk" AS "bk"
        FROM "__let2" AS "t139"
        UNION ALL
        SELECT "t140"."akey" * 10 + 2 AS "ckey", "t140"."bk" AS "bk"
        FROM "__let2" AS "t140"
      ) AS "t141"
    ) AS "t142" ON "t137"."os_key" = "t142"."os_k"
  ) AS "t143"
  JOIN (
    SELECT "t147"."ckey" AS "oe_k", "t147"."bk" AS "oe_bk", "t147"."biz" AS "oe_biz"
    FROM (
      SELECT "t144"."akey" * 10 + 0 AS "ckey", "t144"."bk" AS "bk", "t144"."biz" AS "biz"
      FROM "__let2" AS "t144"
      UNION ALL
      SELECT "t145"."akey" * 10 + 1 AS "ckey", "t145"."bk" AS "bk", "t145"."biz" AS "biz"
      FROM "__let2" AS "t145"
      UNION ALL
      SELECT "t146"."akey" * 10 + 2 AS "ckey", "t146"."bk" AS "bk", "t146"."biz" AS "biz"
      FROM "__let2" AS "t146"
    ) AS "t147"
  ) AS "t148" ON "t143"."oe_key" = "t148"."oe_k"), "__let10" AS (SELECT ("t183"."xi" * 10 + "t183"."lookback") * 1000000 + "t183"."bk" AS "nkey", "t183"."dv" AS "dv", "t183"."dn" AS "dn", "t183"."f" AS "f", "t183"."g" AS "g", "t183"."total" AS "total"
  FROM (
    SELECT "t180"."lookback" AS "lookback", "t180"."xi" AS "xi", "t180"."bk" AS "bk", "t180"."dv" AS "dv", "t180"."dn" AS "dn", CASE WHEN (CAST(CAST(DATEDIFF(DAY, "t180"."fd", "t180"."fn") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CASE WHEN "t182"."pfn" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t180"."pfd" AS DOUBLE) / CAST("t182"."pfn" AS DOUBLE)) END - CAST(1.0 AS NUMBER(2,1)) AS DOUBLE) / CAST((CAST(CAST(DATEDIFF(DAY, "t180"."fd", "t180"."fn") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE)) END AS "f", CASE WHEN CAST(CAST(1.0 AS NUMBER(2,1)) + CASE WHEN (CAST(CAST(DATEDIFF(DAY, "t180"."fd", "t180"."fn") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CASE WHEN "t182"."pfn" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t180"."pfd" AS DOUBLE) / CAST("t182"."pfn" AS DOUBLE)) END - CAST(1.0 AS NUMBER(2,1)) AS DOUBLE) / CAST((CAST(CAST(DATEDIFF(DAY, "t180"."fd", "t180"."fn") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE)) END * (CAST(CAST(DATEDIFF(DAY, "t180"."dv", "t180"."dn") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE) <= 0 THEN CAST(CHR(31) || ('LG#2') || CHR(31) AS DOUBLE) ELSE ln(CAST(1.0 AS NUMBER(2,1)) + CASE WHEN (CAST(CAST(DATEDIFF(DAY, "t180"."fd", "t180"."fn") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CASE WHEN "t182"."pfn" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t180"."pfd" AS DOUBLE) / CAST("t182"."pfn" AS DOUBLE)) END - CAST(1.0 AS NUMBER(2,1)) AS DOUBLE) / CAST((CAST(CAST(DATEDIFF(DAY, "t180"."fd", "t180"."fn") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE)) END * (CAST(CAST(DATEDIFF(DAY, "t180"."dv", "t180"."dn") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE))) END AS "g", SUM(CASE WHEN CAST(CAST(1.0 AS NUMBER(2,1)) + CASE WHEN (CAST(CAST(DATEDIFF(DAY, "t180"."fd", "t180"."fn") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CASE WHEN "t182"."pfn" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t180"."pfd" AS DOUBLE) / CAST("t182"."pfn" AS DOUBLE)) END - CAST(1.0 AS NUMBER(2,1)) AS DOUBLE) / CAST((CAST(CAST(DATEDIFF(DAY, "t180"."fd", "t180"."fn") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE)) END * (CAST(CAST(DATEDIFF(DAY, "t180"."dv", "t180"."dn") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE) <= 0 THEN CAST(CHR(31) || ('LG#2') || CHR(31) AS DOUBLE) ELSE ln(CAST(1.0 AS NUMBER(2,1)) + CASE WHEN (CAST(CAST(DATEDIFF(DAY, "t180"."fd", "t180"."fn") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CASE WHEN "t182"."pfn" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t180"."pfd" AS DOUBLE) / CAST("t182"."pfn" AS DOUBLE)) END - CAST(1.0 AS NUMBER(2,1)) AS DOUBLE) / CAST((CAST(CAST(DATEDIFF(DAY, "t180"."fd", "t180"."fn") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE)) END * (CAST(CAST(DATEDIFF(DAY, "t180"."dv", "t180"."dn") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE))) END) OVER (PARTITION BY "t180"."xi", "t180"."lookback" ORDER BY "t180"."bk" NULLS LAST) AS "total"
    FROM (
      SELECT "t177"."lookback" AS "lookback", "t177"."xi" AS "xi", "t177"."bk" AS "bk", "t177"."dv" AS "dv", "t177"."dn" AS "dn", "t177"."fd" AS "fd", "t177"."fn" AS "fn", "t179"."pfd" AS "pfd", "t177"."pcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t177"."fn") AS "pfn_key"
      FROM (
        SELECT 1 AS "__d", "__j4"."lookback" AS "lookback", "__j4"."xi" AS "xi", "__j4"."pcid" AS "pcid", "__j4"."bk" AS "bk", "__j4"."dv" AS "dv", "__j4"."dn" AS "dn", "t174"."fd" AS "fd", "t176"."fn" AS "fn", "__j4"."pcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t174"."fd") AS "pfd_key"
        FROM (
          SELECT 1 AS "__d", "t170"."bk" - "t164"."lookback" AS "__k", "t164"."lookback" AS "lookback", "t165"."xi" AS "xi", "t165"."pcid" AS "pcid", "t170"."bk" AS "bk", "t170"."dv" AS "dv", "t172"."dn" AS "dn"
          FROM (
            SELECT DISTINCT "t163"."idx" AS "idx", "t163"."lookback" AS "lookback"
            FROM "__let3" AS "t163"
            WHERE "t163"."kind" = 'OIS'
          ) AS "t164"
          JOIN "__let8" AS "t165" ON "t164"."idx" = "t165"."ix"
          JOIN (
            SELECT "t169"."ci" AS "aci", "t169"."bk" AS "bk", "t169"."a" AS "dv"
            FROM (
              SELECT "t166"."ci" AS "ci", 0 AS "bi", "t166"."fol" AS "a", "t166"."bk" AS "bk", "t166"."biz" AS "biz"
              FROM "__let2" AS "t166"
              UNION ALL
              SELECT "t167"."ci" AS "ci", 1 AS "bi", "t167"."pre" AS "a", "t167"."bk" AS "bk", "t167"."biz" AS "biz"
              FROM "__let2" AS "t167"
              UNION ALL
              SELECT "t168"."ci" AS "ci", 2 AS "bi", "t168"."mf" AS "a", "t168"."bk" AS "bk", "t168"."biz" AS "biz"
              FROM "__let2" AS "t168"
            ) AS "t169"
            WHERE "t169"."bi" = 0 AND "t169"."biz" = 1
          ) AS "t170" ON "t165"."ici" = "t170"."aci"
          JOIN (
            SELECT "t171"."bkey" AS "dn_n", "t171"."bt" AS "dn"
            FROM "__let1" AS "t171"
          ) AS "t172" ON "t172"."dn_n" = "t170"."bk" + 1
        ) UNPIVOT INCLUDE NULLS ("__o" FOR "__c" IN ("__d")) AS "__j4"
        JOIN (
          SELECT "t173"."bkey" AS "fd_n", "t173"."bt" AS "fd"
          FROM "__let1" AS "t173"
        ) AS "t174" ON "t174"."fd_n" = "__j4"."__k"
        JOIN (
          SELECT "t175"."bkey" AS "fn_n", "t175"."bt" AS "fn"
          FROM "__let1" AS "t175"
        ) AS "t176" ON "t176"."fn_n" = "__j4"."bk" - "__j4"."lookback" + 1
      ) UNPIVOT INCLUDE NULLS ("__o" FOR "__c" IN ("__d")) AS "t177"
      JOIN (
        SELECT "t178"."gkey" AS "pfd_k", "t178"."df" AS "pfd"
        FROM "__let6" AS "t178"
      ) AS "t179" ON "t177"."pfd_key" = "t179"."pfd_k"
    ) AS "t180"
    JOIN (
      SELECT "t181"."gkey" AS "pfn_k", "t181"."df" AS "pfn"
      FROM "__let6" AS "t181"
    ) AS "t182" ON "t180"."pfn_key" = "t182"."pfn_k"
  ) AS "t183")
SELECT "t224"."trade" AS "trade", SUM("t224"."pv") AS "npv"
FROM (
  SELECT "__j6"."trade" AS "trade", "__j6"."nd" * CASE WHEN "__j6"."dc" = 'ACT_360' THEN (CAST(CAST(DATEDIFF(DAY, "__j6"."s", "__j6"."e") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) WHEN "__j6"."dc" = 'ACT_365F' THEN (CAST(CAST(DATEDIFF(DAY, "__j6"."s", "__j6"."e") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) WHEN "__j6"."dc" = '30_360' THEN (CAST(CAST(360 * (DATE_PART(YEAR, "__j6"."e") - DATE_PART(YEAR, "__j6"."s")) + 30 * (DATE_PART(MONTH, "__j6"."e") - DATE_PART(MONTH, "__j6"."s")) + (CASE WHEN DATE_PART(DAY, "__j6"."e") = 31 AND CASE WHEN DATE_PART(DAY, "__j6"."s") = 31 THEN 30 ELSE DATE_PART(DAY, "__j6"."s") END = 30 THEN 30 ELSE DATE_PART(DAY, "__j6"."e") END - CASE WHEN DATE_PART(DAY, "__j6"."s") = 31 THEN 30 ELSE DATE_PART(DAY, "__j6"."s") END) AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) WHEN "__j6"."dc" = '30E_360' THEN (CAST(CAST(360 * (DATE_PART(YEAR, "__j6"."e") - DATE_PART(YEAR, "__j6"."s")) + 30 * (DATE_PART(MONTH, "__j6"."e") - DATE_PART(MONTH, "__j6"."s")) + (CASE WHEN DATE_PART(DAY, "__j6"."e") = 31 THEN 30 ELSE DATE_PART(DAY, "__j6"."e") END - CASE WHEN DATE_PART(DAY, "__j6"."s") = 31 THEN 30 ELSE DATE_PART(DAY, "__j6"."s") END) AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) ELSE CAST(DATE_PART(YEAR, "__j6"."e") - DATE_PART(YEAR, "__j6"."s") - 1 AS DOUBLE) + CASE WHEN CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "__j6"."s"), 1, 1), date_from_parts(DATE_PART(YEAR, "__j6"."s") + 1, 1, 1)) AS DOUBLE) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CAST(DATEDIFF(DAY, "__j6"."s", date_from_parts(DATE_PART(YEAR, "__j6"."s") + 1, 1, 1)) AS DOUBLE) AS DOUBLE) / CAST(CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "__j6"."s"), 1, 1), date_from_parts(DATE_PART(YEAR, "__j6"."s") + 1, 1, 1)) AS DOUBLE) AS DOUBLE)) END + CASE WHEN CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "__j6"."e"), 1, 1), date_from_parts(DATE_PART(YEAR, "__j6"."e") + 1, 1, 1)) AS DOUBLE) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "__j6"."e"), 1, 1), "__j6"."e") AS DOUBLE) AS DOUBLE) / CAST(CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "__j6"."e"), 1, 1), date_from_parts(DATE_PART(YEAR, "__j6"."e") + 1, 1, 1)) AS DOUBLE) AS DOUBLE)) END END * "t82"."pd" * "__j6"."rate" AS "pv"
  FROM (
    SELECT 1 AS "__d", "t46"."rule" * 100000 + "t55"."e_d" AS "__k", "t46"."trade" AS "trade", "t46"."nd" AS "nd", "t46"."dc" AS "dc", "t57"."s" AS "s", "t55"."e" AS "e", "t46"."rate" AS "rate"
    FROM (
      SELECT "t43"."trade" AS "trade", "t43"."nd" AS "nd", "t43"."rate" AS "rate", "t43"."dc" AS "dc", "t43"."rule" AS "rule", CASE WHEN CAST("t45".VALUE AS BIGINT) = 0 THEN "t43"."ek" ELSE "t43"."mk" - CAST("t45".VALUE AS BIGINT) * "t43"."ms" END AS "ek1", CASE WHEN CAST("t45".VALUE AS BIGINT) = "t43"."np" - 1 THEN "t43"."sk" ELSE "t43"."mk" - (CAST("t45".VALUE AS BIGINT) + 1) * "t43"."ms" END AS "sk1"
      FROM (
        SELECT "t42"."trade" AS "trade", "t42"."nd" AS "nd", "t42"."rate" AS "rate", "t42"."dc" AS "dc", "t42"."rule" AS "rule", "t42"."ms" AS "ms", "t42"."mk" AS "mk", "t42"."ek" AS "ek", "t42"."sk" AS "sk", "t42"."np" AS "np"
        FROM "__let3" AS "t42"
        WHERE "t42"."kind" = 'FIXED'
      ) AS "t43"
      CROSS JOIN LATERAL FLATTEN(INPUT => ARRAY_GENERATE_RANGE(0, "t43"."np")) AS "t45"
    ) AS "t46"
    JOIN (
      SELECT "t54"."mkey" AS "e_k", "t54"."ma" AS "e", "t54"."mk" AS "e_d"
      FROM "__let4" AS "t54"
    ) AS "t55" ON "t55"."e_k" = "t46"."ek1"
    JOIN (
      SELECT "t56"."mkey" AS "s_k", "t56"."ma" AS "s"
      FROM "__let4" AS "t56"
    ) AS "t57" ON "t57"."s_k" = "t46"."sk1"
  ) UNPIVOT INCLUDE NULLS ("__o" FOR "__c" IN ("__d")) AS "__j6"
  JOIN "__let7" AS "t82" ON "t82"."pkey" = "__j6"."__k"
  UNION ALL
  SELECT "t99"."trade" AS "trade", "t99"."nq" * ("t125"."fwd" + "t99"."rate") AS "pv"
  FROM (
    SELECT "__j7"."trade" AS "trade", "__j7"."rate" AS "rate", "__j7"."xi" AS "xi", "__j7"."s_d" AS "s_d", "__j7"."nd" * CASE WHEN "__j7"."dc" = 'ACT_360' THEN (CAST(CAST(DATEDIFF(DAY, "__j7"."s", "__j7"."e") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) WHEN "__j7"."dc" = 'ACT_365F' THEN (CAST(CAST(DATEDIFF(DAY, "__j7"."s", "__j7"."e") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) WHEN "__j7"."dc" = '30_360' THEN (CAST(CAST(360 * (DATE_PART(YEAR, "__j7"."e") - DATE_PART(YEAR, "__j7"."s")) + 30 * (DATE_PART(MONTH, "__j7"."e") - DATE_PART(MONTH, "__j7"."s")) + (CASE WHEN DATE_PART(DAY, "__j7"."e") = 31 AND CASE WHEN DATE_PART(DAY, "__j7"."s") = 31 THEN 30 ELSE DATE_PART(DAY, "__j7"."s") END = 30 THEN 30 ELSE DATE_PART(DAY, "__j7"."e") END - CASE WHEN DATE_PART(DAY, "__j7"."s") = 31 THEN 30 ELSE DATE_PART(DAY, "__j7"."s") END) AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) WHEN "__j7"."dc" = '30E_360' THEN (CAST(CAST(360 * (DATE_PART(YEAR, "__j7"."e") - DATE_PART(YEAR, "__j7"."s")) + 30 * (DATE_PART(MONTH, "__j7"."e") - DATE_PART(MONTH, "__j7"."s")) + (CASE WHEN DATE_PART(DAY, "__j7"."e") = 31 THEN 30 ELSE DATE_PART(DAY, "__j7"."e") END - CASE WHEN DATE_PART(DAY, "__j7"."s") = 31 THEN 30 ELSE DATE_PART(DAY, "__j7"."s") END) AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) ELSE CAST(DATE_PART(YEAR, "__j7"."e") - DATE_PART(YEAR, "__j7"."s") - 1 AS DOUBLE) + CASE WHEN CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "__j7"."s"), 1, 1), date_from_parts(DATE_PART(YEAR, "__j7"."s") + 1, 1, 1)) AS DOUBLE) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CAST(DATEDIFF(DAY, "__j7"."s", date_from_parts(DATE_PART(YEAR, "__j7"."s") + 1, 1, 1)) AS DOUBLE) AS DOUBLE) / CAST(CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "__j7"."s"), 1, 1), date_from_parts(DATE_PART(YEAR, "__j7"."s") + 1, 1, 1)) AS DOUBLE) AS DOUBLE)) END + CASE WHEN CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "__j7"."e"), 1, 1), date_from_parts(DATE_PART(YEAR, "__j7"."e") + 1, 1, 1)) AS DOUBLE) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "__j7"."e"), 1, 1), "__j7"."e") AS DOUBLE) AS DOUBLE) / CAST(CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "__j7"."e"), 1, 1), date_from_parts(DATE_PART(YEAR, "__j7"."e") + 1, 1, 1)) AS DOUBLE) AS DOUBLE)) END END * "t98"."pd" AS "nq"
    FROM (
      SELECT 1 AS "__d", "t93"."rule" * 100000 + "t95"."e_d" AS "__k", "t93"."trade" AS "trade", "t93"."rate" AS "rate", "t93"."xi" AS "xi", "t97"."s_d" AS "s_d", "t93"."nd" AS "nd", "t93"."dc" AS "dc", "t97"."s" AS "s", "t95"."e" AS "e"
      FROM (
        SELECT "t84"."trade" AS "trade", "t84"."nd" AS "nd", "t84"."rate" AS "rate", "t84"."dc" AS "dc", "t84"."rule" AS "rule", "t90"."xi" AS "xi", CASE WHEN CAST("t92".VALUE AS BIGINT) = 0 THEN "t84"."ek" ELSE "t84"."mk" - CAST("t92".VALUE AS BIGINT) * "t84"."ms" END AS "ek1", CASE WHEN CAST("t92".VALUE AS BIGINT) = "t84"."np" - 1 THEN "t84"."sk" ELSE "t84"."mk" - (CAST("t92".VALUE AS BIGINT) + 1) * "t84"."ms" END AS "sk1"
        FROM (
          SELECT "t83"."trade" AS "trade", "t83"."nd" AS "nd", "t83"."rate" AS "rate", "t83"."dc" AS "dc", "t83"."idx" AS "idx", "t83"."rule" AS "rule", "t83"."ms" AS "ms", "t83"."mk" AS "mk", "t83"."ek" AS "ek", "t83"."sk" AS "sk", "t83"."np" AS "np"
          FROM "__let3" AS "t83"
          WHERE "t83"."kind" = 'IBOR'
        ) AS "t84"
        JOIN "__let8" AS "t90" ON "t84"."idx" = "t90"."ix"
        CROSS JOIN LATERAL FLATTEN(INPUT => ARRAY_GENERATE_RANGE(0, "t84"."np")) AS "t92"
      ) AS "t93"
      JOIN (
        SELECT "t94"."mkey" AS "e_k", "t94"."ma" AS "e", "t94"."mk" AS "e_d"
        FROM "__let4" AS "t94"
      ) AS "t95" ON "t95"."e_k" = "t93"."ek1"
      JOIN (
        SELECT "t96"."mkey" AS "s_k", "t96"."ma" AS "s", "t96"."mk" AS "s_d"
        FROM "__let4" AS "t96"
      ) AS "t97" ON "t97"."s_k" = "t93"."sk1"
    ) UNPIVOT INCLUDE NULLS ("__o" FOR "__c" IN ("__d")) AS "__j7"
    JOIN "__let7" AS "t98" ON "t98"."pkey" = "__j7"."__k"
  ) AS "t99"
  JOIN (
    SELECT "t122"."xi" * 100000 + "t122"."k" AS "fkey", CASE WHEN (CAST(CAST(DATEDIFF(DAY, "t122"."v", "t122"."mat") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CASE WHEN "t124"."qm" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t122"."qv" AS DOUBLE) / CAST("t124"."qm" AS DOUBLE)) END - CAST(1.0 AS NUMBER(2,1)) AS DOUBLE) / CAST((CAST(CAST(DATEDIFF(DAY, "t122"."v", "t122"."mat") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE)) END AS "fwd"
    FROM (
      SELECT 1 AS "__d", "t119"."xi" AS "xi", "t119"."k" AS "k", "t119"."v" AS "v", "t119"."mat" AS "mat", "t121"."qv" AS "qv", "t119"."pcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t119"."mat") AS "qm_key"
      FROM (
        SELECT "t113"."xi" AS "xi", "t113"."pcid" AS "pcid", "t113"."k" AS "k", "t113"."v" AS "v", CASE WHEN "t113"."ieom" = 1 AND "t113"."j_beom" = 1 THEN "t118"."m_eomb" ELSE "t118"."m_a" END AS "mat", "t113"."pcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t113"."v") AS "qv_key"
        FROM (
          SELECT "t107"."xi" AS "xi", "t107"."ieom" AS "ieom", "t107"."pcid" AS "pcid", "t107"."k" AS "k", "t107"."v" AS "v", "t112"."j_beom" AS "j_beom", ("t107"."ici" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t107"."v3")) * 10 + "t107"."ibi" AS "m_key"
          FROM (
            SELECT 1 AS "__d", "t101"."xi" AS "xi", "t101"."ici" AS "ici", "t101"."ibi" AS "ibi", "t101"."ieom" AS "ieom", "t101"."pcid" AS "pcid", "t106"."k" AS "k", "t106"."v" AS "v", CAST(CAST(DATEADD(MONTH, "t101"."tenor", "t106"."v") AS TIMESTAMP_NTZ) AS DATE) AS "v3", ("t101"."ici" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t106"."v")) * 10 + 0 AS "j_key"
            FROM (
              SELECT "t100"."xi" AS "xi", "t100"."tenor" AS "tenor", "t100"."ici" AS "ici", "t100"."ibi" AS "ibi", "t100"."ieom" AS "ieom", "t100"."pcid" AS "pcid"
              FROM "__let8" AS "t100"
              WHERE "t100"."tenor" > 0
            ) AS "t101"
            JOIN (
              SELECT "t105"."ci" AS "aci", "t105"."k" AS "k", "t105"."a" AS "v"
              FROM (
                SELECT "t102"."ci" AS "ci", 0 AS "bi", "t102"."k" AS "k", "t102"."fol" AS "a"
                FROM "__let2" AS "t102"
                UNION ALL
                SELECT "t103"."ci" AS "ci", 1 AS "bi", "t103"."k" AS "k", "t103"."pre" AS "a"
                FROM "__let2" AS "t103"
                UNION ALL
                SELECT "t104"."ci" AS "ci", 2 AS "bi", "t104"."k" AS "k", "t104"."mf" AS "a"
                FROM "__let2" AS "t104"
              ) AS "t105"
              WHERE "t105"."bi" = 0
            ) AS "t106" ON "t101"."ici" = "t106"."aci"
          ) UNPIVOT INCLUDE NULLS ("__o" FOR "__c" IN ("__d")) AS "t107"
          JOIN (
            SELECT "t111"."ckey" AS "j_k", "t111"."beom" AS "j_beom"
            FROM (
              SELECT "t108"."akey" * 10 + 0 AS "ckey", "t108"."beom" AS "beom"
              FROM "__let2" AS "t108"
              UNION ALL
              SELECT "t109"."akey" * 10 + 1 AS "ckey", "t109"."beom" AS "beom"
              FROM "__let2" AS "t109"
              UNION ALL
              SELECT "t110"."akey" * 10 + 2 AS "ckey", "t110"."beom" AS "beom"
              FROM "__let2" AS "t110"
            ) AS "t111"
          ) AS "t112" ON "t107"."j_key" = "t112"."j_k"
        ) AS "t113"
        JOIN (
          SELECT "t117"."ckey" AS "m_k", "t117"."a" AS "m_a", "t117"."eomb" AS "m_eomb"
          FROM (
            SELECT "t114"."akey" * 10 + 0 AS "ckey", "t114"."fol" AS "a", "t114"."eomb" AS "eomb"
            FROM "__let2" AS "t114"
            UNION ALL
            SELECT "t115"."akey" * 10 + 1 AS "ckey", "t115"."pre" AS "a", "t115"."eomb" AS "eomb"
            FROM "__let2" AS "t115"
            UNION ALL
            SELECT "t116"."akey" * 10 + 2 AS "ckey", "t116"."mf" AS "a", "t116"."eomb" AS "eomb"
            FROM "__let2" AS "t116"
          ) AS "t117"
        ) AS "t118" ON "t113"."m_key" = "t118"."m_k"
      ) AS "t119"
      JOIN (
        SELECT "t120"."gkey" AS "qv_k", "t120"."df" AS "qv"
        FROM "__let6" AS "t120"
      ) AS "t121" ON "t119"."qv_key" = "t121"."qv_k"
    ) UNPIVOT INCLUDE NULLS ("__o" FOR "__c" IN ("__d")) AS "t122"
    JOIN (
      SELECT "t123"."gkey" AS "qm_k", "t123"."df" AS "qm"
      FROM "__let6" AS "t123"
    ) AS "t124" ON "t122"."qm_key" = "t124"."qm_k"
  ) AS "t125" ON "t125"."fkey" = "t99"."xi" * 100000 + "t99"."s_d"
  UNION ALL
  SELECT "t188"."trade" AS "trade", "t188"."nq" * (CASE WHEN (CAST(CAST(DATEDIFF(DAY, "t188"."s", "t188"."e") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(exp("t188"."g" + CASE WHEN "t199"."lg" IS NULL THEN CAST(0.0 AS NUMBER(1,1)) ELSE "t199"."lg" END) - CAST(1.0 AS NUMBER(2,1)) AS DOUBLE) / CAST((CAST(CAST(DATEDIFF(DAY, "t188"."s", "t188"."e") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE)) END + "t188"."rate") AS "pv"
  FROM (
    SELECT "t158"."trade" AS "trade", "t158"."s" AS "s", "t158"."e" AS "e", "t158"."nq" AS "nq", "t158"."rate" AS "rate", CASE WHEN CAST(CASE WHEN "t160"."pt" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t158"."p0" AS DOUBLE) / CAST("t160"."pt" AS DOUBLE)) END AS DOUBLE) <= 0 THEN CAST(CHR(31) || ('LG#2') || CHR(31) AS DOUBLE) ELSE ln(CASE WHEN "t160"."pt" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t158"."p0" AS DOUBLE) / CAST("t160"."pt" AS DOUBLE)) END) END AS "g"
    FROM (
      SELECT "t155"."trade" AS "trade", "t155"."s" AS "s", "t155"."e" AS "e", "t155"."nq" AS "nq", "t155"."rate" AS "rate", "t157"."p0" AS "p0", "t155"."pcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t155"."vt") AS "pt_key"
      FROM (
        SELECT 1 AS "__d", "t150"."trade" AS "trade", "t150"."s" AS "s", "t150"."e" AS "e", "t150"."nq" AS "nq", "t150"."rate" AS "rate", "t150"."pcid" AS "pcid", "t154"."vt" AS "vt", "t150"."pcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t152"."v0") AS "p0_key"
        FROM (
          SELECT "t149"."trade" AS "trade", "t149"."s" AS "s", "t149"."e" AS "e", "t149"."nq" AS "nq", "t149"."rate" AS "rate", "t149"."lockout" AS "lockout", "t149"."n" AS "n", "t149"."pcid" AS "pcid", "t149"."os" AS "os"
          FROM "__let9" AS "t149"
          WHERE "t149"."lookback" = 0
        ) AS "t150"
        JOIN (
          SELECT "t151"."bkey" AS "v0_n", "t151"."bt" AS "v0"
          FROM "__let1" AS "t151"
        ) AS "t152" ON "t152"."v0_n" = "t150"."os"
        JOIN (
          SELECT "t153"."bkey" AS "vt_n", "t153"."bt" AS "vt"
          FROM "__let1" AS "t153"
        ) AS "t154" ON "t154"."vt_n" = "t150"."os" + ("t150"."n" - "t150"."lockout")
      ) UNPIVOT INCLUDE NULLS ("__o" FOR "__c" IN ("__d")) AS "t155"
      JOIN (
        SELECT "t156"."gkey" AS "p0_k", "t156"."df" AS "p0"
        FROM "__let6" AS "t156"
      ) AS "t157" ON "t155"."p0_key" = "t157"."p0_k"
    ) AS "t158"
    JOIN (
      SELECT "t159"."gkey" AS "pt_k", "t159"."df" AS "pt"
      FROM "__let6" AS "t159"
    ) AS "t160" ON "t158"."pt_key" = "t160"."pt_k"
    UNION ALL
    SELECT "t162"."trade" AS "trade", "t162"."s" AS "s", "t162"."e" AS "e", "t162"."nq" AS "nq", "t162"."rate" AS "rate", CASE WHEN "t162"."n" = 1 THEN CASE WHEN CAST(CAST(1.0 AS NUMBER(2,1)) + "t185"."a_f" * (CAST(CAST(DATEDIFF(DAY, "t162"."s", "t162"."e") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE) <= 0 THEN CAST(CHR(31) || ('LG#2') || CHR(31) AS DOUBLE) ELSE ln(CAST(1.0 AS NUMBER(2,1)) + "t185"."a_f" * (CAST(CAST(DATEDIFF(DAY, "t162"."s", "t162"."e") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE))) END ELSE "t187"."z_t" - "t185"."a_t" + "t185"."a_g" + CASE WHEN ("t162"."s" IS DISTINCT FROM "t185"."a_dv") THEN CASE WHEN CAST(CAST(1.0 AS NUMBER(2,1)) + "t185"."a_f" * (CAST(CAST(DATEDIFF(DAY, "t162"."s", "t185"."a_dn") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE) <= 0 THEN CAST(CHR(31) || ('LG#2') || CHR(31) AS DOUBLE) ELSE ln(CAST(1.0 AS NUMBER(2,1)) + "t185"."a_f" * (CAST(CAST(DATEDIFF(DAY, "t162"."s", "t185"."a_dn") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE))) END - "t185"."a_g" ELSE CAST(0.0 AS NUMBER(1,1)) END + CASE WHEN "t162"."lockout" = 0 AND ("t162"."e" IS DISTINCT FROM "t187"."z_dn") THEN CASE WHEN CAST(CAST(1.0 AS NUMBER(2,1)) + "t187"."z_f" * (CAST(CAST(DATEDIFF(DAY, "t187"."z_dv", "t162"."e") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE) <= 0 THEN CAST(CHR(31) || ('LG#2') || CHR(31) AS DOUBLE) ELSE ln(CAST(1.0 AS NUMBER(2,1)) + "t187"."z_f" * (CAST(CAST(DATEDIFF(DAY, "t187"."z_dv", "t162"."e") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE))) END - "t187"."z_g" ELSE CAST(0.0 AS NUMBER(1,1)) END END AS "g"
    FROM (
      SELECT "t161"."trade" AS "trade", "t161"."s" AS "s", "t161"."e" AS "e", "t161"."nq" AS "nq", "t161"."rate" AS "rate", "t161"."lockout" AS "lockout", "t161"."n" AS "n", "t161"."night" AS "night"
      FROM "__let9" AS "t161"
      WHERE "t161"."lookback" > 0
    ) AS "t162"
    JOIN (
      SELECT "t184"."nkey" AS "a_k", "t184"."dv" AS "a_dv", "t184"."dn" AS "a_dn", "t184"."f" AS "a_f", "t184"."g" AS "a_g", "t184"."total" AS "a_t"
      FROM "__let10" AS "t184"
    ) AS "t185" ON "t185"."a_k" = "t162"."night"
    JOIN (
      SELECT "t186"."nkey" AS "z_k", "t186"."dv" AS "z_dv", "t186"."dn" AS "z_dn", "t186"."f" AS "z_f", "t186"."g" AS "z_g", "t186"."total" AS "z_t"
      FROM "__let10" AS "t186"
    ) AS "t187" ON "t187"."z_k" = "t162"."night" + ("t162"."n" - 1 - "t162"."lockout")
  ) AS "t188"
  LEFT OUTER JOIN (
    SELECT "t193"."trade" AS "lt", "t193"."s" AS "ls", SUM(CASE WHEN CAST(CAST(1.0 AS NUMBER(2,1)) + "t197"."z_f" * (CAST(CAST(DATEDIFF(DAY, "t195"."d_dv", CASE WHEN "t193"."i" = "t193"."n" - 1 THEN "t193"."e" ELSE "t195"."d_dn" END) AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE) <= 0 THEN CAST(CHR(31) || ('LG#2') || CHR(31) AS DOUBLE) ELSE ln(CAST(1.0 AS NUMBER(2,1)) + "t197"."z_f" * (CAST(CAST(DATEDIFF(DAY, "t195"."d_dv", CASE WHEN "t193"."i" = "t193"."n" - 1 THEN "t193"."e" ELSE "t195"."d_dn" END) AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE))) END) AS "lg"
    FROM (
      SELECT "t190"."trade" AS "trade", "t190"."s" AS "s", "t190"."e" AS "e", "t190"."lockout" AS "lockout", "t190"."n" AS "n", "t190"."night" AS "night", CAST("t192".VALUE AS BIGINT) AS "i"
      FROM (
        SELECT "t189"."trade" AS "trade", "t189"."s" AS "s", "t189"."e" AS "e", "t189"."lockout" AS "lockout", "t189"."n" AS "n", "t189"."night" AS "night"
        FROM "__let9" AS "t189"
        WHERE "t189"."lockout" > 0
      ) AS "t190"
      CROSS JOIN LATERAL FLATTEN(INPUT => ARRAY_GENERATE_RANGE(CAST(floor(CAST("t190"."n" - "t190"."lockout" AS DOUBLE)) AS BIGINT), CAST(floor(CAST("t190"."n" AS DOUBLE)) AS BIGINT))) AS "t192"
    ) AS "t193"
    JOIN (
      SELECT "t194"."nkey" AS "d_k", "t194"."dv" AS "d_dv", "t194"."dn" AS "d_dn"
      FROM "__let10" AS "t194"
    ) AS "t195" ON "t195"."d_k" = "t193"."night" + "t193"."i"
    JOIN (
      SELECT "t196"."nkey" AS "z_k", "t196"."f" AS "z_f"
      FROM "__let10" AS "t196"
    ) AS "t197" ON "t197"."z_k" = "t193"."night" + ("t193"."n" - 1 - "t193"."lockout")
    GROUP BY "t193"."trade", "t193"."s"
  ) AS "t199" ON "t188"."trade" = "t199"."lt" AND "t188"."s" = "t199"."ls"
  UNION ALL
  SELECT "t214"."trade" AS "trade", CASE WHEN CAST(1.0 AS NUMBER(2,1)) + CASE WHEN (CAST(CAST(DATEDIFF(DAY, "t214"."fv", "t214"."m_a") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CASE WHEN "t214"."qm" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t214"."qv" AS DOUBLE) / CAST("t214"."qm" AS DOUBLE)) END - CAST(1.0 AS NUMBER(2,1)) AS DOUBLE) / CAST((CAST(CAST(DATEDIFF(DAY, "t214"."fv", "t214"."m_a") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE)) END * (CAST(CAST(DATEDIFF(DAY, "t214"."fv", "t214"."m_a") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t214"."notional" * CAST("t214"."dir" AS DOUBLE) * (CASE WHEN (CAST(CAST(DATEDIFF(DAY, "t214"."fv", "t214"."m_a") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CASE WHEN "t214"."qm" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t214"."qv" AS DOUBLE) / CAST("t214"."qm" AS DOUBLE)) END - CAST(1.0 AS NUMBER(2,1)) AS DOUBLE) / CAST((CAST(CAST(DATEDIFF(DAY, "t214"."fv", "t214"."m_a") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE)) END - "t214"."k") * (CAST(CAST(DATEDIFF(DAY, "t214"."fv", "t214"."m_a") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE) / CAST(CAST(1.0 AS NUMBER(2,1)) + CASE WHEN (CAST(CAST(DATEDIFF(DAY, "t214"."fv", "t214"."m_a") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CASE WHEN "t214"."qm" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t214"."qv" AS DOUBLE) / CAST("t214"."qm" AS DOUBLE)) END - CAST(1.0 AS NUMBER(2,1)) AS DOUBLE) / CAST((CAST(CAST(DATEDIFF(DAY, "t214"."fv", "t214"."m_a") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE)) END * (CAST(CAST(DATEDIFF(DAY, "t214"."fv", "t214"."m_a") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE)) END * "t216"."qd" AS "pv"
  FROM (
    SELECT "t211"."trade" AS "trade", "t211"."fv" AS "fv", "t211"."k" AS "k", "t211"."notional" AS "notional", "t211"."dir" AS "dir", "t211"."m_a" AS "m_a", "t211"."qv" AS "qv", "t213"."qm" AS "qm", "t211"."dcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t211"."fv") AS "qd_key"
    FROM (
      SELECT 1 AS "__d", "t208"."trade" AS "trade", "t208"."fv" AS "fv", "t208"."k" AS "k", "t208"."notional" AS "notional", "t208"."dir" AS "dir", "t208"."dcid" AS "dcid", "t208"."m_a" AS "m_a", "t210"."qv" AS "qv", "t208"."pcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t208"."m_a") AS "qm_key"
      FROM (
        SELECT "t202"."trade" AS "trade", "t202"."fv" AS "fv", "t202"."k" AS "k", "t202"."notional" AS "notional", "t202"."dir" AS "dir", "t202"."pcid" AS "pcid", "t202"."dcid" AS "dcid", "t207"."m_a" AS "m_a", "t202"."pcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t202"."fv") AS "qv_key"
        FROM (
          SELECT 1 AS "__d", "t200"."trade" AS "trade", "t200"."fv" AS "fv", "t200"."k" AS "k", "t200"."notional" AS "notional", "t200"."dir" AS "dir", "t201"."pcid" AS "pcid", 1 AS "dcid", ("t201"."ici" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t200"."fm")) * 10 + "t201"."ibi" AS "m_key"
          FROM "FRAS" AS "t200"
          JOIN "__let8" AS "t201" ON "t200"."fidx" = "t201"."ix"
        ) UNPIVOT INCLUDE NULLS ("__o" FOR "__c" IN ("__d")) AS "t202"
        JOIN (
          SELECT "t206"."ckey" AS "m_k", "t206"."a" AS "m_a"
          FROM (
            SELECT "t203"."akey" * 10 + 0 AS "ckey", "t203"."fol" AS "a"
            FROM "__let2" AS "t203"
            UNION ALL
            SELECT "t204"."akey" * 10 + 1 AS "ckey", "t204"."pre" AS "a"
            FROM "__let2" AS "t204"
            UNION ALL
            SELECT "t205"."akey" * 10 + 2 AS "ckey", "t205"."mf" AS "a"
            FROM "__let2" AS "t205"
          ) AS "t206"
        ) AS "t207" ON "t202"."m_key" = "t207"."m_k"
      ) AS "t208"
      JOIN (
        SELECT "t209"."gkey" AS "qv_k", "t209"."df" AS "qv"
        FROM "__let6" AS "t209"
      ) AS "t210" ON "t208"."qv_key" = "t210"."qv_k"
    ) UNPIVOT INCLUDE NULLS ("__o" FOR "__c" IN ("__d")) AS "t211"
    JOIN (
      SELECT "t212"."gkey" AS "qm_k", "t212"."df" AS "qm"
      FROM "__let6" AS "t212"
    ) AS "t213" ON "t211"."qm_key" = "t213"."qm_k"
  ) AS "t214"
  JOIN (
    SELECT "t215"."gkey" AS "qd_k", "t215"."df" AS "qd"
    FROM "__let6" AS "t215"
  ) AS "t216" ON "t214"."qd_key" = "t216"."qd_k"
  UNION ALL
  SELECT "t221"."trade" AS "trade", "t221"."notional" * ((CAST(1.0 AS NUMBER(2,1)) + "t221"."k" * (CAST(CAST(DATEDIFF(DAY, "t221"."ds", "t221"."de") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE))) * "t223"."qe") - "t221"."notional" * "t221"."qs" AS "pv"
  FROM (
    SELECT "t218"."trade" AS "trade", "t218"."notional" AS "notional", "t218"."ds" AS "ds", "t218"."de" AS "de", "t218"."k" AS "k", "t220"."qs" AS "qs", "t218"."dcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t218"."de") AS "qe_key"
    FROM (
      SELECT "t217"."trade" AS "trade", "t217"."notional" AS "notional", "t217"."ds" AS "ds", "t217"."de" AS "de", "t217"."k" AS "k", CASE WHEN "t217"."ccy" = 'EUR' THEN 1 ELSE 3 END AS "dcid", CASE WHEN "t217"."ccy" = 'EUR' THEN 1 ELSE 3 END * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t217"."ds") AS "qs_key"
      FROM "DEPOSITS" AS "t217"
    ) AS "t218"
    JOIN (
      SELECT "t219"."gkey" AS "qs_k", "t219"."df" AS "qs"
      FROM "__let6" AS "t219"
    ) AS "t220" ON "t218"."qs_key" = "t220"."qs_k"
  ) AS "t221"
  JOIN (
    SELECT "t222"."gkey" AS "qe_k", "t222"."df" AS "qe"
    FROM "__let6" AS "t222"
  ) AS "t223" ON "t221"."qe_key" = "t223"."qe_k"
) AS "t224"
GROUP BY "t224"."trade"
ORDER BY "t224"."trade" NULLS LAST