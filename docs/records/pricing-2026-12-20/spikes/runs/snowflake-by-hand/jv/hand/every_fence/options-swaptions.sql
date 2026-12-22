WITH "__let0" AS (SELECT "t12"."ci" AS "ci", "t12"."k" AS "k", "t12"."d" AS "d", CASE WHEN DAYOFWEEKISO("t12"."d") <= 5 AND "t13"."hd" IS NULL THEN 1 ELSE 0 END AS "biz", DATE_PART(YEAR, "t12"."d") * 12 + DATE_PART(MONTH, "t12"."d") AS "ym", "t12"."ci" * 100000 + "t12"."k" AS "dk", "t12"."ci" * 100000 + SUM(CASE WHEN DAYOFWEEKISO("t12"."d") <= 5 AND "t13"."hd" IS NULL THEN 1 ELSE 0 END) OVER (PARTITION BY "t12"."ci" ORDER BY "t12"."k" NULLS LAST) AS "bk"
  FROM (
    SELECT 1 AS "__d", "t9"."cal" AS "cal", "t9"."ci" AS "ci", CAST("t11".VALUE AS BIGINT) AS "k", CAST(CAST(DATEADD(DAY, CAST("t11".VALUE AS BIGINT), DATE '2026-12-01') AS TIMESTAMP_NTZ) AS DATE) AS "d"
    FROM "CALS" AS "t9"
    CROSS JOIN LATERAL FLATTEN(INPUT => ARRAY_GENERATE_RANGE(0, 9000)) AS "t11"
  ) UNPIVOT ("__o" FOR "__c" IN ("__d")) AS "t12"
  LEFT OUTER JOIN "HOLIDAY" AS "t13" ON "t12"."cal" = "t13"."hcal" AND "t12"."d" = "t13"."hd"), "__let1" AS (SELECT "t17"."bk" AS "bkey", "t17"."d" AS "bt"
  FROM "__let0" AS "t17"
  WHERE "t17"."biz" = 1), "__let2" AS (SELECT "t24"."dk" AS "akey", "t24"."biz" AS "biz", "t24"."bk" AS "bk", "t24"."fol" AS "fol", "t24"."pre" AS "pre", CASE WHEN DATE_PART(MONTH, "t24"."fol") = DATE_PART(MONTH, "t24"."d") THEN "t24"."fol" ELSE "t24"."pre" END AS "mf", "t24"."eomb" AS "eomb", CASE WHEN "t24"."nf" IS NULL THEN 0 WHEN DATE_PART(MONTH, "t24"."nf") = DATE_PART(MONTH, "t24"."d") THEN 0 ELSE 1 END AS "beom"
  FROM (
    SELECT *, LEAD("t19"."fol") OVER (PARTITION BY "t16"."ci" ORDER BY "t16"."k" NULLS LAST) AS "nf"
    FROM (
      SELECT "t15".*, MAX("t15"."bk") OVER (PARTITION BY "t15"."ci", "t15"."ym") AS "mbk"
      FROM "__let0" AS "t15"
    ) AS "t16"
    INNER DIRECTED JOIN (
      SELECT "t18"."bkey" AS "fkey", "t18"."bt" AS "fol"
      FROM "__let1" AS "t18"
    ) AS "t19" ON "t19"."fkey" = "t16"."bk" + 1 - "t16"."biz" FIRST("t19")
    INNER DIRECTED JOIN (
      SELECT "t20"."bkey" AS "pkey", "t20"."bt" AS "pre"
      FROM "__let1" AS "t20"
    ) AS "t21" ON "t21"."pkey" = "t16"."bk" FIRST("t21")
    INNER DIRECTED JOIN (
      SELECT "t22"."bkey" AS "ekey", "t22"."bt" AS "eomb"
      FROM "__let1" AS "t22"
    ) AS "t23" ON "t23"."ekey" = "t16"."mbk" FIRST("t23")
  ) AS "t24"), "__let3" AS (SELECT "t27"."trade" AS "trade", "t27"."leg" AS "leg", "t27"."dir" AS "dir", "t27"."kind" AS "kind", "t27"."ccy" AS "ccy", "t27"."notional" AS "notional", "t27"."start_d" AS "start_d", "t27"."end_d" AS "end_d", "t27"."months" AS "months", "t27"."ci" AS "ci", "t27"."bdc" AS "bdc", "t27"."eom" AS "eom", "t27"."pci" AS "pci", "t27"."paylag" AS "paylag", "t27"."dc" AS "dc", "t27"."rate" AS "rate", "t27"."idx" AS "idx", "t27"."lookback" AS "lookback", "t27"."lockout" AS "lockout", "t27"."dcid" AS "dcid", CASE WHEN "t27"."bdc" = 'F' THEN "t27"."s_fol" WHEN "t27"."bdc" = 'P' THEN "t27"."s_pre" ELSE "t27"."s_mf" END AS "sa", CASE WHEN "t27"."bdc" = 'F' THEN "t29"."t_fol" WHEN "t27"."bdc" = 'P' THEN "t29"."t_pre" ELSE "t29"."t_mf" END AS "ta", "t29"."t_beom" AS "tbeom", CASE WHEN DATE_PART(MONTH, CAST(CAST(DATEADD(DAY, 1, "t27"."end_d") AS TIMESTAMP_NTZ) AS DATE)) = DATE_PART(MONTH, "t27"."end_d") THEN 0 ELSE 1 END AS "ceom"
  FROM (
    SELECT *, "t8"."ci" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t8"."end_d") AS "t_key"
    FROM (
      SELECT *, "t3"."ci" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t1"."start_d") AS "s_key"
      FROM "LEGS" AS "t1"
      INNER DIRECTED JOIN (
        SELECT "t2"."cal" AS "lc1", "t2"."ci" AS "ci"
        FROM "CALS" AS "t2"
      ) AS "t3" ON "t1"."cal" = "t3"."lc1" FIRST("t3")
      INNER DIRECTED JOIN (
        SELECT "t4"."cal" AS "lc2", "t4"."ci" AS "pci"
        FROM "CALS" AS "t4"
      ) AS "t5" ON "t1"."paycal" = "t5"."lc2" FIRST("t5")
      INNER DIRECTED JOIN (
        SELECT "t6"."curve" AS "dcn", "t6"."cid" AS "dcid"
        FROM "CURVES" AS "t6"
      ) AS "t7" ON "t7"."dcn" = CASE WHEN "t1"."ccy" = 'EUR' THEN 'EUR_D' ELSE 'USD_D' END FIRST("t7")
    ) AS "t8"
    INNER DIRECTED JOIN (
      SELECT "t25"."akey" AS "s_k", "t25"."fol" AS "s_fol", "t25"."pre" AS "s_pre", "t25"."mf" AS "s_mf"
      FROM "__let2" AS "t25"
    ) AS "t26" ON "t8"."s_key" = "t26"."s_k" FIRST("t26")
  ) AS "t27"
  INNER DIRECTED JOIN (
    SELECT 1 AS "__d", "t28"."akey" AS "t_k", "t28"."fol" AS "t_fol", "t28"."pre" AS "t_pre", "t28"."mf" AS "t_mf", "t28"."beom" AS "t_beom"
    FROM "__let2" AS "t28"
  ) UNPIVOT ("__o" FOR "__c" IN ("__d")) AS "t29" ON "t27"."t_key" = "t29"."t_k" FIRST("t29")), "__let4" AS (SELECT *, CASE WHEN "t47"."paylag" = 0 THEN CASE WHEN "t47"."bdc" = 'F' THEN "t49"."p_fol" WHEN "t47"."bdc" = 'P' THEN "t49"."p_pre" ELSE "t49"."p_mf" END ELSE "t51"."pl" END AS "pay", CASE WHEN "t47"."dc" = 'ACT_360' THEN (CAST(CAST(DATEDIFF(DAY, "t47"."s", "t47"."e") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) WHEN "t47"."dc" = 'ACT_365F' THEN (CAST(CAST(DATEDIFF(DAY, "t47"."s", "t47"."e") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) WHEN "t47"."dc" = '30_360' THEN (CAST(CAST(360 * (DATE_PART(YEAR, "t47"."e") - DATE_PART(YEAR, "t47"."s")) + 30 * (DATE_PART(MONTH, "t47"."e") - DATE_PART(MONTH, "t47"."s")) + (CASE WHEN DATE_PART(DAY, "t47"."e") = 31 AND CASE WHEN DATE_PART(DAY, "t47"."s") = 31 THEN 30 ELSE DATE_PART(DAY, "t47"."s") END = 30 THEN 30 ELSE DATE_PART(DAY, "t47"."e") END - CASE WHEN DATE_PART(DAY, "t47"."s") = 31 THEN 30 ELSE DATE_PART(DAY, "t47"."s") END) AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) WHEN "t47"."dc" = '30E_360' THEN (CAST(CAST(360 * (DATE_PART(YEAR, "t47"."e") - DATE_PART(YEAR, "t47"."s")) + 30 * (DATE_PART(MONTH, "t47"."e") - DATE_PART(MONTH, "t47"."s")) + (CASE WHEN DATE_PART(DAY, "t47"."e") = 31 THEN 30 ELSE DATE_PART(DAY, "t47"."e") END - CASE WHEN DATE_PART(DAY, "t47"."s") = 31 THEN 30 ELSE DATE_PART(DAY, "t47"."s") END) AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) ELSE CAST(DATE_PART(YEAR, "t47"."e") - DATE_PART(YEAR, "t47"."s") - 1 AS DOUBLE) + CASE WHEN CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "t47"."s"), 1, 1), date_from_parts(DATE_PART(YEAR, "t47"."s") + 1, 1, 1)) AS DOUBLE) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CAST(DATEDIFF(DAY, "t47"."s", date_from_parts(DATE_PART(YEAR, "t47"."s") + 1, 1, 1)) AS DOUBLE) AS DOUBLE) / CAST(CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "t47"."s"), 1, 1), date_from_parts(DATE_PART(YEAR, "t47"."s") + 1, 1, 1)) AS DOUBLE) AS DOUBLE)) END + CASE WHEN CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "t47"."e"), 1, 1), date_from_parts(DATE_PART(YEAR, "t47"."e") + 1, 1, 1)) AS DOUBLE) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "t47"."e"), 1, 1), "t47"."e") AS DOUBLE) AS DOUBLE) / CAST(CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "t47"."e"), 1, 1), date_from_parts(DATE_PART(YEAR, "t47"."e") + 1, 1, 1)) AS DOUBLE) AS DOUBLE)) END END AS "yf"
  FROM (
    SELECT *, "t46"."pci" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t45"."e") AS "p_key"
    FROM (
      SELECT "t44"."trade" AS "st", "t44"."leg" AS "sl", "t44"."sd" AS "s", "t44"."ed" AS "e"
      FROM (
        SELECT "t43".*, LEAD("t43"."sd") OVER (PARTITION BY "t43"."trade", "t43"."leg" ORDER BY "t43"."sd" NULLS LAST) AS "ed"
        FROM (
          SELECT "t40"."trade" AS "trade", "t40"."leg" AS "leg", "t40"."sd" AS "sd"
          FROM (
            SELECT *, CASE WHEN "t37"."bdc" = 'F' THEN "t37"."r_fol" WHEN "t37"."bdc" = 'P' THEN "t37"."r_pre" ELSE "t37"."r_mf" END AS "ra", CASE WHEN "t37"."eom" = 1 AND "t37"."tbeom" = 1 THEN CASE WHEN "t37"."bdc" = 'F' THEN "t39"."q_fol" WHEN "t37"."bdc" = 'P' THEN "t39"."q_pre" ELSE "t39"."q_mf" END WHEN "t37"."bdc" = 'F' THEN "t37"."r_fol" WHEN "t37"."bdc" = 'P' THEN "t37"."r_pre" ELSE "t37"."r_mf" END AS "sd", MAX("t37"."kk") OVER (PARTITION BY "t37"."trade", "t37"."leg") AS "km"
            FROM (
              SELECT *, "t34"."ci" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t34"."re") AS "q_key"
              FROM (
                SELECT "t31".*, CAST("t33".VALUE AS BIGINT) AS "k", CAST("t33".VALUE AS BIGINT) AS "kk", CAST(CAST(DATEADD(MONTH, 0 - CAST("t33".VALUE AS BIGINT) * "t31"."months", "t31"."end_d") AS TIMESTAMP_NTZ) AS DATE) AS "r0", CASE WHEN "t31"."eom" = 1 AND "t31"."ceom" = 1 THEN CAST(CAST(DATEADD(DAY, -1, CAST(CAST(DATEADD(MONTH, 1, CAST(DATE_TRUNC('month', CAST(CAST(DATEADD(MONTH, 0 - CAST("t33".VALUE AS BIGINT) * "t31"."months", "t31"."end_d") AS TIMESTAMP_NTZ) AS DATE)) AS DATE)) AS TIMESTAMP_NTZ) AS DATE)) AS TIMESTAMP_NTZ) AS DATE) ELSE CAST(CAST(DATEADD(MONTH, 0 - CAST("t33".VALUE AS BIGINT) * "t31"."months", "t31"."end_d") AS TIMESTAMP_NTZ) AS DATE) END AS "rd", CAST(CAST(DATEADD(DAY, -1, CAST(CAST(DATEADD(MONTH, 1, CAST(DATE_TRUNC('month', CASE WHEN "t31"."eom" = 1 AND "t31"."ceom" = 1 THEN CAST(CAST(DATEADD(DAY, -1, CAST(CAST(DATEADD(MONTH, 1, CAST(DATE_TRUNC('month', CAST(CAST(DATEADD(MONTH, 0 - CAST("t33".VALUE AS BIGINT) * "t31"."months", "t31"."end_d") AS TIMESTAMP_NTZ) AS DATE)) AS DATE)) AS TIMESTAMP_NTZ) AS DATE)) AS TIMESTAMP_NTZ) AS DATE) ELSE CAST(CAST(DATEADD(MONTH, 0 - CAST("t33".VALUE AS BIGINT) * "t31"."months", "t31"."end_d") AS TIMESTAMP_NTZ) AS DATE) END) AS DATE)) AS TIMESTAMP_NTZ) AS DATE)) AS TIMESTAMP_NTZ) AS DATE) AS "re", "t31"."ci" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', CASE WHEN "t31"."eom" = 1 AND "t31"."ceom" = 1 THEN CAST(CAST(DATEADD(DAY, -1, CAST(CAST(DATEADD(MONTH, 1, CAST(DATE_TRUNC('month', CAST(CAST(DATEADD(MONTH, 0 - CAST("t33".VALUE AS BIGINT) * "t31"."months", "t31"."end_d") AS TIMESTAMP_NTZ) AS DATE)) AS DATE)) AS TIMESTAMP_NTZ) AS DATE)) AS TIMESTAMP_NTZ) AS DATE) ELSE CAST(CAST(DATEADD(MONTH, 0 - CAST("t33".VALUE AS BIGINT) * "t31"."months", "t31"."end_d") AS TIMESTAMP_NTZ) AS DATE) END) AS "r_key"
                FROM (
                  SELECT "t30".*, CAST(floor(CASE WHEN CAST("t30"."months" AS DOUBLE) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CAST((DATE_PART(YEAR, "t30"."end_d") - DATE_PART(YEAR, "t30"."start_d")) * 12 + (DATE_PART(MONTH, "t30"."end_d") - DATE_PART(MONTH, "t30"."start_d")) AS DOUBLE) AS DOUBLE) / CAST(CAST("t30"."months" AS DOUBLE) AS DOUBLE)) END) AS BIGINT) + 2 AS "nk"
                  FROM "__let3" AS "t30"
                ) AS "t31"
                CROSS JOIN LATERAL FLATTEN(INPUT => ARRAY_GENERATE_RANGE(1, "t31"."nk" + 1)) AS "t33"
                WHERE CASE WHEN "t31"."eom" = 1 AND "t31"."ceom" = 1 THEN CAST(CAST(DATEADD(DAY, -1, CAST(CAST(DATEADD(MONTH, 1, CAST(DATE_TRUNC('month', CAST(CAST(DATEADD(MONTH, 0 - CAST("t33".VALUE AS BIGINT) * "t31"."months", "t31"."end_d") AS TIMESTAMP_NTZ) AS DATE)) AS DATE)) AS TIMESTAMP_NTZ) AS DATE)) AS TIMESTAMP_NTZ) AS DATE) ELSE CAST(CAST(DATEADD(MONTH, 0 - CAST("t33".VALUE AS BIGINT) * "t31"."months", "t31"."end_d") AS TIMESTAMP_NTZ) AS DATE) END >= "t31"."start_d"
              ) AS "t34"
              INNER DIRECTED JOIN (
                SELECT "t35"."akey" AS "r_k", "t35"."fol" AS "r_fol", "t35"."pre" AS "r_pre", "t35"."mf" AS "r_mf"
                FROM "__let2" AS "t35"
              ) AS "t36" ON "t34"."r_key" = "t36"."r_k" FIRST("t36")
            ) AS "t37"
            INNER DIRECTED JOIN (
              SELECT "t38"."akey" AS "q_k", "t38"."fol" AS "q_fol", "t38"."pre" AS "q_pre", "t38"."mf" AS "q_mf"
              FROM "__let2" AS "t38"
            ) AS "t39" ON "t37"."q_key" = "t39"."q_k" FIRST("t39")
          ) AS "t40"
          WHERE "t40"."kk" < "t40"."km" OR ("t40"."ra" IS DISTINCT FROM "t40"."sa")
          UNION ALL
          SELECT "t41"."trade" AS "trade", "t41"."leg" AS "leg", "t41"."ta" AS "sd"
          FROM "__let3" AS "t41"
          UNION ALL
          SELECT "t42"."trade" AS "trade", "t42"."leg" AS "leg", "t42"."sa" AS "sd"
          FROM "__let3" AS "t42"
        ) AS "t43"
        QUALIFY LEAD("t43"."sd") OVER (PARTITION BY "t43"."trade", "t43"."leg" ORDER BY "t43"."sd" NULLS LAST) IS NOT NULL
      ) AS "t44"
    ) AS "t45"
    INNER DIRECTED JOIN "__let3" AS "t46" ON "t45"."st" = "t46"."trade" AND "t45"."sl" = "t46"."leg" FIRST("t46")
  ) AS "t47"
  INNER DIRECTED JOIN (
    SELECT "t48"."akey" AS "p_k", "t48"."bk" AS "p_bk", "t48"."fol" AS "p_fol", "t48"."pre" AS "p_pre", "t48"."mf" AS "p_mf"
    FROM "__let2" AS "t48"
  ) AS "t49" ON "t47"."p_key" = "t49"."p_k" FIRST("t49")
  INNER DIRECTED JOIN (
    SELECT "t50"."bkey" AS "pl_n", "t50"."bt" AS "pl"
    FROM "__let1" AS "t50"
  ) AS "t51" ON "t51"."pl_n" = "t49"."p_bk" + "t47"."paylag" FIRST("t51")), "__let5" AS (SELECT *, (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t60"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) AS "t", "t60"."z" * (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t60"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) AS "y", LAG((CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t60"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE))) OVER (PARTITION BY "t60"."curve" ORDER BY (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t60"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) NULLS LAST) AS "t0", LAG("t60"."z") OVER (PARTITION BY "t60"."curve" ORDER BY (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t60"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) NULLS LAST) AS "z0", LAG("t60"."z" * (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t60"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE))) OVER (PARTITION BY "t60"."curve" ORDER BY (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t60"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) NULLS LAST) AS "y0", LEAD((CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t60"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE))) OVER (PARTITION BY "t60"."curve" ORDER BY (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t60"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) NULLS LAST) AS "tn"
  FROM (
    SELECT "t58"."curve" AS "curve", "t58"."kd" AS "kd", "t58"."z" AS "z"
    FROM "KNOTS" AS "t58"
    UNION ALL
    SELECT "t59"."curve" AS "curve", DATE '2026-12-21' AS "kd", "t59"."z" AS "z"
    FROM "KNOTS" AS "t59"
    WHERE "t59"."pillar" = '1W'
  ) AS "t60"
  INNER DIRECTED JOIN (
    SELECT "t61"."curve" AS "cc", "t61"."interp" AS "interp", "t61"."extrap" AS "extrap"
    FROM "CURVES" AS "t61"
  ) AS "t62" ON "t60"."curve" = "t62"."cc" FIRST("t62")), "__let6" AS (SELECT "t57"."gkey" AS "gkey", exp(CAST(0.0 AS NUMBER(1,1)) - CASE WHEN "t65"."kind" = 'E' THEN "t65"."ya" + "t65"."sl" * ("t57"."t" - "t65"."a") WHEN "t65"."interp" = 'LINEAR_ZERO' THEN ("t65"."za" + ("t65"."zb" - "t65"."za") * CASE WHEN "t65"."b" - "t65"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t57"."t" - "t65"."a" AS DOUBLE) / CAST("t65"."b" - "t65"."a" AS DOUBLE)) END) * "t57"."t" ELSE "t65"."ya" + ("t65"."yb" - "t65"."ya") * CASE WHEN "t65"."b" - "t65"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t57"."t" - "t65"."a" AS DOUBLE) / CAST("t65"."b" - "t65"."a" AS DOUBLE)) END END) AS "df"
  FROM (
    SELECT 1 AS "__d", "t54"."curve" AS "gc", "t54"."cid" * 100000 + CAST("t56".VALUE AS BIGINT) AS "gkey", (CAST(CAST(CAST("t56".VALUE AS BIGINT) AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) AS "t"
    FROM "CURVES" AS "t54"
    CROSS JOIN LATERAL FLATTEN(INPUT => ARRAY_GENERATE_RANGE(0, 8600)) AS "t56"
  ) UNPIVOT ("__o" FOR "__c" IN ("__d")) AS "t57"
  INNER DIRECTED JOIN (
    SELECT 1 AS "__d", "t65".*
    FROM (
      SELECT "t63"."curve" AS "sc", "t63"."interp" AS "interp", 'I' AS "kind", "t63"."t0" AS "a", "t63"."t" AS "b", "t63"."z0" AS "za", "t63"."z" AS "zb", "t63"."y0" AS "ya", "t63"."y" AS "yb", CAST(0.0 AS NUMBER(1,1)) AS "sl"
      FROM "__let5" AS "t63"
      WHERE "t63"."t0" IS NOT NULL
      UNION ALL
      SELECT "t64"."curve" AS "sc", "t64"."interp" AS "interp", 'E' AS "kind", "t64"."t" AS "a", CAST(1000000.0 AS NUMBER(8,1)) AS "b", "t64"."z" AS "za", "t64"."z" AS "zb", "t64"."y" AS "ya", "t64"."y" AS "yb", CASE WHEN "t64"."extrap" = 'FLAT_ZERO' THEN "t64"."z" WHEN "t64"."interp" = 'LINEAR_ZERO' THEN "t64"."z" + "t64"."t" * CASE WHEN "t64"."t" - "t64"."t0" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t64"."z" - "t64"."z0" AS DOUBLE) / CAST("t64"."t" - "t64"."t0" AS DOUBLE)) END WHEN "t64"."t" - "t64"."t0" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t64"."y" - "t64"."y0" AS DOUBLE) / CAST("t64"."t" - "t64"."t0" AS DOUBLE)) END AS "sl"
      FROM "__let5" AS "t64"
      WHERE "t64"."tn" IS NULL
    ) AS "t65"
  ) UNPIVOT ("__o" FOR "__c" IN ("__d")) AS "t65" ON "t57"."gc" = "t65"."sc" AND "t57"."t" >= "t65"."a" AND "t57"."t" <= "t65"."b" AND ("t57"."t" > "t65"."a" OR "t65"."a" = CAST(0.0 AS NUMBER(1,1))) FIRST("t65"))
SELECT "t0"."trade" AS "trade", "t68"."ann" AS "ann", CASE WHEN "t68"."ann" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t99"."fpv" AS DOUBLE) / CAST("t68"."ann" AS DOUBLE)) END AS "f"
FROM "SWAPTIONS" AS "t0"
INNER DIRECTED JOIN (
  SELECT 1 AS "__d", "t53"."st" AS "st", SUM("t53"."notional" * "t53"."yf" * "t67"."qa") AS "ann"
  FROM (
    SELECT 1 AS "__d", "t52"."st" AS "st", "t52"."notional" AS "notional", "t52"."pay" AS "pay", "t52"."yf" AS "yf", "t52"."dcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t52"."pay") AS "qa_key"
    FROM "__let4" AS "t52"
    WHERE "t52"."kind" = 'FIXED'
  ) UNPIVOT ("__o" FOR "__c" IN ("__d")) AS "t53"
  INNER DIRECTED JOIN (
    SELECT 1 AS "__d", "t66"."gkey" AS "qa_k", "t66"."df" AS "qa"
    FROM "__let6" AS "t66"
  ) UNPIVOT ("__o" FOR "__c" IN ("__d")) AS "t67" ON "t53"."qa_key" = "t67"."qa_k" FIRST("t67")
  WHERE "t53"."pay" > DATE '2026-12-21'
  GROUP BY "t53"."st"
) UNPIVOT ("__o" FOR "__c" IN ("__d")) AS "t68" ON "t0"."trade" = "t68"."st" FIRST("t68")
INNER DIRECTED JOIN (
  SELECT 1 AS "__d", "t95"."st" AS "ft", SUM("t95"."notional" * "t95"."yf" * CASE WHEN (CAST(CAST(DATEDIFF(DAY, "t95"."v", "t95"."mat") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CASE WHEN "t95"."qm" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t95"."qv" AS DOUBLE) / CAST("t95"."qm" AS DOUBLE)) END - CAST(1.0 AS NUMBER(2,1)) AS DOUBLE) / CAST((CAST(CAST(DATEDIFF(DAY, "t95"."v", "t95"."mat") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE)) END * "t97"."qp") AS "fpv"
  FROM (
    SELECT *, "t92"."dcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t92"."pay") AS "qp_key"
    FROM (
      SELECT *, "t89"."pcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t89"."mat") AS "qm_key"
      FROM (
        SELECT *, "t86"."pcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t86"."v") AS "qv_key"
        FROM (
          SELECT *, CASE WHEN "t83"."ieom" = 1 AND "t83"."j_beom" = 1 THEN "t85"."m_eomb" WHEN "t83"."ibdc" = 'F' THEN "t85"."m_fol" WHEN "t83"."ibdc" = 'P' THEN "t85"."m_pre" ELSE "t85"."m_mf" END AS "mat"
          FROM (
            SELECT *, "t80"."ici" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t80"."v3") AS "m_key"
            FROM (
              SELECT *, "t79"."i_fol" AS "v", CAST(CAST(DATEADD(MONTH, "t77"."tenor", "t79"."i_fol") AS TIMESTAMP_NTZ) AS DATE) AS "v3", "t77"."ici" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t79"."i_fol") AS "j_key"
              FROM (
                SELECT *, "t76"."ici" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t70"."s") AS "i_key"
                FROM (
                  SELECT *
                  FROM "__let4" AS "t69"
                  WHERE "t69"."kind" = 'IBOR'
                ) AS "t70"
                INNER DIRECTED JOIN (
                  SELECT "t71"."idx" AS "ix", "t71"."tenor" AS "tenor", "t73"."ici" AS "ici", "t71"."ibdc" AS "ibdc", "t71"."ieom" AS "ieom", "t75"."pcid" AS "pcid"
                  FROM "INDICES" AS "t71"
                  INNER DIRECTED JOIN (
                    SELECT 1 AS "__d", "t72"."cal" AS "ixc", "t72"."ci" AS "ici"
                    FROM "CALS" AS "t72"
                  ) UNPIVOT ("__o" FOR "__c" IN ("__d")) AS "t73" ON "t71"."icl" = "t73"."ixc" FIRST("t73")
                  INNER DIRECTED JOIN (
                    SELECT 1 AS "__d", "t74"."curve" AS "ixp", "t74"."cid" AS "pcid"
                    FROM "CURVES" AS "t74"
                  ) UNPIVOT ("__o" FOR "__c" IN ("__d")) AS "t75" ON "t71"."pcurve" = "t75"."ixp" FIRST("t75")
                ) AS "t76" ON "t70"."idx" = "t76"."ix" FIRST("t76")
              ) AS "t77"
              INNER DIRECTED JOIN (
                SELECT "t78"."akey" AS "i_k", "t78"."fol" AS "i_fol", "t78"."bk" AS "i_bk", "t78"."biz" AS "i_biz"
                FROM "__let2" AS "t78"
              ) AS "t79" ON "t77"."i_key" = "t79"."i_k" FIRST("t79")
            ) AS "t80"
            INNER DIRECTED JOIN (
              SELECT "t81"."akey" AS "j_k", "t81"."beom" AS "j_beom"
              FROM "__let2" AS "t81"
            ) AS "t82" ON "t80"."j_key" = "t82"."j_k" FIRST("t82")
          ) AS "t83"
          INNER DIRECTED JOIN (
            SELECT "t84"."akey" AS "m_k", "t84"."fol" AS "m_fol", "t84"."pre" AS "m_pre", "t84"."mf" AS "m_mf", "t84"."eomb" AS "m_eomb"
            FROM "__let2" AS "t84"
          ) AS "t85" ON "t83"."m_key" = "t85"."m_k" FIRST("t85")
        ) AS "t86"
        INNER DIRECTED JOIN (
          SELECT "t87"."bkey" AS "fixd_n", "t87"."bt" AS "fixd"
          FROM "__let1" AS "t87"
        ) AS "t88" ON "t88"."fixd_n" = "t86"."i_bk" - 1 - "t86"."i_biz" FIRST("t88")
      ) AS "t89"
      INNER DIRECTED JOIN (
        SELECT "t90"."gkey" AS "qv_k", "t90"."df" AS "qv"
        FROM "__let6" AS "t90"
      ) AS "t91" ON "t89"."qv_key" = "t91"."qv_k" FIRST("t91")
    ) AS "t92"
    INNER DIRECTED JOIN (
      SELECT "t93"."gkey" AS "qm_k", "t93"."df" AS "qm"
      FROM "__let6" AS "t93"
    ) AS "t94" ON "t92"."qm_key" = "t94"."qm_k" FIRST("t94")
  ) AS "t95"
  INNER DIRECTED JOIN (
    SELECT 1 AS "__d", "t96"."gkey" AS "qp_k", "t96"."df" AS "qp"
    FROM "__let6" AS "t96"
  ) UNPIVOT ("__o" FOR "__c" IN ("__d")) AS "t97" ON "t95"."qp_key" = "t97"."qp_k" FIRST("t97")
  WHERE "t95"."pay" > DATE '2026-12-21'
  GROUP BY "t95"."st"
) UNPIVOT ("__o" FOR "__c" IN ("__d")) AS "t99" ON "t0"."trade" = "t99"."ft" FIRST("t99")
ORDER BY "t0"."trade" NULLS LAST