WITH "__let0" AS (SELECT "t11"."ci" AS "ci", "t11"."k" AS "k", "t11"."d" AS "d", CASE WHEN DAYOFWEEKISO("t11"."d") <= 5 AND "t12"."hd" IS NULL THEN 1 ELSE 0 END AS "biz", DATE_PART(YEAR, "t11"."d") * 12 + DATE_PART(MONTH, "t11"."d") AS "ym", "t11"."ci" * 100000 + "t11"."k" AS "dk", "t11"."ci" * 100000 + SUM(CASE WHEN DAYOFWEEKISO("t11"."d") <= 5 AND "t12"."hd" IS NULL THEN 1 ELSE 0 END) OVER (PARTITION BY "t11"."ci" ORDER BY "t11"."k" NULLS LAST) AS "bk"
  FROM (
    SELECT "t8"."cal" AS "cal", "t8"."ci" AS "ci", CAST("t10".VALUE AS BIGINT) AS "k", CAST(CAST(DATEADD(DAY, CAST("t10".VALUE AS BIGINT), DATE '2026-12-01') AS TIMESTAMP_NTZ) AS DATE) AS "d"
    FROM "CALS" AS "t8"
    CROSS JOIN LATERAL FLATTEN(INPUT => ARRAY_GENERATE_RANGE(0, 9000)) AS "t10"
  ) AS "t11"
  LEFT OUTER JOIN "HOLIDAY" AS "t12" ON "t11"."cal" = "t12"."hcal" AND "t11"."d" = "t12"."hd"), "__let1" AS (SELECT "t16"."bk" AS "bkey", "t16"."d" AS "bt"
  FROM "__let0" AS "t16"
  WHERE "t16"."biz" = 1), "__let2" AS (SELECT "t23"."dk" AS "akey", "t23"."biz" AS "biz", "t23"."bk" AS "bk", "t23"."fol" AS "fol", "t23"."pre" AS "pre", CASE WHEN DATE_PART(MONTH, "t23"."fol") = DATE_PART(MONTH, "t23"."d") THEN "t23"."fol" ELSE "t23"."pre" END AS "mf", "t23"."eomb" AS "eomb", CASE WHEN "t23"."nf" IS NULL THEN 0 WHEN DATE_PART(MONTH, "t23"."nf") = DATE_PART(MONTH, "t23"."d") THEN 0 ELSE 1 END AS "beom"
  FROM (
    SELECT "t15"."d", "t15"."biz", "t15"."dk", "t15"."bk", "t18"."fol", "t20"."pre", "t22"."eomb", LEAD("t18"."fol") OVER (PARTITION BY "t15"."ci" ORDER BY "t15"."k" NULLS LAST) AS "nf"
    FROM (
      SELECT "t14"."ci", "t14"."k", "t14"."d", "t14"."biz", "t14"."dk", "t14"."bk", MAX("t14"."bk") OVER (PARTITION BY "t14"."ci", "t14"."ym") AS "mbk"
      FROM "__let0" AS "t14"
    ) AS "t15"
    INNER DIRECTED JOIN (
      SELECT "t17"."bkey" AS "fkey", "t17"."bt" AS "fol"
      FROM "__let1" AS "t17"
    ) AS "t18" ON "t18"."fkey" = "t15"."bk" + 1 - "t15"."biz" FIRST("t18")
    INNER DIRECTED JOIN (
      SELECT "t19"."bkey" AS "pkey", "t19"."bt" AS "pre"
      FROM "__let1" AS "t19"
    ) AS "t20" ON "t20"."pkey" = "t15"."bk" FIRST("t20")
    INNER DIRECTED JOIN (
      SELECT "t21"."bkey" AS "ekey", "t21"."bt" AS "eomb"
      FROM "__let1" AS "t21"
    ) AS "t22" ON "t22"."ekey" = "t15"."mbk" FIRST("t22")
  ) AS "t23"), "__let3" AS (SELECT "t26"."trade" AS "trade", "t26"."leg" AS "leg", "t26"."dir" AS "dir", "t26"."kind" AS "kind", "t26"."notional" AS "notional", "t26"."start_d" AS "start_d", "t26"."end_d" AS "end_d", "t26"."months" AS "months", "t26"."ci" AS "ci", "t26"."bdc" AS "bdc", "t26"."eom" AS "eom", "t26"."pci" AS "pci", "t26"."paylag" AS "paylag", "t26"."dc" AS "dc", "t26"."rate" AS "rate", "t26"."idx" AS "idx", "t26"."lookback" AS "lookback", "t26"."lockout" AS "lockout", "t26"."dcid" AS "dcid", CASE WHEN "t26"."bdc" = 'F' THEN "t26"."s_fol" WHEN "t26"."bdc" = 'P' THEN "t26"."s_pre" ELSE "t26"."s_mf" END AS "sa", CASE WHEN "t26"."bdc" = 'F' THEN "t28"."t_fol" WHEN "t26"."bdc" = 'P' THEN "t28"."t_pre" ELSE "t28"."t_mf" END AS "ta", "t28"."t_beom" AS "tbeom", CASE WHEN DATE_PART(MONTH, CAST(CAST(DATEADD(DAY, 1, "t26"."end_d") AS TIMESTAMP_NTZ) AS DATE)) = DATE_PART(MONTH, "t26"."end_d") THEN 0 ELSE 1 END AS "ceom"
  FROM (
    SELECT "t7"."trade", "t7"."leg", "t7"."dir", "t7"."kind", "t7"."notional", "t7"."start_d", "t7"."end_d", "t7"."months", "t7"."bdc", "t7"."eom", "t7"."paylag", "t7"."dc", "t7"."rate", "t7"."idx", "t7"."lookback", "t7"."lockout", "t7"."ci", "t7"."pci", "t7"."dcid", "t25"."s_fol", "t25"."s_pre", "t25"."s_mf", "t7"."ci" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t7"."end_d") AS "t_key"
    FROM (
      SELECT "t0"."trade", "t0"."leg", "t0"."dir", "t0"."kind", "t0"."notional", "t0"."start_d", "t0"."end_d", "t0"."months", "t0"."bdc", "t0"."eom", "t0"."paylag", "t0"."dc", "t0"."rate", "t0"."idx", "t0"."lookback", "t0"."lockout", "t2"."ci", "t4"."pci", "t6"."dcid", "t2"."ci" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t0"."start_d") AS "s_key"
      FROM "LEGS" AS "t0"
      INNER DIRECTED JOIN (
        SELECT "t1"."cal" AS "lc1", "t1"."ci" AS "ci"
        FROM "CALS" AS "t1"
      ) AS "t2" ON "t0"."cal" = "t2"."lc1" FIRST("t2")
      INNER DIRECTED JOIN (
        SELECT "t3"."cal" AS "lc2", "t3"."ci" AS "pci"
        FROM "CALS" AS "t3"
      ) AS "t4" ON "t0"."paycal" = "t4"."lc2" FIRST("t4")
      INNER DIRECTED JOIN (
        SELECT "t5"."curve" AS "dcn", "t5"."cid" AS "dcid"
        FROM "CURVES" AS "t5"
      ) AS "t6" ON "t6"."dcn" = CASE WHEN "t0"."ccy" = 'EUR' THEN 'EUR_D' ELSE 'USD_D' END FIRST("t6")
    ) AS "t7"
    INNER DIRECTED JOIN (
      SELECT "t24"."akey" AS "s_k", "t24"."fol" AS "s_fol", "t24"."pre" AS "s_pre", "t24"."mf" AS "s_mf"
      FROM "__let2" AS "t24"
    ) AS "t25" ON "t7"."s_key" = "t25"."s_k" FIRST("t25")
  ) AS "t26"
  INNER DIRECTED JOIN (
    SELECT "t27"."akey" AS "t_k", "t27"."fol" AS "t_fol", "t27"."pre" AS "t_pre", "t27"."mf" AS "t_mf", "t27"."beom" AS "t_beom"
    FROM "__let2" AS "t27"
  ) AS "t28" ON "t26"."t_key" = "t28"."t_k" FIRST("t28")), "__let4" AS (SELECT "t46"."st", "t46"."sl", "t46"."s", "t46"."e", "t46"."dir", "t46"."kind", "t46"."notional", "t46"."rate", "t46"."idx", "t46"."lookback", "t46"."lockout", "t46"."dcid", CASE WHEN "t46"."paylag" = 0 THEN CASE WHEN "t46"."bdc" = 'F' THEN "t48"."p_fol" WHEN "t46"."bdc" = 'P' THEN "t48"."p_pre" ELSE "t48"."p_mf" END ELSE "t50"."pl" END AS "pay", CASE WHEN "t46"."dc" = 'ACT_360' THEN (CAST(CAST(DATEDIFF(DAY, "t46"."s", "t46"."e") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) WHEN "t46"."dc" = 'ACT_365F' THEN (CAST(CAST(DATEDIFF(DAY, "t46"."s", "t46"."e") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) WHEN "t46"."dc" = '30_360' THEN (CAST(CAST(360 * (DATE_PART(YEAR, "t46"."e") - DATE_PART(YEAR, "t46"."s")) + 30 * (DATE_PART(MONTH, "t46"."e") - DATE_PART(MONTH, "t46"."s")) + (CASE WHEN DATE_PART(DAY, "t46"."e") = 31 AND CASE WHEN DATE_PART(DAY, "t46"."s") = 31 THEN 30 ELSE DATE_PART(DAY, "t46"."s") END = 30 THEN 30 ELSE DATE_PART(DAY, "t46"."e") END - CASE WHEN DATE_PART(DAY, "t46"."s") = 31 THEN 30 ELSE DATE_PART(DAY, "t46"."s") END) AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) WHEN "t46"."dc" = '30E_360' THEN (CAST(CAST(360 * (DATE_PART(YEAR, "t46"."e") - DATE_PART(YEAR, "t46"."s")) + 30 * (DATE_PART(MONTH, "t46"."e") - DATE_PART(MONTH, "t46"."s")) + (CASE WHEN DATE_PART(DAY, "t46"."e") = 31 THEN 30 ELSE DATE_PART(DAY, "t46"."e") END - CASE WHEN DATE_PART(DAY, "t46"."s") = 31 THEN 30 ELSE DATE_PART(DAY, "t46"."s") END) AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) ELSE CAST(DATE_PART(YEAR, "t46"."e") - DATE_PART(YEAR, "t46"."s") - 1 AS DOUBLE) + CASE WHEN CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "t46"."s"), 1, 1), date_from_parts(DATE_PART(YEAR, "t46"."s") + 1, 1, 1)) AS DOUBLE) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CAST(DATEDIFF(DAY, "t46"."s", date_from_parts(DATE_PART(YEAR, "t46"."s") + 1, 1, 1)) AS DOUBLE) AS DOUBLE) / CAST(CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "t46"."s"), 1, 1), date_from_parts(DATE_PART(YEAR, "t46"."s") + 1, 1, 1)) AS DOUBLE) AS DOUBLE)) END + CASE WHEN CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "t46"."e"), 1, 1), date_from_parts(DATE_PART(YEAR, "t46"."e") + 1, 1, 1)) AS DOUBLE) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "t46"."e"), 1, 1), "t46"."e") AS DOUBLE) AS DOUBLE) / CAST(CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "t46"."e"), 1, 1), date_from_parts(DATE_PART(YEAR, "t46"."e") + 1, 1, 1)) AS DOUBLE) AS DOUBLE)) END END AS "yf"
  FROM (
    SELECT "t44"."st", "t44"."sl", "t44"."s", "t44"."e", "t45"."dir", "t45"."kind", "t45"."notional", "t45"."bdc", "t45"."paylag", "t45"."dc", "t45"."rate", "t45"."idx", "t45"."lookback", "t45"."lockout", "t45"."dcid", "t45"."pci" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t44"."e") AS "p_key"
    FROM (
      SELECT "t43"."trade" AS "st", "t43"."leg" AS "sl", "t43"."sd" AS "s", "t43"."ed" AS "e"
      FROM (
        SELECT "t42"."trade", "t42"."leg", "t42"."sd", LEAD("t42"."sd") OVER (PARTITION BY "t42"."trade", "t42"."leg" ORDER BY "t42"."sd" NULLS LAST) AS "ed"
        FROM (
          SELECT 1 AS "__d", "t42".*
          FROM (
            SELECT "t39"."trade" AS "trade", "t39"."leg" AS "leg", "t39"."sd" AS "sd"
            FROM (
              SELECT "t36"."trade", "t36"."leg", "t36"."sa", "t36"."kk", CASE WHEN "t36"."bdc" = 'F' THEN "t36"."r_fol" WHEN "t36"."bdc" = 'P' THEN "t36"."r_pre" ELSE "t36"."r_mf" END AS "ra", CASE WHEN "t36"."eom" = 1 AND "t36"."tbeom" = 1 THEN CASE WHEN "t36"."bdc" = 'F' THEN "t38"."q_fol" WHEN "t36"."bdc" = 'P' THEN "t38"."q_pre" ELSE "t38"."q_mf" END WHEN "t36"."bdc" = 'F' THEN "t36"."r_fol" WHEN "t36"."bdc" = 'P' THEN "t36"."r_pre" ELSE "t36"."r_mf" END AS "sd", MAX("t36"."kk") OVER (PARTITION BY "t36"."trade", "t36"."leg") AS "km"
              FROM (
                SELECT "t33"."trade", "t33"."leg", "t33"."bdc", "t33"."eom", "t33"."sa", "t33"."tbeom", "t33"."kk", "t35"."r_fol", "t35"."r_pre", "t35"."r_mf", "t33"."ci" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t33"."re") AS "q_key"
                FROM (
                  SELECT "t30"."trade", "t30"."leg", "t30"."ci", "t30"."bdc", "t30"."eom", "t30"."sa", "t30"."tbeom", CAST("t32".VALUE AS BIGINT) AS "kk", CAST(CAST(DATEADD(MONTH, 0 - CAST("t32".VALUE AS BIGINT) * "t30"."months", "t30"."end_d") AS TIMESTAMP_NTZ) AS DATE) AS "r0", CASE WHEN "t30"."eom" = 1 AND "t30"."ceom" = 1 THEN CAST(CAST(DATEADD(DAY, -1, CAST(CAST(DATEADD(MONTH, 1, CAST(DATE_TRUNC('month', CAST(CAST(DATEADD(MONTH, 0 - CAST("t32".VALUE AS BIGINT) * "t30"."months", "t30"."end_d") AS TIMESTAMP_NTZ) AS DATE)) AS DATE)) AS TIMESTAMP_NTZ) AS DATE)) AS TIMESTAMP_NTZ) AS DATE) ELSE CAST(CAST(DATEADD(MONTH, 0 - CAST("t32".VALUE AS BIGINT) * "t30"."months", "t30"."end_d") AS TIMESTAMP_NTZ) AS DATE) END AS "rd", CAST(CAST(DATEADD(DAY, -1, CAST(CAST(DATEADD(MONTH, 1, CAST(DATE_TRUNC('month', CASE WHEN "t30"."eom" = 1 AND "t30"."ceom" = 1 THEN CAST(CAST(DATEADD(DAY, -1, CAST(CAST(DATEADD(MONTH, 1, CAST(DATE_TRUNC('month', CAST(CAST(DATEADD(MONTH, 0 - CAST("t32".VALUE AS BIGINT) * "t30"."months", "t30"."end_d") AS TIMESTAMP_NTZ) AS DATE)) AS DATE)) AS TIMESTAMP_NTZ) AS DATE)) AS TIMESTAMP_NTZ) AS DATE) ELSE CAST(CAST(DATEADD(MONTH, 0 - CAST("t32".VALUE AS BIGINT) * "t30"."months", "t30"."end_d") AS TIMESTAMP_NTZ) AS DATE) END) AS DATE)) AS TIMESTAMP_NTZ) AS DATE)) AS TIMESTAMP_NTZ) AS DATE) AS "re", "t30"."ci" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', CASE WHEN "t30"."eom" = 1 AND "t30"."ceom" = 1 THEN CAST(CAST(DATEADD(DAY, -1, CAST(CAST(DATEADD(MONTH, 1, CAST(DATE_TRUNC('month', CAST(CAST(DATEADD(MONTH, 0 - CAST("t32".VALUE AS BIGINT) * "t30"."months", "t30"."end_d") AS TIMESTAMP_NTZ) AS DATE)) AS DATE)) AS TIMESTAMP_NTZ) AS DATE)) AS TIMESTAMP_NTZ) AS DATE) ELSE CAST(CAST(DATEADD(MONTH, 0 - CAST("t32".VALUE AS BIGINT) * "t30"."months", "t30"."end_d") AS TIMESTAMP_NTZ) AS DATE) END) AS "r_key"
                  FROM (
                    SELECT "t29"."trade", "t29"."leg", "t29"."start_d", "t29"."end_d", "t29"."months", "t29"."ci", "t29"."bdc", "t29"."eom", "t29"."sa", "t29"."tbeom", "t29"."ceom", CAST(floor(CASE WHEN CAST("t29"."months" AS DOUBLE) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CAST((DATE_PART(YEAR, "t29"."end_d") - DATE_PART(YEAR, "t29"."start_d")) * 12 + (DATE_PART(MONTH, "t29"."end_d") - DATE_PART(MONTH, "t29"."start_d")) AS DOUBLE) AS DOUBLE) / CAST(CAST("t29"."months" AS DOUBLE) AS DOUBLE)) END) AS BIGINT) + 2 AS "nk"
                    FROM "__let3" AS "t29"
                  ) AS "t30"
                  CROSS JOIN LATERAL FLATTEN(INPUT => ARRAY_GENERATE_RANGE(1, "t30"."nk" + 1)) AS "t32"
                  WHERE CASE WHEN "t30"."eom" = 1 AND "t30"."ceom" = 1 THEN CAST(CAST(DATEADD(DAY, -1, CAST(CAST(DATEADD(MONTH, 1, CAST(DATE_TRUNC('month', CAST(CAST(DATEADD(MONTH, 0 - CAST("t32".VALUE AS BIGINT) * "t30"."months", "t30"."end_d") AS TIMESTAMP_NTZ) AS DATE)) AS DATE)) AS TIMESTAMP_NTZ) AS DATE)) AS TIMESTAMP_NTZ) AS DATE) ELSE CAST(CAST(DATEADD(MONTH, 0 - CAST("t32".VALUE AS BIGINT) * "t30"."months", "t30"."end_d") AS TIMESTAMP_NTZ) AS DATE) END >= "t30"."start_d"
                ) AS "t33"
                INNER DIRECTED JOIN (
                  SELECT "t34"."akey" AS "r_k", "t34"."fol" AS "r_fol", "t34"."pre" AS "r_pre", "t34"."mf" AS "r_mf"
                  FROM "__let2" AS "t34"
                ) AS "t35" ON "t33"."r_key" = "t35"."r_k" FIRST("t35")
              ) AS "t36"
              INNER DIRECTED JOIN (
                SELECT "t37"."akey" AS "q_k", "t37"."fol" AS "q_fol", "t37"."pre" AS "q_pre", "t37"."mf" AS "q_mf"
                FROM "__let2" AS "t37"
              ) AS "t38" ON "t36"."q_key" = "t38"."q_k" FIRST("t38")
            ) AS "t39"
            WHERE "t39"."kk" < "t39"."km" OR ("t39"."ra" IS DISTINCT FROM "t39"."sa")
            UNION ALL
            SELECT "t40"."trade" AS "trade", "t40"."leg" AS "leg", "t40"."ta" AS "sd"
            FROM "__let3" AS "t40"
            UNION ALL
            SELECT "t41"."trade" AS "trade", "t41"."leg" AS "leg", "t41"."sa" AS "sd"
            FROM "__let3" AS "t41"
          ) AS "t42"
        ) UNPIVOT ("__o" FOR "__c" IN ("__d")) AS "t42"
        QUALIFY LEAD("t42"."sd") OVER (PARTITION BY "t42"."trade", "t42"."leg" ORDER BY "t42"."sd" NULLS LAST) IS NOT NULL
      ) AS "t43"
    ) AS "t44"
    INNER DIRECTED JOIN "__let3" AS "t45" ON "t44"."st" = "t45"."trade" AND "t44"."sl" = "t45"."leg" FIRST("t45")
  ) AS "t46"
  INNER DIRECTED JOIN (
    SELECT "t47"."akey" AS "p_k", "t47"."bk" AS "p_bk", "t47"."fol" AS "p_fol", "t47"."pre" AS "p_pre", "t47"."mf" AS "p_mf"
    FROM "__let2" AS "t47"
  ) AS "t48" ON "t46"."p_key" = "t48"."p_k" FIRST("t48")
  INNER DIRECTED JOIN (
    SELECT "t49"."bkey" AS "pl_n", "t49"."bt" AS "pl"
    FROM "__let1" AS "t49"
  ) AS "t50" ON "t50"."pl_n" = "t48"."p_bk" + "t46"."paylag" FIRST("t50")), "__let5" AS (SELECT "t76"."curve", "t76"."z", "t78"."interp", "t78"."extrap", (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t76"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) AS "t", "t76"."z" * (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t76"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) AS "y", LAG((CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t76"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE))) OVER (PARTITION BY "t76"."curve" ORDER BY (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t76"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) NULLS LAST) AS "t0", LAG("t76"."z") OVER (PARTITION BY "t76"."curve" ORDER BY (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t76"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) NULLS LAST) AS "z0", LAG("t76"."z" * (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t76"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE))) OVER (PARTITION BY "t76"."curve" ORDER BY (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t76"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) NULLS LAST) AS "y0", LEAD((CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t76"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE))) OVER (PARTITION BY "t76"."curve" ORDER BY (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t76"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) NULLS LAST) AS "tn"
  FROM (
    SELECT "t74"."curve" AS "curve", "t74"."kd" AS "kd", "t74"."z" AS "z"
    FROM "KNOTS" AS "t74"
    UNION ALL
    SELECT "t75"."curve" AS "curve", DATE '2026-12-21' AS "kd", "t75"."z" AS "z"
    FROM "KNOTS" AS "t75"
    WHERE "t75"."pillar" = '1W'
  ) AS "t76"
  INNER DIRECTED JOIN (
    SELECT "t77"."curve" AS "cc", "t77"."interp" AS "interp", "t77"."extrap" AS "extrap"
    FROM "CURVES" AS "t77"
  ) AS "t78" ON "t76"."curve" = "t78"."cc" FIRST("t78")), "__let6" AS (SELECT "t73"."gkey" AS "gkey", exp(CAST(0.0 AS NUMBER(1,1)) - CASE WHEN "t81"."kind" = 'E' THEN "t81"."ya" + "t81"."sl" * ("t73"."t" - "t81"."a") WHEN "t81"."interp" = 'LINEAR_ZERO' THEN ("t81"."za" + ("t81"."zb" - "t81"."za") * CASE WHEN "t81"."b" - "t81"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t73"."t" - "t81"."a" AS DOUBLE) / CAST("t81"."b" - "t81"."a" AS DOUBLE)) END) * "t73"."t" ELSE "t81"."ya" + ("t81"."yb" - "t81"."ya") * CASE WHEN "t81"."b" - "t81"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t73"."t" - "t81"."a" AS DOUBLE) / CAST("t81"."b" - "t81"."a" AS DOUBLE)) END END) AS "df"
  FROM (
    SELECT "t70"."curve" AS "gc", "t70"."cid" * 100000 + CAST("t72".VALUE AS BIGINT) AS "gkey", (CAST(CAST(CAST("t72".VALUE AS BIGINT) AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) AS "t"
    FROM "CURVES" AS "t70"
    CROSS JOIN LATERAL FLATTEN(INPUT => ARRAY_GENERATE_RANGE(0, 8600)) AS "t72"
  ) AS "t73"
  INNER DIRECTED JOIN (
    SELECT "t79"."curve" AS "sc", "t79"."interp" AS "interp", 'I' AS "kind", "t79"."t0" AS "a", "t79"."t" AS "b", "t79"."z0" AS "za", "t79"."z" AS "zb", "t79"."y0" AS "ya", "t79"."y" AS "yb", CAST(0.0 AS NUMBER(1,1)) AS "sl"
    FROM "__let5" AS "t79"
    WHERE "t79"."t0" IS NOT NULL
    UNION ALL
    SELECT "t80"."curve" AS "sc", "t80"."interp" AS "interp", 'E' AS "kind", "t80"."t" AS "a", CAST(1000000.0 AS NUMBER(8,1)) AS "b", "t80"."z" AS "za", "t80"."z" AS "zb", "t80"."y" AS "ya", "t80"."y" AS "yb", CASE WHEN "t80"."extrap" = 'FLAT_ZERO' THEN "t80"."z" WHEN "t80"."interp" = 'LINEAR_ZERO' THEN "t80"."z" + "t80"."t" * CASE WHEN "t80"."t" - "t80"."t0" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t80"."z" - "t80"."z0" AS DOUBLE) / CAST("t80"."t" - "t80"."t0" AS DOUBLE)) END WHEN "t80"."t" - "t80"."t0" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t80"."y" - "t80"."y0" AS DOUBLE) / CAST("t80"."t" - "t80"."t0" AS DOUBLE)) END AS "sl"
    FROM "__let5" AS "t80"
    WHERE "t80"."tn" IS NULL
  ) AS "t81" ON "t73"."gc" = "t81"."sc" AND "t73"."t" >= "t81"."a" AND "t73"."t" <= "t81"."b" AND ("t73"."t" > "t81"."a" OR "t81"."a" = CAST(0.0 AS NUMBER(1,1))) FIRST("t81")), "__let7" AS (SELECT "t109"."st", "t109"."sl", "t109"."s", "t109"."e", "t109"."dir", "t109"."notional", "t109"."rate", "t109"."lookback", "t109"."lockout", "t109"."dcid", "t109"."pay", "t109"."yf", "t109"."pcid", "t109"."os_bk", "t109"."n", "t109"."ilo", "t109"."ihi", CASE WHEN "t109"."lookback" = 0 THEN CASE WHEN "t111"."pt" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t109"."p0" AS DOUBLE) / CAST("t111"."pt" AS DOUBLE)) END ELSE CAST(1.0 AS NUMBER(2,1)) END AS "tf"
  FROM (
    SELECT "t106"."st", "t106"."sl", "t106"."s", "t106"."e", "t106"."dir", "t106"."notional", "t106"."rate", "t106"."lookback", "t106"."lockout", "t106"."dcid", "t106"."pay", "t106"."yf", "t106"."pcid", "t106"."os_bk", "t106"."n", "t106"."ilo", "t106"."ihi", "t108"."p0", "t106"."pcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t106"."vt") AS "pt_key"
    FROM (
      SELECT "t101"."st", "t101"."sl", "t101"."s", "t101"."e", "t101"."dir", "t101"."notional", "t101"."rate", "t101"."lookback", "t101"."lockout", "t101"."dcid", "t101"."pay", "t101"."yf", "t101"."pcid", "t101"."os_bk", "t101"."n", "t101"."ilo", "t101"."ihi", "t105"."vt", "t101"."pcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t103"."v0") AS "p0_key"
      FROM (
        SELECT "t98"."st", "t98"."sl", "t98"."s", "t98"."e", "t98"."dir", "t98"."notional", "t98"."rate", "t98"."lookback", "t98"."lockout", "t98"."dcid", "t98"."pay", "t98"."yf", "t98"."pcid", "t98"."os_bk", "t100"."oe_bk" + 1 - "t100"."oe_biz" - "t98"."os_bk" AS "n", CASE WHEN "t98"."lookback" = 0 THEN "t98"."os_bk" + ("t100"."oe_bk" + 1 - "t100"."oe_biz" - "t98"."os_bk" - "t98"."lockout") ELSE "t98"."os_bk" END AS "ilo", "t98"."os_bk" + ("t100"."oe_bk" + 1 - "t100"."oe_biz" - "t98"."os_bk" - 1) AS "ihi"
        FROM (
          SELECT "t95"."st", "t95"."sl", "t95"."s", "t95"."e", "t95"."dir", "t95"."notional", "t95"."rate", "t95"."lookback", "t95"."lockout", "t95"."dcid", "t95"."pay", "t95"."yf", "t95"."pcid", "t97"."os_bk", "t95"."ici" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t95"."e") AS "oe_key"
          FROM (
            SELECT "t88"."st", "t88"."sl", "t88"."s", "t88"."e", "t88"."dir", "t88"."notional", "t88"."rate", "t88"."lookback", "t88"."lockout", "t88"."dcid", "t88"."pay", "t88"."yf", "t94"."ici", "t94"."pcid", "t94"."ici" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t88"."s") AS "os_key"
            FROM (
              SELECT "t87"."st", "t87"."sl", "t87"."s", "t87"."e", "t87"."dir", "t87"."notional", "t87"."rate", "t87"."idx", "t87"."lookback", "t87"."lockout", "t87"."dcid", "t87"."pay", "t87"."yf"
              FROM "__let4" AS "t87"
              WHERE "t87"."kind" = 'OIS'
            ) AS "t88"
            INNER DIRECTED JOIN (
              SELECT "t89"."idx" AS "ix", "t91"."ici" AS "ici", "t93"."pcid" AS "pcid"
              FROM "INDICES" AS "t89"
              INNER DIRECTED JOIN (
                SELECT "t90"."cal" AS "ixc", "t90"."ci" AS "ici"
                FROM "CALS" AS "t90"
              ) AS "t91" ON "t89"."icl" = "t91"."ixc" FIRST("t91")
              INNER DIRECTED JOIN (
                SELECT "t92"."curve" AS "ixp", "t92"."cid" AS "pcid"
                FROM "CURVES" AS "t92"
              ) AS "t93" ON "t89"."pcurve" = "t93"."ixp" FIRST("t93")
            ) AS "t94" ON "t88"."idx" = "t94"."ix" FIRST("t94")
          ) AS "t95"
          INNER DIRECTED JOIN (
            SELECT "t96"."akey" AS "os_k", "t96"."bk" AS "os_bk"
            FROM "__let2" AS "t96"
          ) AS "t97" ON "t95"."os_key" = "t97"."os_k" FIRST("t97")
        ) AS "t98"
        INNER DIRECTED JOIN (
          SELECT "t99"."akey" AS "oe_k", "t99"."bk" AS "oe_bk", "t99"."biz" AS "oe_biz"
          FROM "__let2" AS "t99"
        ) AS "t100" ON "t98"."oe_key" = "t100"."oe_k" FIRST("t100")
      ) AS "t101"
      INNER DIRECTED JOIN (
        SELECT "t102"."bkey" AS "v0_n", "t102"."bt" AS "v0"
        FROM "__let1" AS "t102"
      ) AS "t103" ON "t103"."v0_n" = "t101"."os_bk" FIRST("t103")
      INNER DIRECTED JOIN (
        SELECT "t104"."bkey" AS "vt_n", "t104"."bt" AS "vt"
        FROM "__let1" AS "t104"
      ) AS "t105" ON "t105"."vt_n" = "t101"."os_bk" + ("t101"."n" - "t101"."lockout") FIRST("t105")
    ) AS "t106"
    INNER DIRECTED JOIN (
      SELECT "t107"."gkey" AS "p0_k", "t107"."df" AS "p0"
      FROM "__let6" AS "t107"
    ) AS "t108" ON "t106"."p0_key" = "t108"."p0_k" FIRST("t108")
  ) AS "t109"
  INNER DIRECTED JOIN (
    SELECT "t110"."gkey" AS "pt_k", "t110"."df" AS "pt"
    FROM "__let6" AS "t110"
  ) AS "t111" ON "t109"."pt_key" = "t111"."pt_k" FIRST("t111"))
SELECT "t170"."trade" AS "trade", SUM("t170"."pv") AS "npv"
FROM (
  SELECT "t136"."trade" AS "trade", CAST("t136"."dir" AS DOUBLE) * "t136"."amount" * "t138"."pd" AS "pv"
  FROM (
    SELECT "t135"."trade" AS "trade", "t135"."dir" AS "dir", "t135"."amount" AS "amount", "t135"."dcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t135"."pay") AS "pd_key"
    FROM (
      SELECT "t51"."st" AS "trade", "t51"."dir" AS "dir", "t51"."pay" AS "pay", "t51"."dcid" AS "dcid", "t51"."notional" * "t51"."rate" * "t51"."yf" AS "amount"
      FROM "__let4" AS "t51"
      WHERE "t51"."kind" = 'FIXED'
      UNION ALL
      SELECT "t84"."st" AS "trade", "t84"."dir" AS "dir", "t84"."pay" AS "pay", "t84"."dcid" AS "dcid", "t84"."notional" * (CASE WHEN (CAST(CAST(DATEDIFF(DAY, "t84"."v", "t84"."mat") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CASE WHEN "t86"."qm" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t84"."qv" AS DOUBLE) / CAST("t86"."qm" AS DOUBLE)) END - CAST(1.0 AS NUMBER(2,1)) AS DOUBLE) / CAST((CAST(CAST(DATEDIFF(DAY, "t84"."v", "t84"."mat") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE)) END + "t84"."rate") * "t84"."yf" AS "amount"
      FROM (
        SELECT "t69"."st", "t69"."dir", "t69"."notional", "t69"."rate", "t69"."dcid", "t69"."pay", "t69"."yf", "t69"."v", "t69"."mat", "t83"."qv", "t69"."pcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t69"."mat") AS "qm_key"
        FROM (
          SELECT "t66"."st", "t66"."dir", "t66"."notional", "t66"."rate", "t66"."dcid", "t66"."pay", "t66"."yf", "t66"."pcid", "t66"."v", CASE WHEN "t66"."ieom" = 1 AND "t66"."j_beom" = 1 THEN "t68"."m_eomb" WHEN "t66"."ibdc" = 'F' THEN "t68"."m_fol" WHEN "t66"."ibdc" = 'P' THEN "t68"."m_pre" ELSE "t68"."m_mf" END AS "mat", "t66"."pcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t66"."v") AS "qv_key"
          FROM (
            SELECT "t63"."st", "t63"."dir", "t63"."notional", "t63"."rate", "t63"."dcid", "t63"."pay", "t63"."yf", "t63"."ibdc", "t63"."ieom", "t63"."pcid", "t63"."v", "t65"."j_beom", "t63"."ici" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t63"."v3") AS "m_key"
            FROM (
              SELECT "t60"."st", "t60"."dir", "t60"."notional", "t60"."rate", "t60"."dcid", "t60"."pay", "t60"."yf", "t60"."ici", "t60"."ibdc", "t60"."ieom", "t60"."pcid", "t62"."i_fol" AS "v", CAST(CAST(DATEADD(MONTH, "t60"."tenor", "t62"."i_fol") AS TIMESTAMP_NTZ) AS DATE) AS "v3", "t60"."ici" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t62"."i_fol") AS "j_key"
              FROM (
                SELECT "t53"."st", "t53"."dir", "t53"."notional", "t53"."rate", "t53"."dcid", "t53"."pay", "t53"."yf", "t59"."tenor", "t59"."ici", "t59"."ibdc", "t59"."ieom", "t59"."pcid", "t59"."ici" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t53"."s") AS "i_key"
                FROM (
                  SELECT "t52"."st", "t52"."s", "t52"."dir", "t52"."notional", "t52"."rate", "t52"."idx", "t52"."dcid", "t52"."pay", "t52"."yf"
                  FROM "__let4" AS "t52"
                  WHERE "t52"."kind" = 'IBOR'
                ) AS "t53"
                INNER DIRECTED JOIN (
                  SELECT "t54"."idx" AS "ix", "t54"."tenor" AS "tenor", "t56"."ici" AS "ici", "t54"."ibdc" AS "ibdc", "t54"."ieom" AS "ieom", "t58"."pcid" AS "pcid"
                  FROM "INDICES" AS "t54"
                  INNER DIRECTED JOIN (
                    SELECT "t55"."cal" AS "ixc", "t55"."ci" AS "ici"
                    FROM "CALS" AS "t55"
                  ) AS "t56" ON "t54"."icl" = "t56"."ixc" FIRST("t56")
                  INNER DIRECTED JOIN (
                    SELECT "t57"."curve" AS "ixp", "t57"."cid" AS "pcid"
                    FROM "CURVES" AS "t57"
                  ) AS "t58" ON "t54"."pcurve" = "t58"."ixp" FIRST("t58")
                ) AS "t59" ON "t53"."idx" = "t59"."ix" FIRST("t59")
              ) AS "t60"
              INNER DIRECTED JOIN (
                SELECT "t61"."akey" AS "i_k", "t61"."fol" AS "i_fol"
                FROM "__let2" AS "t61"
              ) AS "t62" ON "t60"."i_key" = "t62"."i_k" FIRST("t62")
            ) AS "t63"
            INNER DIRECTED JOIN (
              SELECT "t64"."akey" AS "j_k", "t64"."beom" AS "j_beom"
              FROM "__let2" AS "t64"
            ) AS "t65" ON "t63"."j_key" = "t65"."j_k" FIRST("t65")
          ) AS "t66"
          INNER DIRECTED JOIN (
            SELECT "t67"."akey" AS "m_k", "t67"."fol" AS "m_fol", "t67"."pre" AS "m_pre", "t67"."mf" AS "m_mf", "t67"."eomb" AS "m_eomb"
            FROM "__let2" AS "t67"
          ) AS "t68" ON "t66"."m_key" = "t68"."m_k" FIRST("t68")
        ) AS "t69"
        INNER DIRECTED JOIN (
          SELECT "t82"."gkey" AS "qv_k", "t82"."df" AS "qv"
          FROM "__let6" AS "t82"
        ) AS "t83" ON "t69"."qv_key" = "t83"."qv_k" FIRST("t83")
      ) AS "t84"
      INNER DIRECTED JOIN (
        SELECT "t85"."gkey" AS "qm_k", "t85"."df" AS "qm"
        FROM "__let6" AS "t85"
      ) AS "t86" ON "t84"."qm_key" = "t86"."qm_k" FIRST("t86")
      UNION ALL
      SELECT "t112"."st" AS "trade", "t112"."dir" AS "dir", "t112"."pay" AS "pay", "t112"."dcid" AS "dcid", "t112"."notional" * (CASE WHEN (CAST(CAST(DATEDIFF(DAY, "t112"."s", "t112"."e") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t112"."tf" * exp(CASE WHEN "t134"."gs" IS NULL THEN CAST(0.0 AS NUMBER(1,1)) ELSE "t134"."gs" END) - CAST(1.0 AS NUMBER(2,1)) AS DOUBLE) / CAST((CAST(CAST(DATEDIFF(DAY, "t112"."s", "t112"."e") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE)) END + "t112"."rate") * "t112"."yf" AS "amount"
      FROM "__let7" AS "t112"
      LEFT OUTER JOIN (
        SELECT 1 AS "__d", "t130"."st" AS "gt", "t130"."sl" AS "gl", "t130"."s" AS "gss", SUM(CASE WHEN CAST(CAST(1.0 AS NUMBER(2,1)) + CASE WHEN (CAST(CAST(DATEDIFF(DAY, "t130"."fd", "t130"."fn") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CASE WHEN "t132"."pfn" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t130"."pfd" AS DOUBLE) / CAST("t132"."pfn" AS DOUBLE)) END - CAST(1.0 AS NUMBER(2,1)) AS DOUBLE) / CAST((CAST(CAST(DATEDIFF(DAY, "t130"."fd", "t130"."fn") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE)) END * (CAST(CAST(DATEDIFF(DAY, CASE WHEN "t130"."i" = 0 THEN "t130"."s" ELSE "t130"."dv" END, CASE WHEN "t130"."i" + 1 = "t130"."n" THEN "t130"."e" ELSE "t130"."dn" END) AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE) <= 0 THEN CAST(CHR(31) || ('LG#2') || CHR(31) AS DOUBLE) ELSE ln(CAST(1.0 AS NUMBER(2,1)) + CASE WHEN (CAST(CAST(DATEDIFF(DAY, "t130"."fd", "t130"."fn") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CASE WHEN "t132"."pfn" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t130"."pfd" AS DOUBLE) / CAST("t132"."pfn" AS DOUBLE)) END - CAST(1.0 AS NUMBER(2,1)) AS DOUBLE) / CAST((CAST(CAST(DATEDIFF(DAY, "t130"."fd", "t130"."fn") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE)) END * (CAST(CAST(DATEDIFF(DAY, CASE WHEN "t130"."i" = 0 THEN "t130"."s" ELSE "t130"."dv" END, CASE WHEN "t130"."i" + 1 = "t130"."n" THEN "t130"."e" ELSE "t130"."dn" END) AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE))) END) AS "gs"
        FROM (
          SELECT "t127"."st", "t127"."sl", "t127"."s", "t127"."e", "t127"."n", "t127"."dv", "t127"."i", "t127"."dn", "t127"."fd", "t127"."fn", "t129"."pfd", "t127"."pcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t127"."fn") AS "pfn_key"
          FROM (
            SELECT "t122"."st", "t122"."sl", "t122"."s", "t122"."e", "t122"."pcid", "t122"."n", "t122"."dv", "t122"."i", "t122"."dn", "t124"."fd", "t126"."fn", "t122"."pcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t124"."fd") AS "pfd_key"
            FROM (
              SELECT "t119"."st", "t119"."sl", "t119"."s", "t119"."e", "t119"."pcid", "t119"."n", "t119"."dv", "t119"."i", "t121"."dn", "t119"."os_bk" + CASE WHEN "t119"."i" < "t119"."n" - 1 - "t119"."lockout" THEN "t119"."i" ELSE "t119"."n" - 1 - "t119"."lockout" END - "t119"."lookback" AS "fi"
              FROM (
                SELECT "t116"."st", "t116"."sl", "t116"."s", "t116"."e", "t116"."lookback", "t116"."lockout", "t116"."pcid", "t116"."os_bk", "t116"."n", "t116"."di", "t118"."dv", "t116"."di" - "t116"."os_bk" AS "i"
                FROM (
                  SELECT "t113"."st", "t113"."sl", "t113"."s", "t113"."e", "t113"."lookback", "t113"."lockout", "t113"."pcid", "t113"."os_bk", "t113"."n", CAST("t115".VALUE AS BIGINT) AS "di"
                  FROM "__let7" AS "t113"
                  CROSS JOIN LATERAL FLATTEN(INPUT => ARRAY_GENERATE_RANGE(CAST(floor(CAST("t113"."ilo" AS DOUBLE)) AS BIGINT), CAST(floor(CAST("t113"."ihi" AS DOUBLE)) AS BIGINT) + 1)) AS "t115"
                ) AS "t116"
                INNER DIRECTED JOIN (
                  SELECT "t117"."bkey" AS "dv_n", "t117"."bt" AS "dv"
                  FROM "__let1" AS "t117"
                ) AS "t118" ON "t118"."dv_n" = "t116"."di" FIRST("t118")
              ) AS "t119"
              INNER DIRECTED JOIN (
                SELECT "t120"."bkey" AS "dn_n", "t120"."bt" AS "dn"
                FROM "__let1" AS "t120"
              ) AS "t121" ON "t121"."dn_n" = "t119"."di" + 1 FIRST("t121")
            ) AS "t122"
            INNER DIRECTED JOIN (
              SELECT "t123"."bkey" AS "fd_n", "t123"."bt" AS "fd"
              FROM "__let1" AS "t123"
            ) AS "t124" ON "t124"."fd_n" = "t122"."fi" FIRST("t124")
            INNER DIRECTED JOIN (
              SELECT "t125"."bkey" AS "fn_n", "t125"."bt" AS "fn"
              FROM "__let1" AS "t125"
            ) AS "t126" ON "t126"."fn_n" = "t122"."fi" + 1 FIRST("t126")
          ) AS "t127"
          INNER DIRECTED JOIN (
            SELECT "t128"."gkey" AS "pfd_k", "t128"."df" AS "pfd"
            FROM "__let6" AS "t128"
          ) AS "t129" ON "t127"."pfd_key" = "t129"."pfd_k" FIRST("t129")
        ) AS "t130"
        INNER DIRECTED JOIN (
          SELECT "t131"."gkey" AS "pfn_k", "t131"."df" AS "pfn"
          FROM "__let6" AS "t131"
        ) AS "t132" ON "t130"."pfn_key" = "t132"."pfn_k" FIRST("t132")
        GROUP BY "t130"."st", "t130"."sl", "t130"."s"
      ) UNPIVOT ("__o" FOR "__c" IN ("__d")) AS "t134" ON "t112"."st" = "t134"."gt" AND "t112"."sl" = "t134"."gl" AND "t112"."s" = "t134"."gss"
    ) AS "t135"
    WHERE "t135"."pay" > DATE '2026-12-21'
  ) AS "t136"
  INNER DIRECTED JOIN (
    SELECT "t137"."gkey" AS "pd_k", "t137"."df" AS "pd"
    FROM "__let6" AS "t137"
  ) AS "t138" ON "t136"."pd_key" = "t138"."pd_k" FIRST("t138")
  UNION ALL
  SELECT "t158"."trade" AS "trade", CASE WHEN CAST(1.0 AS NUMBER(2,1)) + CASE WHEN (CAST(CAST(DATEDIFF(DAY, "t158"."fv", "t158"."mat") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CASE WHEN "t158"."qm" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t158"."qv" AS DOUBLE) / CAST("t158"."qm" AS DOUBLE)) END - CAST(1.0 AS NUMBER(2,1)) AS DOUBLE) / CAST((CAST(CAST(DATEDIFF(DAY, "t158"."fv", "t158"."mat") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE)) END * (CAST(CAST(DATEDIFF(DAY, "t158"."fv", "t158"."mat") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t158"."notional" * CAST("t158"."dir" AS DOUBLE) * (CASE WHEN (CAST(CAST(DATEDIFF(DAY, "t158"."fv", "t158"."mat") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CASE WHEN "t158"."qm" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t158"."qv" AS DOUBLE) / CAST("t158"."qm" AS DOUBLE)) END - CAST(1.0 AS NUMBER(2,1)) AS DOUBLE) / CAST((CAST(CAST(DATEDIFF(DAY, "t158"."fv", "t158"."mat") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE)) END - "t158"."k") * (CAST(CAST(DATEDIFF(DAY, "t158"."fv", "t158"."mat") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE) / CAST(CAST(1.0 AS NUMBER(2,1)) + CASE WHEN (CAST(CAST(DATEDIFF(DAY, "t158"."fv", "t158"."mat") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CASE WHEN "t158"."qm" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t158"."qv" AS DOUBLE) / CAST("t158"."qm" AS DOUBLE)) END - CAST(1.0 AS NUMBER(2,1)) AS DOUBLE) / CAST((CAST(CAST(DATEDIFF(DAY, "t158"."fv", "t158"."mat") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE)) END * (CAST(CAST(DATEDIFF(DAY, "t158"."fv", "t158"."mat") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE)) END * "t160"."qd" AS "pv"
  FROM (
    SELECT "t155"."trade", "t155"."fv", "t155"."k", "t155"."notional", "t155"."dir", "t155"."mat", "t155"."qv", "t157"."qm", "t155"."dcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t155"."fv") AS "qd_key"
    FROM (
      SELECT "t152"."trade", "t152"."fv", "t152"."k", "t152"."notional", "t152"."dir", "t152"."dcid", "t152"."mat", "t154"."qv", "t152"."pcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t152"."mat") AS "qm_key"
      FROM (
        SELECT "t149"."trade", "t149"."fv", "t149"."k", "t149"."notional", "t149"."dir", "t149"."pcid", "t149"."dcid", CASE WHEN "t149"."ibdc" = 'F' THEN "t151"."fz_fol" WHEN "t149"."ibdc" = 'P' THEN "t151"."fz_pre" ELSE "t151"."fz_mf" END AS "mat", "t149"."pcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t149"."fv") AS "qv_key"
        FROM (
          SELECT "t146"."trade", "t146"."fv", "t146"."k", "t146"."notional", "t146"."dir", "t146"."ibdc", "t146"."pcid", "t148"."dcid", "t146"."ici" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t146"."fm") AS "fz_key"
          FROM (
            SELECT "t139"."trade", "t139"."fv", "t139"."fm", "t139"."k", "t139"."notional", "t139"."dir", "t145"."ici", "t145"."ibdc", "t145"."pcid", 'EUR' AS "ccy"
            FROM "FRAS" AS "t139"
            INNER DIRECTED JOIN (
              SELECT "t140"."idx" AS "ix", "t142"."ici" AS "ici", "t140"."ibdc" AS "ibdc", "t144"."pcid" AS "pcid"
              FROM "INDICES" AS "t140"
              INNER DIRECTED JOIN (
                SELECT "t141"."cal" AS "ixc", "t141"."ci" AS "ici"
                FROM "CALS" AS "t141"
              ) AS "t142" ON "t140"."icl" = "t142"."ixc" FIRST("t142")
              INNER DIRECTED JOIN (
                SELECT "t143"."curve" AS "ixp", "t143"."cid" AS "pcid"
                FROM "CURVES" AS "t143"
              ) AS "t144" ON "t140"."pcurve" = "t144"."ixp" FIRST("t144")
            ) AS "t145" ON "t139"."fidx" = "t145"."ix" FIRST("t145")
          ) AS "t146"
          INNER DIRECTED JOIN (
            SELECT "t147"."curve" AS "dcn", "t147"."cid" AS "dcid"
            FROM "CURVES" AS "t147"
          ) AS "t148" ON "t148"."dcn" = CASE WHEN "t146"."ccy" = 'EUR' THEN 'EUR_D' ELSE 'USD_D' END FIRST("t148")
        ) AS "t149"
        INNER DIRECTED JOIN (
          SELECT "t150"."akey" AS "fz_k", "t150"."fol" AS "fz_fol", "t150"."pre" AS "fz_pre", "t150"."mf" AS "fz_mf"
          FROM "__let2" AS "t150"
        ) AS "t151" ON "t149"."fz_key" = "t151"."fz_k" FIRST("t151")
      ) AS "t152"
      INNER DIRECTED JOIN (
        SELECT "t153"."gkey" AS "qv_k", "t153"."df" AS "qv"
        FROM "__let6" AS "t153"
      ) AS "t154" ON "t152"."qv_key" = "t154"."qv_k" FIRST("t154")
    ) AS "t155"
    INNER DIRECTED JOIN (
      SELECT "t156"."gkey" AS "qm_k", "t156"."df" AS "qm"
      FROM "__let6" AS "t156"
    ) AS "t157" ON "t155"."qm_key" = "t157"."qm_k" FIRST("t157")
  ) AS "t158"
  INNER DIRECTED JOIN (
    SELECT "t159"."gkey" AS "qd_k", "t159"."df" AS "qd"
    FROM "__let6" AS "t159"
  ) AS "t160" ON "t158"."qd_key" = "t160"."qd_k" FIRST("t160")
  UNION ALL
  SELECT "t167"."trade" AS "trade", "t167"."notional" * ((CAST(1.0 AS NUMBER(2,1)) + "t167"."k" * (CAST(CAST(DATEDIFF(DAY, "t167"."ds", "t167"."de") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE))) * "t169"."qe") - "t167"."notional" * "t167"."qs" AS "pv"
  FROM (
    SELECT "t164"."trade", "t164"."notional", "t164"."ds", "t164"."de", "t164"."k", "t166"."qs", "t164"."dcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t164"."de") AS "qe_key"
    FROM (
      SELECT "t161"."trade", "t161"."notional", "t161"."ds", "t161"."de", "t161"."k", "t163"."dcid", "t163"."dcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t161"."ds") AS "qs_key"
      FROM "DEPOSITS" AS "t161"
      INNER DIRECTED JOIN (
        SELECT "t162"."curve" AS "dcn", "t162"."cid" AS "dcid"
        FROM "CURVES" AS "t162"
      ) AS "t163" ON "t163"."dcn" = CASE WHEN "t161"."ccy" = 'EUR' THEN 'EUR_D' ELSE 'USD_D' END FIRST("t163")
    ) AS "t164"
    INNER DIRECTED JOIN (
      SELECT "t165"."gkey" AS "qs_k", "t165"."df" AS "qs"
      FROM "__let6" AS "t165"
    ) AS "t166" ON "t164"."qs_key" = "t166"."qs_k" FIRST("t166")
  ) AS "t167"
  INNER DIRECTED JOIN (
    SELECT "t168"."gkey" AS "qe_k", "t168"."df" AS "qe"
    FROM "__let6" AS "t168"
  ) AS "t169" ON "t167"."qe_key" = "t169"."qe_k" FIRST("t169")
) AS "t170"
GROUP BY "t170"."trade"
ORDER BY "t170"."trade" NULLS LAST