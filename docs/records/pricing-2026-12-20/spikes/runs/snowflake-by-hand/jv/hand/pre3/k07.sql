WITH "__let0" AS (SELECT "t11"."ci" AS "ci", "t11"."k" AS "k", "t11"."d" AS "d", CASE WHEN DAYOFWEEKISO("t11"."d") <= 5 AND "t12"."hd" IS NULL THEN 1 ELSE 0 END AS "biz", DATE_PART(YEAR, "t11"."d") * 12 + DATE_PART(MONTH, "t11"."d") AS "ym", "t11"."ci" * 100000 + "t11"."k" AS "dk", "t11"."ci" * 100000 + SUM(CASE WHEN DAYOFWEEKISO("t11"."d") <= 5 AND "t12"."hd" IS NULL THEN 1 ELSE 0 END) OVER (PARTITION BY "t11"."ci" ORDER BY "t11"."k" NULLS LAST) AS "bk"
  FROM (
    SELECT "t8"."cal" AS "cal", "t8"."ci" AS "ci", CAST("t10".VALUE AS BIGINT) AS "k", CAST(CAST(DATEADD(DAY, CAST("t10".VALUE AS BIGINT), DATE '2026-12-01') AS TIMESTAMP_NTZ) AS DATE) AS "d"
    FROM "CALS" AS "t8"
    CROSS JOIN LATERAL FLATTEN(INPUT => ARRAY_GENERATE_RANGE(0, 9000)) AS "t10"
  ) AS "t11"
  LEFT OUTER JOIN "HOLIDAY" AS "t12" ON "t11"."cal" = "t12"."hcal" AND "t11"."d" = "t12"."hd"),  "__let1" AS (SELECT "t16"."bk" AS "bkey", "t16"."d" AS "bt"
  FROM "__let0" AS "t16"
  WHERE "t16"."biz" = 1),  "__let2" AS (SELECT "t23"."dk" AS "akey", "t23"."biz" AS "biz", "t23"."bk" AS "bk", "t23"."fol" AS "fol", "t23"."pre" AS "pre", CASE WHEN DATE_PART(MONTH, "t23"."fol") = DATE_PART(MONTH, "t23"."d") THEN "t23"."fol" ELSE "t23"."pre" END AS "mf", "t23"."eomb" AS "eomb", CASE WHEN "t23"."nf" IS NULL THEN 0 WHEN DATE_PART(MONTH, "t23"."nf") = DATE_PART(MONTH, "t23"."d") THEN 0 ELSE 1 END AS "beom"
  FROM (
    SELECT "t15"."d", "t15"."biz", "t15"."dk", "t15"."bk", "t18"."fol", "t20"."pre", "t22"."eomb", LEAD("t18"."fol") OVER (PARTITION BY "t15"."ci" ORDER BY "t15"."k" NULLS LAST) AS "nf"
    FROM (
      SELECT "t14"."ci", "t14"."k", "t14"."d", "t14"."biz", "t14"."dk", "t14"."bk", MAX("t14"."bk") OVER (PARTITION BY "t14"."ci", "t14"."ym") AS "mbk"
      FROM "__let0" AS "t14"
    ) AS "t15"
    JOIN (
      SELECT "t17"."bkey" AS "fkey", "t17"."bt" AS "fol"
      FROM "__let1" AS "t17"
    ) AS "t18" ON "t18"."fkey" = "t15"."bk" + 1 - "t15"."biz"
    JOIN (
      SELECT "t19"."bkey" AS "pkey", "t19"."bt" AS "pre"
      FROM "__let1" AS "t19"
    ) AS "t20" ON "t20"."pkey" = "t15"."bk"
    JOIN (
      SELECT "t21"."bkey" AS "ekey", "t21"."bt" AS "eomb"
      FROM "__let1" AS "t21"
    ) AS "t22" ON "t22"."ekey" = "t15"."mbk"
  ) AS "t23"),  "__let3" AS (SELECT "t26"."trade" AS "trade", "t26"."leg" AS "leg", "t26"."dir" AS "dir", "t26"."kind" AS "kind", "t26"."notional" AS "notional", "t26"."start_d" AS "start_d", "t26"."end_d" AS "end_d", "t26"."months" AS "months", "t26"."ci" AS "ci", "t26"."bdc" AS "bdc", "t26"."eom" AS "eom", "t26"."pci" AS "pci", "t26"."paylag" AS "paylag", "t26"."dc" AS "dc", "t26"."rate" AS "rate", "t26"."idx" AS "idx", "t26"."lookback" AS "lookback", "t26"."lockout" AS "lockout", "t26"."dcid" AS "dcid", CASE WHEN "t26"."bdc" = 'F' THEN "t26"."s_fol" WHEN "t26"."bdc" = 'P' THEN "t26"."s_pre" ELSE "t26"."s_mf" END AS "sa", CASE WHEN "t26"."bdc" = 'F' THEN "t28"."t_fol" WHEN "t26"."bdc" = 'P' THEN "t28"."t_pre" ELSE "t28"."t_mf" END AS "ta", "t28"."t_beom" AS "tbeom", CASE WHEN DATE_PART(MONTH, CAST(CAST(DATEADD(DAY, 1, "t26"."end_d") AS TIMESTAMP_NTZ) AS DATE)) = DATE_PART(MONTH, "t26"."end_d") THEN 0 ELSE 1 END AS "ceom"
  FROM (
    SELECT "t7"."trade", "t7"."leg", "t7"."dir", "t7"."kind", "t7"."notional", "t7"."start_d", "t7"."end_d", "t7"."months", "t7"."bdc", "t7"."eom", "t7"."paylag", "t7"."dc", "t7"."rate", "t7"."idx", "t7"."lookback", "t7"."lockout", "t7"."ci", "t7"."pci", "t7"."dcid", "t25"."s_fol", "t25"."s_pre", "t25"."s_mf", "t7"."ci" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t7"."end_d") AS "t_key"
    FROM (
      SELECT 1 AS "__d7", "t0"."trade", "t0"."leg", "t0"."dir", "t0"."kind", "t0"."notional", "t0"."start_d", "t0"."end_d", "t0"."months", "t0"."bdc", "t0"."eom", "t0"."paylag", "t0"."dc", "t0"."rate", "t0"."idx", "t0"."lookback", "t0"."lockout", "t2"."ci", "t4"."pci", "t6"."dcid", "t2"."ci" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t0"."start_d") AS "s_key"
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
    ) UNPIVOT ("__o7" FOR "__c7" IN ("__d7")) AS "t7"
    JOIN (
      SELECT "t24"."akey" AS "s_k", "t24"."fol" AS "s_fol", "t24"."pre" AS "s_pre", "t24"."mf" AS "s_mf"
      FROM "__let2" AS "t24"
    ) AS "t25" ON "t7"."s_key" = "t25"."s_k"
  ) AS "t26"
  JOIN (
    SELECT "t27"."akey" AS "t_k", "t27"."fol" AS "t_fol", "t27"."pre" AS "t_pre", "t27"."mf" AS "t_mf", "t27"."beom" AS "t_beom"
    FROM "__let2" AS "t27"
  ) AS "t28" ON "t26"."t_key" = "t28"."t_k"),  "__let4" AS (SELECT "w48"."st", "w48"."sl", "w48"."s", "w48"."e", "w48"."dir", "w48"."kind", "w48"."notional", "w48"."rate", "w48"."idx", "w48"."lookback", "w48"."lockout", "w48"."dcid", CASE WHEN "w48"."paylag" = 0 THEN CASE WHEN "w48"."bdc" = 'F' THEN "w48"."p_fol" WHEN "w48"."bdc" = 'P' THEN "w48"."p_pre" ELSE "w48"."p_mf" END ELSE "t50"."pl" END AS "pay", CASE WHEN "w48"."dc" = 'ACT_360' THEN (CAST(CAST(DATEDIFF(DAY, "w48"."s", "w48"."e") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) WHEN "w48"."dc" = 'ACT_365F' THEN (CAST(CAST(DATEDIFF(DAY, "w48"."s", "w48"."e") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) WHEN "w48"."dc" = '30_360' THEN (CAST(CAST(360 * (DATE_PART(YEAR, "w48"."e") - DATE_PART(YEAR, "w48"."s")) + 30 * (DATE_PART(MONTH, "w48"."e") - DATE_PART(MONTH, "w48"."s")) + (CASE WHEN DATE_PART(DAY, "w48"."e") = 31 AND CASE WHEN DATE_PART(DAY, "w48"."s") = 31 THEN 30 ELSE DATE_PART(DAY, "w48"."s") END = 30 THEN 30 ELSE DATE_PART(DAY, "w48"."e") END - CASE WHEN DATE_PART(DAY, "w48"."s") = 31 THEN 30 ELSE DATE_PART(DAY, "w48"."s") END) AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) WHEN "w48"."dc" = '30E_360' THEN (CAST(CAST(360 * (DATE_PART(YEAR, "w48"."e") - DATE_PART(YEAR, "w48"."s")) + 30 * (DATE_PART(MONTH, "w48"."e") - DATE_PART(MONTH, "w48"."s")) + (CASE WHEN DATE_PART(DAY, "w48"."e") = 31 THEN 30 ELSE DATE_PART(DAY, "w48"."e") END - CASE WHEN DATE_PART(DAY, "w48"."s") = 31 THEN 30 ELSE DATE_PART(DAY, "w48"."s") END) AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) ELSE CAST(DATE_PART(YEAR, "w48"."e") - DATE_PART(YEAR, "w48"."s") - 1 AS DOUBLE) + CASE WHEN CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "w48"."s"), 1, 1), date_from_parts(DATE_PART(YEAR, "w48"."s") + 1, 1, 1)) AS DOUBLE) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CAST(DATEDIFF(DAY, "w48"."s", date_from_parts(DATE_PART(YEAR, "w48"."s") + 1, 1, 1)) AS DOUBLE) AS DOUBLE) / CAST(CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "w48"."s"), 1, 1), date_from_parts(DATE_PART(YEAR, "w48"."s") + 1, 1, 1)) AS DOUBLE) AS DOUBLE)) END + CASE WHEN CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "w48"."e"), 1, 1), date_from_parts(DATE_PART(YEAR, "w48"."e") + 1, 1, 1)) AS DOUBLE) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "w48"."e"), 1, 1), "w48"."e") AS DOUBLE) AS DOUBLE) / CAST(CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "w48"."e"), 1, 1), date_from_parts(DATE_PART(YEAR, "w48"."e") + 1, 1, 1)) AS DOUBLE) AS DOUBLE)) END END AS "yf"
  FROM (SELECT 1 AS "__dw48", "t46".*, "t48".*, "t48"."p_bk" + "t46"."paylag" AS "__kw48" FROM (
    SELECT 1 AS "__d46", "t44"."st", "t44"."sl", "t44"."s", "t44"."e", "t45"."dir", "t45"."kind", "t45"."notional", "t45"."bdc", "t45"."paylag", "t45"."dc", "t45"."rate", "t45"."idx", "t45"."lookback", "t45"."lockout", "t45"."dcid", "t45"."pci" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t44"."e") AS "p_key"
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
                JOIN (
                  SELECT "t34"."akey" AS "r_k", "t34"."fol" AS "r_fol", "t34"."pre" AS "r_pre", "t34"."mf" AS "r_mf"
                  FROM "__let2" AS "t34"
                ) AS "t35" ON "t33"."r_key" = "t35"."r_k"
              ) AS "t36"
              JOIN (
                SELECT "t37"."akey" AS "q_k", "t37"."fol" AS "q_fol", "t37"."pre" AS "q_pre", "t37"."mf" AS "q_mf"
                FROM "__let2" AS "t37"
              ) AS "t38" ON "t36"."q_key" = "t38"."q_k"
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
    JOIN "__let3" AS "t45" ON "t44"."st" = "t45"."trade" AND "t44"."sl" = "t45"."leg"
  ) UNPIVOT ("__o46" FOR "__c46" IN ("__d46")) AS "t46"
  JOIN (
    SELECT "t47"."akey" AS "p_k", "t47"."bk" AS "p_bk", "t47"."fol" AS "p_fol", "t47"."pre" AS "p_pre", "t47"."mf" AS "p_mf"
    FROM "__let2" AS "t47"
  ) AS "t48" ON "t46"."p_key" = "t48"."p_k") UNPIVOT ("__ow48" FOR "__cw48" IN ("__dw48")) AS "w48"
  JOIN (
    SELECT "t49"."bkey" AS "pl_n", "t49"."bt" AS "pl"
    FROM "__let1" AS "t49"
  ) AS "t50" ON "t50"."pl_n" = "w48"."__kw48"),  "__let5" AS (SELECT "t76"."curve", "t76"."z", "t78"."interp", "t78"."extrap", (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t76"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) AS "t", "t76"."z" * (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t76"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) AS "y", LAG((CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t76"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE))) OVER (PARTITION BY "t76"."curve" ORDER BY (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t76"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) NULLS LAST) AS "t0", LAG("t76"."z") OVER (PARTITION BY "t76"."curve" ORDER BY (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t76"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) NULLS LAST) AS "z0", LAG("t76"."z" * (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t76"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE))) OVER (PARTITION BY "t76"."curve" ORDER BY (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t76"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) NULLS LAST) AS "y0", LEAD((CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t76"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE))) OVER (PARTITION BY "t76"."curve" ORDER BY (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t76"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) NULLS LAST) AS "tn"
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
  ) AS "t78" ON "t76"."curve" = "t78"."cc"),  "__let6" AS (SELECT "t73"."gkey" AS "gkey", exp(CAST(0.0 AS NUMBER(1,1)) - CASE WHEN "t81"."kind" = 'E' THEN "t81"."ya" + "t81"."sl" * ("t73"."t" - "t81"."a") WHEN "t81"."interp" = 'LINEAR_ZERO' THEN ("t81"."za" + ("t81"."zb" - "t81"."za") * CASE WHEN "t81"."b" - "t81"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t73"."t" - "t81"."a" AS DOUBLE) / CAST("t81"."b" - "t81"."a" AS DOUBLE)) END) * "t73"."t" ELSE "t81"."ya" + ("t81"."yb" - "t81"."ya") * CASE WHEN "t81"."b" - "t81"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t73"."t" - "t81"."a" AS DOUBLE) / CAST("t81"."b" - "t81"."a" AS DOUBLE)) END END) AS "df"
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
  ) AS "t81" ON "t73"."gc" = "t81"."sc" AND "t73"."t" >= "t81"."a" AND "t73"."t" <= "t81"."b" AND ("t73"."t" > "t81"."a" OR "t81"."a" = CAST(0.0 AS NUMBER(1,1))))
SELECT * FROM "__let6"