WITH "__let0" AS (SELECT "t14"."curve", "t14"."z", "t16"."interp", "t16"."extrap", (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t14"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) AS "t", "t14"."z" * (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t14"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) AS "y", LAG((CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t14"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE))) OVER (PARTITION BY "t14"."curve" ORDER BY (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t14"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) NULLS LAST) AS "t0", LAG("t14"."z") OVER (PARTITION BY "t14"."curve" ORDER BY (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t14"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) NULLS LAST) AS "z0", LAG("t14"."z" * (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t14"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE))) OVER (PARTITION BY "t14"."curve" ORDER BY (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t14"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) NULLS LAST) AS "y0", LEAD((CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t14"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE))) OVER (PARTITION BY "t14"."curve" ORDER BY (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t14"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) NULLS LAST) AS "tn"
  FROM (
    SELECT "t12"."curve" AS "curve", "t12"."kd" AS "kd", "t12"."z" AS "z"
    FROM "KNOTS" AS "t12"
    UNION ALL
    SELECT "t13"."curve" AS "curve", DATE '2026-12-21' AS "kd", "t13"."z" AS "z"
    FROM "KNOTS" AS "t13"
    WHERE "t13"."pillar" = '1W'
  ) AS "t14"
  INNER DIRECTED JOIN (
    SELECT "t15"."curve" AS "cc", "t15"."interp" AS "interp", "t15"."extrap" AS "extrap"
    FROM "CURVES" AS "t15"
  ) AS "t16" ON "t14"."curve" = "t16"."cc" FIRST("t16")), "__let1" AS (SELECT "t11"."gkey" AS "gkey", exp(CAST(0.0 AS NUMBER(1,1)) - CASE WHEN "t19"."kind" = 'E' THEN "t19"."ya" + "t19"."sl" * ("t11"."t" - "t19"."a") WHEN "t19"."interp" = 'LINEAR_ZERO' THEN ("t19"."za" + ("t19"."zb" - "t19"."za") * CASE WHEN "t19"."b" - "t19"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t11"."t" - "t19"."a" AS DOUBLE) / CAST("t19"."b" - "t19"."a" AS DOUBLE)) END) * "t11"."t" ELSE "t19"."ya" + ("t19"."yb" - "t19"."ya") * CASE WHEN "t19"."b" - "t19"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t11"."t" - "t19"."a" AS DOUBLE) / CAST("t19"."b" - "t19"."a" AS DOUBLE)) END END) AS "df"
  FROM (
    SELECT "t8"."curve" AS "gc", "t8"."cid" * 100000 + CAST("t10".VALUE AS BIGINT) AS "gkey", (CAST(CAST(CAST("t10".VALUE AS BIGINT) AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) AS "t"
    FROM "CURVES" AS "t8"
    CROSS JOIN LATERAL FLATTEN(INPUT => ARRAY_GENERATE_RANGE(0, 8600)) AS "t10"
  ) AS "t11"
  INNER DIRECTED JOIN (
    SELECT "t17"."curve" AS "sc", "t17"."interp" AS "interp", 'I' AS "kind", "t17"."t0" AS "a", "t17"."t" AS "b", "t17"."z0" AS "za", "t17"."z" AS "zb", "t17"."y0" AS "ya", "t17"."y" AS "yb", CAST(0.0 AS NUMBER(1,1)) AS "sl"
    FROM "__let0" AS "t17"
    WHERE "t17"."t0" IS NOT NULL
    UNION ALL
    SELECT "t18"."curve" AS "sc", "t18"."interp" AS "interp", 'E' AS "kind", "t18"."t" AS "a", CAST(1000000.0 AS NUMBER(8,1)) AS "b", "t18"."z" AS "za", "t18"."z" AS "zb", "t18"."y" AS "ya", "t18"."y" AS "yb", CASE WHEN "t18"."extrap" = 'FLAT_ZERO' THEN "t18"."z" WHEN "t18"."interp" = 'LINEAR_ZERO' THEN "t18"."z" + "t18"."t" * CASE WHEN "t18"."t" - "t18"."t0" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t18"."z" - "t18"."z0" AS DOUBLE) / CAST("t18"."t" - "t18"."t0" AS DOUBLE)) END WHEN "t18"."t" - "t18"."t0" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t18"."y" - "t18"."y0" AS DOUBLE) / CAST("t18"."t" - "t18"."t0" AS DOUBLE)) END AS "sl"
    FROM "__let0" AS "t18"
    WHERE "t18"."tn" IS NULL
  ) AS "t19" ON "t11"."gc" = "t19"."sc" AND "t11"."t" >= "t19"."a" AND "t11"."t" <= "t19"."b" AND ("t11"."t" > "t19"."a" OR "t19"."a" = CAST(0.0 AS NUMBER(1,1))) FIRST("t19")), "__let2" AS (SELECT "t36"."ci" AS "ci", "t36"."k" AS "k", "t36"."d" AS "d", CASE WHEN DAYOFWEEKISO("t36"."d") <= 5 AND "t37"."hd" IS NULL THEN 1 ELSE 0 END AS "biz", DATE_PART(YEAR, "t36"."d") * 12 + DATE_PART(MONTH, "t36"."d") AS "ym", "t36"."ci" * 100000 + "t36"."k" AS "dk", "t36"."ci" * 100000 + SUM(CASE WHEN DAYOFWEEKISO("t36"."d") <= 5 AND "t37"."hd" IS NULL THEN 1 ELSE 0 END) OVER (PARTITION BY "t36"."ci" ORDER BY "t36"."k" NULLS LAST) AS "bk"
  FROM (
    SELECT "t33"."cal" AS "cal", "t33"."ci" AS "ci", CAST("t35".VALUE AS BIGINT) AS "k", CAST(CAST(DATEADD(DAY, CAST("t35".VALUE AS BIGINT), DATE '2026-12-01') AS TIMESTAMP_NTZ) AS DATE) AS "d"
    FROM "CALS" AS "t33"
    CROSS JOIN LATERAL FLATTEN(INPUT => ARRAY_GENERATE_RANGE(0, 9000)) AS "t35"
  ) AS "t36"
  LEFT OUTER JOIN "HOLIDAY" AS "t37" ON "t36"."cal" = "t37"."hcal" AND "t36"."d" = "t37"."hd"), "__let3" AS (SELECT "t41"."bk" AS "bkey", "t41"."d" AS "bt"
  FROM "__let2" AS "t41"
  WHERE "t41"."biz" = 1), "__let4" AS (SELECT "t48"."dk" AS "akey", "t48"."biz" AS "biz", "t48"."bk" AS "bk", "t48"."fol" AS "fol", "t48"."pre" AS "pre", CASE WHEN DATE_PART(MONTH, "t48"."fol") = DATE_PART(MONTH, "t48"."d") THEN "t48"."fol" ELSE "t48"."pre" END AS "mf", "t48"."eomb" AS "eomb", CASE WHEN "t48"."nf" IS NULL THEN 0 WHEN DATE_PART(MONTH, "t48"."nf") = DATE_PART(MONTH, "t48"."d") THEN 0 ELSE 1 END AS "beom"
  FROM (
    SELECT "t40"."d", "t40"."biz", "t40"."dk", "t40"."bk", "t43"."fol", "t45"."pre", "t47"."eomb", LEAD("t43"."fol") OVER (PARTITION BY "t40"."ci" ORDER BY "t40"."k" NULLS LAST) AS "nf"
    FROM (
      SELECT "t39"."ci", "t39"."k", "t39"."d", "t39"."biz", "t39"."dk", "t39"."bk", MAX("t39"."bk") OVER (PARTITION BY "t39"."ci", "t39"."ym") AS "mbk"
      FROM "__let2" AS "t39"
    ) AS "t40"
    INNER DIRECTED JOIN (
      SELECT "t42"."bkey" AS "fkey", "t42"."bt" AS "fol"
      FROM "__let3" AS "t42"
    ) AS "t43" ON "t43"."fkey" = "t40"."bk" + 1 - "t40"."biz" FIRST("t43")
    INNER DIRECTED JOIN (
      SELECT "t44"."bkey" AS "pkey", "t44"."bt" AS "pre"
      FROM "__let3" AS "t44"
    ) AS "t45" ON "t45"."pkey" = "t40"."bk" FIRST("t45")
    INNER DIRECTED JOIN (
      SELECT "t46"."bkey" AS "ekey", "t46"."bt" AS "eomb"
      FROM "__let3" AS "t46"
    ) AS "t47" ON "t47"."ekey" = "t40"."mbk" FIRST("t47")
  ) AS "t48"), "__let5" AS (SELECT "t51"."trade" AS "trade", "t51"."leg" AS "leg", "t51"."kind" AS "kind", "t51"."notional" AS "notional", "t51"."start_d" AS "start_d", "t51"."end_d" AS "end_d", "t51"."months" AS "months", "t51"."ci" AS "ci", "t51"."bdc" AS "bdc", "t51"."eom" AS "eom", "t51"."pci" AS "pci", "t51"."paylag" AS "paylag", "t51"."dc" AS "dc", "t51"."idx" AS "idx", "t51"."dcid" AS "dcid", CASE WHEN "t51"."bdc" = 'F' THEN "t51"."s_fol" WHEN "t51"."bdc" = 'P' THEN "t51"."s_pre" ELSE "t51"."s_mf" END AS "sa", CASE WHEN "t51"."bdc" = 'F' THEN "t53"."t_fol" WHEN "t51"."bdc" = 'P' THEN "t53"."t_pre" ELSE "t53"."t_mf" END AS "ta", "t53"."t_beom" AS "tbeom", CASE WHEN DATE_PART(MONTH, CAST(CAST(DATEADD(DAY, 1, "t51"."end_d") AS TIMESTAMP_NTZ) AS DATE)) = DATE_PART(MONTH, "t51"."end_d") THEN 0 ELSE 1 END AS "ceom"
  FROM (
    SELECT "t32"."trade", "t32"."leg", "t32"."kind", "t32"."notional", "t32"."start_d", "t32"."end_d", "t32"."months", "t32"."bdc", "t32"."eom", "t32"."paylag", "t32"."dc", "t32"."idx", "t32"."ci", "t32"."pci", "t32"."dcid", "t50"."s_fol", "t50"."s_pre", "t50"."s_mf", "t32"."ci" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t32"."end_d") AS "t_key"
    FROM (
      SELECT "t25"."trade", "t25"."leg", "t25"."kind", "t25"."notional", "t25"."start_d", "t25"."end_d", "t25"."months", "t25"."bdc", "t25"."eom", "t25"."paylag", "t25"."dc", "t25"."idx", "t27"."ci", "t29"."pci", "t31"."dcid", "t27"."ci" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t25"."start_d") AS "s_key"
      FROM "LEGS" AS "t25"
      INNER DIRECTED JOIN (
        SELECT "t26"."cal" AS "lc1", "t26"."ci" AS "ci"
        FROM "CALS" AS "t26"
      ) AS "t27" ON "t25"."cal" = "t27"."lc1" FIRST("t27")
      INNER DIRECTED JOIN (
        SELECT "t28"."cal" AS "lc2", "t28"."ci" AS "pci"
        FROM "CALS" AS "t28"
      ) AS "t29" ON "t25"."paycal" = "t29"."lc2" FIRST("t29")
      INNER DIRECTED JOIN (
        SELECT "t30"."curve" AS "dcn", "t30"."cid" AS "dcid"
        FROM "CURVES" AS "t30"
      ) AS "t31" ON "t31"."dcn" = CASE WHEN "t25"."ccy" = 'EUR' THEN 'EUR_D' ELSE 'USD_D' END FIRST("t31")
    ) AS "t32"
    INNER DIRECTED JOIN (
      SELECT "t49"."akey" AS "s_k", "t49"."fol" AS "s_fol", "t49"."pre" AS "s_pre", "t49"."mf" AS "s_mf"
      FROM "__let4" AS "t49"
    ) AS "t50" ON "t32"."s_key" = "t50"."s_k" FIRST("t50")
  ) AS "t51"
  INNER DIRECTED JOIN (
    SELECT "t52"."akey" AS "t_k", "t52"."fol" AS "t_fol", "t52"."pre" AS "t_pre", "t52"."mf" AS "t_mf", "t52"."beom" AS "t_beom"
    FROM "__let4" AS "t52"
  ) AS "t53" ON "t51"."t_key" = "t53"."t_k" FIRST("t53")), "__let6" AS (SELECT "t71"."st", "t71"."s", "t71"."kind", "t71"."notional", "t71"."idx", "t71"."dcid", CASE WHEN "t71"."paylag" = 0 THEN CASE WHEN "t71"."bdc" = 'F' THEN "t73"."p_fol" WHEN "t71"."bdc" = 'P' THEN "t73"."p_pre" ELSE "t73"."p_mf" END ELSE "t75"."pl" END AS "pay", CASE WHEN "t71"."dc" = 'ACT_360' THEN (CAST(CAST(DATEDIFF(DAY, "t71"."s", "t71"."e") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) WHEN "t71"."dc" = 'ACT_365F' THEN (CAST(CAST(DATEDIFF(DAY, "t71"."s", "t71"."e") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) WHEN "t71"."dc" = '30_360' THEN (CAST(CAST(360 * (DATE_PART(YEAR, "t71"."e") - DATE_PART(YEAR, "t71"."s")) + 30 * (DATE_PART(MONTH, "t71"."e") - DATE_PART(MONTH, "t71"."s")) + (CASE WHEN DATE_PART(DAY, "t71"."e") = 31 AND CASE WHEN DATE_PART(DAY, "t71"."s") = 31 THEN 30 ELSE DATE_PART(DAY, "t71"."s") END = 30 THEN 30 ELSE DATE_PART(DAY, "t71"."e") END - CASE WHEN DATE_PART(DAY, "t71"."s") = 31 THEN 30 ELSE DATE_PART(DAY, "t71"."s") END) AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) WHEN "t71"."dc" = '30E_360' THEN (CAST(CAST(360 * (DATE_PART(YEAR, "t71"."e") - DATE_PART(YEAR, "t71"."s")) + 30 * (DATE_PART(MONTH, "t71"."e") - DATE_PART(MONTH, "t71"."s")) + (CASE WHEN DATE_PART(DAY, "t71"."e") = 31 THEN 30 ELSE DATE_PART(DAY, "t71"."e") END - CASE WHEN DATE_PART(DAY, "t71"."s") = 31 THEN 30 ELSE DATE_PART(DAY, "t71"."s") END) AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) ELSE CAST(DATE_PART(YEAR, "t71"."e") - DATE_PART(YEAR, "t71"."s") - 1 AS DOUBLE) + CASE WHEN CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "t71"."s"), 1, 1), date_from_parts(DATE_PART(YEAR, "t71"."s") + 1, 1, 1)) AS DOUBLE) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CAST(DATEDIFF(DAY, "t71"."s", date_from_parts(DATE_PART(YEAR, "t71"."s") + 1, 1, 1)) AS DOUBLE) AS DOUBLE) / CAST(CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "t71"."s"), 1, 1), date_from_parts(DATE_PART(YEAR, "t71"."s") + 1, 1, 1)) AS DOUBLE) AS DOUBLE)) END + CASE WHEN CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "t71"."e"), 1, 1), date_from_parts(DATE_PART(YEAR, "t71"."e") + 1, 1, 1)) AS DOUBLE) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "t71"."e"), 1, 1), "t71"."e") AS DOUBLE) AS DOUBLE) / CAST(CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "t71"."e"), 1, 1), date_from_parts(DATE_PART(YEAR, "t71"."e") + 1, 1, 1)) AS DOUBLE) AS DOUBLE)) END END AS "yf"
  FROM (
    SELECT "t69"."st", "t69"."s", "t69"."e", "t70"."kind", "t70"."notional", "t70"."bdc", "t70"."paylag", "t70"."dc", "t70"."idx", "t70"."dcid", "t70"."pci" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t69"."e") AS "p_key"
    FROM (
      SELECT "t68"."trade" AS "st", "t68"."leg" AS "sl", "t68"."sd" AS "s", "t68"."ed" AS "e"
      FROM (
        SELECT "t67"."trade", "t67"."leg", "t67"."sd", LEAD("t67"."sd") OVER (PARTITION BY "t67"."trade", "t67"."leg" ORDER BY "t67"."sd" NULLS LAST) AS "ed"
        FROM (
          SELECT 1 AS "__d", "t67".*
          FROM (
            SELECT "t64"."trade" AS "trade", "t64"."leg" AS "leg", "t64"."sd" AS "sd"
            FROM (
              SELECT "t61"."trade", "t61"."leg", "t61"."sa", "t61"."kk", CASE WHEN "t61"."bdc" = 'F' THEN "t61"."r_fol" WHEN "t61"."bdc" = 'P' THEN "t61"."r_pre" ELSE "t61"."r_mf" END AS "ra", CASE WHEN "t61"."eom" = 1 AND "t61"."tbeom" = 1 THEN CASE WHEN "t61"."bdc" = 'F' THEN "t63"."q_fol" WHEN "t61"."bdc" = 'P' THEN "t63"."q_pre" ELSE "t63"."q_mf" END WHEN "t61"."bdc" = 'F' THEN "t61"."r_fol" WHEN "t61"."bdc" = 'P' THEN "t61"."r_pre" ELSE "t61"."r_mf" END AS "sd", MAX("t61"."kk") OVER (PARTITION BY "t61"."trade", "t61"."leg") AS "km"
              FROM (
                SELECT "t58"."trade", "t58"."leg", "t58"."bdc", "t58"."eom", "t58"."sa", "t58"."tbeom", "t58"."kk", "t60"."r_fol", "t60"."r_pre", "t60"."r_mf", "t58"."ci" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t58"."re") AS "q_key"
                FROM (
                  SELECT "t55"."trade", "t55"."leg", "t55"."ci", "t55"."bdc", "t55"."eom", "t55"."sa", "t55"."tbeom", CAST("t57".VALUE AS BIGINT) AS "kk", CAST(CAST(DATEADD(MONTH, 0 - CAST("t57".VALUE AS BIGINT) * "t55"."months", "t55"."end_d") AS TIMESTAMP_NTZ) AS DATE) AS "r0", CASE WHEN "t55"."eom" = 1 AND "t55"."ceom" = 1 THEN CAST(CAST(DATEADD(DAY, -1, CAST(CAST(DATEADD(MONTH, 1, CAST(DATE_TRUNC('month', CAST(CAST(DATEADD(MONTH, 0 - CAST("t57".VALUE AS BIGINT) * "t55"."months", "t55"."end_d") AS TIMESTAMP_NTZ) AS DATE)) AS DATE)) AS TIMESTAMP_NTZ) AS DATE)) AS TIMESTAMP_NTZ) AS DATE) ELSE CAST(CAST(DATEADD(MONTH, 0 - CAST("t57".VALUE AS BIGINT) * "t55"."months", "t55"."end_d") AS TIMESTAMP_NTZ) AS DATE) END AS "rd", CAST(CAST(DATEADD(DAY, -1, CAST(CAST(DATEADD(MONTH, 1, CAST(DATE_TRUNC('month', CASE WHEN "t55"."eom" = 1 AND "t55"."ceom" = 1 THEN CAST(CAST(DATEADD(DAY, -1, CAST(CAST(DATEADD(MONTH, 1, CAST(DATE_TRUNC('month', CAST(CAST(DATEADD(MONTH, 0 - CAST("t57".VALUE AS BIGINT) * "t55"."months", "t55"."end_d") AS TIMESTAMP_NTZ) AS DATE)) AS DATE)) AS TIMESTAMP_NTZ) AS DATE)) AS TIMESTAMP_NTZ) AS DATE) ELSE CAST(CAST(DATEADD(MONTH, 0 - CAST("t57".VALUE AS BIGINT) * "t55"."months", "t55"."end_d") AS TIMESTAMP_NTZ) AS DATE) END) AS DATE)) AS TIMESTAMP_NTZ) AS DATE)) AS TIMESTAMP_NTZ) AS DATE) AS "re", "t55"."ci" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', CASE WHEN "t55"."eom" = 1 AND "t55"."ceom" = 1 THEN CAST(CAST(DATEADD(DAY, -1, CAST(CAST(DATEADD(MONTH, 1, CAST(DATE_TRUNC('month', CAST(CAST(DATEADD(MONTH, 0 - CAST("t57".VALUE AS BIGINT) * "t55"."months", "t55"."end_d") AS TIMESTAMP_NTZ) AS DATE)) AS DATE)) AS TIMESTAMP_NTZ) AS DATE)) AS TIMESTAMP_NTZ) AS DATE) ELSE CAST(CAST(DATEADD(MONTH, 0 - CAST("t57".VALUE AS BIGINT) * "t55"."months", "t55"."end_d") AS TIMESTAMP_NTZ) AS DATE) END) AS "r_key"
                  FROM (
                    SELECT "t54"."trade", "t54"."leg", "t54"."start_d", "t54"."end_d", "t54"."months", "t54"."ci", "t54"."bdc", "t54"."eom", "t54"."sa", "t54"."tbeom", "t54"."ceom", CAST(floor(CASE WHEN CAST("t54"."months" AS DOUBLE) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CAST((DATE_PART(YEAR, "t54"."end_d") - DATE_PART(YEAR, "t54"."start_d")) * 12 + (DATE_PART(MONTH, "t54"."end_d") - DATE_PART(MONTH, "t54"."start_d")) AS DOUBLE) AS DOUBLE) / CAST(CAST("t54"."months" AS DOUBLE) AS DOUBLE)) END) AS BIGINT) + 2 AS "nk"
                    FROM "__let5" AS "t54"
                  ) AS "t55"
                  CROSS JOIN LATERAL FLATTEN(INPUT => ARRAY_GENERATE_RANGE(1, "t55"."nk" + 1)) AS "t57"
                  WHERE CASE WHEN "t55"."eom" = 1 AND "t55"."ceom" = 1 THEN CAST(CAST(DATEADD(DAY, -1, CAST(CAST(DATEADD(MONTH, 1, CAST(DATE_TRUNC('month', CAST(CAST(DATEADD(MONTH, 0 - CAST("t57".VALUE AS BIGINT) * "t55"."months", "t55"."end_d") AS TIMESTAMP_NTZ) AS DATE)) AS DATE)) AS TIMESTAMP_NTZ) AS DATE)) AS TIMESTAMP_NTZ) AS DATE) ELSE CAST(CAST(DATEADD(MONTH, 0 - CAST("t57".VALUE AS BIGINT) * "t55"."months", "t55"."end_d") AS TIMESTAMP_NTZ) AS DATE) END >= "t55"."start_d"
                ) AS "t58"
                INNER DIRECTED JOIN (
                  SELECT "t59"."akey" AS "r_k", "t59"."fol" AS "r_fol", "t59"."pre" AS "r_pre", "t59"."mf" AS "r_mf"
                  FROM "__let4" AS "t59"
                ) AS "t60" ON "t58"."r_key" = "t60"."r_k" FIRST("t60")
              ) AS "t61"
              INNER DIRECTED JOIN (
                SELECT "t62"."akey" AS "q_k", "t62"."fol" AS "q_fol", "t62"."pre" AS "q_pre", "t62"."mf" AS "q_mf"
                FROM "__let4" AS "t62"
              ) AS "t63" ON "t61"."q_key" = "t63"."q_k" FIRST("t63")
            ) AS "t64"
            WHERE "t64"."kk" < "t64"."km" OR ("t64"."ra" IS DISTINCT FROM "t64"."sa")
            UNION ALL
            SELECT "t65"."trade" AS "trade", "t65"."leg" AS "leg", "t65"."ta" AS "sd"
            FROM "__let5" AS "t65"
            UNION ALL
            SELECT "t66"."trade" AS "trade", "t66"."leg" AS "leg", "t66"."sa" AS "sd"
            FROM "__let5" AS "t66"
          ) AS "t67"
        ) UNPIVOT ("__o" FOR "__c" IN ("__d")) AS "t67"
        QUALIFY LEAD("t67"."sd") OVER (PARTITION BY "t67"."trade", "t67"."leg" ORDER BY "t67"."sd" NULLS LAST) IS NOT NULL
      ) AS "t68"
    ) AS "t69"
    INNER DIRECTED JOIN "__let5" AS "t70" ON "t69"."st" = "t70"."trade" AND "t69"."sl" = "t70"."leg" FIRST("t70")
  ) AS "t71"
  INNER DIRECTED JOIN (
    SELECT "t72"."akey" AS "p_k", "t72"."bk" AS "p_bk", "t72"."fol" AS "p_fol", "t72"."pre" AS "p_pre", "t72"."mf" AS "p_mf"
    FROM "__let4" AS "t72"
  ) AS "t73" ON "t71"."p_key" = "t73"."p_k" FIRST("t73")
  INNER DIRECTED JOIN (
    SELECT "t74"."bkey" AS "pl_n", "t74"."bt" AS "pl"
    FROM "__let3" AS "t74"
  ) AS "t75" ON "t75"."pl_n" = "t73"."p_bk" + "t71"."paylag" FIRST("t75")), "__let7" AS (SELECT "t102"."st" AS "trade", "t102"."fixd" AS "fixd", "t102"."notional" * "t102"."yf" AS "nyf", "t104"."qp" AS "qp", CASE WHEN (CAST(CAST(DATEDIFF(DAY, "t102"."v", "t102"."mat") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CASE WHEN "t102"."qm" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t102"."qv" AS DOUBLE) / CAST("t102"."qm" AS DOUBLE)) END - CAST(1.0 AS NUMBER(2,1)) AS DOUBLE) / CAST((CAST(CAST(DATEDIFF(DAY, "t102"."v", "t102"."mat") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE)) END AS "fwd"
  FROM (
    SELECT "t99"."st", "t99"."notional", "t99"."pay", "t99"."yf", "t99"."v", "t99"."mat", "t99"."fixd", "t99"."qv", "t101"."qm", "t99"."dcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t99"."pay") AS "qp_key"
    FROM (
      SELECT "t96"."st", "t96"."notional", "t96"."dcid", "t96"."pay", "t96"."yf", "t96"."v", "t96"."mat", "t96"."fixd", "t98"."qv", "t96"."pcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t96"."mat") AS "qm_key"
      FROM (
        SELECT "t93"."st", "t93"."notional", "t93"."dcid", "t93"."pay", "t93"."yf", "t93"."pcid", "t93"."v", "t93"."mat", "t95"."fixd", "t93"."pcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t93"."v") AS "qv_key"
        FROM (
          SELECT "t90"."st", "t90"."notional", "t90"."dcid", "t90"."pay", "t90"."yf", "t90"."pcid", "t90"."i_bk", "t90"."i_biz", "t90"."v", CASE WHEN "t90"."ieom" = 1 AND "t90"."j_beom" = 1 THEN "t92"."m_eomb" WHEN "t90"."ibdc" = 'F' THEN "t92"."m_fol" WHEN "t90"."ibdc" = 'P' THEN "t92"."m_pre" ELSE "t92"."m_mf" END AS "mat"
          FROM (
            SELECT "t87"."st", "t87"."notional", "t87"."dcid", "t87"."pay", "t87"."yf", "t87"."ibdc", "t87"."ieom", "t87"."pcid", "t87"."i_bk", "t87"."i_biz", "t87"."v", "t89"."j_beom", "t87"."ici" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t87"."v3") AS "m_key"
            FROM (
              SELECT "t84"."st", "t84"."notional", "t84"."dcid", "t84"."pay", "t84"."yf", "t84"."ici", "t84"."ibdc", "t84"."ieom", "t84"."pcid", "t86"."i_bk", "t86"."i_biz", "t86"."i_fol" AS "v", CAST(CAST(DATEADD(MONTH, "t84"."tenor", "t86"."i_fol") AS TIMESTAMP_NTZ) AS DATE) AS "v3", "t84"."ici" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t86"."i_fol") AS "j_key"
              FROM (
                SELECT "t77"."st", "t77"."notional", "t77"."dcid", "t77"."pay", "t77"."yf", "t83"."tenor", "t83"."ici", "t83"."ibdc", "t83"."ieom", "t83"."pcid", "t83"."ici" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t77"."s") AS "i_key"
                FROM (
                  SELECT "t76"."st", "t76"."s", "t76"."notional", "t76"."idx", "t76"."dcid", "t76"."pay", "t76"."yf"
                  FROM "__let6" AS "t76"
                  WHERE "t76"."kind" = 'IBOR'
                ) AS "t77"
                INNER DIRECTED JOIN (
                  SELECT "t78"."idx" AS "ix", "t78"."tenor" AS "tenor", "t80"."ici" AS "ici", "t78"."ibdc" AS "ibdc", "t78"."ieom" AS "ieom", "t82"."pcid" AS "pcid"
                  FROM "INDICES" AS "t78"
                  INNER DIRECTED JOIN (
                    SELECT "t79"."cal" AS "ixc", "t79"."ci" AS "ici"
                    FROM "CALS" AS "t79"
                  ) AS "t80" ON "t78"."icl" = "t80"."ixc" FIRST("t80")
                  INNER DIRECTED JOIN (
                    SELECT "t81"."curve" AS "ixp", "t81"."cid" AS "pcid"
                    FROM "CURVES" AS "t81"
                  ) AS "t82" ON "t78"."pcurve" = "t82"."ixp" FIRST("t82")
                ) AS "t83" ON "t77"."idx" = "t83"."ix" FIRST("t83")
              ) AS "t84"
              INNER DIRECTED JOIN (
                SELECT "t85"."akey" AS "i_k", "t85"."fol" AS "i_fol", "t85"."bk" AS "i_bk", "t85"."biz" AS "i_biz"
                FROM "__let4" AS "t85"
              ) AS "t86" ON "t84"."i_key" = "t86"."i_k" FIRST("t86")
            ) AS "t87"
            INNER DIRECTED JOIN (
              SELECT "t88"."akey" AS "j_k", "t88"."beom" AS "j_beom"
              FROM "__let4" AS "t88"
            ) AS "t89" ON "t87"."j_key" = "t89"."j_k" FIRST("t89")
          ) AS "t90"
          INNER DIRECTED JOIN (
            SELECT "t91"."akey" AS "m_k", "t91"."fol" AS "m_fol", "t91"."pre" AS "m_pre", "t91"."mf" AS "m_mf", "t91"."eomb" AS "m_eomb"
            FROM "__let4" AS "t91"
          ) AS "t92" ON "t90"."m_key" = "t92"."m_k" FIRST("t92")
        ) AS "t93"
        INNER DIRECTED JOIN (
          SELECT "t94"."bkey" AS "fixd_n", "t94"."bt" AS "fixd"
          FROM "__let3" AS "t94"
        ) AS "t95" ON "t95"."fixd_n" = "t93"."i_bk" - 1 - "t93"."i_biz" FIRST("t95")
      ) AS "t96"
      INNER DIRECTED JOIN (
        SELECT "t97"."gkey" AS "qv_k", "t97"."df" AS "qv"
        FROM "__let1" AS "t97"
      ) AS "t98" ON "t96"."qv_key" = "t98"."qv_k" FIRST("t98")
    ) AS "t99"
    INNER DIRECTED JOIN (
      SELECT "t100"."gkey" AS "qm_k", "t100"."df" AS "qm"
      FROM "__let1" AS "t100"
    ) AS "t101" ON "t99"."qm_key" = "t101"."qm_k" FIRST("t101")
  ) AS "t102"
  INNER DIRECTED JOIN (
    SELECT "t103"."gkey" AS "qp_k", "t103"."df" AS "qp"
    FROM "__let1" AS "t103"
  ) AS "t104" ON "t102"."qp_key" = "t104"."qp_k" FIRST("t104")
  WHERE "t102"."pay" > DATE '2026-12-21')
SELECT "t119"."trade" AS "trade", SUM(CASE WHEN "t119"."model" = 'LN' THEN "t119"."sc" * "t119"."w" * ("t119"."f" * (0.5 * (CAST(1.0 AS NUMBER(2,1)) + CASE WHEN CAST("t119"."u1" AS DOUBLE) IS NULL THEN NULL WHEN CAST("t119"."u1" AS DOUBLE) <> CAST("t119"."u1" AS DOUBLE) OR CAST("t119"."u1" AS DOUBLE) > 0.0E0 AND -CAST("t119"."u1" AS DOUBLE) > 0.0E0 THEN CAST("t119"."u1" AS DOUBLE) WHEN abs(CAST("t119"."u1" AS DOUBLE)) <= 0.84375E0 THEN CAST("t119"."u1" AS DOUBLE) + CAST("t119"."u1" AS DOUBLE) * (CAST((((-2.3763016656650163E-5 * least_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0) * least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 0.7119140625E0) + -0.005770270296489442E0) * least_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0) * least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 0.7119140625E0) + -0.02848174957559851E0) * least_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0) * least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 0.7119140625E0) + -0.3250421072470015E0) * least_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0) * least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 0.7119140625E0) + 0.12837916709551256E0 AS DOUBLE) / CAST(((((-3.960228278775368E-6 * least_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0) * least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 0.7119140625E0) + 1.3249473800432164E-4) * least_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0) * least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 0.7119140625E0) + 0.005081306281875766E0) * least_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0) * least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 0.7119140625E0) + 0.0650222499887673E0) * least_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0) * least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 0.7119140625E0) + 0.39791722395915535E0) * least_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0) * least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 0.7119140625E0) + 1.0E0 AS DOUBLE)) WHEN abs(CAST("t119"."u1" AS DOUBLE)) <= 4.0E0 THEN CASE WHEN CAST("t119"."u1" AS DOUBLE) >= 0.0E0 THEN 1.0E0 ELSE -1.0E0 END * (1.0E0 - exp(-least_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0) * least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 700.0E0)) * (CAST((((((((2.1531153547440383E-8 * least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0) + 0.5641884969886701E0) * least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0) + 8.883149794388377E0) * least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0) + 66.11919063714163E0) * least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0) + 298.6351381974001E0) * least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0) + 881.952221241769E0) * least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0) + 1712.0476126340707E0) * least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0) + 2051.0783778260716E0) * least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0) + 1230.3393547979972E0 AS DOUBLE) / CAST((((((((1.0E0 * least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0) + 15.744926110709835E0) * least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0) + 117.6939508913125E0) * least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0) + 537.1811018620099E0) * least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0) + 1621.3895745666903E0) * least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0) + 3290.7992357334597E0) * least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0) + 4362.619090143247E0) * least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0) + 3439.3676741437216E0) * least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0) + 1230.3393548037495E0 AS DOUBLE))) WHEN abs(CAST("t119"."u1" AS DOUBLE)) < 27.0E0 THEN CASE WHEN CAST("t119"."u1" AS DOUBLE) >= 0.0E0 THEN 1.0E0 ELSE -1.0E0 END * (1.0E0 - (CAST(exp(-least_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0) * least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 700.0E0)) * (0.5641895835477563E0 - (1.0E0 / CAST(greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 4.0E0) * greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 4.0E0) AS DOUBLE)) * (CAST(((((0.016315387137302097E0 * (1.0E0 / CAST(greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 4.0E0) * greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 4.0E0) AS DOUBLE)) + 0.30532663496123236E0) * (1.0E0 / CAST(greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 4.0E0) * greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 4.0E0) AS DOUBLE)) + 0.36034489994980445E0) * (1.0E0 / CAST(greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 4.0E0) * greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 4.0E0) AS DOUBLE)) + 0.12578172611122926E0) * (1.0E0 / CAST(greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 4.0E0) * greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 4.0E0) AS DOUBLE)) + 0.016083785148742275E0) * (1.0E0 / CAST(greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 4.0E0) * greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 4.0E0) AS DOUBLE)) + 6.587491615298378E-4 AS DOUBLE) / CAST(((((1.0E0 * (1.0E0 / CAST(greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 4.0E0) * greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 4.0E0) AS DOUBLE)) + 2.568520192289822E0) * (1.0E0 / CAST(greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 4.0E0) * greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 4.0E0) AS DOUBLE)) + 1.8729528499234604E0) * (1.0E0 / CAST(greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 4.0E0) * greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 4.0E0) AS DOUBLE)) + 0.5279051029514285E0) * (1.0E0 / CAST(greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 4.0E0) * greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 4.0E0) AS DOUBLE)) + 0.06051834131244132E0) * (1.0E0 / CAST(greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 4.0E0) * greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 4.0E0) AS DOUBLE)) + 0.0023352049762686918E0 AS DOUBLE))) AS DOUBLE) / CAST(greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 4.0E0) AS DOUBLE))) WHEN abs(CAST("t119"."u1" AS DOUBLE)) >= 27.0E0 THEN CASE WHEN CAST("t119"."u1" AS DOUBLE) >= 0.0E0 THEN 1.0E0 ELSE -1.0E0 END ELSE CAST("t119"."u1" AS DOUBLE) END)) - "t119"."k" * (0.5 * (CAST(1.0 AS NUMBER(2,1)) + CASE WHEN CAST("t119"."u2" AS DOUBLE) IS NULL THEN NULL WHEN CAST("t119"."u2" AS DOUBLE) <> CAST("t119"."u2" AS DOUBLE) OR CAST("t119"."u2" AS DOUBLE) > 0.0E0 AND -CAST("t119"."u2" AS DOUBLE) > 0.0E0 THEN CAST("t119"."u2" AS DOUBLE) WHEN abs(CAST("t119"."u2" AS DOUBLE)) <= 0.84375E0 THEN CAST("t119"."u2" AS DOUBLE) + CAST("t119"."u2" AS DOUBLE) * (CAST((((-2.3763016656650163E-5 * least_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0) * least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0), 0.7119140625E0) + -0.005770270296489442E0) * least_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0) * least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0), 0.7119140625E0) + -0.02848174957559851E0) * least_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0) * least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0), 0.7119140625E0) + -0.3250421072470015E0) * least_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0) * least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0), 0.7119140625E0) + 0.12837916709551256E0 AS DOUBLE) / CAST(((((-3.960228278775368E-6 * least_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0) * least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0), 0.7119140625E0) + 1.3249473800432164E-4) * least_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0) * least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0), 0.7119140625E0) + 0.005081306281875766E0) * least_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0) * least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0), 0.7119140625E0) + 0.0650222499887673E0) * least_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0) * least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0), 0.7119140625E0) + 0.39791722395915535E0) * least_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0) * least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0), 0.7119140625E0) + 1.0E0 AS DOUBLE)) WHEN abs(CAST("t119"."u2" AS DOUBLE)) <= 4.0E0 THEN CASE WHEN CAST("t119"."u2" AS DOUBLE) >= 0.0E0 THEN 1.0E0 ELSE -1.0E0 END * (1.0E0 - exp(-least_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0) * least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0), 700.0E0)) * (CAST((((((((2.1531153547440383E-8 * least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0) + 0.5641884969886701E0) * least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0) + 8.883149794388377E0) * least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0) + 66.11919063714163E0) * least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0) + 298.6351381974001E0) * least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0) + 881.952221241769E0) * least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0) + 1712.0476126340707E0) * least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0) + 2051.0783778260716E0) * least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0) + 1230.3393547979972E0 AS DOUBLE) / CAST((((((((1.0E0 * least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0) + 15.744926110709835E0) * least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0) + 117.6939508913125E0) * least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0) + 537.1811018620099E0) * least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0) + 1621.3895745666903E0) * least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0) + 3290.7992357334597E0) * least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0) + 4362.619090143247E0) * least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0) + 3439.3676741437216E0) * least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0) + 1230.3393548037495E0 AS DOUBLE))) WHEN abs(CAST("t119"."u2" AS DOUBLE)) < 27.0E0 THEN CASE WHEN CAST("t119"."u2" AS DOUBLE) >= 0.0E0 THEN 1.0E0 ELSE -1.0E0 END * (1.0E0 - (CAST(exp(-least_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0) * least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0), 700.0E0)) * (0.5641895835477563E0 - (1.0E0 / CAST(greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0), 4.0E0) * greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0), 4.0E0) AS DOUBLE)) * (CAST(((((0.016315387137302097E0 * (1.0E0 / CAST(greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0), 4.0E0) * greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0), 4.0E0) AS DOUBLE)) + 0.30532663496123236E0) * (1.0E0 / CAST(greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0), 4.0E0) * greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0), 4.0E0) AS DOUBLE)) + 0.36034489994980445E0) * (1.0E0 / CAST(greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0), 4.0E0) * greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0), 4.0E0) AS DOUBLE)) + 0.12578172611122926E0) * (1.0E0 / CAST(greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0), 4.0E0) * greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0), 4.0E0) AS DOUBLE)) + 0.016083785148742275E0) * (1.0E0 / CAST(greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0), 4.0E0) * greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0), 4.0E0) AS DOUBLE)) + 6.587491615298378E-4 AS DOUBLE) / CAST(((((1.0E0 * (1.0E0 / CAST(greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0), 4.0E0) * greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0), 4.0E0) AS DOUBLE)) + 2.568520192289822E0) * (1.0E0 / CAST(greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0), 4.0E0) * greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0), 4.0E0) AS DOUBLE)) + 1.8729528499234604E0) * (1.0E0 / CAST(greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0), 4.0E0) * greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0), 4.0E0) AS DOUBLE)) + 0.5279051029514285E0) * (1.0E0 / CAST(greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0), 4.0E0) * greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0), 4.0E0) AS DOUBLE)) + 0.06051834131244132E0) * (1.0E0 / CAST(greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0), 4.0E0) * greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0), 4.0E0) AS DOUBLE)) + 0.0023352049762686918E0 AS DOUBLE))) AS DOUBLE) / CAST(greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u2" AS DOUBLE)), 27.0E0), 4.0E0) AS DOUBLE))) WHEN abs(CAST("t119"."u2" AS DOUBLE)) >= 27.0E0 THEN CASE WHEN CAST("t119"."u2" AS DOUBLE) >= 0.0E0 THEN 1.0E0 ELSE -1.0E0 END ELSE CAST("t119"."u2" AS DOUBLE) END))) ELSE "t119"."sc" * ("t119"."w" * ("t119"."f" - "t119"."k") * (0.5 * (CAST(1.0 AS NUMBER(2,1)) + CASE WHEN CAST("t119"."u1" AS DOUBLE) IS NULL THEN NULL WHEN CAST("t119"."u1" AS DOUBLE) <> CAST("t119"."u1" AS DOUBLE) OR CAST("t119"."u1" AS DOUBLE) > 0.0E0 AND -CAST("t119"."u1" AS DOUBLE) > 0.0E0 THEN CAST("t119"."u1" AS DOUBLE) WHEN abs(CAST("t119"."u1" AS DOUBLE)) <= 0.84375E0 THEN CAST("t119"."u1" AS DOUBLE) + CAST("t119"."u1" AS DOUBLE) * (CAST((((-2.3763016656650163E-5 * least_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0) * least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 0.7119140625E0) + -0.005770270296489442E0) * least_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0) * least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 0.7119140625E0) + -0.02848174957559851E0) * least_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0) * least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 0.7119140625E0) + -0.3250421072470015E0) * least_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0) * least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 0.7119140625E0) + 0.12837916709551256E0 AS DOUBLE) / CAST(((((-3.960228278775368E-6 * least_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0) * least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 0.7119140625E0) + 1.3249473800432164E-4) * least_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0) * least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 0.7119140625E0) + 0.005081306281875766E0) * least_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0) * least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 0.7119140625E0) + 0.0650222499887673E0) * least_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0) * least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 0.7119140625E0) + 0.39791722395915535E0) * least_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0) * least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 0.7119140625E0) + 1.0E0 AS DOUBLE)) WHEN abs(CAST("t119"."u1" AS DOUBLE)) <= 4.0E0 THEN CASE WHEN CAST("t119"."u1" AS DOUBLE) >= 0.0E0 THEN 1.0E0 ELSE -1.0E0 END * (1.0E0 - exp(-least_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0) * least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 700.0E0)) * (CAST((((((((2.1531153547440383E-8 * least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0) + 0.5641884969886701E0) * least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0) + 8.883149794388377E0) * least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0) + 66.11919063714163E0) * least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0) + 298.6351381974001E0) * least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0) + 881.952221241769E0) * least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0) + 1712.0476126340707E0) * least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0) + 2051.0783778260716E0) * least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0) + 1230.3393547979972E0 AS DOUBLE) / CAST((((((((1.0E0 * least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0) + 15.744926110709835E0) * least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0) + 117.6939508913125E0) * least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0) + 537.1811018620099E0) * least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0) + 1621.3895745666903E0) * least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0) + 3290.7992357334597E0) * least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0) + 4362.619090143247E0) * least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0) + 3439.3676741437216E0) * least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0) + 1230.3393548037495E0 AS DOUBLE))) WHEN abs(CAST("t119"."u1" AS DOUBLE)) < 27.0E0 THEN CASE WHEN CAST("t119"."u1" AS DOUBLE) >= 0.0E0 THEN 1.0E0 ELSE -1.0E0 END * (1.0E0 - (CAST(exp(-least_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0) * least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 700.0E0)) * (0.5641895835477563E0 - (1.0E0 / CAST(greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 4.0E0) * greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 4.0E0) AS DOUBLE)) * (CAST(((((0.016315387137302097E0 * (1.0E0 / CAST(greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 4.0E0) * greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 4.0E0) AS DOUBLE)) + 0.30532663496123236E0) * (1.0E0 / CAST(greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 4.0E0) * greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 4.0E0) AS DOUBLE)) + 0.36034489994980445E0) * (1.0E0 / CAST(greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 4.0E0) * greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 4.0E0) AS DOUBLE)) + 0.12578172611122926E0) * (1.0E0 / CAST(greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 4.0E0) * greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 4.0E0) AS DOUBLE)) + 0.016083785148742275E0) * (1.0E0 / CAST(greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 4.0E0) * greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 4.0E0) AS DOUBLE)) + 6.587491615298378E-4 AS DOUBLE) / CAST(((((1.0E0 * (1.0E0 / CAST(greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 4.0E0) * greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 4.0E0) AS DOUBLE)) + 2.568520192289822E0) * (1.0E0 / CAST(greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 4.0E0) * greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 4.0E0) AS DOUBLE)) + 1.8729528499234604E0) * (1.0E0 / CAST(greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 4.0E0) * greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 4.0E0) AS DOUBLE)) + 0.5279051029514285E0) * (1.0E0 / CAST(greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 4.0E0) * greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 4.0E0) AS DOUBLE)) + 0.06051834131244132E0) * (1.0E0 / CAST(greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 4.0E0) * greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 4.0E0) AS DOUBLE)) + 0.0023352049762686918E0 AS DOUBLE))) AS DOUBLE) / CAST(greatest_ignore_nulls(least_ignore_nulls(abs(CAST("t119"."u1" AS DOUBLE)), 27.0E0), 4.0E0) AS DOUBLE))) WHEN abs(CAST("t119"."u1" AS DOUBLE)) >= 27.0E0 THEN CASE WHEN CAST("t119"."u1" AS DOUBLE) >= 0.0E0 THEN 1.0E0 ELSE -1.0E0 END ELSE CAST("t119"."u1" AS DOUBLE) END)) + "t119"."sd" * (exp((CAST(0.0 AS NUMBER(1,1)) - 0.5) * ("t119"."a1" * "t119"."a1")) * 0.3989422804014327)) END) AS "npv"
FROM (
  SELECT DISTINCT 1 AS "__d", "t118"."trade" AS "trade", "t118"."f" AS "f", "t118"."k" AS "k", "t118"."w" AS "w", "t118"."sd" AS "sd", "t118"."sc" AS "sc", "t118"."model" AS "model", "t118"."a1" AS "a1", CASE WHEN "t118"."model" = 'LN' THEN "t118"."a1" - "t118"."w" * "t118"."sd" ELSE "t118"."a1" END AS "a2", "t118"."a1" * 0.7071067811865476 AS "u1", CASE WHEN "t118"."model" = 'LN' THEN "t118"."a1" - "t118"."w" * "t118"."sd" ELSE "t118"."a1" END * 0.7071067811865476 AS "u2"
  FROM (
    SELECT 1 AS "__d", "t117"."trade" AS "trade", "t117"."f" AS "f", "t117"."k" AS "k", "t117"."w" AS "w", "t117"."sd" AS "sd", "t117"."sc" AS "sc", "t117"."model" AS "model", CASE WHEN "t117"."model" = 'LN' THEN CASE WHEN "t117"."sd" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t117"."w" * (CASE WHEN CAST(CASE WHEN "t117"."k" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t117"."f" AS DOUBLE) / CAST("t117"."k" AS DOUBLE)) END AS DOUBLE) <= 0 THEN CAST(CHR(31) || ('LG#2') || CHR(31) AS DOUBLE) ELSE ln(CASE WHEN "t117"."k" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t117"."f" AS DOUBLE) / CAST("t117"."k" AS DOUBLE)) END) END + 0.5 * "t117"."sd" * "t117"."sd") AS DOUBLE) / CAST("t117"."sd" AS DOUBLE)) END WHEN "t117"."sd" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t117"."w" * ("t117"."f" - "t117"."k") AS DOUBLE) / CAST("t117"."sd" AS DOUBLE)) END AS "a1"
    FROM (
      SELECT 1 AS "__d", "t117".*
      FROM (
        SELECT "t22"."trade" AS "trade", CASE WHEN "t24"."qd" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t22"."spot" * "t22"."qf" AS DOUBLE) / CAST("t24"."qd" AS DOUBLE)) END AS "f", "t22"."k" AS "k", CAST("t22"."w" AS DOUBLE) AS "w", "t22"."vol" * CASE WHEN CAST((CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t22"."expiry") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE) < 0 THEN CAST(CHR(31) || ('LG#3') || CHR(31) AS DOUBLE) ELSE sqrt((CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t22"."expiry") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE))) END AS "sd", "t22"."notional" * "t24"."qd" AS "sc", 'LN' AS "model"
        FROM (
          SELECT "t7"."trade", "t7"."expiry", "t7"."k", "t7"."w", "t7"."notional", "t7"."vol", "t7"."spot", "t21"."qf", "t7"."dcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t7"."expiry") AS "qd_key"
          FROM (
            SELECT "t0"."trade", "t0"."expiry", "t0"."k", "t0"."w", "t0"."notional", "t0"."vol", "t2"."spot", "t6"."dcid", "t4"."fcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t0"."expiry") AS "qf_key"
            FROM "FXO" AS "t0"
            INNER DIRECTED JOIN (
              SELECT "t1"."pair" AS "sp", "t1"."spot" AS "spot"
              FROM "SPOTS" AS "t1"
            ) AS "t2" ON "t0"."pair" = "t2"."sp" FIRST("t2")
            INNER DIRECTED JOIN (
              SELECT "t3"."curve" AS "fcn", "t3"."cid" AS "fcid"
              FROM "CURVES" AS "t3"
            ) AS "t4" ON "t0"."fcurve" = "t4"."fcn" FIRST("t4")
            INNER DIRECTED JOIN (
              SELECT "t5"."curve" AS "dcn", "t5"."cid" AS "dcid"
              FROM "CURVES" AS "t5"
            ) AS "t6" ON "t0"."dcurve" = "t6"."dcn" FIRST("t6")
          ) AS "t7"
          INNER DIRECTED JOIN (
            SELECT "t20"."gkey" AS "qf_k", "t20"."df" AS "qf"
            FROM "__let1" AS "t20"
          ) AS "t21" ON "t7"."qf_key" = "t21"."qf_k" FIRST("t21")
        ) AS "t22"
        INNER DIRECTED JOIN (
          SELECT "t23"."gkey" AS "qd_k", "t23"."df" AS "qd"
          FROM "__let1" AS "t23"
        ) AS "t24" ON "t22"."qd_key" = "t24"."qd_k" FIRST("t24")
        UNION ALL
        SELECT "t105"."trade" AS "trade", "t105"."fwd" AS "f", "t107"."ck" AS "k", CAST("t107"."cw" AS DOUBLE) AS "w", "t107"."cvol" * CASE WHEN CAST((CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t105"."fixd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE) < 0 THEN CAST(CHR(31) || ('LG#4') || CHR(31) AS DOUBLE) ELSE sqrt((CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t105"."fixd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE))) END AS "sd", "t105"."nyf" * "t105"."qp" AS "sc", "t107"."cm" AS "model"
        FROM "__let7" AS "t105"
        INNER DIRECTED JOIN (
          SELECT "t106"."trade" AS "ct", "t106"."k" AS "ck", "t106"."w" AS "cw", "t106"."vol" AS "cvol", "t106"."model" AS "cm"
          FROM "CAPS" AS "t106"
        ) AS "t107" ON "t105"."trade" = "t107"."ct" FIRST("t107")
        UNION ALL
        SELECT "t108"."trade" AS "trade", CASE WHEN "t113"."ann" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t116"."fpv" AS DOUBLE) / CAST("t113"."ann" AS DOUBLE)) END AS "f", "t108"."k" AS "k", CAST("t108"."w" AS DOUBLE) AS "w", "t108"."vol" * CASE WHEN CAST((CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t108"."expiry") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE) < 0 THEN CAST(CHR(31) || ('LG#5') || CHR(31) AS DOUBLE) ELSE sqrt((CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t108"."expiry") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE))) END AS "sd", "t113"."ann" AS "sc", "t108"."model" AS "model"
        FROM "SWAPTIONS" AS "t108"
        INNER DIRECTED JOIN (
          SELECT "t110"."st" AS "st", SUM("t110"."notional" * "t110"."yf" * "t112"."qa") AS "ann"
          FROM (
            SELECT "t109"."st" AS "st", "t109"."notional" AS "notional", "t109"."pay" AS "pay", "t109"."yf" AS "yf", "t109"."dcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t109"."pay") AS "qa_key"
            FROM "__let6" AS "t109"
            WHERE "t109"."kind" = 'FIXED'
          ) AS "t110"
          INNER DIRECTED JOIN (
            SELECT "t111"."gkey" AS "qa_k", "t111"."df" AS "qa"
            FROM "__let1" AS "t111"
          ) AS "t112" ON "t110"."qa_key" = "t112"."qa_k" FIRST("t112")
          WHERE "t110"."pay" > DATE '2026-12-21'
          GROUP BY "t110"."st"
        ) AS "t113" ON "t108"."trade" = "t113"."st" FIRST("t113")
        INNER DIRECTED JOIN (
          SELECT "t114"."trade" AS "ft", SUM("t114"."nyf" * "t114"."fwd" * "t114"."qp") AS "fpv"
          FROM "__let7" AS "t114"
          GROUP BY "t114"."trade"
        ) AS "t116" ON "t108"."trade" = "t116"."ft" FIRST("t116")
      ) AS "t117"
    ) UNPIVOT ("__o" FOR "__c" IN ("__d")) AS "t117"
  ) UNPIVOT ("__o" FOR "__c" IN ("__d")) AS "t118"
) UNPIVOT ("__o" FOR "__c" IN ("__d")) AS "t119"
GROUP BY "t119"."trade"
ORDER BY "t119"."trade" NULLS LAST