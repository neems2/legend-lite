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
  CROSS JOIN LATERAL FLATTEN(INPUT => ARRAY_GENERATE_RANGE("t51"."dd", "t51"."to")) AS "t53"), "__let5" AS (SELECT "t74"."curve" AS "curve", "t74"."pillar" AS "pillar", "t74"."z" AS "z", "t76"."cid" AS "cid", "t76"."interp" AS "interp", "t76"."extrap" AS "extrap", (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t74"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) AS "t", "t74"."z" * (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t74"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) AS "y", LAG((CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t74"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE))) OVER (PARTITION BY "t76"."cid" ORDER BY (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t74"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) NULLS LAST) AS "t0", LAG("t74"."z") OVER (PARTITION BY "t76"."cid" ORDER BY (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t74"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) NULLS LAST) AS "z0", LAG("t74"."z" * (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t74"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE))) OVER (PARTITION BY "t76"."cid" ORDER BY (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t74"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) NULLS LAST) AS "y0", LAG("t74"."pillar") OVER (PARTITION BY "t76"."cid" ORDER BY (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t74"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) NULLS LAST) AS "p0", LEAD((CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t74"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE))) OVER (PARTITION BY "t76"."cid" ORDER BY (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t74"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) NULLS LAST) AS "tn", ROW_NUMBER() OVER (PARTITION BY "t76"."cid" ORDER BY (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t74"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) NULLS LAST) AS "r"
  FROM (
    SELECT "t72"."curve" AS "curve", "t72"."pillar" AS "pillar", "t72"."kd" AS "kd", "t72"."z" AS "z"
    FROM "KNOTS" AS "t72"
    UNION ALL
    SELECT "t73"."curve" AS "curve", "t73"."pillar" AS "pillar", DATE '2026-12-21' AS "kd", "t73"."z" AS "z"
    FROM "KNOTS" AS "t73"
    WHERE "t73"."pillar" = '1W'
  ) AS "t74"
  JOIN (
    SELECT "t75"."curve" AS "cc", "t75"."cid" AS "cid", "t75"."interp" AS "interp", "t75"."extrap" AS "extrap"
    FROM "CURVES" AS "t75"
  ) AS "t76" ON "t74"."curve" = "t76"."cc"), "__let6" AS (SELECT "t71"."gc" * 100000 + "t71"."gk" AS "gkey", "t79"."sg" AS "sg", exp(CAST(0.0 AS NUMBER(1,1)) - CASE WHEN "t79"."kind" = 'E' THEN "t79"."ya" + "t79"."sl" * ("t71"."t" - "t79"."a") WHEN "t79"."interp" = 'LINEAR_ZERO' THEN ("t79"."za" + ("t79"."zb" - "t79"."za") * CASE WHEN "t79"."b" - "t79"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t71"."t" - "t79"."a" AS DOUBLE) / CAST("t79"."b" - "t79"."a" AS DOUBLE)) END) * "t71"."t" ELSE "t79"."ya" + ("t79"."yb" - "t79"."ya") * CASE WHEN "t79"."b" - "t79"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t71"."t" - "t79"."a" AS DOUBLE) / CAST("t79"."b" - "t79"."a" AS DOUBLE)) END END) AS "df", CASE WHEN "t79"."kind" = 'E' THEN CASE WHEN "t79"."extrap" = 'FLAT_ZERO' THEN CAST(0.0 AS NUMBER(1,1)) WHEN "t79"."interp" = 'LINEAR_ZERO' THEN CAST(0.0 AS NUMBER(1,1)) - ("t71"."t" - "t79"."a") * CASE WHEN "t79"."a" - "t79"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t79"."a" AS DOUBLE) / CAST("t79"."a" - "t79"."ta" AS DOUBLE)) END ELSE CAST(0.0 AS NUMBER(1,1)) - ("t71"."t" - "t79"."a") * CASE WHEN "t79"."a" - "t79"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t79"."ta" AS DOUBLE) / CAST("t79"."a" - "t79"."ta" AS DOUBLE)) END END WHEN "t79"."interp" = 'LINEAR_ZERO' THEN (CAST(1.0 AS NUMBER(2,1)) - CASE WHEN "t79"."b" - "t79"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t71"."t" - "t79"."a" AS DOUBLE) / CAST("t79"."b" - "t79"."a" AS DOUBLE)) END) * "t71"."t" ELSE "t79"."a" * (CAST(1.0 AS NUMBER(2,1)) - CASE WHEN "t79"."b" - "t79"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t71"."t" - "t79"."a" AS DOUBLE) / CAST("t79"."b" - "t79"."a" AS DOUBLE)) END) END AS "sa", CASE WHEN "t79"."kind" = 'E' THEN CASE WHEN "t79"."extrap" = 'FLAT_ZERO' THEN "t71"."t" WHEN "t79"."interp" = 'LINEAR_ZERO' THEN "t79"."a" + ("t71"."t" - "t79"."a") * (CAST(1.0 AS NUMBER(2,1)) + CASE WHEN "t79"."a" - "t79"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t79"."a" AS DOUBLE) / CAST("t79"."a" - "t79"."ta" AS DOUBLE)) END) ELSE "t79"."a" + ("t71"."t" - "t79"."a") * CASE WHEN "t79"."a" - "t79"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t79"."a" AS DOUBLE) / CAST("t79"."a" - "t79"."ta" AS DOUBLE)) END END WHEN "t79"."interp" = 'LINEAR_ZERO' THEN CASE WHEN "t79"."b" - "t79"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t71"."t" - "t79"."a" AS DOUBLE) / CAST("t79"."b" - "t79"."a" AS DOUBLE)) END * "t71"."t" ELSE "t79"."b" * CASE WHEN "t79"."b" - "t79"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t71"."t" - "t79"."a" AS DOUBLE) / CAST("t79"."b" - "t79"."a" AS DOUBLE)) END END AS "sb"
  FROM (
    SELECT "t68"."cid" AS "gc", CAST("t70".VALUE AS BIGINT) AS "gk", (CAST(CAST(CAST("t70".VALUE AS BIGINT) AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) AS "t"
    FROM "CURVES" AS "t68"
    CROSS JOIN LATERAL FLATTEN(INPUT => ARRAY_GENERATE_RANGE(0, 8600)) AS "t70"
  ) AS "t71"
  JOIN (
    SELECT "t77"."cid" AS "sc", "t77"."cid" * 100 + "t77"."r" AS "sg", "t77"."interp" AS "interp", "t77"."extrap" AS "extrap", 'I' AS "kind", "t77"."t0" AS "a", "t77"."t" AS "b", "t77"."z0" AS "za", "t77"."z" AS "zb", "t77"."y0" AS "ya", "t77"."y" AS "yb", CAST(0.0 AS NUMBER(1,1)) AS "sl", CAST(0.0 AS NUMBER(1,1)) AS "ta"
    FROM "__let5" AS "t77"
    WHERE "t77"."t0" IS NOT NULL
    UNION ALL
    SELECT "t78"."cid" AS "sc", "t78"."cid" * 100 + "t78"."r" + 1 AS "sg", "t78"."interp" AS "interp", "t78"."extrap" AS "extrap", 'E' AS "kind", "t78"."t" AS "a", CAST(1000000.0 AS NUMBER(8,1)) AS "b", "t78"."z" AS "za", "t78"."z" AS "zb", "t78"."y" AS "ya", "t78"."y" AS "yb", CASE WHEN "t78"."extrap" = 'FLAT_ZERO' THEN "t78"."z" WHEN "t78"."interp" = 'LINEAR_ZERO' THEN "t78"."z" + "t78"."t" * CASE WHEN "t78"."t" - "t78"."t0" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t78"."z" - "t78"."z0" AS DOUBLE) / CAST("t78"."t" - "t78"."t0" AS DOUBLE)) END WHEN "t78"."t" - "t78"."t0" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t78"."y" - "t78"."y0" AS DOUBLE) / CAST("t78"."t" - "t78"."t0" AS DOUBLE)) END AS "sl", "t78"."t0" AS "ta"
    FROM "__let5" AS "t78"
    WHERE "t78"."tn" IS NULL
  ) AS "t79" ON "t71"."gc" = "t79"."sc" AND "t71"."t" >= "t79"."a" AND "t71"."t" <= "t79"."b" AND ("t71"."t" > "t79"."a" OR "t79"."a" = CAST(0.0 AS NUMBER(1,1)))), "__let7" AS (SELECT "t67"."rule" * 100000 + "t67"."k" AS "pkey", "t81"."pd" AS "pd", "t81"."pd_sg" AS "psg", "t81"."pd_a" AS "pa", "t81"."pd_b" AS "pb"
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
    SELECT "t80"."gkey" AS "pd_k", "t80"."df" AS "pd", "t80"."sg" AS "pd_sg", "t80"."sa" AS "pd_a", "t80"."sb" AS "pd_b"
    FROM "__let6" AS "t80"
  ) AS "t81" ON "t67"."pd_key" = "t81"."pd_k"), "__let8" AS (SELECT "t86"."idx" AS "ix", "t90"."pcid" * 10 + "t88"."ici" AS "xi", "t86"."tenor" AS "tenor", "t88"."ici" AS "ici", CASE WHEN "t86"."ibdc" = 'F' THEN 0 WHEN "t86"."ibdc" = 'P' THEN 1 ELSE 2 END AS "ibi", "t86"."ieom" AS "ieom", "t90"."pcid" AS "pcid"
  FROM "INDICES" AS "t86"
  JOIN (
    SELECT "t87"."cal" AS "ixc", "t87"."ci" AS "ici"
    FROM "CALS" AS "t87"
  ) AS "t88" ON "t86"."icl" = "t88"."ixc"
  JOIN (
    SELECT "t89"."curve" AS "ixp", "t89"."cid" AS "pcid"
    FROM "CURVES" AS "t89"
  ) AS "t90" ON "t86"."pcurve" = "t90"."ixp"), "__let9" AS (SELECT "t123"."xi" * 100000 + "t123"."k" AS "fkey", CASE WHEN (CAST(CAST(DATEDIFF(DAY, "t123"."v", "t123"."mat") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CASE WHEN "t125"."qm" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t123"."qv" AS DOUBLE) / CAST("t125"."qm" AS DOUBLE)) END - CAST(1.0 AS NUMBER(2,1)) AS DOUBLE) / CAST((CAST(CAST(DATEDIFF(DAY, "t123"."v", "t123"."mat") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE)) END AS "fwd", CASE WHEN (CAST(CAST(DATEDIFF(DAY, "t123"."v", "t123"."mat") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CASE WHEN "t125"."qm" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t123"."qv" AS DOUBLE) / CAST("t125"."qm" AS DOUBLE)) END AS DOUBLE) / CAST((CAST(CAST(DATEDIFF(DAY, "t123"."v", "t123"."mat") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE)) END AS "rr", "t123"."qv_sg" AS "vg", "t123"."qv_a" AS "va", "t123"."qv_b" AS "vb", "t125"."qm_sg" AS "mg", "t125"."qm_a" AS "ma", "t125"."qm_b" AS "mb"
  FROM (
    SELECT 1 AS "__d", "t120"."xi" AS "xi", "t120"."k" AS "k", "t120"."v" AS "v", "t120"."mat" AS "mat", "t122"."qv" AS "qv", "t122"."qv_sg" AS "qv_sg", "t122"."qv_a" AS "qv_a", "t122"."qv_b" AS "qv_b", "t120"."pcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t120"."mat") AS "qm_key"
    FROM (
      SELECT "t114"."xi" AS "xi", "t114"."pcid" AS "pcid", "t114"."k" AS "k", "t114"."v" AS "v", CASE WHEN "t114"."ieom" = 1 AND "t114"."j_beom" = 1 THEN "t119"."m_eomb" ELSE "t119"."m_a" END AS "mat", "t114"."pcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t114"."v") AS "qv_key"
      FROM (
        SELECT "t108"."xi" AS "xi", "t108"."ieom" AS "ieom", "t108"."pcid" AS "pcid", "t108"."k" AS "k", "t108"."v" AS "v", "t113"."j_beom" AS "j_beom", ("t108"."ici" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t108"."v3")) * 10 + "t108"."ibi" AS "m_key"
        FROM (
          SELECT 1 AS "__d", "t102"."xi" AS "xi", "t102"."ici" AS "ici", "t102"."ibi" AS "ibi", "t102"."ieom" AS "ieom", "t102"."pcid" AS "pcid", "t107"."k" AS "k", "t107"."v" AS "v", CAST(CAST(DATEADD(MONTH, "t102"."tenor", "t107"."v") AS TIMESTAMP_NTZ) AS DATE) AS "v3", ("t102"."ici" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t107"."v")) * 10 + 0 AS "j_key"
          FROM (
            SELECT "t101"."xi" AS "xi", "t101"."tenor" AS "tenor", "t101"."ici" AS "ici", "t101"."ibi" AS "ibi", "t101"."ieom" AS "ieom", "t101"."pcid" AS "pcid"
            FROM "__let8" AS "t101"
            WHERE "t101"."tenor" > 0
          ) AS "t102"
          JOIN (
            SELECT "t106"."ci" AS "aci", "t106"."k" AS "k", "t106"."a" AS "v"
            FROM (
              SELECT "t103"."ci" AS "ci", 0 AS "bi", "t103"."k" AS "k", "t103"."fol" AS "a"
              FROM "__let2" AS "t103"
              UNION ALL
              SELECT "t104"."ci" AS "ci", 1 AS "bi", "t104"."k" AS "k", "t104"."pre" AS "a"
              FROM "__let2" AS "t104"
              UNION ALL
              SELECT "t105"."ci" AS "ci", 2 AS "bi", "t105"."k" AS "k", "t105"."mf" AS "a"
              FROM "__let2" AS "t105"
            ) AS "t106"
            WHERE "t106"."bi" = 0
          ) AS "t107" ON "t102"."ici" = "t107"."aci"
        ) UNPIVOT INCLUDE NULLS ("__o" FOR "__c" IN ("__d")) AS "t108"
        JOIN (
          SELECT "t112"."ckey" AS "j_k", "t112"."beom" AS "j_beom"
          FROM (
            SELECT "t109"."akey" * 10 + 0 AS "ckey", "t109"."beom" AS "beom"
            FROM "__let2" AS "t109"
            UNION ALL
            SELECT "t110"."akey" * 10 + 1 AS "ckey", "t110"."beom" AS "beom"
            FROM "__let2" AS "t110"
            UNION ALL
            SELECT "t111"."akey" * 10 + 2 AS "ckey", "t111"."beom" AS "beom"
            FROM "__let2" AS "t111"
          ) AS "t112"
        ) AS "t113" ON "t108"."j_key" = "t113"."j_k"
      ) AS "t114"
      JOIN (
        SELECT "t118"."ckey" AS "m_k", "t118"."a" AS "m_a", "t118"."eomb" AS "m_eomb"
        FROM (
          SELECT "t115"."akey" * 10 + 0 AS "ckey", "t115"."fol" AS "a", "t115"."eomb" AS "eomb"
          FROM "__let2" AS "t115"
          UNION ALL
          SELECT "t116"."akey" * 10 + 1 AS "ckey", "t116"."pre" AS "a", "t116"."eomb" AS "eomb"
          FROM "__let2" AS "t116"
          UNION ALL
          SELECT "t117"."akey" * 10 + 2 AS "ckey", "t117"."mf" AS "a", "t117"."eomb" AS "eomb"
          FROM "__let2" AS "t117"
        ) AS "t118"
      ) AS "t119" ON "t114"."m_key" = "t119"."m_k"
    ) AS "t120"
    JOIN (
      SELECT "t121"."gkey" AS "qv_k", "t121"."df" AS "qv", "t121"."sg" AS "qv_sg", "t121"."sa" AS "qv_a", "t121"."sb" AS "qv_b"
      FROM "__let6" AS "t121"
    ) AS "t122" ON "t120"."qv_key" = "t122"."qv_k"
  ) UNPIVOT INCLUDE NULLS ("__o" FOR "__c" IN ("__d")) AS "t123"
  JOIN (
    SELECT "t124"."gkey" AS "qm_k", "t124"."df" AS "qm", "t124"."sg" AS "qm_sg", "t124"."sa" AS "qm_a", "t124"."sb" AS "qm_b"
    FROM "__let6" AS "t124"
  ) AS "t125" ON "t123"."qm_key" = "t125"."qm_k"), "__let10" AS (SELECT "t100"."trade" AS "trade", "t127"."fkey" AS "fk0", "t100"."psg" AS "psg", "t100"."pa" AS "pa", "t100"."pb" AS "pb", "t100"."nq" * ("t127"."fwd" + "t100"."rate") AS "pv", "t100"."nq" * "t127"."rr" AS "kk"
  FROM (
    SELECT 1 AS "__d", "__j5"."trade" AS "trade", "__j5"."rate" AS "rate", "__j5"."xi" AS "xi", "__j5"."s_d" AS "s_d", "t99"."psg" AS "psg", "t99"."pa" AS "pa", "t99"."pb" AS "pb", "__j5"."nd" * CASE WHEN "__j5"."dc" = 'ACT_360' THEN (CAST(CAST(DATEDIFF(DAY, "__j5"."s", "__j5"."e") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) WHEN "__j5"."dc" = 'ACT_365F' THEN (CAST(CAST(DATEDIFF(DAY, "__j5"."s", "__j5"."e") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) WHEN "__j5"."dc" = '30_360' THEN (CAST(CAST(360 * (DATE_PART(YEAR, "__j5"."e") - DATE_PART(YEAR, "__j5"."s")) + 30 * (DATE_PART(MONTH, "__j5"."e") - DATE_PART(MONTH, "__j5"."s")) + (CASE WHEN DATE_PART(DAY, "__j5"."e") = 31 AND CASE WHEN DATE_PART(DAY, "__j5"."s") = 31 THEN 30 ELSE DATE_PART(DAY, "__j5"."s") END = 30 THEN 30 ELSE DATE_PART(DAY, "__j5"."e") END - CASE WHEN DATE_PART(DAY, "__j5"."s") = 31 THEN 30 ELSE DATE_PART(DAY, "__j5"."s") END) AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) WHEN "__j5"."dc" = '30E_360' THEN (CAST(CAST(360 * (DATE_PART(YEAR, "__j5"."e") - DATE_PART(YEAR, "__j5"."s")) + 30 * (DATE_PART(MONTH, "__j5"."e") - DATE_PART(MONTH, "__j5"."s")) + (CASE WHEN DATE_PART(DAY, "__j5"."e") = 31 THEN 30 ELSE DATE_PART(DAY, "__j5"."e") END - CASE WHEN DATE_PART(DAY, "__j5"."s") = 31 THEN 30 ELSE DATE_PART(DAY, "__j5"."s") END) AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) ELSE CAST(DATE_PART(YEAR, "__j5"."e") - DATE_PART(YEAR, "__j5"."s") - 1 AS DOUBLE) + CASE WHEN CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "__j5"."s"), 1, 1), date_from_parts(DATE_PART(YEAR, "__j5"."s") + 1, 1, 1)) AS DOUBLE) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CAST(DATEDIFF(DAY, "__j5"."s", date_from_parts(DATE_PART(YEAR, "__j5"."s") + 1, 1, 1)) AS DOUBLE) AS DOUBLE) / CAST(CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "__j5"."s"), 1, 1), date_from_parts(DATE_PART(YEAR, "__j5"."s") + 1, 1, 1)) AS DOUBLE) AS DOUBLE)) END + CASE WHEN CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "__j5"."e"), 1, 1), date_from_parts(DATE_PART(YEAR, "__j5"."e") + 1, 1, 1)) AS DOUBLE) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "__j5"."e"), 1, 1), "__j5"."e") AS DOUBLE) AS DOUBLE) / CAST(CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "__j5"."e"), 1, 1), date_from_parts(DATE_PART(YEAR, "__j5"."e") + 1, 1, 1)) AS DOUBLE) AS DOUBLE)) END END * "t99"."pd" AS "nq"
    FROM (
      SELECT 1 AS "__d", "t94"."rule" * 100000 + "t96"."e_d" AS "__k", "t94"."trade" AS "trade", "t94"."rate" AS "rate", "t94"."xi" AS "xi", "t98"."s_d" AS "s_d", "t94"."nd" AS "nd", "t94"."dc" AS "dc", "t98"."s" AS "s", "t96"."e" AS "e"
      FROM (
        SELECT "t85"."trade" AS "trade", "t85"."nd" AS "nd", "t85"."rate" AS "rate", "t85"."dc" AS "dc", "t85"."rule" AS "rule", "t91"."xi" AS "xi", CASE WHEN CAST("t93".VALUE AS BIGINT) = 0 THEN "t85"."ek" ELSE "t85"."mk" - CAST("t93".VALUE AS BIGINT) * "t85"."ms" END AS "ek1", CASE WHEN CAST("t93".VALUE AS BIGINT) = "t85"."np" - 1 THEN "t85"."sk" ELSE "t85"."mk" - (CAST("t93".VALUE AS BIGINT) + 1) * "t85"."ms" END AS "sk1"
        FROM (
          SELECT "t84"."trade" AS "trade", "t84"."nd" AS "nd", "t84"."rate" AS "rate", "t84"."dc" AS "dc", "t84"."idx" AS "idx", "t84"."rule" AS "rule", "t84"."ms" AS "ms", "t84"."mk" AS "mk", "t84"."ek" AS "ek", "t84"."sk" AS "sk", "t84"."np" AS "np"
          FROM "__let3" AS "t84"
          WHERE "t84"."kind" = 'IBOR'
        ) AS "t85"
        JOIN "__let8" AS "t91" ON "t85"."idx" = "t91"."ix"
        CROSS JOIN LATERAL FLATTEN(INPUT => ARRAY_GENERATE_RANGE(0, "t85"."np")) AS "t93"
      ) AS "t94"
      JOIN (
        SELECT "t95"."mkey" AS "e_k", "t95"."ma" AS "e", "t95"."mk" AS "e_d"
        FROM "__let4" AS "t95"
      ) AS "t96" ON "t96"."e_k" = "t94"."ek1"
      JOIN (
        SELECT "t97"."mkey" AS "s_k", "t97"."ma" AS "s", "t97"."mk" AS "s_d"
        FROM "__let4" AS "t97"
      ) AS "t98" ON "t98"."s_k" = "t94"."sk1"
    ) UNPIVOT INCLUDE NULLS ("__o" FOR "__c" IN ("__d")) AS "__j5"
    JOIN "__let7" AS "t99" ON "t99"."pkey" = "__j5"."__k"
  ) UNPIVOT INCLUDE NULLS ("__o" FOR "__c" IN ("__d")) AS "t100"
  JOIN (
    SELECT "t126"."fkey" AS "fkey", "t126"."fwd" AS "fwd", "t126"."rr" AS "rr"
    FROM "__let9" AS "t126"
  ) AS "t127" ON "t127"."fkey" = "t100"."xi" * 100000 + "t100"."s_d"), "__let11" AS (SELECT "t151"."trade" AS "trade", "t151"."s" AS "s", "t151"."e" AS "e", "t151"."nq" AS "nq", "t151"."rate" AS "rate", "t151"."psg" AS "psg", "t151"."pa" AS "pa", "t151"."pb" AS "pb", "t151"."lookback" AS "lookback", "t151"."lockout" AS "lockout", "t156"."oe_bk" + 1 - "t156"."oe_biz" - "t151"."os_bk" AS "n", "t151"."pcid" AS "pcid", "t151"."os_bk" AS "os", "t151"."xi" * 10 + "t151"."lookback" AS "nx0", ("t151"."xi" * 10 + "t151"."lookback") * 10000 + ("t151"."os_bk" - "t151"."ici" * 100000) AS "night", (CAST(CAST(DATEDIFF(DAY, "t151"."s", "t151"."e") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS "tau"
  FROM (
    SELECT "t145"."trade" AS "trade", "t145"."rate" AS "rate", "t145"."lookback" AS "lookback", "t145"."lockout" AS "lockout", "t145"."xi" AS "xi", "t145"."ici" AS "ici", "t145"."pcid" AS "pcid", "t145"."e" AS "e", "t145"."s" AS "s", "t145"."psg" AS "psg", "t145"."pa" AS "pa", "t145"."pb" AS "pb", "t145"."nq" AS "nq", "t150"."os_bk" AS "os_bk", ("t145"."ici" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t145"."e")) * 10 + 0 AS "oe_key"
    FROM (
      SELECT "__j6"."trade" AS "trade", "__j6"."rate" AS "rate", "__j6"."lookback" AS "lookback", "__j6"."lockout" AS "lockout", "__j6"."xi" AS "xi", "__j6"."ici" AS "ici", "__j6"."pcid" AS "pcid", "__j6"."e" AS "e", "__j6"."s" AS "s", "t144"."psg" AS "psg", "t144"."pa" AS "pa", "t144"."pb" AS "pb", "__j6"."nd" * CASE WHEN "__j6"."dc" = 'ACT_360' THEN (CAST(CAST(DATEDIFF(DAY, "__j6"."s", "__j6"."e") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) WHEN "__j6"."dc" = 'ACT_365F' THEN (CAST(CAST(DATEDIFF(DAY, "__j6"."s", "__j6"."e") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) WHEN "__j6"."dc" = '30_360' THEN (CAST(CAST(360 * (DATE_PART(YEAR, "__j6"."e") - DATE_PART(YEAR, "__j6"."s")) + 30 * (DATE_PART(MONTH, "__j6"."e") - DATE_PART(MONTH, "__j6"."s")) + (CASE WHEN DATE_PART(DAY, "__j6"."e") = 31 AND CASE WHEN DATE_PART(DAY, "__j6"."s") = 31 THEN 30 ELSE DATE_PART(DAY, "__j6"."s") END = 30 THEN 30 ELSE DATE_PART(DAY, "__j6"."e") END - CASE WHEN DATE_PART(DAY, "__j6"."s") = 31 THEN 30 ELSE DATE_PART(DAY, "__j6"."s") END) AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) WHEN "__j6"."dc" = '30E_360' THEN (CAST(CAST(360 * (DATE_PART(YEAR, "__j6"."e") - DATE_PART(YEAR, "__j6"."s")) + 30 * (DATE_PART(MONTH, "__j6"."e") - DATE_PART(MONTH, "__j6"."s")) + (CASE WHEN DATE_PART(DAY, "__j6"."e") = 31 THEN 30 ELSE DATE_PART(DAY, "__j6"."e") END - CASE WHEN DATE_PART(DAY, "__j6"."s") = 31 THEN 30 ELSE DATE_PART(DAY, "__j6"."s") END) AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) ELSE CAST(DATE_PART(YEAR, "__j6"."e") - DATE_PART(YEAR, "__j6"."s") - 1 AS DOUBLE) + CASE WHEN CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "__j6"."s"), 1, 1), date_from_parts(DATE_PART(YEAR, "__j6"."s") + 1, 1, 1)) AS DOUBLE) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CAST(DATEDIFF(DAY, "__j6"."s", date_from_parts(DATE_PART(YEAR, "__j6"."s") + 1, 1, 1)) AS DOUBLE) AS DOUBLE) / CAST(CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "__j6"."s"), 1, 1), date_from_parts(DATE_PART(YEAR, "__j6"."s") + 1, 1, 1)) AS DOUBLE) AS DOUBLE)) END + CASE WHEN CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "__j6"."e"), 1, 1), date_from_parts(DATE_PART(YEAR, "__j6"."e") + 1, 1, 1)) AS DOUBLE) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "__j6"."e"), 1, 1), "__j6"."e") AS DOUBLE) AS DOUBLE) / CAST(CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "__j6"."e"), 1, 1), date_from_parts(DATE_PART(YEAR, "__j6"."e") + 1, 1, 1)) AS DOUBLE) AS DOUBLE)) END END * "t144"."pd" AS "nq", ("__j6"."ici" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "__j6"."s")) * 10 + 0 AS "os_key"
      FROM (
        SELECT 1 AS "__d", "t139"."rule" * 100000 + "t141"."e_d" AS "__k", "t139"."trade" AS "trade", "t139"."rate" AS "rate", "t139"."lookback" AS "lookback", "t139"."lockout" AS "lockout", "t139"."xi" AS "xi", "t139"."ici" AS "ici", "t139"."pcid" AS "pcid", "t141"."e" AS "e", "t143"."s" AS "s", "t139"."nd" AS "nd", "t139"."dc" AS "dc"
        FROM (
          SELECT "t135"."trade" AS "trade", "t135"."nd" AS "nd", "t135"."rate" AS "rate", "t135"."dc" AS "dc", "t135"."lookback" AS "lookback", "t135"."lockout" AS "lockout", "t135"."rule" AS "rule", "t136"."xi" AS "xi", "t136"."ici" AS "ici", "t136"."pcid" AS "pcid", CASE WHEN CAST("t138".VALUE AS BIGINT) = 0 THEN "t135"."ek" ELSE "t135"."mk" - CAST("t138".VALUE AS BIGINT) * "t135"."ms" END AS "ek1", CASE WHEN CAST("t138".VALUE AS BIGINT) = "t135"."np" - 1 THEN "t135"."sk" ELSE "t135"."mk" - (CAST("t138".VALUE AS BIGINT) + 1) * "t135"."ms" END AS "sk1"
          FROM (
            SELECT "t134"."trade" AS "trade", "t134"."nd" AS "nd", "t134"."rate" AS "rate", "t134"."dc" AS "dc", "t134"."idx" AS "idx", "t134"."lookback" AS "lookback", "t134"."lockout" AS "lockout", "t134"."rule" AS "rule", "t134"."ms" AS "ms", "t134"."mk" AS "mk", "t134"."ek" AS "ek", "t134"."sk" AS "sk", "t134"."np" AS "np"
            FROM "__let3" AS "t134"
            WHERE "t134"."kind" = 'OIS'
          ) AS "t135"
          JOIN "__let8" AS "t136" ON "t135"."idx" = "t136"."ix"
          CROSS JOIN LATERAL FLATTEN(INPUT => ARRAY_GENERATE_RANGE(0, "t135"."np")) AS "t138"
        ) AS "t139"
        JOIN (
          SELECT "t140"."mkey" AS "e_k", "t140"."ma" AS "e", "t140"."mk" AS "e_d"
          FROM "__let4" AS "t140"
        ) AS "t141" ON "t141"."e_k" = "t139"."ek1"
        JOIN (
          SELECT "t142"."mkey" AS "s_k", "t142"."ma" AS "s"
          FROM "__let4" AS "t142"
        ) AS "t143" ON "t143"."s_k" = "t139"."sk1"
      ) UNPIVOT INCLUDE NULLS ("__o" FOR "__c" IN ("__d")) AS "__j6"
      JOIN "__let7" AS "t144" ON "t144"."pkey" = "__j6"."__k"
    ) AS "t145"
    JOIN (
      SELECT "t149"."ckey" AS "os_k", "t149"."bk" AS "os_bk"
      FROM (
        SELECT "t146"."akey" * 10 + 0 AS "ckey", "t146"."bk" AS "bk"
        FROM "__let2" AS "t146"
        UNION ALL
        SELECT "t147"."akey" * 10 + 1 AS "ckey", "t147"."bk" AS "bk"
        FROM "__let2" AS "t147"
        UNION ALL
        SELECT "t148"."akey" * 10 + 2 AS "ckey", "t148"."bk" AS "bk"
        FROM "__let2" AS "t148"
      ) AS "t149"
    ) AS "t150" ON "t145"."os_key" = "t150"."os_k"
  ) AS "t151"
  JOIN (
    SELECT "t155"."ckey" AS "oe_k", "t155"."bk" AS "oe_bk", "t155"."biz" AS "oe_biz"
    FROM (
      SELECT "t152"."akey" * 10 + 0 AS "ckey", "t152"."bk" AS "bk", "t152"."biz" AS "biz"
      FROM "__let2" AS "t152"
      UNION ALL
      SELECT "t153"."akey" * 10 + 1 AS "ckey", "t153"."bk" AS "bk", "t153"."biz" AS "biz"
      FROM "__let2" AS "t153"
      UNION ALL
      SELECT "t154"."akey" * 10 + 2 AS "ckey", "t154"."bk" AS "bk", "t154"."biz" AS "biz"
      FROM "__let2" AS "t154"
    ) AS "t155"
  ) AS "t156" ON "t151"."oe_key" = "t156"."oe_k"), "__let12" AS (SELECT "t194"."nx" * 10000 + ("t194"."bk" - "t194"."ici" * 100000) AS "nkey", "t194"."nx" AS "nx", "t194"."dv" AS "dv", "t194"."dn" AS "dn", "t194"."f" AS "f", "t194"."g" AS "g", "t194"."total" AS "total", "t194"."rr" AS "rr", CASE WHEN CAST(1.0 AS NUMBER(2,1)) + "t194"."f" * "t194"."al" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t194"."rr" * "t194"."al" AS DOUBLE) / CAST(CAST(1.0 AS NUMBER(2,1)) + "t194"."f" * "t194"."al" AS DOUBLE)) END AS "u", "t194"."pfd_sg" AS "vg", "t194"."pfd_a" AS "va", "t194"."pfd_b" AS "vb", "t194"."pfn_sg" AS "mg", "t194"."pfn_a" AS "ma", "t194"."pfn_b" AS "mb"
  FROM (
    SELECT 1 AS "__d", "t191"."ici" AS "ici", "t191"."bk" AS "bk", "t191"."dv" AS "dv", "t191"."dn" AS "dn", "t191"."pfd_sg" AS "pfd_sg", "t191"."pfd_a" AS "pfd_a", "t191"."pfd_b" AS "pfd_b", "t193"."pfn_sg" AS "pfn_sg", "t193"."pfn_a" AS "pfn_a", "t193"."pfn_b" AS "pfn_b", (CAST(CAST(DATEDIFF(DAY, "t191"."dv", "t191"."dn") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS "al", CASE WHEN (CAST(CAST(DATEDIFF(DAY, "t191"."fd", "t191"."fn") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CASE WHEN "t193"."pfn" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t191"."pfd" AS DOUBLE) / CAST("t193"."pfn" AS DOUBLE)) END - CAST(1.0 AS NUMBER(2,1)) AS DOUBLE) / CAST((CAST(CAST(DATEDIFF(DAY, "t191"."fd", "t191"."fn") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE)) END AS "f", CASE WHEN CAST(CAST(1.0 AS NUMBER(2,1)) + CASE WHEN (CAST(CAST(DATEDIFF(DAY, "t191"."fd", "t191"."fn") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CASE WHEN "t193"."pfn" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t191"."pfd" AS DOUBLE) / CAST("t193"."pfn" AS DOUBLE)) END - CAST(1.0 AS NUMBER(2,1)) AS DOUBLE) / CAST((CAST(CAST(DATEDIFF(DAY, "t191"."fd", "t191"."fn") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE)) END * (CAST(CAST(DATEDIFF(DAY, "t191"."dv", "t191"."dn") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE) <= 0 THEN CAST(CHR(31) || ('LG#2') || CHR(31) AS DOUBLE) ELSE ln(CAST(1.0 AS NUMBER(2,1)) + CASE WHEN (CAST(CAST(DATEDIFF(DAY, "t191"."fd", "t191"."fn") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CASE WHEN "t193"."pfn" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t191"."pfd" AS DOUBLE) / CAST("t193"."pfn" AS DOUBLE)) END - CAST(1.0 AS NUMBER(2,1)) AS DOUBLE) / CAST((CAST(CAST(DATEDIFF(DAY, "t191"."fd", "t191"."fn") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE)) END * (CAST(CAST(DATEDIFF(DAY, "t191"."dv", "t191"."dn") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE))) END AS "g", CASE WHEN (CAST(CAST(DATEDIFF(DAY, "t191"."fd", "t191"."fn") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CASE WHEN "t193"."pfn" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t191"."pfd" AS DOUBLE) / CAST("t193"."pfn" AS DOUBLE)) END AS DOUBLE) / CAST((CAST(CAST(DATEDIFF(DAY, "t191"."fd", "t191"."fn") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE)) END AS "rr", "t191"."xi" * 10 + "t191"."lookback" AS "nx", SUM(CASE WHEN CAST(CAST(1.0 AS NUMBER(2,1)) + CASE WHEN (CAST(CAST(DATEDIFF(DAY, "t191"."fd", "t191"."fn") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CASE WHEN "t193"."pfn" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t191"."pfd" AS DOUBLE) / CAST("t193"."pfn" AS DOUBLE)) END - CAST(1.0 AS NUMBER(2,1)) AS DOUBLE) / CAST((CAST(CAST(DATEDIFF(DAY, "t191"."fd", "t191"."fn") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE)) END * (CAST(CAST(DATEDIFF(DAY, "t191"."dv", "t191"."dn") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE) <= 0 THEN CAST(CHR(31) || ('LG#2') || CHR(31) AS DOUBLE) ELSE ln(CAST(1.0 AS NUMBER(2,1)) + CASE WHEN (CAST(CAST(DATEDIFF(DAY, "t191"."fd", "t191"."fn") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CASE WHEN "t193"."pfn" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t191"."pfd" AS DOUBLE) / CAST("t193"."pfn" AS DOUBLE)) END - CAST(1.0 AS NUMBER(2,1)) AS DOUBLE) / CAST((CAST(CAST(DATEDIFF(DAY, "t191"."fd", "t191"."fn") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE)) END * (CAST(CAST(DATEDIFF(DAY, "t191"."dv", "t191"."dn") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE))) END) OVER (PARTITION BY "t191"."xi" * 10 + "t191"."lookback" ORDER BY "t191"."bk" NULLS LAST) AS "total"
    FROM (
      SELECT "t188"."lookback" AS "lookback", "t188"."xi" AS "xi", "t188"."ici" AS "ici", "t188"."bk" AS "bk", "t188"."dv" AS "dv", "t188"."dn" AS "dn", "t188"."fd" AS "fd", "t188"."fn" AS "fn", "t190"."pfd" AS "pfd", "t190"."pfd_sg" AS "pfd_sg", "t190"."pfd_a" AS "pfd_a", "t190"."pfd_b" AS "pfd_b", "t188"."pcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t188"."fn") AS "pfn_key"
      FROM (
        SELECT 1 AS "__d", "__j7"."lookback" AS "lookback", "__j7"."xi" AS "xi", "__j7"."ici" AS "ici", "__j7"."pcid" AS "pcid", "__j7"."bk" AS "bk", "__j7"."dv" AS "dv", "__j7"."dn" AS "dn", "t185"."fd" AS "fd", "t187"."fn" AS "fn", "__j7"."pcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t185"."fd") AS "pfd_key"
        FROM (
          SELECT 1 AS "__d", "t181"."bk" - "t175"."lookback" AS "__k", "t175"."lookback" AS "lookback", "t176"."xi" AS "xi", "t176"."ici" AS "ici", "t176"."pcid" AS "pcid", "t181"."bk" AS "bk", "t181"."dv" AS "dv", "t183"."dn" AS "dn"
          FROM (
            SELECT DISTINCT "t174"."idx" AS "idx", "t174"."lookback" AS "lookback"
            FROM "__let3" AS "t174"
            WHERE "t174"."kind" = 'OIS'
          ) AS "t175"
          JOIN "__let8" AS "t176" ON "t175"."idx" = "t176"."ix"
          JOIN (
            SELECT "t180"."ci" AS "aci", "t180"."bk" AS "bk", "t180"."a" AS "dv"
            FROM (
              SELECT "t177"."ci" AS "ci", 0 AS "bi", "t177"."fol" AS "a", "t177"."bk" AS "bk", "t177"."biz" AS "biz"
              FROM "__let2" AS "t177"
              UNION ALL
              SELECT "t178"."ci" AS "ci", 1 AS "bi", "t178"."pre" AS "a", "t178"."bk" AS "bk", "t178"."biz" AS "biz"
              FROM "__let2" AS "t178"
              UNION ALL
              SELECT "t179"."ci" AS "ci", 2 AS "bi", "t179"."mf" AS "a", "t179"."bk" AS "bk", "t179"."biz" AS "biz"
              FROM "__let2" AS "t179"
            ) AS "t180"
            WHERE "t180"."bi" = 0 AND "t180"."biz" = 1
          ) AS "t181" ON "t176"."ici" = "t181"."aci"
          JOIN (
            SELECT "t182"."bkey" AS "dn_n", "t182"."bt" AS "dn"
            FROM "__let1" AS "t182"
          ) AS "t183" ON "t183"."dn_n" = "t181"."bk" + 1
        ) UNPIVOT INCLUDE NULLS ("__o" FOR "__c" IN ("__d")) AS "__j7"
        JOIN (
          SELECT "t184"."bkey" AS "fd_n", "t184"."bt" AS "fd"
          FROM "__let1" AS "t184"
        ) AS "t185" ON "t185"."fd_n" = "__j7"."__k"
        JOIN (
          SELECT "t186"."bkey" AS "fn_n", "t186"."bt" AS "fn"
          FROM "__let1" AS "t186"
        ) AS "t187" ON "t187"."fn_n" = "__j7"."bk" - "__j7"."lookback" + 1
      ) UNPIVOT INCLUDE NULLS ("__o" FOR "__c" IN ("__d")) AS "t188"
      JOIN (
        SELECT "t189"."gkey" AS "pfd_k", "t189"."df" AS "pfd", "t189"."sg" AS "pfd_sg", "t189"."sa" AS "pfd_a", "t189"."sb" AS "pfd_b"
        FROM "__let6" AS "t189"
      ) AS "t190" ON "t188"."pfd_key" = "t190"."pfd_k"
    ) AS "t191"
    JOIN (
      SELECT "t192"."gkey" AS "pfn_k", "t192"."df" AS "pfn", "t192"."sg" AS "pfn_sg", "t192"."sa" AS "pfn_a", "t192"."sb" AS "pfn_b"
      FROM "__let6" AS "t192"
    ) AS "t193" ON "t191"."pfn_key" = "t193"."pfn_k"
  ) UNPIVOT INCLUDE NULLS ("__o" FOR "__c" IN ("__d")) AS "t194"), "__let13" AS (SELECT "t195"."nkey" AS "nkey", "t195"."dv" AS "dv", "t195"."dn" AS "dn", "t195"."f" AS "f", "t195"."g" AS "g", "t195"."total" AS "total", "t195"."rr" AS "rr", "t195"."u" AS "u"
  FROM "__let12" AS "t195"), "__let14" AS (SELECT "t173"."trade" AS "lt", "t173"."s" AS "ls", "t199"."z_k" AS "zk", "t199"."z_f" AS "f", "t199"."z_r" AS "r", (CAST(CAST(DATEDIFF(DAY, "t197"."d_dv", CASE WHEN "t173"."i" = "t173"."n" - 1 THEN "t173"."e" ELSE "t197"."d_dn" END) AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS "al"
  FROM (
    SELECT "t170"."trade" AS "trade", "t170"."s" AS "s", "t170"."e" AS "e", "t170"."lockout" AS "lockout", "t170"."n" AS "n", "t170"."night" AS "night", CAST("t172".VALUE AS BIGINT) AS "i"
    FROM (
      SELECT "t169"."trade" AS "trade", "t169"."s" AS "s", "t169"."e" AS "e", "t169"."lockout" AS "lockout", "t169"."n" AS "n", "t169"."night" AS "night"
      FROM "__let11" AS "t169"
      WHERE "t169"."lockout" > 0
    ) AS "t170"
    CROSS JOIN LATERAL FLATTEN(INPUT => ARRAY_GENERATE_RANGE(CAST(floor(CAST("t170"."n" - "t170"."lockout" AS DOUBLE)) AS BIGINT), CAST(floor(CAST("t170"."n" AS DOUBLE)) AS BIGINT))) AS "t172"
  ) AS "t173"
  JOIN (
    SELECT "t196"."nkey" AS "d_k", "t196"."dv" AS "d_dv", "t196"."dn" AS "d_dn"
    FROM "__let13" AS "t196"
  ) AS "t197" ON "t197"."d_k" = "t173"."night" + "t173"."i"
  JOIN (
    SELECT "t198"."nkey" AS "z_k", "t198"."f" AS "z_f", "t198"."rr" AS "z_r"
    FROM "__let13" AS "t198"
  ) AS "t199" ON "t199"."z_k" = "t173"."night" + ("t173"."n" - 1 - "t173"."lockout")), "__let15" AS (SELECT "t200"."lt" AS "lt", "t200"."ls" AS "ls", SUM(CASE WHEN CAST(CAST(1.0 AS NUMBER(2,1)) + "t200"."f" * "t200"."al" AS DOUBLE) <= 0 THEN CAST(CHR(31) || ('LG#2') || CHR(31) AS DOUBLE) ELSE ln(CAST(1.0 AS NUMBER(2,1)) + "t200"."f" * "t200"."al") END) AS "lg"
  FROM "__let14" AS "t200"
  GROUP BY "t200"."lt", "t200"."ls"), "__let16" AS (SELECT "t166"."trade" AS "trade", "t166"."s" AS "s", "t166"."nq" AS "nq", "t166"."rate" AS "rate", "t166"."psg" AS "psg", "t166"."pa" AS "pa", "t166"."pb" AS "pb", "t166"."tau" AS "tau", "t166"."p0_sg" AS "p0_sg", "t166"."p0_a" AS "p0_a", "t166"."p0_b" AS "p0_b", "t168"."pt_sg" AS "pt_sg", "t168"."pt_a" AS "pt_a", "t168"."pt_b" AS "pt_b", CASE WHEN "t168"."pt" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t166"."p0" AS DOUBLE) / CAST("t168"."pt" AS DOUBLE)) END * exp(CASE WHEN "t201"."lg" IS NULL THEN CAST(0.0 AS NUMBER(1,1)) ELSE "t201"."lg" END) AS "cc", CASE WHEN "t166"."tau" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t166"."nq" * (CASE WHEN "t168"."pt" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t166"."p0" AS DOUBLE) / CAST("t168"."pt" AS DOUBLE)) END * exp(CASE WHEN "t201"."lg" IS NULL THEN CAST(0.0 AS NUMBER(1,1)) ELSE "t201"."lg" END)) AS DOUBLE) / CAST("t166"."tau" AS DOUBLE)) END AS "mm"
  FROM (
    SELECT "t163"."trade" AS "trade", "t163"."s" AS "s", "t163"."nq" AS "nq", "t163"."rate" AS "rate", "t163"."psg" AS "psg", "t163"."pa" AS "pa", "t163"."pb" AS "pb", "t163"."tau" AS "tau", "t165"."p0" AS "p0", "t165"."p0_sg" AS "p0_sg", "t165"."p0_a" AS "p0_a", "t165"."p0_b" AS "p0_b", "t163"."pcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t163"."vt") AS "pt_key"
    FROM (
      SELECT 1 AS "__d", "t158"."trade" AS "trade", "t158"."s" AS "s", "t158"."nq" AS "nq", "t158"."rate" AS "rate", "t158"."psg" AS "psg", "t158"."pa" AS "pa", "t158"."pb" AS "pb", "t158"."pcid" AS "pcid", "t158"."tau" AS "tau", "t162"."vt" AS "vt", "t158"."pcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t160"."v0") AS "p0_key"
      FROM (
        SELECT "t157"."trade" AS "trade", "t157"."s" AS "s", "t157"."nq" AS "nq", "t157"."rate" AS "rate", "t157"."psg" AS "psg", "t157"."pa" AS "pa", "t157"."pb" AS "pb", "t157"."lockout" AS "lockout", "t157"."n" AS "n", "t157"."pcid" AS "pcid", "t157"."os" AS "os", "t157"."tau" AS "tau"
        FROM "__let11" AS "t157"
        WHERE "t157"."lookback" = 0
      ) AS "t158"
      JOIN (
        SELECT "t159"."bkey" AS "v0_n", "t159"."bt" AS "v0"
        FROM "__let1" AS "t159"
      ) AS "t160" ON "t160"."v0_n" = "t158"."os"
      JOIN (
        SELECT "t161"."bkey" AS "vt_n", "t161"."bt" AS "vt"
        FROM "__let1" AS "t161"
      ) AS "t162" ON "t162"."vt_n" = "t158"."os" + ("t158"."n" - "t158"."lockout")
    ) UNPIVOT INCLUDE NULLS ("__o" FOR "__c" IN ("__d")) AS "t163"
    JOIN (
      SELECT "t164"."gkey" AS "p0_k", "t164"."df" AS "p0", "t164"."sg" AS "p0_sg", "t164"."sa" AS "p0_a", "t164"."sb" AS "p0_b"
      FROM "__let6" AS "t164"
    ) AS "t165" ON "t163"."p0_key" = "t165"."p0_k"
  ) AS "t166"
  JOIN (
    SELECT "t167"."gkey" AS "pt_k", "t167"."df" AS "pt", "t167"."sg" AS "pt_sg", "t167"."sa" AS "pt_a", "t167"."sb" AS "pt_b"
    FROM "__let6" AS "t167"
  ) AS "t168" ON "t166"."pt_key" = "t168"."pt_k"
  LEFT OUTER JOIN "__let15" AS "t201" ON "t166"."trade" = "t201"."lt" AND "t166"."s" = "t201"."ls"), "__let17" AS (SELECT "t210"."trade" AS "trade", "t210"."s" AS "s", "t210"."e" AS "e", "t210"."nq" AS "nq", "t210"."rate" AS "rate", "t210"."psg" AS "psg", "t210"."pa" AS "pa", "t210"."pb" AS "pb", "t210"."lockout" AS "lockout", "t210"."n" AS "n", "t210"."nx0" AS "nx0", "t210"."night" AS "night", "t210"."tau" AS "tau", "t210"."a_k" AS "a_k", "t210"."a_dv" AS "a_dv", "t210"."a_dn" AS "a_dn", "t210"."a_f" AS "a_f", "t210"."a_r" AS "a_r", "t210"."a_u" AS "a_u", "t210"."z_k" AS "z_k", "t210"."z_dv" AS "z_dv", "t210"."z_dn" AS "z_dn", "t210"."z_f" AS "z_f", "t210"."z_r" AS "z_r", "t210"."z_u" AS "z_u", exp("t210"."g" + CASE WHEN "t210"."lg" IS NULL THEN CAST(0.0 AS NUMBER(1,1)) ELSE "t210"."lg" END) AS "cc", CASE WHEN "t210"."tau" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t210"."nq" * exp("t210"."g" + CASE WHEN "t210"."lg" IS NULL THEN CAST(0.0 AS NUMBER(1,1)) ELSE "t210"."lg" END) AS DOUBLE) / CAST("t210"."tau" AS DOUBLE)) END AS "mm"
  FROM (
    SELECT 1 AS "__d", "t204"."trade" AS "trade", "t204"."s" AS "s", "t204"."e" AS "e", "t204"."nq" AS "nq", "t204"."rate" AS "rate", "t204"."psg" AS "psg", "t204"."pa" AS "pa", "t204"."pb" AS "pb", "t204"."lockout" AS "lockout", "t204"."n" AS "n", "t204"."nx0" AS "nx0", "t204"."night" AS "night", "t204"."tau" AS "tau", "t206"."a_k" AS "a_k", "t206"."a_dv" AS "a_dv", "t206"."a_dn" AS "a_dn", "t206"."a_f" AS "a_f", "t206"."a_r" AS "a_r", "t206"."a_u" AS "a_u", "t208"."z_k" AS "z_k", "t208"."z_dv" AS "z_dv", "t208"."z_dn" AS "z_dn", "t208"."z_f" AS "z_f", "t208"."z_r" AS "z_r", "t208"."z_u" AS "z_u", "t209"."lg" AS "lg", CASE WHEN "t204"."n" = 1 THEN CASE WHEN CAST(CAST(1.0 AS NUMBER(2,1)) + "t206"."a_f" * "t204"."tau" AS DOUBLE) <= 0 THEN CAST(CHR(31) || ('LG#2') || CHR(31) AS DOUBLE) ELSE ln(CAST(1.0 AS NUMBER(2,1)) + "t206"."a_f" * "t204"."tau") END ELSE "t208"."z_t" - "t206"."a_t" + "t206"."a_g" + CASE WHEN ("t204"."s" IS DISTINCT FROM "t206"."a_dv") THEN CASE WHEN CAST(CAST(1.0 AS NUMBER(2,1)) + "t206"."a_f" * (CAST(CAST(DATEDIFF(DAY, "t204"."s", "t206"."a_dn") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE) <= 0 THEN CAST(CHR(31) || ('LG#2') || CHR(31) AS DOUBLE) ELSE ln(CAST(1.0 AS NUMBER(2,1)) + "t206"."a_f" * (CAST(CAST(DATEDIFF(DAY, "t204"."s", "t206"."a_dn") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE))) END - "t206"."a_g" ELSE CAST(0.0 AS NUMBER(1,1)) END + CASE WHEN "t204"."lockout" = 0 AND ("t204"."e" IS DISTINCT FROM "t208"."z_dn") THEN CASE WHEN CAST(CAST(1.0 AS NUMBER(2,1)) + "t208"."z_f" * (CAST(CAST(DATEDIFF(DAY, "t208"."z_dv", "t204"."e") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE) <= 0 THEN CAST(CHR(31) || ('LG#2') || CHR(31) AS DOUBLE) ELSE ln(CAST(1.0 AS NUMBER(2,1)) + "t208"."z_f" * (CAST(CAST(DATEDIFF(DAY, "t208"."z_dv", "t204"."e") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE))) END - "t208"."z_g" ELSE CAST(0.0 AS NUMBER(1,1)) END END AS "g"
    FROM (
      SELECT "t203"."trade" AS "trade", "t203"."s" AS "s", "t203"."e" AS "e", "t203"."nq" AS "nq", "t203"."rate" AS "rate", "t203"."psg" AS "psg", "t203"."pa" AS "pa", "t203"."pb" AS "pb", "t203"."lockout" AS "lockout", "t203"."n" AS "n", "t203"."nx0" AS "nx0", "t203"."night" AS "night", "t203"."tau" AS "tau"
      FROM "__let11" AS "t203"
      WHERE "t203"."lookback" > 0
    ) AS "t204"
    JOIN (
      SELECT "t205"."nkey" AS "a_k", "t205"."dv" AS "a_dv", "t205"."dn" AS "a_dn", "t205"."f" AS "a_f", "t205"."g" AS "a_g", "t205"."total" AS "a_t", "t205"."rr" AS "a_r", "t205"."u" AS "a_u"
      FROM "__let13" AS "t205"
    ) AS "t206" ON "t206"."a_k" = "t204"."night"
    JOIN (
      SELECT "t207"."nkey" AS "z_k", "t207"."dv" AS "z_dv", "t207"."dn" AS "z_dn", "t207"."f" AS "z_f", "t207"."g" AS "z_g", "t207"."total" AS "z_t", "t207"."rr" AS "z_r", "t207"."u" AS "z_u"
      FROM "__let13" AS "t207"
    ) AS "t208" ON "t208"."z_k" = "t204"."night" + ("t204"."n" - 1 - "t204"."lockout")
    LEFT OUTER JOIN "__let15" AS "t209" ON "t204"."trade" = "t209"."lt" AND "t204"."s" = "t209"."ls"
  ) UNPIVOT INCLUDE NULLS ("__o" FOR "__c" IN ("__d")) AS "t210"), "__let18" AS (SELECT "t219"."nk" AS "nk", "t219"."nx" AS "nx", "t219"."u" AS "u", "t219"."sg" AS "sg", SUM("t219"."da") AS "da", SUM("t219"."db") AS "db"
  FROM (
    SELECT "t217"."nkey" AS "nk", "t217"."nx" AS "nx", "t217"."u" AS "u", "t217"."vg" AS "sg", CAST(0.0 AS NUMBER(1,1)) - "t217"."va" AS "da", CAST(0.0 AS NUMBER(1,1)) - "t217"."vb" AS "db"
    FROM "__let12" AS "t217"
    UNION ALL
    SELECT "t218"."nkey" AS "nk", "t218"."nx" AS "nx", "t218"."u" AS "u", "t218"."mg" AS "sg", "t218"."ma" AS "da", "t218"."mb" AS "db"
    FROM "__let12" AS "t218"
  ) AS "t219"
  GROUP BY "t219"."nk", "t219"."nx", "t219"."u", "t219"."sg"), "__let19" AS (SELECT "t224"."nk" * 400 + "t224"."sg" AS "tkey", "t224"."u" * "t224"."da" AS "ua", "t224"."u" * "t224"."db" AS "ub", SUM("t224"."u" * "t224"."da") OVER (PARTITION BY "t224"."nx", "t224"."sg" ORDER BY "t224"."nk" NULLS LAST) AS "ta", SUM("t224"."u" * "t224"."db") OVER (PARTITION BY "t224"."nx", "t224"."sg" ORDER BY "t224"."nk" NULLS LAST) AS "tb"
  FROM "__let18" AS "t224"), "__let20" AS (SELECT "t260"."trade" AS "trade", "t260"."qv_sg" AS "qv_sg", "t260"."qv_a" AS "qv_a", "t260"."qv_b" AS "qv_b", "t260"."qm_sg" AS "qm_sg", "t260"."qm_a" AS "qm_a", "t260"."qm_b" AS "qm_b", "t260"."qd_sg" AS "qd_sg", "t260"."qd_a" AS "qd_a", "t260"."qd_b" AS "qd_b", CASE WHEN CAST(1.0 AS NUMBER(2,1)) + "t260"."ff" * "t260"."tt" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t260"."notional" * CAST("t260"."dir" AS DOUBLE) * ("t260"."ff" - "t260"."k") * "t260"."tt" AS DOUBLE) / CAST(CAST(1.0 AS NUMBER(2,1)) + "t260"."ff" * "t260"."tt" AS DOUBLE)) END * "t260"."qd" AS "pv", "t260"."notional" * CAST("t260"."dir" AS DOUBLE) * "t260"."qd" * (CAST(1.0 AS NUMBER(2,1)) + "t260"."k" * "t260"."tt") * CASE WHEN "t260"."qv" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t260"."qm" AS DOUBLE) / CAST("t260"."qv" AS DOUBLE)) END AS "kk"
  FROM (
    SELECT "t257"."trade" AS "trade", "t257"."k" AS "k", "t257"."notional" AS "notional", "t257"."dir" AS "dir", "t257"."qv" AS "qv", "t257"."qv_sg" AS "qv_sg", "t257"."qv_a" AS "qv_a", "t257"."qv_b" AS "qv_b", "t257"."qm" AS "qm", "t257"."qm_sg" AS "qm_sg", "t257"."qm_a" AS "qm_a", "t257"."qm_b" AS "qm_b", "t259"."qd" AS "qd", "t259"."qd_sg" AS "qd_sg", "t259"."qd_a" AS "qd_a", "t259"."qd_b" AS "qd_b", (CAST(CAST(DATEDIFF(DAY, "t257"."fv", "t257"."m_a") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS "tt", CASE WHEN (CAST(CAST(DATEDIFF(DAY, "t257"."fv", "t257"."m_a") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CASE WHEN "t257"."qm" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t257"."qv" AS DOUBLE) / CAST("t257"."qm" AS DOUBLE)) END - CAST(1.0 AS NUMBER(2,1)) AS DOUBLE) / CAST((CAST(CAST(DATEDIFF(DAY, "t257"."fv", "t257"."m_a") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE)) END AS "ff"
    FROM (
      SELECT "t254"."trade" AS "trade", "t254"."fv" AS "fv", "t254"."k" AS "k", "t254"."notional" AS "notional", "t254"."dir" AS "dir", "t254"."m_a" AS "m_a", "t254"."qv" AS "qv", "t254"."qv_sg" AS "qv_sg", "t254"."qv_a" AS "qv_a", "t254"."qv_b" AS "qv_b", "t256"."qm" AS "qm", "t256"."qm_sg" AS "qm_sg", "t256"."qm_a" AS "qm_a", "t256"."qm_b" AS "qm_b", "t254"."dcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t254"."fv") AS "qd_key"
      FROM (
        SELECT 1 AS "__d", "t251"."trade" AS "trade", "t251"."fv" AS "fv", "t251"."k" AS "k", "t251"."notional" AS "notional", "t251"."dir" AS "dir", "t251"."dcid" AS "dcid", "t251"."m_a" AS "m_a", "t253"."qv" AS "qv", "t253"."qv_sg" AS "qv_sg", "t253"."qv_a" AS "qv_a", "t253"."qv_b" AS "qv_b", "t251"."pcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t251"."m_a") AS "qm_key"
        FROM (
          SELECT "t245"."trade" AS "trade", "t245"."fv" AS "fv", "t245"."k" AS "k", "t245"."notional" AS "notional", "t245"."dir" AS "dir", "t245"."pcid" AS "pcid", "t245"."dcid" AS "dcid", "t250"."m_a" AS "m_a", "t245"."pcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t245"."fv") AS "qv_key"
          FROM (
            SELECT 1 AS "__d", "t243"."trade" AS "trade", "t243"."fv" AS "fv", "t243"."k" AS "k", "t243"."notional" AS "notional", "t243"."dir" AS "dir", "t244"."pcid" AS "pcid", 1 AS "dcid", ("t244"."ici" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t243"."fm")) * 10 + "t244"."ibi" AS "m_key"
            FROM "FRAS" AS "t243"
            JOIN "__let8" AS "t244" ON "t243"."fidx" = "t244"."ix"
          ) UNPIVOT INCLUDE NULLS ("__o" FOR "__c" IN ("__d")) AS "t245"
          JOIN (
            SELECT "t249"."ckey" AS "m_k", "t249"."a" AS "m_a"
            FROM (
              SELECT "t246"."akey" * 10 + 0 AS "ckey", "t246"."fol" AS "a"
              FROM "__let2" AS "t246"
              UNION ALL
              SELECT "t247"."akey" * 10 + 1 AS "ckey", "t247"."pre" AS "a"
              FROM "__let2" AS "t247"
              UNION ALL
              SELECT "t248"."akey" * 10 + 2 AS "ckey", "t248"."mf" AS "a"
              FROM "__let2" AS "t248"
            ) AS "t249"
          ) AS "t250" ON "t245"."m_key" = "t250"."m_k"
        ) AS "t251"
        JOIN (
          SELECT "t252"."gkey" AS "qv_k", "t252"."df" AS "qv", "t252"."sg" AS "qv_sg", "t252"."sa" AS "qv_a", "t252"."sb" AS "qv_b"
          FROM "__let6" AS "t252"
        ) AS "t253" ON "t251"."qv_key" = "t253"."qv_k"
      ) UNPIVOT INCLUDE NULLS ("__o" FOR "__c" IN ("__d")) AS "t254"
      JOIN (
        SELECT "t255"."gkey" AS "qm_k", "t255"."df" AS "qm", "t255"."sg" AS "qm_sg", "t255"."sa" AS "qm_a", "t255"."sb" AS "qm_b"
        FROM "__let6" AS "t255"
      ) AS "t256" ON "t254"."qm_key" = "t256"."qm_k"
    ) AS "t257"
    JOIN (
      SELECT "t258"."gkey" AS "qd_k", "t258"."df" AS "qd", "t258"."sg" AS "qd_sg", "t258"."sa" AS "qd_a", "t258"."sb" AS "qd_b"
      FROM "__let6" AS "t258"
    ) AS "t259" ON "t257"."qd_key" = "t259"."qd_k"
  ) AS "t260"), "__let21" AS (SELECT "t268"."trade" AS "trade", "t268"."qs_sg" AS "qs_sg", "t268"."qs_a" AS "qs_a", "t268"."qs_b" AS "qs_b", "t270"."qe_sg" AS "qe_sg", "t270"."qe_a" AS "qe_a", "t270"."qe_b" AS "qe_b", "t268"."notional" * (CAST(1.0 AS NUMBER(2,1)) + "t268"."k" * (CAST(CAST(DATEDIFF(DAY, "t268"."ds", "t268"."de") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE))) * "t270"."qe" AS "ae", "t268"."notional" * "t268"."qs" AS "bs"
  FROM (
    SELECT "t265"."trade" AS "trade", "t265"."notional" AS "notional", "t265"."ds" AS "ds", "t265"."de" AS "de", "t265"."k" AS "k", "t267"."qs" AS "qs", "t267"."qs_sg" AS "qs_sg", "t267"."qs_a" AS "qs_a", "t267"."qs_b" AS "qs_b", "t265"."dcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t265"."de") AS "qe_key"
    FROM (
      SELECT "t264"."trade" AS "trade", "t264"."notional" AS "notional", "t264"."ds" AS "ds", "t264"."de" AS "de", "t264"."k" AS "k", CASE WHEN "t264"."ccy" = 'EUR' THEN 1 ELSE 3 END AS "dcid", CASE WHEN "t264"."ccy" = 'EUR' THEN 1 ELSE 3 END * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t264"."ds") AS "qs_key"
      FROM "DEPOSITS" AS "t264"
    ) AS "t265"
    JOIN (
      SELECT "t266"."gkey" AS "qs_k", "t266"."df" AS "qs", "t266"."sg" AS "qs_sg", "t266"."sa" AS "qs_a", "t266"."sb" AS "qs_b"
      FROM "__let6" AS "t266"
    ) AS "t267" ON "t265"."qs_key" = "t267"."qs_k"
  ) AS "t268"
  JOIN (
    SELECT "t269"."gkey" AS "qe_k", "t269"."df" AS "qe", "t269"."sg" AS "qe_sg", "t269"."sa" AS "qe_a", "t269"."sb" AS "qe_b"
    FROM "__let6" AS "t269"
  ) AS "t270" ON "t268"."qe_key" = "t270"."qe_k"), "__let22" AS (SELECT "t279"."curve" AS "nc", "t279"."pillar" AS "np", ROW_NUMBER() OVER (ORDER BY "t279"."curve" NULLS LAST, "t279"."pillar" NULLS LAST) AS "kn"
  FROM "KNOTS" AS "t279"), "__let23" AS (SELECT "t274"."trade" AS "trade", "t274"."a" AS "a", "t274"."b" AS "b", "t284"."ka" AS "ka", "t284"."kb" AS "kb"
  FROM (
    SELECT "t273"."trade" AS "trade", "t273"."sg" AS "sg", SUM("t273"."a") AS "a", SUM("t273"."b") AS "b"
    FROM (
      SELECT "t83"."trade" AS "trade", "t83"."psg" AS "sg", (CAST(0.0 AS NUMBER(1,1)) - "t83"."nq" * "t83"."rate") * "t83"."pa" AS "a", (CAST(0.0 AS NUMBER(1,1)) - "t83"."nq" * "t83"."rate") * "t83"."pb" AS "b"
      FROM (
        SELECT 1 AS "__d", "__j12"."trade" AS "trade", "__j12"."rate" AS "rate", "t82"."psg" AS "psg", "t82"."pa" AS "pa", "t82"."pb" AS "pb", "__j12"."nd" * CASE WHEN "__j12"."dc" = 'ACT_360' THEN (CAST(CAST(DATEDIFF(DAY, "__j12"."s", "__j12"."e") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) WHEN "__j12"."dc" = 'ACT_365F' THEN (CAST(CAST(DATEDIFF(DAY, "__j12"."s", "__j12"."e") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) WHEN "__j12"."dc" = '30_360' THEN (CAST(CAST(360 * (DATE_PART(YEAR, "__j12"."e") - DATE_PART(YEAR, "__j12"."s")) + 30 * (DATE_PART(MONTH, "__j12"."e") - DATE_PART(MONTH, "__j12"."s")) + (CASE WHEN DATE_PART(DAY, "__j12"."e") = 31 AND CASE WHEN DATE_PART(DAY, "__j12"."s") = 31 THEN 30 ELSE DATE_PART(DAY, "__j12"."s") END = 30 THEN 30 ELSE DATE_PART(DAY, "__j12"."e") END - CASE WHEN DATE_PART(DAY, "__j12"."s") = 31 THEN 30 ELSE DATE_PART(DAY, "__j12"."s") END) AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) WHEN "__j12"."dc" = '30E_360' THEN (CAST(CAST(360 * (DATE_PART(YEAR, "__j12"."e") - DATE_PART(YEAR, "__j12"."s")) + 30 * (DATE_PART(MONTH, "__j12"."e") - DATE_PART(MONTH, "__j12"."s")) + (CASE WHEN DATE_PART(DAY, "__j12"."e") = 31 THEN 30 ELSE DATE_PART(DAY, "__j12"."e") END - CASE WHEN DATE_PART(DAY, "__j12"."s") = 31 THEN 30 ELSE DATE_PART(DAY, "__j12"."s") END) AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) ELSE CAST(DATE_PART(YEAR, "__j12"."e") - DATE_PART(YEAR, "__j12"."s") - 1 AS DOUBLE) + CASE WHEN CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "__j12"."s"), 1, 1), date_from_parts(DATE_PART(YEAR, "__j12"."s") + 1, 1, 1)) AS DOUBLE) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CAST(DATEDIFF(DAY, "__j12"."s", date_from_parts(DATE_PART(YEAR, "__j12"."s") + 1, 1, 1)) AS DOUBLE) AS DOUBLE) / CAST(CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "__j12"."s"), 1, 1), date_from_parts(DATE_PART(YEAR, "__j12"."s") + 1, 1, 1)) AS DOUBLE) AS DOUBLE)) END + CASE WHEN CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "__j12"."e"), 1, 1), date_from_parts(DATE_PART(YEAR, "__j12"."e") + 1, 1, 1)) AS DOUBLE) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "__j12"."e"), 1, 1), "__j12"."e") AS DOUBLE) AS DOUBLE) / CAST(CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "__j12"."e"), 1, 1), date_from_parts(DATE_PART(YEAR, "__j12"."e") + 1, 1, 1)) AS DOUBLE) AS DOUBLE)) END END * "t82"."pd" AS "nq"
        FROM (
          SELECT 1 AS "__d", "t46"."rule" * 100000 + "t55"."e_d" AS "__k", "t46"."trade" AS "trade", "t46"."rate" AS "rate", "t46"."nd" AS "nd", "t46"."dc" AS "dc", "t57"."s" AS "s", "t55"."e" AS "e"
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
        ) UNPIVOT INCLUDE NULLS ("__o" FOR "__c" IN ("__d")) AS "__j12"
        JOIN "__let7" AS "t82" ON "t82"."pkey" = "__j12"."__k"
      ) UNPIVOT INCLUDE NULLS ("__o" FOR "__c" IN ("__d")) AS "t83"
      UNION ALL
      SELECT "t128"."trade" AS "trade", "t128"."psg" AS "sg", (CAST(0.0 AS NUMBER(1,1)) - "t128"."pv") * "t128"."pa" AS "a", (CAST(0.0 AS NUMBER(1,1)) - "t128"."pv") * "t128"."pb" AS "b"
      FROM "__let10" AS "t128"
      UNION ALL
      SELECT "t129"."trade" AS "trade", "t133"."sg" AS "sg", "t129"."kk" * "t133"."da" AS "a", "t129"."kk" * "t133"."db" AS "b"
      FROM "__let10" AS "t129"
      JOIN (
        SELECT "t132"."fk" AS "fk", "t132"."sg" AS "sg", SUM("t132"."da") AS "da", SUM("t132"."db") AS "db"
        FROM (
          SELECT "t130"."fkey" AS "fk", "t130"."vg" AS "sg", CAST(0.0 AS NUMBER(1,1)) - "t130"."va" AS "da", CAST(0.0 AS NUMBER(1,1)) - "t130"."vb" AS "db"
          FROM "__let9" AS "t130"
          UNION ALL
          SELECT "t131"."fkey" AS "fk", "t131"."mg" AS "sg", "t131"."ma" AS "da", "t131"."mb" AS "db"
          FROM "__let9" AS "t131"
        ) AS "t132"
        GROUP BY "t132"."fk", "t132"."sg"
      ) AS "t133" ON "t129"."fk0" = "t133"."fk"
      UNION ALL
      SELECT "t212"."trade" AS "trade", "t212"."psg" AS "sg", (CAST(0.0 AS NUMBER(1,1)) - "t212"."pv") * "t212"."pa" AS "a", (CAST(0.0 AS NUMBER(1,1)) - "t212"."pv") * "t212"."pb" AS "b"
      FROM (
        SELECT "t202"."trade" AS "trade", "t202"."psg" AS "psg", "t202"."pa" AS "pa", "t202"."pb" AS "pb", "t202"."nq" * (CASE WHEN "t202"."tau" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t202"."cc" - CAST(1.0 AS NUMBER(2,1)) AS DOUBLE) / CAST("t202"."tau" AS DOUBLE)) END + "t202"."rate") AS "pv"
        FROM "__let16" AS "t202"
        UNION ALL
        SELECT "t211"."trade" AS "trade", "t211"."psg" AS "psg", "t211"."pa" AS "pa", "t211"."pb" AS "pb", "t211"."nq" * (CASE WHEN "t211"."tau" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t211"."cc" - CAST(1.0 AS NUMBER(2,1)) AS DOUBLE) / CAST("t211"."tau" AS DOUBLE)) END + "t211"."rate") AS "pv"
        FROM "__let17" AS "t211"
      ) AS "t212"
      UNION ALL
      SELECT "t213"."trade" AS "trade", "t213"."p0_sg" AS "sg", (CAST(0.0 AS NUMBER(1,1)) - "t213"."mm") * "t213"."p0_a" AS "a", (CAST(0.0 AS NUMBER(1,1)) - "t213"."mm") * "t213"."p0_b" AS "b"
      FROM "__let16" AS "t213"
      UNION ALL
      SELECT "t214"."trade" AS "trade", "t214"."pt_sg" AS "sg", "t214"."mm" * "t214"."pt_a" AS "a", "t214"."mm" * "t214"."pt_b" AS "b"
      FROM "__let16" AS "t214"
      UNION ALL
      SELECT "t223"."trade" AS "trade", "t223"."ssg" AS "sg", "t223"."mm" * ("t229"."ta2" - "t227"."ta1" + "t227"."ua1") AS "a", "t223"."mm" * ("t229"."tb2" - "t227"."tb1" + "t227"."ub1") AS "b"
      FROM (
        SELECT 1 AS "__d", "t216"."trade" AS "trade", "t216"."mm" AS "mm", "t222"."ssg" AS "ssg", CASE WHEN "t222"."lo" > "t216"."first0" THEN "t222"."lo" ELSE "t216"."first0" END * 400 + "t222"."ssg" AS "k1", CASE WHEN "t222"."hi" < "t216"."last0" THEN "t222"."hi" ELSE "t216"."last0" END * 400 + "t222"."ssg" AS "k2"
        FROM (
          SELECT "t215"."trade" AS "trade", "t215"."nx0" AS "nx0", "t215"."mm" AS "mm", "t215"."night" AS "first0", "t215"."night" + ("t215"."n" - 1 - "t215"."lockout") AS "last0"
          FROM "__let17" AS "t215"
        ) AS "t216"
        JOIN (
          SELECT "t220"."nx" AS "nx", "t220"."sg" AS "ssg", MIN("t220"."nk") AS "lo", MAX("t220"."nk") AS "hi"
          FROM "__let18" AS "t220"
          GROUP BY "t220"."nx", "t220"."sg"
        ) AS "t222" ON "t216"."nx0" = "t222"."nx" AND "t222"."lo" <= "t216"."last0" AND "t222"."hi" >= "t216"."first0"
      ) UNPIVOT INCLUDE NULLS ("__o" FOR "__c" IN ("__d")) AS "t223"
      JOIN (
        SELECT "t226"."tkey" AS "t1", "t226"."ua" AS "ua1", "t226"."ub" AS "ub1", "t226"."ta" AS "ta1", "t226"."tb" AS "tb1"
        FROM "__let19" AS "t226"
      ) AS "t227" ON "t223"."k1" = "t227"."t1"
      JOIN (
        SELECT "t228"."tkey" AS "t2", "t228"."ta" AS "ta2", "t228"."tb" AS "tb2"
        FROM "__let19" AS "t228"
      ) AS "t229" ON "t223"."k2" = "t229"."t2"
      UNION ALL
      SELECT "t231"."trade" AS "trade", "t232"."sg" AS "sg", "t231"."m" * "t232"."da" AS "a", "t231"."m" * "t232"."db" AS "b"
      FROM (
        SELECT "t230"."trade" AS "trade", "t230"."a_k" AS "a_k", "t230"."mm" * (CASE WHEN CAST(1.0 AS NUMBER(2,1)) + "t230"."a_f" * (CAST(CAST(DATEDIFF(DAY, "t230"."s", CASE WHEN "t230"."n" = 1 AND "t230"."lockout" = 0 THEN "t230"."e" ELSE "t230"."a_dn" END) AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t230"."a_r" * (CAST(CAST(DATEDIFF(DAY, "t230"."s", CASE WHEN "t230"."n" = 1 AND "t230"."lockout" = 0 THEN "t230"."e" ELSE "t230"."a_dn" END) AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE) / CAST(CAST(1.0 AS NUMBER(2,1)) + "t230"."a_f" * (CAST(CAST(DATEDIFF(DAY, "t230"."s", CASE WHEN "t230"."n" = 1 AND "t230"."lockout" = 0 THEN "t230"."e" ELSE "t230"."a_dn" END) AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE)) END - "t230"."a_u") AS "m"
        FROM "__let17" AS "t230"
        WHERE ("t230"."s" IS DISTINCT FROM "t230"."a_dv")
      ) AS "t231"
      JOIN "__let18" AS "t232" ON "t231"."a_k" = "t232"."nk"
      UNION ALL
      SELECT "t234"."trade" AS "trade", "t235"."sg" AS "sg", "t234"."m" * "t235"."da" AS "a", "t234"."m" * "t235"."db" AS "b"
      FROM (
        SELECT "t233"."trade" AS "trade", "t233"."z_k" AS "z_k", "t233"."mm" * (CASE WHEN CAST(1.0 AS NUMBER(2,1)) + "t233"."z_f" * (CAST(CAST(DATEDIFF(DAY, "t233"."z_dv", "t233"."e") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t233"."z_r" * (CAST(CAST(DATEDIFF(DAY, "t233"."z_dv", "t233"."e") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE) / CAST(CAST(1.0 AS NUMBER(2,1)) + "t233"."z_f" * (CAST(CAST(DATEDIFF(DAY, "t233"."z_dv", "t233"."e") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE)) END - "t233"."z_u") AS "m"
        FROM "__let17" AS "t233"
        WHERE "t233"."lockout" = 0 AND ("t233"."e" IS DISTINCT FROM "t233"."z_dn") AND ("t233"."n" > 1 OR "t233"."s" = "t233"."a_dv")
      ) AS "t234"
      JOIN "__let18" AS "t235" ON "t234"."z_k" = "t235"."nk"
      UNION ALL
      SELECT "t241"."trade" AS "trade", "t242"."sg" AS "sg", "t241"."m" * "t242"."da" AS "a", "t241"."m" * "t242"."db" AS "b"
      FROM (
        SELECT "t236"."zk" AS "zk", "t240"."trade" AS "trade", CASE WHEN CAST(1.0 AS NUMBER(2,1)) + "t236"."f" * "t236"."al" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t240"."mm" * "t236"."r" * "t236"."al" AS DOUBLE) / CAST(CAST(1.0 AS NUMBER(2,1)) + "t236"."f" * "t236"."al" AS DOUBLE)) END AS "m"
        FROM "__let14" AS "t236"
        JOIN (
          SELECT "t239"."trade" AS "trade", "t239"."s" AS "s", "t239"."mm" AS "mm"
          FROM (
            SELECT "t237"."trade" AS "trade", "t237"."s" AS "s", "t237"."mm" AS "mm"
            FROM "__let16" AS "t237"
            UNION ALL
            SELECT "t238"."trade" AS "trade", "t238"."s" AS "s", "t238"."mm" AS "mm"
            FROM "__let17" AS "t238"
          ) AS "t239"
        ) AS "t240" ON "t236"."lt" = "t240"."trade" AND "t236"."ls" = "t240"."s"
      ) AS "t241"
      JOIN "__let18" AS "t242" ON "t241"."zk" = "t242"."nk"
      UNION ALL
      SELECT "t261"."trade" AS "trade", "t261"."qv_sg" AS "sg", (CAST(0.0 AS NUMBER(1,1)) - "t261"."kk") * "t261"."qv_a" AS "a", (CAST(0.0 AS NUMBER(1,1)) - "t261"."kk") * "t261"."qv_b" AS "b"
      FROM "__let20" AS "t261"
      UNION ALL
      SELECT "t262"."trade" AS "trade", "t262"."qm_sg" AS "sg", "t262"."kk" * "t262"."qm_a" AS "a", "t262"."kk" * "t262"."qm_b" AS "b"
      FROM "__let20" AS "t262"
      UNION ALL
      SELECT "t263"."trade" AS "trade", "t263"."qd_sg" AS "sg", (CAST(0.0 AS NUMBER(1,1)) - "t263"."pv") * "t263"."qd_a" AS "a", (CAST(0.0 AS NUMBER(1,1)) - "t263"."pv") * "t263"."qd_b" AS "b"
      FROM "__let20" AS "t263"
      UNION ALL
      SELECT "t271"."trade" AS "trade", "t271"."qe_sg" AS "sg", (CAST(0.0 AS NUMBER(1,1)) - "t271"."ae") * "t271"."qe_a" AS "a", (CAST(0.0 AS NUMBER(1,1)) - "t271"."ae") * "t271"."qe_b" AS "b"
      FROM "__let21" AS "t271"
      UNION ALL
      SELECT "t272"."trade" AS "trade", "t272"."qs_sg" AS "sg", "t272"."bs" * "t272"."qs_a" AS "a", "t272"."bs" * "t272"."qs_b" AS "b"
      FROM "__let21" AS "t272"
    ) AS "t273"
    GROUP BY "t273"."trade", "t273"."sg"
  ) AS "t274"
  JOIN (
    SELECT "t278"."esg" AS "esg", "t281"."ka" AS "ka", "t283"."kb" AS "kb"
    FROM (
      SELECT "t277"."sg" AS "esg", "t277"."cv" AS "cv", "t277"."pa" AS "pa", "t277"."pb" AS "pb"
      FROM (
        SELECT "t275"."curve" AS "cv", "t275"."cid" * 100 + "t275"."r" AS "sg", "t275"."p0" AS "pa", "t275"."pillar" AS "pb"
        FROM "__let5" AS "t275"
        WHERE "t275"."t0" IS NOT NULL
        UNION ALL
        SELECT "t276"."curve" AS "cv", "t276"."cid" * 100 + "t276"."r" + 1 AS "sg", "t276"."p0" AS "pa", "t276"."pillar" AS "pb"
        FROM "__let5" AS "t276"
        WHERE "t276"."tn" IS NULL
      ) AS "t277"
    ) AS "t278"
    JOIN (
      SELECT "t280"."nc" AS "c1", "t280"."np" AS "p1", "t280"."kn" AS "ka"
      FROM "__let22" AS "t280"
    ) AS "t281" ON "t278"."cv" = "t281"."c1" AND "t278"."pa" = "t281"."p1"
    JOIN (
      SELECT "t282"."nc" AS "c2", "t282"."np" AS "p2", "t282"."kn" AS "kb"
      FROM "__let22" AS "t282"
    ) AS "t283" ON "t278"."cv" = "t283"."c2" AND "t278"."pb" = "t283"."p2"
  ) AS "t284" ON "t274"."sg" = "t284"."esg")
SELECT "_rows1"."trade" AS "trade", "_rows1"."cv" AS "cv", "_rows1"."pl" AS "pl", "_rows1"."delta" AS "delta"
FROM (
  SELECT "t288"."trade" AS "trade", "t290"."cv" AS "cv", "t290"."pl" AS "pl", "t288"."delta" AS "delta", "t288"."kn" AS "_ord0"
  FROM (
    SELECT "t287"."trade" AS "trade", "t287"."kn" AS "kn", SUM("t287"."d") AS "delta"
    FROM (
      SELECT "t285"."trade" AS "trade", "t285"."ka" AS "kn", "t285"."a" AS "d"
      FROM "__let23" AS "t285"
      UNION ALL
      SELECT "t286"."trade" AS "trade", "t286"."kb" AS "kn", "t286"."b" AS "d"
      FROM "__let23" AS "t286"
    ) AS "t287"
    WHERE ("t287"."d" IS DISTINCT FROM CAST(0.0 AS NUMBER(1,1)))
    GROUP BY "t287"."trade", "t287"."kn"
  ) AS "t288"
  JOIN (
    SELECT "t289"."kn" AS "k9", "t289"."nc" AS "cv", "t289"."np" AS "pl"
    FROM "__let22" AS "t289"
  ) AS "t290" ON "t288"."kn" = "t290"."k9"
  ORDER BY "t288"."trade" NULLS LAST, "t288"."kn" NULLS LAST
) AS "_rows1"
ORDER BY "_rows1"."trade" NULLS LAST, "_rows1"."_ord0" NULLS LAST