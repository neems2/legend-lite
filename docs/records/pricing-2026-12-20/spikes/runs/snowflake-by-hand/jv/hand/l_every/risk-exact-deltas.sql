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
  ) AS "t50" ON "t50"."pl_n" = "t48"."p_bk" + "t46"."paylag" FIRST("t50")), "__let5" AS (SELECT "t61"."curve", "t61"."pillar", "t63"."interp", "t63"."extrap", "t65"."sid", "t61"."z" + "t65"."dz" AS "zz", (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t61"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) AS "t", ("t61"."z" + "t65"."dz") * (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t61"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) AS "y", LAG((CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t61"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE))) OVER (PARTITION BY "t65"."sid", "t61"."curve" ORDER BY (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t61"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) NULLS LAST) AS "t0", LAG("t61"."z" + "t65"."dz") OVER (PARTITION BY "t65"."sid", "t61"."curve" ORDER BY (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t61"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) NULLS LAST) AS "z0", LAG(("t61"."z" + "t65"."dz") * (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t61"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE))) OVER (PARTITION BY "t65"."sid", "t61"."curve" ORDER BY (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t61"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) NULLS LAST) AS "y0", LEAD((CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t61"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE))) OVER (PARTITION BY "t65"."sid", "t61"."curve" ORDER BY (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t61"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) NULLS LAST) AS "tn", LAG("t61"."pillar") OVER (PARTITION BY "t65"."sid", "t61"."curve" ORDER BY (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t61"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) NULLS LAST) AS "p0"
  FROM (
    SELECT "t59"."curve" AS "curve", "t59"."pillar" AS "pillar", "t59"."kd" AS "kd", "t59"."z" AS "z"
    FROM "KNOTS" AS "t59"
    UNION ALL
    SELECT "t60"."curve" AS "curve", "t60"."pillar" AS "pillar", DATE '2026-12-21' AS "kd", "t60"."z" AS "z"
    FROM "KNOTS" AS "t60"
    WHERE "t60"."pillar" = '1W'
  ) AS "t61"
  INNER DIRECTED JOIN (
    SELECT "t62"."curve" AS "cc", "t62"."interp" AS "interp", "t62"."extrap" AS "extrap"
    FROM "CURVES" AS "t62"
  ) AS "t63" ON "t61"."curve" = "t63"."cc" FIRST("t63")
  INNER DIRECTED JOIN (
    SELECT "t64"."sid", "t64"."scurve", "t64"."spillar", "t64"."dz"
    FROM "SCEN" AS "t64"
    WHERE "t64"."sid" = 0
  ) AS "t65" ON "t61"."curve" = "t65"."scurve" AND "t61"."pillar" = "t65"."spillar" FIRST("t65")), "__let6" AS (SELECT "t58"."gc", "t58"."gkey", "t58"."t", "t68"."interp", "t68"."extrap", "t68"."kind", "t68"."a", "t68"."b", "t68"."za", "t68"."zb", "t68"."ya", "t68"."yb", "t68"."sl", "t68"."pa", "t68"."pb", "t68"."ta"
  FROM (
    SELECT "t55"."sid" AS "gs", "t53"."curve" AS "gc", ("t55"."sid" * 10 + "t53"."cid") * 100000 + CAST("t57".VALUE AS BIGINT) AS "gkey", (CAST(CAST(CAST("t57".VALUE AS BIGINT) AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) AS "t"
    FROM "CURVES" AS "t53"
    INNER DIRECTED JOIN (
      SELECT "t54"."sid" AS "sid"
      FROM "SCEN" AS "t54"
      WHERE "t54"."sid" = 0 AND "t54"."scurve" = 'EUR_D' AND "t54"."spillar" = '1W'
    ) AS "t55" ON TRUE FIRST("t55")
    CROSS JOIN LATERAL FLATTEN(INPUT => ARRAY_GENERATE_RANGE(0, 8600)) AS "t57"
  ) AS "t58"
  INNER DIRECTED JOIN (
    SELECT "t66"."sid" AS "ss", "t66"."curve" AS "sc", "t66"."interp" AS "interp", "t66"."extrap" AS "extrap", 'I' AS "kind", "t66"."t0" AS "a", "t66"."t" AS "b", "t66"."z0" AS "za", "t66"."zz" AS "zb", "t66"."y0" AS "ya", "t66"."y" AS "yb", CAST(0.0 AS NUMBER(1,1)) AS "sl", "t66"."p0" AS "pa", "t66"."pillar" AS "pb", CAST(0.0 AS NUMBER(1,1)) AS "ta"
    FROM "__let5" AS "t66"
    WHERE "t66"."t0" IS NOT NULL
    UNION ALL
    SELECT "t67"."sid" AS "ss", "t67"."curve" AS "sc", "t67"."interp" AS "interp", "t67"."extrap" AS "extrap", 'E' AS "kind", "t67"."t" AS "a", CAST(1000000.0 AS NUMBER(8,1)) AS "b", "t67"."zz" AS "za", "t67"."zz" AS "zb", "t67"."y" AS "ya", "t67"."y" AS "yb", CASE WHEN "t67"."extrap" = 'FLAT_ZERO' THEN "t67"."zz" WHEN "t67"."interp" = 'LINEAR_ZERO' THEN "t67"."zz" + "t67"."t" * CASE WHEN "t67"."t" - "t67"."t0" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t67"."zz" - "t67"."z0" AS DOUBLE) / CAST("t67"."t" - "t67"."t0" AS DOUBLE)) END WHEN "t67"."t" - "t67"."t0" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t67"."y" - "t67"."y0" AS DOUBLE) / CAST("t67"."t" - "t67"."t0" AS DOUBLE)) END AS "sl", "t67"."p0" AS "pa", "t67"."pillar" AS "pb", "t67"."t0" AS "ta"
    FROM "__let5" AS "t67"
    WHERE "t67"."tn" IS NULL
  ) AS "t68" ON "t58"."gs" = "t68"."ss" AND "t58"."gc" = "t68"."sc" AND "t58"."t" >= "t68"."a" AND "t58"."t" <= "t68"."b" AND ("t58"."t" > "t68"."a" OR "t68"."a" = CAST(0.0 AS NUMBER(1,1))) FIRST("t68")), "__let7" AS (SELECT "t69"."gkey" AS "gkey", exp(CAST(0.0 AS NUMBER(1,1)) - CASE WHEN "t69"."kind" = 'E' THEN "t69"."ya" + "t69"."sl" * ("t69"."t" - "t69"."a") WHEN "t69"."interp" = 'LINEAR_ZERO' THEN ("t69"."za" + ("t69"."zb" - "t69"."za") * CASE WHEN "t69"."b" - "t69"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t69"."t" - "t69"."a" AS DOUBLE) / CAST("t69"."b" - "t69"."a" AS DOUBLE)) END) * "t69"."t" ELSE "t69"."ya" + ("t69"."yb" - "t69"."ya") * CASE WHEN "t69"."b" - "t69"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t69"."t" - "t69"."a" AS DOUBLE) / CAST("t69"."b" - "t69"."a" AS DOUBLE)) END END) AS "df"
  FROM "__let6" AS "t69"), "__let8" AS (SELECT "t100"."trade", "t100"."pay", "t100"."dcid", "t100"."pcid", "t100"."v", "t100"."mat", CAST("t100"."dir" AS DOUBLE) * ("t100"."notional" * (CASE WHEN (CAST(CAST(DATEDIFF(DAY, "t100"."v", "t100"."mat") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CASE WHEN "t100"."qm" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t100"."qv" AS DOUBLE) / CAST("t100"."qm" AS DOUBLE)) END - CAST(1.0 AS NUMBER(2,1)) AS DOUBLE) / CAST((CAST(CAST(DATEDIFF(DAY, "t100"."v", "t100"."mat") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE)) END + "t100"."rate") * "t100"."yf") * "t102"."pd" AS "pv", CAST("t100"."dir" AS DOUBLE) * "t100"."notional" * "t100"."yf" * "t102"."pd" * CASE WHEN (CAST(CAST(DATEDIFF(DAY, "t100"."v", "t100"."mat") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CASE WHEN "t100"."qm" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t100"."qv" AS DOUBLE) / CAST("t100"."qm" AS DOUBLE)) END AS DOUBLE) / CAST((CAST(CAST(DATEDIFF(DAY, "t100"."v", "t100"."mat") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE)) END AS "kk"
  FROM (
    SELECT "t97"."trade", "t97"."dir", "t97"."pay", "t97"."dcid", "t97"."pcid", "t97"."v", "t97"."mat", "t97"."notional", "t97"."rate", "t97"."yf", "t97"."qv", "t99"."qm", "t97"."dcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t97"."pay") AS "pd_key"
    FROM (
      SELECT "t94"."trade", "t94"."dir", "t94"."pay", "t94"."dcid", "t94"."pcid", "t94"."v", "t94"."mat", "t94"."notional", "t94"."rate", "t94"."yf", "t96"."qv", "t94"."pcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t94"."mat") AS "qm_key"
      FROM (
        SELECT "t91"."st" AS "trade", "t91"."dir" AS "dir", "t91"."pay" AS "pay", "t91"."dcid" AS "dcid", "t91"."pcid" AS "pcid", "t91"."v" AS "v", CASE WHEN "t91"."ieom" = 1 AND "t91"."j_beom" = 1 THEN "t93"."m_eomb" WHEN "t91"."ibdc" = 'F' THEN "t93"."m_fol" WHEN "t91"."ibdc" = 'P' THEN "t93"."m_pre" ELSE "t93"."m_mf" END AS "mat", "t91"."notional" AS "notional", "t91"."rate" AS "rate", "t91"."yf" AS "yf", "t91"."pcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t91"."v") AS "qv_key"
        FROM (
          SELECT "t88"."st", "t88"."dir", "t88"."notional", "t88"."rate", "t88"."dcid", "t88"."pay", "t88"."yf", "t88"."ibdc", "t88"."ieom", "t88"."pcid", "t88"."v", "t90"."j_beom", "t88"."ici" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t88"."v3") AS "m_key"
          FROM (
            SELECT "t85"."st", "t85"."dir", "t85"."notional", "t85"."rate", "t85"."dcid", "t85"."pay", "t85"."yf", "t85"."ici", "t85"."ibdc", "t85"."ieom", "t85"."pcid", "t87"."i_fol" AS "v", CAST(CAST(DATEADD(MONTH, "t85"."tenor", "t87"."i_fol") AS TIMESTAMP_NTZ) AS DATE) AS "v3", "t85"."ici" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t87"."i_fol") AS "j_key"
            FROM (
              SELECT "t78"."st", "t78"."dir", "t78"."notional", "t78"."rate", "t78"."dcid", "t78"."pay", "t78"."yf", "t84"."tenor", "t84"."ici", "t84"."ibdc", "t84"."ieom", "t84"."pcid", "t84"."ici" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t78"."s") AS "i_key"
              FROM (
                SELECT "t77"."st", "t77"."s", "t77"."dir", "t77"."notional", "t77"."rate", "t77"."idx", "t77"."dcid", "t77"."pay", "t77"."yf"
                FROM "__let4" AS "t77"
                WHERE "t77"."kind" = 'IBOR'
              ) AS "t78"
              INNER DIRECTED JOIN (
                SELECT "t79"."idx" AS "ix", "t79"."tenor" AS "tenor", "t81"."ici" AS "ici", "t79"."ibdc" AS "ibdc", "t79"."ieom" AS "ieom", "t83"."pcid" AS "pcid"
                FROM "INDICES" AS "t79"
                INNER DIRECTED JOIN (
                  SELECT "t80"."cal" AS "ixc", "t80"."ci" AS "ici"
                  FROM "CALS" AS "t80"
                ) AS "t81" ON "t79"."icl" = "t81"."ixc" FIRST("t81")
                INNER DIRECTED JOIN (
                  SELECT "t82"."curve" AS "ixp", "t82"."cid" AS "pcid"
                  FROM "CURVES" AS "t82"
                ) AS "t83" ON "t79"."pcurve" = "t83"."ixp" FIRST("t83")
              ) AS "t84" ON "t78"."idx" = "t84"."ix" FIRST("t84")
            ) AS "t85"
            INNER DIRECTED JOIN (
              SELECT "t86"."akey" AS "i_k", "t86"."fol" AS "i_fol"
              FROM "__let2" AS "t86"
            ) AS "t87" ON "t85"."i_key" = "t87"."i_k" FIRST("t87")
          ) AS "t88"
          INNER DIRECTED JOIN (
            SELECT "t89"."akey" AS "j_k", "t89"."beom" AS "j_beom"
            FROM "__let2" AS "t89"
          ) AS "t90" ON "t88"."j_key" = "t90"."j_k" FIRST("t90")
        ) AS "t91"
        INNER DIRECTED JOIN (
          SELECT "t92"."akey" AS "m_k", "t92"."fol" AS "m_fol", "t92"."pre" AS "m_pre", "t92"."mf" AS "m_mf", "t92"."eomb" AS "m_eomb"
          FROM "__let2" AS "t92"
        ) AS "t93" ON "t91"."m_key" = "t93"."m_k" FIRST("t93")
        WHERE "t91"."pay" > DATE '2026-12-21'
      ) AS "t94"
      INNER DIRECTED JOIN (
        SELECT "t95"."gkey" AS "qv_k", "t95"."df" AS "qv"
        FROM "__let7" AS "t95"
      ) AS "t96" ON "t94"."qv_key" = "t96"."qv_k" FIRST("t96")
    ) AS "t97"
    INNER DIRECTED JOIN (
      SELECT "t98"."gkey" AS "qm_k", "t98"."df" AS "qm"
      FROM "__let7" AS "t98"
    ) AS "t99" ON "t97"."qm_key" = "t99"."qm_k" FIRST("t99")
  ) AS "t100"
  INNER DIRECTED JOIN (
    SELECT "t101"."gkey" AS "pd_k", "t101"."df" AS "pd"
    FROM "__let7" AS "t101"
  ) AS "t102" ON "t100"."pd_key" = "t102"."pd_k" FIRST("t102")), "__let9" AS (SELECT "t135"."st" AS "st", "t135"."sl" AS "sl", "t135"."s" AS "s", "t135"."e" AS "e", "t135"."dir" AS "dir", "t135"."pay" AS "pay", "t135"."dcid" AS "dcid", "t135"."pcid" AS "pcid", "t135"."notional" AS "notional", "t135"."rate" AS "rate", "t135"."yf" AS "yf", "t135"."lookback" AS "lookback", "t135"."lockout" AS "lockout", "t135"."os_bk" AS "os_bk", "t135"."n" AS "n", "t135"."ilo" AS "ilo", "t135"."ihi" AS "ihi", "t137"."v0" AS "v0", "t139"."vt" AS "vt"
  FROM (
    SELECT "t132"."st", "t132"."sl", "t132"."s", "t132"."e", "t132"."dir", "t132"."notional", "t132"."rate", "t132"."lookback", "t132"."lockout", "t132"."dcid", "t132"."pay", "t132"."yf", "t132"."pcid", "t132"."os_bk", "t134"."oe_bk" + 1 - "t134"."oe_biz" - "t132"."os_bk" AS "n", CASE WHEN "t132"."lookback" = 0 THEN "t132"."os_bk" + ("t134"."oe_bk" + 1 - "t134"."oe_biz" - "t132"."os_bk" - "t132"."lockout") ELSE "t132"."os_bk" END AS "ilo", "t132"."os_bk" + ("t134"."oe_bk" + 1 - "t134"."oe_biz" - "t132"."os_bk" - 1) AS "ihi"
    FROM (
      SELECT "t129"."st", "t129"."sl", "t129"."s", "t129"."e", "t129"."dir", "t129"."notional", "t129"."rate", "t129"."lookback", "t129"."lockout", "t129"."dcid", "t129"."pay", "t129"."yf", "t129"."pcid", "t131"."os_bk", "t129"."ici" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t129"."e") AS "oe_key"
      FROM (
        SELECT "t122"."st", "t122"."sl", "t122"."s", "t122"."e", "t122"."dir", "t122"."notional", "t122"."rate", "t122"."lookback", "t122"."lockout", "t122"."dcid", "t122"."pay", "t122"."yf", "t128"."ici", "t128"."pcid", "t128"."ici" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t122"."s") AS "os_key"
        FROM (
          SELECT "t121"."st", "t121"."sl", "t121"."s", "t121"."e", "t121"."dir", "t121"."notional", "t121"."rate", "t121"."idx", "t121"."lookback", "t121"."lockout", "t121"."dcid", "t121"."pay", "t121"."yf"
          FROM "__let4" AS "t121"
          WHERE "t121"."kind" = 'OIS'
        ) AS "t122"
        INNER DIRECTED JOIN (
          SELECT "t123"."idx" AS "ix", "t125"."ici" AS "ici", "t127"."pcid" AS "pcid"
          FROM "INDICES" AS "t123"
          INNER DIRECTED JOIN (
            SELECT "t124"."cal" AS "ixc", "t124"."ci" AS "ici"
            FROM "CALS" AS "t124"
          ) AS "t125" ON "t123"."icl" = "t125"."ixc" FIRST("t125")
          INNER DIRECTED JOIN (
            SELECT "t126"."curve" AS "ixp", "t126"."cid" AS "pcid"
            FROM "CURVES" AS "t126"
          ) AS "t127" ON "t123"."pcurve" = "t127"."ixp" FIRST("t127")
        ) AS "t128" ON "t122"."idx" = "t128"."ix" FIRST("t128")
      ) AS "t129"
      INNER DIRECTED JOIN (
        SELECT "t130"."akey" AS "os_k", "t130"."bk" AS "os_bk"
        FROM "__let2" AS "t130"
      ) AS "t131" ON "t129"."os_key" = "t131"."os_k" FIRST("t131")
    ) AS "t132"
    INNER DIRECTED JOIN (
      SELECT "t133"."akey" AS "oe_k", "t133"."bk" AS "oe_bk", "t133"."biz" AS "oe_biz"
      FROM "__let2" AS "t133"
    ) AS "t134" ON "t132"."oe_key" = "t134"."oe_k" FIRST("t134")
  ) AS "t135"
  INNER DIRECTED JOIN (
    SELECT "t136"."bkey" AS "v0_n", "t136"."bt" AS "v0"
    FROM "__let1" AS "t136"
  ) AS "t137" ON "t137"."v0_n" = "t135"."os_bk" FIRST("t137")
  INNER DIRECTED JOIN (
    SELECT "t138"."bkey" AS "vt_n", "t138"."bt" AS "vt"
    FROM "__let1" AS "t138"
  ) AS "t139" ON "t139"."vt_n" = "t135"."os_bk" + ("t135"."n" - "t135"."lockout") FIRST("t139")), "__let10" AS (SELECT "t168"."st", "t168"."sl", "t168"."s", "t168"."pcid", "t168"."fd", "t168"."fn", CASE WHEN "t168"."be" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CASE WHEN "t170"."pfn" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t168"."pfd" AS DOUBLE) / CAST("t170"."pfn" AS DOUBLE)) END - CAST(1.0 AS NUMBER(2,1)) AS DOUBLE) / CAST("t168"."be" AS DOUBLE)) END AS "f", CASE WHEN CAST(CAST(1.0 AS NUMBER(2,1)) + CASE WHEN "t168"."be" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CASE WHEN "t170"."pfn" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t168"."pfd" AS DOUBLE) / CAST("t170"."pfn" AS DOUBLE)) END - CAST(1.0 AS NUMBER(2,1)) AS DOUBLE) / CAST("t168"."be" AS DOUBLE)) END * "t168"."al" AS DOUBLE) <= 0 THEN CAST(CHR(31) || ('LG#2') || CHR(31) AS DOUBLE) ELSE ln(CAST(1.0 AS NUMBER(2,1)) + CASE WHEN "t168"."be" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CASE WHEN "t170"."pfn" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t168"."pfd" AS DOUBLE) / CAST("t170"."pfn" AS DOUBLE)) END - CAST(1.0 AS NUMBER(2,1)) AS DOUBLE) / CAST("t168"."be" AS DOUBLE)) END * "t168"."al") END AS "g", CASE WHEN "t168"."be" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CASE WHEN CAST(1.0 AS NUMBER(2,1)) + CASE WHEN "t168"."be" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CASE WHEN "t170"."pfn" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t168"."pfd" AS DOUBLE) / CAST("t170"."pfn" AS DOUBLE)) END - CAST(1.0 AS NUMBER(2,1)) AS DOUBLE) / CAST("t168"."be" AS DOUBLE)) END * "t168"."al" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t168"."al" AS DOUBLE) / CAST(CAST(1.0 AS NUMBER(2,1)) + CASE WHEN "t168"."be" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CASE WHEN "t170"."pfn" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t168"."pfd" AS DOUBLE) / CAST("t170"."pfn" AS DOUBLE)) END - CAST(1.0 AS NUMBER(2,1)) AS DOUBLE) / CAST("t168"."be" AS DOUBLE)) END * "t168"."al" AS DOUBLE)) END * CASE WHEN "t170"."pfn" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t168"."pfd" AS DOUBLE) / CAST("t170"."pfn" AS DOUBLE)) END AS DOUBLE) / CAST("t168"."be" AS DOUBLE)) END AS "u"
  FROM (
    SELECT 1 AS "__d", "t165"."st", "t165"."sl", "t165"."s", "t165"."pcid", "t165"."fd", "t165"."fn", "t165"."al", "t165"."be", "t167"."pfd", "t165"."pcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t165"."fn") AS "pfn_key"
    FROM (
      SELECT "t160"."st" AS "st", "t160"."sl" AS "sl", "t160"."s" AS "s", "t160"."pcid" AS "pcid", "t162"."fd" AS "fd", "t164"."fn" AS "fn", (CAST(CAST(DATEDIFF(DAY, CASE WHEN "t160"."i" = 0 THEN "t160"."s" ELSE "t160"."dv" END, CASE WHEN "t160"."i" + 1 = "t160"."n" THEN "t160"."e" ELSE "t160"."dn" END) AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS "al", (CAST(CAST(DATEDIFF(DAY, "t162"."fd", "t164"."fn") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS "be", "t160"."pcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t162"."fd") AS "pfd_key"
      FROM (
        SELECT "t157"."st", "t157"."sl", "t157"."s", "t157"."e", "t157"."pcid", "t157"."n", "t157"."dv", "t157"."i", "t159"."dn", "t157"."os_bk" + CASE WHEN "t157"."i" < "t157"."n" - 1 - "t157"."lockout" THEN "t157"."i" ELSE "t157"."n" - 1 - "t157"."lockout" END - "t157"."lookback" AS "fi"
        FROM (
          SELECT "t154"."st", "t154"."sl", "t154"."s", "t154"."e", "t154"."pcid", "t154"."lookback", "t154"."lockout", "t154"."os_bk", "t154"."n", "t154"."di", "t156"."dv", "t154"."di" - "t154"."os_bk" AS "i"
          FROM (
            SELECT "t151"."st", "t151"."sl", "t151"."s", "t151"."e", "t151"."pcid", "t151"."lookback", "t151"."lockout", "t151"."os_bk", "t151"."n", CAST("t153".VALUE AS BIGINT) AS "di"
            FROM "__let9" AS "t151"
            CROSS JOIN LATERAL FLATTEN(INPUT => ARRAY_GENERATE_RANGE(CAST(floor(CAST("t151"."ilo" AS DOUBLE)) AS BIGINT), CAST(floor(CAST("t151"."ihi" AS DOUBLE)) AS BIGINT) + 1)) AS "t153"
          ) AS "t154"
          INNER DIRECTED JOIN (
            SELECT "t155"."bkey" AS "dv_n", "t155"."bt" AS "dv"
            FROM "__let1" AS "t155"
          ) AS "t156" ON "t156"."dv_n" = "t154"."di" FIRST("t156")
        ) AS "t157"
        INNER DIRECTED JOIN (
          SELECT "t158"."bkey" AS "dn_n", "t158"."bt" AS "dn"
          FROM "__let1" AS "t158"
        ) AS "t159" ON "t159"."dn_n" = "t157"."di" + 1 FIRST("t159")
      ) AS "t160"
      INNER DIRECTED JOIN (
        SELECT "t161"."bkey" AS "fd_n", "t161"."bt" AS "fd"
        FROM "__let1" AS "t161"
      ) AS "t162" ON "t162"."fd_n" = "t160"."fi" FIRST("t162")
      INNER DIRECTED JOIN (
        SELECT "t163"."bkey" AS "fn_n", "t163"."bt" AS "fn"
        FROM "__let1" AS "t163"
      ) AS "t164" ON "t164"."fn_n" = "t160"."fi" + 1 FIRST("t164")
    ) AS "t165"
    INNER DIRECTED JOIN (
      SELECT "t166"."gkey" AS "pfd_k", "t166"."df" AS "pfd"
      FROM "__let7" AS "t166"
    ) AS "t167" ON "t165"."pfd_key" = "t167"."pfd_k" FIRST("t167")
  ) UNPIVOT ("__o" FOR "__c" IN ("__d")) AS "t168"
  INNER DIRECTED JOIN (
    SELECT "t169"."gkey" AS "pfn_k", "t169"."df" AS "pfn"
    FROM "__let7" AS "t169"
  ) AS "t170" ON "t168"."pfn_key" = "t170"."pfn_k" FIRST("t170")), "__let11" AS (SELECT "t150"."st" AS "trade", "t150"."st" AS "st", "t150"."sl" AS "sl", "t150"."s" AS "s", "t150"."lookback" AS "lookback", "t150"."pcid" AS "pcid", "t150"."dcid" AS "dcid", "t150"."v0" AS "v0", "t150"."vt" AS "vt", "t150"."pay" AS "pay", CAST("t150"."dir" AS DOUBLE) * ("t150"."notional" * (CASE WHEN (CAST(CAST(DATEDIFF(DAY, "t150"."s", "t150"."e") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t150"."tf" * exp(CASE WHEN "t173"."gs" IS NULL THEN CAST(0.0 AS NUMBER(1,1)) ELSE "t173"."gs" END) - CAST(1.0 AS NUMBER(2,1)) AS DOUBLE) / CAST((CAST(CAST(DATEDIFF(DAY, "t150"."s", "t150"."e") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE)) END + "t150"."rate") * "t150"."yf") * "t150"."pd" AS "pv", CASE WHEN (CAST(CAST(DATEDIFF(DAY, "t150"."s", "t150"."e") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CAST("t150"."dir" AS DOUBLE) * "t150"."notional" * "t150"."yf" * "t150"."pd" * ("t150"."tf" * exp(CASE WHEN "t173"."gs" IS NULL THEN CAST(0.0 AS NUMBER(1,1)) ELSE "t173"."gs" END)) AS DOUBLE) / CAST((CAST(CAST(DATEDIFF(DAY, "t150"."s", "t150"."e") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE)) END AS "mm"
  FROM (
    SELECT "t147"."st", "t147"."sl", "t147"."s", "t147"."e", "t147"."dir", "t147"."pay", "t147"."dcid", "t147"."pcid", "t147"."notional", "t147"."rate", "t147"."yf", "t147"."lookback", "t147"."v0", "t147"."vt", "t149"."pd", CASE WHEN "t147"."lookback" = 0 THEN CASE WHEN "t147"."pt" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t147"."p0" AS DOUBLE) / CAST("t147"."pt" AS DOUBLE)) END ELSE CAST(1.0 AS NUMBER(2,1)) END AS "tf"
    FROM (
      SELECT "t144"."st", "t144"."sl", "t144"."s", "t144"."e", "t144"."dir", "t144"."pay", "t144"."dcid", "t144"."pcid", "t144"."notional", "t144"."rate", "t144"."yf", "t144"."lookback", "t144"."v0", "t144"."vt", "t144"."p0", "t146"."pt", "t144"."dcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t144"."pay") AS "pd_key"
      FROM (
        SELECT "t141"."st", "t141"."sl", "t141"."s", "t141"."e", "t141"."dir", "t141"."pay", "t141"."dcid", "t141"."pcid", "t141"."notional", "t141"."rate", "t141"."yf", "t141"."lookback", "t141"."v0", "t141"."vt", "t143"."p0", "t141"."pcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t141"."vt") AS "pt_key"
        FROM (
          SELECT "t140"."st", "t140"."sl", "t140"."s", "t140"."e", "t140"."dir", "t140"."pay", "t140"."dcid", "t140"."pcid", "t140"."notional", "t140"."rate", "t140"."yf", "t140"."lookback", "t140"."v0", "t140"."vt", "t140"."pcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t140"."v0") AS "p0_key"
          FROM "__let9" AS "t140"
          WHERE "t140"."pay" > DATE '2026-12-21'
        ) AS "t141"
        INNER DIRECTED JOIN (
          SELECT "t142"."gkey" AS "p0_k", "t142"."df" AS "p0"
          FROM "__let7" AS "t142"
        ) AS "t143" ON "t141"."p0_key" = "t143"."p0_k" FIRST("t143")
      ) AS "t144"
      INNER DIRECTED JOIN (
        SELECT "t145"."gkey" AS "pt_k", "t145"."df" AS "pt"
        FROM "__let7" AS "t145"
      ) AS "t146" ON "t144"."pt_key" = "t146"."pt_k" FIRST("t146")
    ) AS "t147"
    INNER DIRECTED JOIN (
      SELECT "t148"."gkey" AS "pd_k", "t148"."df" AS "pd"
      FROM "__let7" AS "t148"
    ) AS "t149" ON "t147"."pd_key" = "t149"."pd_k" FIRST("t149")
  ) AS "t150"
  LEFT OUTER JOIN (
    SELECT "t171"."st" AS "gt", "t171"."sl" AS "gl", "t171"."s" AS "gss", SUM("t171"."g") AS "gs"
    FROM "__let10" AS "t171"
    GROUP BY "t171"."st", "t171"."sl", "t171"."s"
  ) AS "t173" ON "t150"."st" = "t173"."gt" AND "t150"."sl" = "t173"."gl" AND "t150"."s" = "t173"."gss"), "__let12" AS (SELECT "t230"."trade" AS "trade", "t230"."fv" AS "fv", "t230"."mat" AS "mat", "t230"."pcid" AS "pcid", "t230"."dcid" AS "dcid", CASE WHEN CAST(1.0 AS NUMBER(2,1)) + "t230"."ff" * "t230"."tt" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t230"."notional" * CAST("t230"."dir" AS DOUBLE) * ("t230"."ff" - "t230"."k") * "t230"."tt" AS DOUBLE) / CAST(CAST(1.0 AS NUMBER(2,1)) + "t230"."ff" * "t230"."tt" AS DOUBLE)) END * "t230"."qd" AS "pv", "t230"."notional" * CAST("t230"."dir" AS DOUBLE) * "t230"."qd" * (CAST(1.0 AS NUMBER(2,1)) + "t230"."k" * "t230"."tt") * CASE WHEN "t230"."qv" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t230"."qm" AS DOUBLE) / CAST("t230"."qv" AS DOUBLE)) END AS "kk"
  FROM (
    SELECT 1 AS "__d", "t227"."trade", "t227"."fv", "t227"."mat", "t227"."k", "t227"."notional", "t227"."dir", "t227"."pcid", "t227"."dcid", "t227"."qv", "t227"."qm", "t229"."qd", (CAST(CAST(DATEDIFF(DAY, "t227"."fv", "t227"."mat") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS "tt", CASE WHEN (CAST(CAST(DATEDIFF(DAY, "t227"."fv", "t227"."mat") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CASE WHEN "t227"."qm" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t227"."qv" AS DOUBLE) / CAST("t227"."qm" AS DOUBLE)) END - CAST(1.0 AS NUMBER(2,1)) AS DOUBLE) / CAST((CAST(CAST(DATEDIFF(DAY, "t227"."fv", "t227"."mat") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE)) END AS "ff"
    FROM (
      SELECT "t224"."trade", "t224"."fv", "t224"."mat", "t224"."k", "t224"."notional", "t224"."dir", "t224"."pcid", "t224"."dcid", "t224"."qv", "t226"."qm", "t224"."dcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t224"."fv") AS "qd_key"
      FROM (
        SELECT "t221"."trade", "t221"."fv", "t221"."mat", "t221"."k", "t221"."notional", "t221"."dir", "t221"."pcid", "t221"."dcid", "t223"."qv", "t221"."pcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t221"."mat") AS "qm_key"
        FROM (
          SELECT "t218"."trade" AS "trade", "t218"."fv" AS "fv", CASE WHEN "t218"."ibdc" = 'F' THEN "t220"."fz_fol" WHEN "t218"."ibdc" = 'P' THEN "t220"."fz_pre" ELSE "t220"."fz_mf" END AS "mat", "t218"."k" AS "k", "t218"."notional" AS "notional", "t218"."dir" AS "dir", "t218"."pcid" AS "pcid", "t218"."dcid" AS "dcid", "t218"."pcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t218"."fv") AS "qv_key"
          FROM (
            SELECT "t215"."trade", "t215"."fv", "t215"."k", "t215"."notional", "t215"."dir", "t215"."ibdc", "t215"."pcid", "t217"."dcid", "t215"."ici" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t215"."fm") AS "fz_key"
            FROM (
              SELECT "t208"."trade", "t208"."fv", "t208"."fm", "t208"."k", "t208"."notional", "t208"."dir", "t214"."ici", "t214"."ibdc", "t214"."pcid", 'EUR' AS "ccy"
              FROM "FRAS" AS "t208"
              INNER DIRECTED JOIN (
                SELECT "t209"."idx" AS "ix", "t211"."ici" AS "ici", "t209"."ibdc" AS "ibdc", "t213"."pcid" AS "pcid"
                FROM "INDICES" AS "t209"
                INNER DIRECTED JOIN (
                  SELECT "t210"."cal" AS "ixc", "t210"."ci" AS "ici"
                  FROM "CALS" AS "t210"
                ) AS "t211" ON "t209"."icl" = "t211"."ixc" FIRST("t211")
                INNER DIRECTED JOIN (
                  SELECT "t212"."curve" AS "ixp", "t212"."cid" AS "pcid"
                  FROM "CURVES" AS "t212"
                ) AS "t213" ON "t209"."pcurve" = "t213"."ixp" FIRST("t213")
              ) AS "t214" ON "t208"."fidx" = "t214"."ix" FIRST("t214")
            ) AS "t215"
            INNER DIRECTED JOIN (
              SELECT "t216"."curve" AS "dcn", "t216"."cid" AS "dcid"
              FROM "CURVES" AS "t216"
            ) AS "t217" ON "t217"."dcn" = CASE WHEN "t215"."ccy" = 'EUR' THEN 'EUR_D' ELSE 'USD_D' END FIRST("t217")
          ) AS "t218"
          INNER DIRECTED JOIN (
            SELECT "t219"."akey" AS "fz_k", "t219"."fol" AS "fz_fol", "t219"."pre" AS "fz_pre", "t219"."mf" AS "fz_mf"
            FROM "__let2" AS "t219"
          ) AS "t220" ON "t218"."fz_key" = "t220"."fz_k" FIRST("t220")
        ) AS "t221"
        INNER DIRECTED JOIN (
          SELECT "t222"."gkey" AS "qv_k", "t222"."df" AS "qv"
          FROM "__let7" AS "t222"
        ) AS "t223" ON "t221"."qv_key" = "t223"."qv_k" FIRST("t223")
      ) AS "t224"
      INNER DIRECTED JOIN (
        SELECT "t225"."gkey" AS "qm_k", "t225"."df" AS "qm"
        FROM "__let7" AS "t225"
      ) AS "t226" ON "t224"."qm_key" = "t226"."qm_k" FIRST("t226")
    ) AS "t227"
    INNER DIRECTED JOIN (
      SELECT "t228"."gkey" AS "qd_k", "t228"."df" AS "qd"
      FROM "__let7" AS "t228"
    ) AS "t229" ON "t227"."qd_key" = "t229"."qd_k" FIRST("t229")
  ) UNPIVOT ("__o" FOR "__c" IN ("__d")) AS "t230"), "__let13" AS (SELECT "t255"."trade", "t255"."ds", "t255"."de", "t255"."dcid", "t255"."notional" * (CAST(1.0 AS NUMBER(2,1)) + "t255"."k" * (CAST(CAST(DATEDIFF(DAY, "t255"."ds", "t255"."de") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE))) * "t257"."qe" AS "ae", "t255"."notional" * "t255"."qs" AS "bs"
  FROM (
    SELECT "t252"."trade", "t252"."notional", "t252"."ds", "t252"."de", "t252"."k", "t252"."dcid", "t254"."qs", "t252"."dcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t252"."de") AS "qe_key"
    FROM (
      SELECT "t249"."trade" AS "trade", "t249"."notional" AS "notional", "t249"."ds" AS "ds", "t249"."de" AS "de", "t249"."k" AS "k", "t251"."dcid" AS "dcid", "t251"."dcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t249"."ds") AS "qs_key"
      FROM "DEPOSITS" AS "t249"
      INNER DIRECTED JOIN (
        SELECT "t250"."curve" AS "dcn", "t250"."cid" AS "dcid"
        FROM "CURVES" AS "t250"
      ) AS "t251" ON "t251"."dcn" = CASE WHEN "t249"."ccy" = 'EUR' THEN 'EUR_D' ELSE 'USD_D' END FIRST("t251")
    ) AS "t252"
    INNER DIRECTED JOIN (
      SELECT "t253"."gkey" AS "qs_k", "t253"."df" AS "qs"
      FROM "__let7" AS "t253"
    ) AS "t254" ON "t252"."qs_key" = "t254"."qs_k" FIRST("t254")
  ) AS "t255"
  INNER DIRECTED JOIN (
    SELECT "t256"."gkey" AS "qe_k", "t256"."df" AS "qe"
    FROM "__let7" AS "t256"
  ) AS "t257" ON "t255"."qe_key" = "t257"."qe_k" FIRST("t257"))
SELECT "t270"."trade" AS "trade", "t270"."cv" AS "cv", "t270"."pl" AS "pl", SUM("t270"."d") AS "delta"
FROM (
  SELECT "t72"."trade" AS "trade", "t76"."w_cv" AS "cv", "t76"."w_pl" AS "pl", (CAST(0.0 AS NUMBER(1,1)) - CAST("t72"."dir" AS DOUBLE) * "t72"."amount" * "t72"."pd") * "t76"."w_s" AS "d"
  FROM (
    SELECT "t52"."trade", "t52"."dir", "t52"."amount", "t71"."pd", "t52"."dcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t52"."pay") AS "w_key"
    FROM (
      SELECT "t51"."st" AS "trade", "t51"."dir" AS "dir", "t51"."pay" AS "pay", "t51"."dcid" AS "dcid", "t51"."notional" * "t51"."rate" * "t51"."yf" AS "amount", "t51"."dcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t51"."pay") AS "pd_key"
      FROM "__let4" AS "t51"
      WHERE "t51"."kind" = 'FIXED' AND "t51"."pay" > DATE '2026-12-21'
    ) AS "t52"
    INNER DIRECTED JOIN (
      SELECT "t70"."gkey" AS "pd_k", "t70"."df" AS "pd"
      FROM "__let7" AS "t70"
    ) AS "t71" ON "t52"."pd_key" = "t71"."pd_k" FIRST("t71")
  ) AS "t72"
  INNER DIRECTED JOIN (
    SELECT "t75"."skey" AS "w_k", "t75"."scv" AS "w_cv", "t75"."sp" AS "w_pl", "t75"."s" AS "w_s"
    FROM (
      SELECT 1 AS "__d", "t75".*
      FROM (
        SELECT "t73"."gkey" AS "skey", "t73"."gc" AS "scv", "t73"."pa" AS "sp", CASE WHEN "t73"."kind" = 'E' THEN CASE WHEN "t73"."extrap" = 'FLAT_ZERO' THEN CAST(0.0 AS NUMBER(1,1)) WHEN "t73"."interp" = 'LINEAR_ZERO' THEN CAST(0.0 AS NUMBER(1,1)) - ("t73"."t" - "t73"."a") * CASE WHEN "t73"."a" - "t73"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t73"."a" AS DOUBLE) / CAST("t73"."a" - "t73"."ta" AS DOUBLE)) END ELSE CAST(0.0 AS NUMBER(1,1)) - ("t73"."t" - "t73"."a") * CASE WHEN "t73"."a" - "t73"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t73"."ta" AS DOUBLE) / CAST("t73"."a" - "t73"."ta" AS DOUBLE)) END END WHEN "t73"."interp" = 'LINEAR_ZERO' THEN (CAST(1.0 AS NUMBER(2,1)) - CASE WHEN "t73"."b" - "t73"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t73"."t" - "t73"."a" AS DOUBLE) / CAST("t73"."b" - "t73"."a" AS DOUBLE)) END) * "t73"."t" ELSE "t73"."a" * (CAST(1.0 AS NUMBER(2,1)) - CASE WHEN "t73"."b" - "t73"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t73"."t" - "t73"."a" AS DOUBLE) / CAST("t73"."b" - "t73"."a" AS DOUBLE)) END) END AS "s"
        FROM "__let6" AS "t73"
        UNION ALL
        SELECT "t74"."gkey" AS "skey", "t74"."gc" AS "scv", "t74"."pb" AS "sp", CASE WHEN "t74"."kind" = 'E' THEN CASE WHEN "t74"."extrap" = 'FLAT_ZERO' THEN "t74"."t" WHEN "t74"."interp" = 'LINEAR_ZERO' THEN "t74"."a" + ("t74"."t" - "t74"."a") * (CAST(1.0 AS NUMBER(2,1)) + CASE WHEN "t74"."a" - "t74"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t74"."a" AS DOUBLE) / CAST("t74"."a" - "t74"."ta" AS DOUBLE)) END) ELSE "t74"."a" + ("t74"."t" - "t74"."a") * CASE WHEN "t74"."a" - "t74"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t74"."a" AS DOUBLE) / CAST("t74"."a" - "t74"."ta" AS DOUBLE)) END END WHEN "t74"."interp" = 'LINEAR_ZERO' THEN CASE WHEN "t74"."b" - "t74"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t74"."t" - "t74"."a" AS DOUBLE) / CAST("t74"."b" - "t74"."a" AS DOUBLE)) END * "t74"."t" ELSE "t74"."b" * CASE WHEN "t74"."b" - "t74"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t74"."t" - "t74"."a" AS DOUBLE) / CAST("t74"."b" - "t74"."a" AS DOUBLE)) END END AS "s"
        FROM "__let6" AS "t74"
      ) AS "t75"
    ) UNPIVOT ("__o" FOR "__c" IN ("__d")) AS "t75"
    WHERE ("t75"."s" IS DISTINCT FROM CAST(0.0 AS NUMBER(1,1)))
  ) AS "t76" ON "t72"."w_key" = "t76"."w_k" FIRST("t76")
  UNION ALL
  SELECT "t104"."trade" AS "trade", "t108"."w_cv" AS "cv", "t108"."w_pl" AS "pl", (CAST(0.0 AS NUMBER(1,1)) - "t104"."kk") * "t108"."w_s" AS "d"
  FROM (
    SELECT "t103"."trade" AS "trade", "t103"."kk" AS "kk", "t103"."pcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t103"."v") AS "w_key"
    FROM "__let8" AS "t103"
  ) AS "t104"
  INNER DIRECTED JOIN (
    SELECT "t107"."skey" AS "w_k", "t107"."scv" AS "w_cv", "t107"."sp" AS "w_pl", "t107"."s" AS "w_s"
    FROM (
      SELECT 1 AS "__d", "t107".*
      FROM (
        SELECT "t105"."gkey" AS "skey", "t105"."gc" AS "scv", "t105"."pa" AS "sp", CASE WHEN "t105"."kind" = 'E' THEN CASE WHEN "t105"."extrap" = 'FLAT_ZERO' THEN CAST(0.0 AS NUMBER(1,1)) WHEN "t105"."interp" = 'LINEAR_ZERO' THEN CAST(0.0 AS NUMBER(1,1)) - ("t105"."t" - "t105"."a") * CASE WHEN "t105"."a" - "t105"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t105"."a" AS DOUBLE) / CAST("t105"."a" - "t105"."ta" AS DOUBLE)) END ELSE CAST(0.0 AS NUMBER(1,1)) - ("t105"."t" - "t105"."a") * CASE WHEN "t105"."a" - "t105"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t105"."ta" AS DOUBLE) / CAST("t105"."a" - "t105"."ta" AS DOUBLE)) END END WHEN "t105"."interp" = 'LINEAR_ZERO' THEN (CAST(1.0 AS NUMBER(2,1)) - CASE WHEN "t105"."b" - "t105"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t105"."t" - "t105"."a" AS DOUBLE) / CAST("t105"."b" - "t105"."a" AS DOUBLE)) END) * "t105"."t" ELSE "t105"."a" * (CAST(1.0 AS NUMBER(2,1)) - CASE WHEN "t105"."b" - "t105"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t105"."t" - "t105"."a" AS DOUBLE) / CAST("t105"."b" - "t105"."a" AS DOUBLE)) END) END AS "s"
        FROM "__let6" AS "t105"
        UNION ALL
        SELECT "t106"."gkey" AS "skey", "t106"."gc" AS "scv", "t106"."pb" AS "sp", CASE WHEN "t106"."kind" = 'E' THEN CASE WHEN "t106"."extrap" = 'FLAT_ZERO' THEN "t106"."t" WHEN "t106"."interp" = 'LINEAR_ZERO' THEN "t106"."a" + ("t106"."t" - "t106"."a") * (CAST(1.0 AS NUMBER(2,1)) + CASE WHEN "t106"."a" - "t106"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t106"."a" AS DOUBLE) / CAST("t106"."a" - "t106"."ta" AS DOUBLE)) END) ELSE "t106"."a" + ("t106"."t" - "t106"."a") * CASE WHEN "t106"."a" - "t106"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t106"."a" AS DOUBLE) / CAST("t106"."a" - "t106"."ta" AS DOUBLE)) END END WHEN "t106"."interp" = 'LINEAR_ZERO' THEN CASE WHEN "t106"."b" - "t106"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t106"."t" - "t106"."a" AS DOUBLE) / CAST("t106"."b" - "t106"."a" AS DOUBLE)) END * "t106"."t" ELSE "t106"."b" * CASE WHEN "t106"."b" - "t106"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t106"."t" - "t106"."a" AS DOUBLE) / CAST("t106"."b" - "t106"."a" AS DOUBLE)) END END AS "s"
        FROM "__let6" AS "t106"
      ) AS "t107"
    ) UNPIVOT ("__o" FOR "__c" IN ("__d")) AS "t107"
    WHERE ("t107"."s" IS DISTINCT FROM CAST(0.0 AS NUMBER(1,1)))
  ) AS "t108" ON "t104"."w_key" = "t108"."w_k" FIRST("t108")
  UNION ALL
  SELECT "t110"."trade" AS "trade", "t114"."w_cv" AS "cv", "t114"."w_pl" AS "pl", "t110"."kk" * "t114"."w_s" AS "d"
  FROM (
    SELECT "t109"."trade" AS "trade", "t109"."kk" AS "kk", "t109"."pcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t109"."mat") AS "w_key"
    FROM "__let8" AS "t109"
  ) AS "t110"
  INNER DIRECTED JOIN (
    SELECT "t113"."skey" AS "w_k", "t113"."scv" AS "w_cv", "t113"."sp" AS "w_pl", "t113"."s" AS "w_s"
    FROM (
      SELECT 1 AS "__d", "t113".*
      FROM (
        SELECT "t111"."gkey" AS "skey", "t111"."gc" AS "scv", "t111"."pa" AS "sp", CASE WHEN "t111"."kind" = 'E' THEN CASE WHEN "t111"."extrap" = 'FLAT_ZERO' THEN CAST(0.0 AS NUMBER(1,1)) WHEN "t111"."interp" = 'LINEAR_ZERO' THEN CAST(0.0 AS NUMBER(1,1)) - ("t111"."t" - "t111"."a") * CASE WHEN "t111"."a" - "t111"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t111"."a" AS DOUBLE) / CAST("t111"."a" - "t111"."ta" AS DOUBLE)) END ELSE CAST(0.0 AS NUMBER(1,1)) - ("t111"."t" - "t111"."a") * CASE WHEN "t111"."a" - "t111"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t111"."ta" AS DOUBLE) / CAST("t111"."a" - "t111"."ta" AS DOUBLE)) END END WHEN "t111"."interp" = 'LINEAR_ZERO' THEN (CAST(1.0 AS NUMBER(2,1)) - CASE WHEN "t111"."b" - "t111"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t111"."t" - "t111"."a" AS DOUBLE) / CAST("t111"."b" - "t111"."a" AS DOUBLE)) END) * "t111"."t" ELSE "t111"."a" * (CAST(1.0 AS NUMBER(2,1)) - CASE WHEN "t111"."b" - "t111"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t111"."t" - "t111"."a" AS DOUBLE) / CAST("t111"."b" - "t111"."a" AS DOUBLE)) END) END AS "s"
        FROM "__let6" AS "t111"
        UNION ALL
        SELECT "t112"."gkey" AS "skey", "t112"."gc" AS "scv", "t112"."pb" AS "sp", CASE WHEN "t112"."kind" = 'E' THEN CASE WHEN "t112"."extrap" = 'FLAT_ZERO' THEN "t112"."t" WHEN "t112"."interp" = 'LINEAR_ZERO' THEN "t112"."a" + ("t112"."t" - "t112"."a") * (CAST(1.0 AS NUMBER(2,1)) + CASE WHEN "t112"."a" - "t112"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t112"."a" AS DOUBLE) / CAST("t112"."a" - "t112"."ta" AS DOUBLE)) END) ELSE "t112"."a" + ("t112"."t" - "t112"."a") * CASE WHEN "t112"."a" - "t112"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t112"."a" AS DOUBLE) / CAST("t112"."a" - "t112"."ta" AS DOUBLE)) END END WHEN "t112"."interp" = 'LINEAR_ZERO' THEN CASE WHEN "t112"."b" - "t112"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t112"."t" - "t112"."a" AS DOUBLE) / CAST("t112"."b" - "t112"."a" AS DOUBLE)) END * "t112"."t" ELSE "t112"."b" * CASE WHEN "t112"."b" - "t112"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t112"."t" - "t112"."a" AS DOUBLE) / CAST("t112"."b" - "t112"."a" AS DOUBLE)) END END AS "s"
        FROM "__let6" AS "t112"
      ) AS "t113"
    ) UNPIVOT ("__o" FOR "__c" IN ("__d")) AS "t113"
    WHERE ("t113"."s" IS DISTINCT FROM CAST(0.0 AS NUMBER(1,1)))
  ) AS "t114" ON "t110"."w_key" = "t114"."w_k" FIRST("t114")
  UNION ALL
  SELECT "t116"."trade" AS "trade", "t120"."w_cv" AS "cv", "t120"."w_pl" AS "pl", (CAST(0.0 AS NUMBER(1,1)) - "t116"."pv") * "t120"."w_s" AS "d"
  FROM (
    SELECT "t115"."trade" AS "trade", "t115"."pv" AS "pv", "t115"."dcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t115"."pay") AS "w_key"
    FROM "__let8" AS "t115"
  ) AS "t116"
  INNER DIRECTED JOIN (
    SELECT "t119"."skey" AS "w_k", "t119"."scv" AS "w_cv", "t119"."sp" AS "w_pl", "t119"."s" AS "w_s"
    FROM (
      SELECT 1 AS "__d", "t119".*
      FROM (
        SELECT "t117"."gkey" AS "skey", "t117"."gc" AS "scv", "t117"."pa" AS "sp", CASE WHEN "t117"."kind" = 'E' THEN CASE WHEN "t117"."extrap" = 'FLAT_ZERO' THEN CAST(0.0 AS NUMBER(1,1)) WHEN "t117"."interp" = 'LINEAR_ZERO' THEN CAST(0.0 AS NUMBER(1,1)) - ("t117"."t" - "t117"."a") * CASE WHEN "t117"."a" - "t117"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t117"."a" AS DOUBLE) / CAST("t117"."a" - "t117"."ta" AS DOUBLE)) END ELSE CAST(0.0 AS NUMBER(1,1)) - ("t117"."t" - "t117"."a") * CASE WHEN "t117"."a" - "t117"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t117"."ta" AS DOUBLE) / CAST("t117"."a" - "t117"."ta" AS DOUBLE)) END END WHEN "t117"."interp" = 'LINEAR_ZERO' THEN (CAST(1.0 AS NUMBER(2,1)) - CASE WHEN "t117"."b" - "t117"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t117"."t" - "t117"."a" AS DOUBLE) / CAST("t117"."b" - "t117"."a" AS DOUBLE)) END) * "t117"."t" ELSE "t117"."a" * (CAST(1.0 AS NUMBER(2,1)) - CASE WHEN "t117"."b" - "t117"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t117"."t" - "t117"."a" AS DOUBLE) / CAST("t117"."b" - "t117"."a" AS DOUBLE)) END) END AS "s"
        FROM "__let6" AS "t117"
        UNION ALL
        SELECT "t118"."gkey" AS "skey", "t118"."gc" AS "scv", "t118"."pb" AS "sp", CASE WHEN "t118"."kind" = 'E' THEN CASE WHEN "t118"."extrap" = 'FLAT_ZERO' THEN "t118"."t" WHEN "t118"."interp" = 'LINEAR_ZERO' THEN "t118"."a" + ("t118"."t" - "t118"."a") * (CAST(1.0 AS NUMBER(2,1)) + CASE WHEN "t118"."a" - "t118"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t118"."a" AS DOUBLE) / CAST("t118"."a" - "t118"."ta" AS DOUBLE)) END) ELSE "t118"."a" + ("t118"."t" - "t118"."a") * CASE WHEN "t118"."a" - "t118"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t118"."a" AS DOUBLE) / CAST("t118"."a" - "t118"."ta" AS DOUBLE)) END END WHEN "t118"."interp" = 'LINEAR_ZERO' THEN CASE WHEN "t118"."b" - "t118"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t118"."t" - "t118"."a" AS DOUBLE) / CAST("t118"."b" - "t118"."a" AS DOUBLE)) END * "t118"."t" ELSE "t118"."b" * CASE WHEN "t118"."b" - "t118"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t118"."t" - "t118"."a" AS DOUBLE) / CAST("t118"."b" - "t118"."a" AS DOUBLE)) END END AS "s"
        FROM "__let6" AS "t118"
      ) AS "t119"
    ) UNPIVOT ("__o" FOR "__c" IN ("__d")) AS "t119"
    WHERE ("t119"."s" IS DISTINCT FROM CAST(0.0 AS NUMBER(1,1)))
  ) AS "t120" ON "t116"."w_key" = "t120"."w_k" FIRST("t120")
  UNION ALL
  SELECT "t174"."trade" AS "trade", "t189"."h_cv" AS "cv", "t189"."h_pl" AS "pl", "t174"."mm" * "t189"."h_s" AS "d"
  FROM "__let11" AS "t174"
  INNER DIRECTED JOIN (
    SELECT "t187"."st" AS "ht", "t187"."sl" AS "hl", "t187"."s" AS "hs", "t187"."cv" AS "h_cv", "t187"."pl" AS "h_pl", SUM("t187"."gd") AS "h_s"
    FROM (
      SELECT "t176"."st" AS "st", "t176"."sl" AS "sl", "t176"."s" AS "s", "t180"."w_cv" AS "cv", "t180"."w_pl" AS "pl", CAST(0.0 AS NUMBER(1,1)) - "t176"."u" * "t180"."w_s" AS "gd"
      FROM (
        SELECT "t175"."st" AS "st", "t175"."sl" AS "sl", "t175"."s" AS "s", "t175"."u" AS "u", "t175"."pcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t175"."fd") AS "w_key"
        FROM "__let10" AS "t175"
      ) AS "t176"
      INNER DIRECTED JOIN (
        SELECT "t179"."skey" AS "w_k", "t179"."scv" AS "w_cv", "t179"."sp" AS "w_pl", "t179"."s" AS "w_s"
        FROM (
          SELECT 1 AS "__d", "t179".*
          FROM (
            SELECT "t177"."gkey" AS "skey", "t177"."gc" AS "scv", "t177"."pa" AS "sp", CASE WHEN "t177"."kind" = 'E' THEN CASE WHEN "t177"."extrap" = 'FLAT_ZERO' THEN CAST(0.0 AS NUMBER(1,1)) WHEN "t177"."interp" = 'LINEAR_ZERO' THEN CAST(0.0 AS NUMBER(1,1)) - ("t177"."t" - "t177"."a") * CASE WHEN "t177"."a" - "t177"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t177"."a" AS DOUBLE) / CAST("t177"."a" - "t177"."ta" AS DOUBLE)) END ELSE CAST(0.0 AS NUMBER(1,1)) - ("t177"."t" - "t177"."a") * CASE WHEN "t177"."a" - "t177"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t177"."ta" AS DOUBLE) / CAST("t177"."a" - "t177"."ta" AS DOUBLE)) END END WHEN "t177"."interp" = 'LINEAR_ZERO' THEN (CAST(1.0 AS NUMBER(2,1)) - CASE WHEN "t177"."b" - "t177"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t177"."t" - "t177"."a" AS DOUBLE) / CAST("t177"."b" - "t177"."a" AS DOUBLE)) END) * "t177"."t" ELSE "t177"."a" * (CAST(1.0 AS NUMBER(2,1)) - CASE WHEN "t177"."b" - "t177"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t177"."t" - "t177"."a" AS DOUBLE) / CAST("t177"."b" - "t177"."a" AS DOUBLE)) END) END AS "s"
            FROM "__let6" AS "t177"
            UNION ALL
            SELECT "t178"."gkey" AS "skey", "t178"."gc" AS "scv", "t178"."pb" AS "sp", CASE WHEN "t178"."kind" = 'E' THEN CASE WHEN "t178"."extrap" = 'FLAT_ZERO' THEN "t178"."t" WHEN "t178"."interp" = 'LINEAR_ZERO' THEN "t178"."a" + ("t178"."t" - "t178"."a") * (CAST(1.0 AS NUMBER(2,1)) + CASE WHEN "t178"."a" - "t178"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t178"."a" AS DOUBLE) / CAST("t178"."a" - "t178"."ta" AS DOUBLE)) END) ELSE "t178"."a" + ("t178"."t" - "t178"."a") * CASE WHEN "t178"."a" - "t178"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t178"."a" AS DOUBLE) / CAST("t178"."a" - "t178"."ta" AS DOUBLE)) END END WHEN "t178"."interp" = 'LINEAR_ZERO' THEN CASE WHEN "t178"."b" - "t178"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t178"."t" - "t178"."a" AS DOUBLE) / CAST("t178"."b" - "t178"."a" AS DOUBLE)) END * "t178"."t" ELSE "t178"."b" * CASE WHEN "t178"."b" - "t178"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t178"."t" - "t178"."a" AS DOUBLE) / CAST("t178"."b" - "t178"."a" AS DOUBLE)) END END AS "s"
            FROM "__let6" AS "t178"
          ) AS "t179"
        ) UNPIVOT ("__o" FOR "__c" IN ("__d")) AS "t179"
        WHERE ("t179"."s" IS DISTINCT FROM CAST(0.0 AS NUMBER(1,1)))
      ) AS "t180" ON "t176"."w_key" = "t180"."w_k" FIRST("t180")
      UNION ALL
      SELECT "t182"."st" AS "st", "t182"."sl" AS "sl", "t182"."s" AS "s", "t186"."w_cv" AS "cv", "t186"."w_pl" AS "pl", "t182"."u" * "t186"."w_s" AS "gd"
      FROM (
        SELECT "t181"."st" AS "st", "t181"."sl" AS "sl", "t181"."s" AS "s", "t181"."u" AS "u", "t181"."pcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t181"."fn") AS "w_key"
        FROM "__let10" AS "t181"
      ) AS "t182"
      INNER DIRECTED JOIN (
        SELECT "t185"."skey" AS "w_k", "t185"."scv" AS "w_cv", "t185"."sp" AS "w_pl", "t185"."s" AS "w_s"
        FROM (
          SELECT 1 AS "__d", "t185".*
          FROM (
            SELECT "t183"."gkey" AS "skey", "t183"."gc" AS "scv", "t183"."pa" AS "sp", CASE WHEN "t183"."kind" = 'E' THEN CASE WHEN "t183"."extrap" = 'FLAT_ZERO' THEN CAST(0.0 AS NUMBER(1,1)) WHEN "t183"."interp" = 'LINEAR_ZERO' THEN CAST(0.0 AS NUMBER(1,1)) - ("t183"."t" - "t183"."a") * CASE WHEN "t183"."a" - "t183"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t183"."a" AS DOUBLE) / CAST("t183"."a" - "t183"."ta" AS DOUBLE)) END ELSE CAST(0.0 AS NUMBER(1,1)) - ("t183"."t" - "t183"."a") * CASE WHEN "t183"."a" - "t183"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t183"."ta" AS DOUBLE) / CAST("t183"."a" - "t183"."ta" AS DOUBLE)) END END WHEN "t183"."interp" = 'LINEAR_ZERO' THEN (CAST(1.0 AS NUMBER(2,1)) - CASE WHEN "t183"."b" - "t183"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t183"."t" - "t183"."a" AS DOUBLE) / CAST("t183"."b" - "t183"."a" AS DOUBLE)) END) * "t183"."t" ELSE "t183"."a" * (CAST(1.0 AS NUMBER(2,1)) - CASE WHEN "t183"."b" - "t183"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t183"."t" - "t183"."a" AS DOUBLE) / CAST("t183"."b" - "t183"."a" AS DOUBLE)) END) END AS "s"
            FROM "__let6" AS "t183"
            UNION ALL
            SELECT "t184"."gkey" AS "skey", "t184"."gc" AS "scv", "t184"."pb" AS "sp", CASE WHEN "t184"."kind" = 'E' THEN CASE WHEN "t184"."extrap" = 'FLAT_ZERO' THEN "t184"."t" WHEN "t184"."interp" = 'LINEAR_ZERO' THEN "t184"."a" + ("t184"."t" - "t184"."a") * (CAST(1.0 AS NUMBER(2,1)) + CASE WHEN "t184"."a" - "t184"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t184"."a" AS DOUBLE) / CAST("t184"."a" - "t184"."ta" AS DOUBLE)) END) ELSE "t184"."a" + ("t184"."t" - "t184"."a") * CASE WHEN "t184"."a" - "t184"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t184"."a" AS DOUBLE) / CAST("t184"."a" - "t184"."ta" AS DOUBLE)) END END WHEN "t184"."interp" = 'LINEAR_ZERO' THEN CASE WHEN "t184"."b" - "t184"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t184"."t" - "t184"."a" AS DOUBLE) / CAST("t184"."b" - "t184"."a" AS DOUBLE)) END * "t184"."t" ELSE "t184"."b" * CASE WHEN "t184"."b" - "t184"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t184"."t" - "t184"."a" AS DOUBLE) / CAST("t184"."b" - "t184"."a" AS DOUBLE)) END END AS "s"
            FROM "__let6" AS "t184"
          ) AS "t185"
        ) UNPIVOT ("__o" FOR "__c" IN ("__d")) AS "t185"
        WHERE ("t185"."s" IS DISTINCT FROM CAST(0.0 AS NUMBER(1,1)))
      ) AS "t186" ON "t182"."w_key" = "t186"."w_k" FIRST("t186")
    ) AS "t187"
    GROUP BY "t187"."st", "t187"."sl", "t187"."s", "t187"."cv", "t187"."pl"
  ) AS "t189" ON "t174"."st" = "t189"."ht" AND "t174"."sl" = "t189"."hl" AND "t174"."s" = "t189"."hs" FIRST("t189")
  UNION ALL
  SELECT "t191"."trade" AS "trade", "t195"."w_cv" AS "cv", "t195"."w_pl" AS "pl", (CAST(0.0 AS NUMBER(1,1)) - "t191"."mm") * "t195"."w_s" AS "d"
  FROM (
    SELECT "t190"."trade" AS "trade", "t190"."mm" AS "mm", "t190"."pcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t190"."v0") AS "w_key"
    FROM "__let11" AS "t190"
    WHERE "t190"."lookback" = 0
  ) AS "t191"
  INNER DIRECTED JOIN (
    SELECT "t194"."skey" AS "w_k", "t194"."scv" AS "w_cv", "t194"."sp" AS "w_pl", "t194"."s" AS "w_s"
    FROM (
      SELECT 1 AS "__d", "t194".*
      FROM (
        SELECT "t192"."gkey" AS "skey", "t192"."gc" AS "scv", "t192"."pa" AS "sp", CASE WHEN "t192"."kind" = 'E' THEN CASE WHEN "t192"."extrap" = 'FLAT_ZERO' THEN CAST(0.0 AS NUMBER(1,1)) WHEN "t192"."interp" = 'LINEAR_ZERO' THEN CAST(0.0 AS NUMBER(1,1)) - ("t192"."t" - "t192"."a") * CASE WHEN "t192"."a" - "t192"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t192"."a" AS DOUBLE) / CAST("t192"."a" - "t192"."ta" AS DOUBLE)) END ELSE CAST(0.0 AS NUMBER(1,1)) - ("t192"."t" - "t192"."a") * CASE WHEN "t192"."a" - "t192"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t192"."ta" AS DOUBLE) / CAST("t192"."a" - "t192"."ta" AS DOUBLE)) END END WHEN "t192"."interp" = 'LINEAR_ZERO' THEN (CAST(1.0 AS NUMBER(2,1)) - CASE WHEN "t192"."b" - "t192"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t192"."t" - "t192"."a" AS DOUBLE) / CAST("t192"."b" - "t192"."a" AS DOUBLE)) END) * "t192"."t" ELSE "t192"."a" * (CAST(1.0 AS NUMBER(2,1)) - CASE WHEN "t192"."b" - "t192"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t192"."t" - "t192"."a" AS DOUBLE) / CAST("t192"."b" - "t192"."a" AS DOUBLE)) END) END AS "s"
        FROM "__let6" AS "t192"
        UNION ALL
        SELECT "t193"."gkey" AS "skey", "t193"."gc" AS "scv", "t193"."pb" AS "sp", CASE WHEN "t193"."kind" = 'E' THEN CASE WHEN "t193"."extrap" = 'FLAT_ZERO' THEN "t193"."t" WHEN "t193"."interp" = 'LINEAR_ZERO' THEN "t193"."a" + ("t193"."t" - "t193"."a") * (CAST(1.0 AS NUMBER(2,1)) + CASE WHEN "t193"."a" - "t193"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t193"."a" AS DOUBLE) / CAST("t193"."a" - "t193"."ta" AS DOUBLE)) END) ELSE "t193"."a" + ("t193"."t" - "t193"."a") * CASE WHEN "t193"."a" - "t193"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t193"."a" AS DOUBLE) / CAST("t193"."a" - "t193"."ta" AS DOUBLE)) END END WHEN "t193"."interp" = 'LINEAR_ZERO' THEN CASE WHEN "t193"."b" - "t193"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t193"."t" - "t193"."a" AS DOUBLE) / CAST("t193"."b" - "t193"."a" AS DOUBLE)) END * "t193"."t" ELSE "t193"."b" * CASE WHEN "t193"."b" - "t193"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t193"."t" - "t193"."a" AS DOUBLE) / CAST("t193"."b" - "t193"."a" AS DOUBLE)) END END AS "s"
        FROM "__let6" AS "t193"
      ) AS "t194"
    ) UNPIVOT ("__o" FOR "__c" IN ("__d")) AS "t194"
    WHERE ("t194"."s" IS DISTINCT FROM CAST(0.0 AS NUMBER(1,1)))
  ) AS "t195" ON "t191"."w_key" = "t195"."w_k" FIRST("t195")
  UNION ALL
  SELECT "t197"."trade" AS "trade", "t201"."w_cv" AS "cv", "t201"."w_pl" AS "pl", "t197"."mm" * "t201"."w_s" AS "d"
  FROM (
    SELECT "t196"."trade" AS "trade", "t196"."mm" AS "mm", "t196"."pcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t196"."vt") AS "w_key"
    FROM "__let11" AS "t196"
    WHERE "t196"."lookback" = 0
  ) AS "t197"
  INNER DIRECTED JOIN (
    SELECT "t200"."skey" AS "w_k", "t200"."scv" AS "w_cv", "t200"."sp" AS "w_pl", "t200"."s" AS "w_s"
    FROM (
      SELECT 1 AS "__d", "t200".*
      FROM (
        SELECT "t198"."gkey" AS "skey", "t198"."gc" AS "scv", "t198"."pa" AS "sp", CASE WHEN "t198"."kind" = 'E' THEN CASE WHEN "t198"."extrap" = 'FLAT_ZERO' THEN CAST(0.0 AS NUMBER(1,1)) WHEN "t198"."interp" = 'LINEAR_ZERO' THEN CAST(0.0 AS NUMBER(1,1)) - ("t198"."t" - "t198"."a") * CASE WHEN "t198"."a" - "t198"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t198"."a" AS DOUBLE) / CAST("t198"."a" - "t198"."ta" AS DOUBLE)) END ELSE CAST(0.0 AS NUMBER(1,1)) - ("t198"."t" - "t198"."a") * CASE WHEN "t198"."a" - "t198"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t198"."ta" AS DOUBLE) / CAST("t198"."a" - "t198"."ta" AS DOUBLE)) END END WHEN "t198"."interp" = 'LINEAR_ZERO' THEN (CAST(1.0 AS NUMBER(2,1)) - CASE WHEN "t198"."b" - "t198"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t198"."t" - "t198"."a" AS DOUBLE) / CAST("t198"."b" - "t198"."a" AS DOUBLE)) END) * "t198"."t" ELSE "t198"."a" * (CAST(1.0 AS NUMBER(2,1)) - CASE WHEN "t198"."b" - "t198"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t198"."t" - "t198"."a" AS DOUBLE) / CAST("t198"."b" - "t198"."a" AS DOUBLE)) END) END AS "s"
        FROM "__let6" AS "t198"
        UNION ALL
        SELECT "t199"."gkey" AS "skey", "t199"."gc" AS "scv", "t199"."pb" AS "sp", CASE WHEN "t199"."kind" = 'E' THEN CASE WHEN "t199"."extrap" = 'FLAT_ZERO' THEN "t199"."t" WHEN "t199"."interp" = 'LINEAR_ZERO' THEN "t199"."a" + ("t199"."t" - "t199"."a") * (CAST(1.0 AS NUMBER(2,1)) + CASE WHEN "t199"."a" - "t199"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t199"."a" AS DOUBLE) / CAST("t199"."a" - "t199"."ta" AS DOUBLE)) END) ELSE "t199"."a" + ("t199"."t" - "t199"."a") * CASE WHEN "t199"."a" - "t199"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t199"."a" AS DOUBLE) / CAST("t199"."a" - "t199"."ta" AS DOUBLE)) END END WHEN "t199"."interp" = 'LINEAR_ZERO' THEN CASE WHEN "t199"."b" - "t199"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t199"."t" - "t199"."a" AS DOUBLE) / CAST("t199"."b" - "t199"."a" AS DOUBLE)) END * "t199"."t" ELSE "t199"."b" * CASE WHEN "t199"."b" - "t199"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t199"."t" - "t199"."a" AS DOUBLE) / CAST("t199"."b" - "t199"."a" AS DOUBLE)) END END AS "s"
        FROM "__let6" AS "t199"
      ) AS "t200"
    ) UNPIVOT ("__o" FOR "__c" IN ("__d")) AS "t200"
    WHERE ("t200"."s" IS DISTINCT FROM CAST(0.0 AS NUMBER(1,1)))
  ) AS "t201" ON "t197"."w_key" = "t201"."w_k" FIRST("t201")
  UNION ALL
  SELECT "t203"."trade" AS "trade", "t207"."w_cv" AS "cv", "t207"."w_pl" AS "pl", (CAST(0.0 AS NUMBER(1,1)) - "t203"."pv") * "t207"."w_s" AS "d"
  FROM (
    SELECT "t202"."trade" AS "trade", "t202"."pv" AS "pv", "t202"."dcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t202"."pay") AS "w_key"
    FROM "__let11" AS "t202"
  ) AS "t203"
  INNER DIRECTED JOIN (
    SELECT "t206"."skey" AS "w_k", "t206"."scv" AS "w_cv", "t206"."sp" AS "w_pl", "t206"."s" AS "w_s"
    FROM (
      SELECT 1 AS "__d", "t206".*
      FROM (
        SELECT "t204"."gkey" AS "skey", "t204"."gc" AS "scv", "t204"."pa" AS "sp", CASE WHEN "t204"."kind" = 'E' THEN CASE WHEN "t204"."extrap" = 'FLAT_ZERO' THEN CAST(0.0 AS NUMBER(1,1)) WHEN "t204"."interp" = 'LINEAR_ZERO' THEN CAST(0.0 AS NUMBER(1,1)) - ("t204"."t" - "t204"."a") * CASE WHEN "t204"."a" - "t204"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t204"."a" AS DOUBLE) / CAST("t204"."a" - "t204"."ta" AS DOUBLE)) END ELSE CAST(0.0 AS NUMBER(1,1)) - ("t204"."t" - "t204"."a") * CASE WHEN "t204"."a" - "t204"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t204"."ta" AS DOUBLE) / CAST("t204"."a" - "t204"."ta" AS DOUBLE)) END END WHEN "t204"."interp" = 'LINEAR_ZERO' THEN (CAST(1.0 AS NUMBER(2,1)) - CASE WHEN "t204"."b" - "t204"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t204"."t" - "t204"."a" AS DOUBLE) / CAST("t204"."b" - "t204"."a" AS DOUBLE)) END) * "t204"."t" ELSE "t204"."a" * (CAST(1.0 AS NUMBER(2,1)) - CASE WHEN "t204"."b" - "t204"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t204"."t" - "t204"."a" AS DOUBLE) / CAST("t204"."b" - "t204"."a" AS DOUBLE)) END) END AS "s"
        FROM "__let6" AS "t204"
        UNION ALL
        SELECT "t205"."gkey" AS "skey", "t205"."gc" AS "scv", "t205"."pb" AS "sp", CASE WHEN "t205"."kind" = 'E' THEN CASE WHEN "t205"."extrap" = 'FLAT_ZERO' THEN "t205"."t" WHEN "t205"."interp" = 'LINEAR_ZERO' THEN "t205"."a" + ("t205"."t" - "t205"."a") * (CAST(1.0 AS NUMBER(2,1)) + CASE WHEN "t205"."a" - "t205"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t205"."a" AS DOUBLE) / CAST("t205"."a" - "t205"."ta" AS DOUBLE)) END) ELSE "t205"."a" + ("t205"."t" - "t205"."a") * CASE WHEN "t205"."a" - "t205"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t205"."a" AS DOUBLE) / CAST("t205"."a" - "t205"."ta" AS DOUBLE)) END END WHEN "t205"."interp" = 'LINEAR_ZERO' THEN CASE WHEN "t205"."b" - "t205"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t205"."t" - "t205"."a" AS DOUBLE) / CAST("t205"."b" - "t205"."a" AS DOUBLE)) END * "t205"."t" ELSE "t205"."b" * CASE WHEN "t205"."b" - "t205"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t205"."t" - "t205"."a" AS DOUBLE) / CAST("t205"."b" - "t205"."a" AS DOUBLE)) END END AS "s"
        FROM "__let6" AS "t205"
      ) AS "t206"
    ) UNPIVOT ("__o" FOR "__c" IN ("__d")) AS "t206"
    WHERE ("t206"."s" IS DISTINCT FROM CAST(0.0 AS NUMBER(1,1)))
  ) AS "t207" ON "t203"."w_key" = "t207"."w_k" FIRST("t207")
  UNION ALL
  SELECT "t232"."trade" AS "trade", "t236"."w_cv" AS "cv", "t236"."w_pl" AS "pl", (CAST(0.0 AS NUMBER(1,1)) - "t232"."kk") * "t236"."w_s" AS "d"
  FROM (
    SELECT "t231"."trade" AS "trade", "t231"."kk" AS "kk", "t231"."pcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t231"."fv") AS "w_key"
    FROM "__let12" AS "t231"
  ) AS "t232"
  INNER DIRECTED JOIN (
    SELECT "t235"."skey" AS "w_k", "t235"."scv" AS "w_cv", "t235"."sp" AS "w_pl", "t235"."s" AS "w_s"
    FROM (
      SELECT 1 AS "__d", "t235".*
      FROM (
        SELECT "t233"."gkey" AS "skey", "t233"."gc" AS "scv", "t233"."pa" AS "sp", CASE WHEN "t233"."kind" = 'E' THEN CASE WHEN "t233"."extrap" = 'FLAT_ZERO' THEN CAST(0.0 AS NUMBER(1,1)) WHEN "t233"."interp" = 'LINEAR_ZERO' THEN CAST(0.0 AS NUMBER(1,1)) - ("t233"."t" - "t233"."a") * CASE WHEN "t233"."a" - "t233"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t233"."a" AS DOUBLE) / CAST("t233"."a" - "t233"."ta" AS DOUBLE)) END ELSE CAST(0.0 AS NUMBER(1,1)) - ("t233"."t" - "t233"."a") * CASE WHEN "t233"."a" - "t233"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t233"."ta" AS DOUBLE) / CAST("t233"."a" - "t233"."ta" AS DOUBLE)) END END WHEN "t233"."interp" = 'LINEAR_ZERO' THEN (CAST(1.0 AS NUMBER(2,1)) - CASE WHEN "t233"."b" - "t233"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t233"."t" - "t233"."a" AS DOUBLE) / CAST("t233"."b" - "t233"."a" AS DOUBLE)) END) * "t233"."t" ELSE "t233"."a" * (CAST(1.0 AS NUMBER(2,1)) - CASE WHEN "t233"."b" - "t233"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t233"."t" - "t233"."a" AS DOUBLE) / CAST("t233"."b" - "t233"."a" AS DOUBLE)) END) END AS "s"
        FROM "__let6" AS "t233"
        UNION ALL
        SELECT "t234"."gkey" AS "skey", "t234"."gc" AS "scv", "t234"."pb" AS "sp", CASE WHEN "t234"."kind" = 'E' THEN CASE WHEN "t234"."extrap" = 'FLAT_ZERO' THEN "t234"."t" WHEN "t234"."interp" = 'LINEAR_ZERO' THEN "t234"."a" + ("t234"."t" - "t234"."a") * (CAST(1.0 AS NUMBER(2,1)) + CASE WHEN "t234"."a" - "t234"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t234"."a" AS DOUBLE) / CAST("t234"."a" - "t234"."ta" AS DOUBLE)) END) ELSE "t234"."a" + ("t234"."t" - "t234"."a") * CASE WHEN "t234"."a" - "t234"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t234"."a" AS DOUBLE) / CAST("t234"."a" - "t234"."ta" AS DOUBLE)) END END WHEN "t234"."interp" = 'LINEAR_ZERO' THEN CASE WHEN "t234"."b" - "t234"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t234"."t" - "t234"."a" AS DOUBLE) / CAST("t234"."b" - "t234"."a" AS DOUBLE)) END * "t234"."t" ELSE "t234"."b" * CASE WHEN "t234"."b" - "t234"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t234"."t" - "t234"."a" AS DOUBLE) / CAST("t234"."b" - "t234"."a" AS DOUBLE)) END END AS "s"
        FROM "__let6" AS "t234"
      ) AS "t235"
    ) UNPIVOT ("__o" FOR "__c" IN ("__d")) AS "t235"
    WHERE ("t235"."s" IS DISTINCT FROM CAST(0.0 AS NUMBER(1,1)))
  ) AS "t236" ON "t232"."w_key" = "t236"."w_k" FIRST("t236")
  UNION ALL
  SELECT "t238"."trade" AS "trade", "t242"."w_cv" AS "cv", "t242"."w_pl" AS "pl", "t238"."kk" * "t242"."w_s" AS "d"
  FROM (
    SELECT "t237"."trade" AS "trade", "t237"."kk" AS "kk", "t237"."pcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t237"."mat") AS "w_key"
    FROM "__let12" AS "t237"
  ) AS "t238"
  INNER DIRECTED JOIN (
    SELECT "t241"."skey" AS "w_k", "t241"."scv" AS "w_cv", "t241"."sp" AS "w_pl", "t241"."s" AS "w_s"
    FROM (
      SELECT 1 AS "__d", "t241".*
      FROM (
        SELECT "t239"."gkey" AS "skey", "t239"."gc" AS "scv", "t239"."pa" AS "sp", CASE WHEN "t239"."kind" = 'E' THEN CASE WHEN "t239"."extrap" = 'FLAT_ZERO' THEN CAST(0.0 AS NUMBER(1,1)) WHEN "t239"."interp" = 'LINEAR_ZERO' THEN CAST(0.0 AS NUMBER(1,1)) - ("t239"."t" - "t239"."a") * CASE WHEN "t239"."a" - "t239"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t239"."a" AS DOUBLE) / CAST("t239"."a" - "t239"."ta" AS DOUBLE)) END ELSE CAST(0.0 AS NUMBER(1,1)) - ("t239"."t" - "t239"."a") * CASE WHEN "t239"."a" - "t239"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t239"."ta" AS DOUBLE) / CAST("t239"."a" - "t239"."ta" AS DOUBLE)) END END WHEN "t239"."interp" = 'LINEAR_ZERO' THEN (CAST(1.0 AS NUMBER(2,1)) - CASE WHEN "t239"."b" - "t239"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t239"."t" - "t239"."a" AS DOUBLE) / CAST("t239"."b" - "t239"."a" AS DOUBLE)) END) * "t239"."t" ELSE "t239"."a" * (CAST(1.0 AS NUMBER(2,1)) - CASE WHEN "t239"."b" - "t239"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t239"."t" - "t239"."a" AS DOUBLE) / CAST("t239"."b" - "t239"."a" AS DOUBLE)) END) END AS "s"
        FROM "__let6" AS "t239"
        UNION ALL
        SELECT "t240"."gkey" AS "skey", "t240"."gc" AS "scv", "t240"."pb" AS "sp", CASE WHEN "t240"."kind" = 'E' THEN CASE WHEN "t240"."extrap" = 'FLAT_ZERO' THEN "t240"."t" WHEN "t240"."interp" = 'LINEAR_ZERO' THEN "t240"."a" + ("t240"."t" - "t240"."a") * (CAST(1.0 AS NUMBER(2,1)) + CASE WHEN "t240"."a" - "t240"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t240"."a" AS DOUBLE) / CAST("t240"."a" - "t240"."ta" AS DOUBLE)) END) ELSE "t240"."a" + ("t240"."t" - "t240"."a") * CASE WHEN "t240"."a" - "t240"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t240"."a" AS DOUBLE) / CAST("t240"."a" - "t240"."ta" AS DOUBLE)) END END WHEN "t240"."interp" = 'LINEAR_ZERO' THEN CASE WHEN "t240"."b" - "t240"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t240"."t" - "t240"."a" AS DOUBLE) / CAST("t240"."b" - "t240"."a" AS DOUBLE)) END * "t240"."t" ELSE "t240"."b" * CASE WHEN "t240"."b" - "t240"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t240"."t" - "t240"."a" AS DOUBLE) / CAST("t240"."b" - "t240"."a" AS DOUBLE)) END END AS "s"
        FROM "__let6" AS "t240"
      ) AS "t241"
    ) UNPIVOT ("__o" FOR "__c" IN ("__d")) AS "t241"
    WHERE ("t241"."s" IS DISTINCT FROM CAST(0.0 AS NUMBER(1,1)))
  ) AS "t242" ON "t238"."w_key" = "t242"."w_k" FIRST("t242")
  UNION ALL
  SELECT "t244"."trade" AS "trade", "t248"."w_cv" AS "cv", "t248"."w_pl" AS "pl", (CAST(0.0 AS NUMBER(1,1)) - "t244"."pv") * "t248"."w_s" AS "d"
  FROM (
    SELECT "t243"."trade" AS "trade", "t243"."pv" AS "pv", "t243"."dcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t243"."fv") AS "w_key"
    FROM "__let12" AS "t243"
  ) AS "t244"
  INNER DIRECTED JOIN (
    SELECT "t247"."skey" AS "w_k", "t247"."scv" AS "w_cv", "t247"."sp" AS "w_pl", "t247"."s" AS "w_s"
    FROM (
      SELECT 1 AS "__d", "t247".*
      FROM (
        SELECT "t245"."gkey" AS "skey", "t245"."gc" AS "scv", "t245"."pa" AS "sp", CASE WHEN "t245"."kind" = 'E' THEN CASE WHEN "t245"."extrap" = 'FLAT_ZERO' THEN CAST(0.0 AS NUMBER(1,1)) WHEN "t245"."interp" = 'LINEAR_ZERO' THEN CAST(0.0 AS NUMBER(1,1)) - ("t245"."t" - "t245"."a") * CASE WHEN "t245"."a" - "t245"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t245"."a" AS DOUBLE) / CAST("t245"."a" - "t245"."ta" AS DOUBLE)) END ELSE CAST(0.0 AS NUMBER(1,1)) - ("t245"."t" - "t245"."a") * CASE WHEN "t245"."a" - "t245"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t245"."ta" AS DOUBLE) / CAST("t245"."a" - "t245"."ta" AS DOUBLE)) END END WHEN "t245"."interp" = 'LINEAR_ZERO' THEN (CAST(1.0 AS NUMBER(2,1)) - CASE WHEN "t245"."b" - "t245"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t245"."t" - "t245"."a" AS DOUBLE) / CAST("t245"."b" - "t245"."a" AS DOUBLE)) END) * "t245"."t" ELSE "t245"."a" * (CAST(1.0 AS NUMBER(2,1)) - CASE WHEN "t245"."b" - "t245"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t245"."t" - "t245"."a" AS DOUBLE) / CAST("t245"."b" - "t245"."a" AS DOUBLE)) END) END AS "s"
        FROM "__let6" AS "t245"
        UNION ALL
        SELECT "t246"."gkey" AS "skey", "t246"."gc" AS "scv", "t246"."pb" AS "sp", CASE WHEN "t246"."kind" = 'E' THEN CASE WHEN "t246"."extrap" = 'FLAT_ZERO' THEN "t246"."t" WHEN "t246"."interp" = 'LINEAR_ZERO' THEN "t246"."a" + ("t246"."t" - "t246"."a") * (CAST(1.0 AS NUMBER(2,1)) + CASE WHEN "t246"."a" - "t246"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t246"."a" AS DOUBLE) / CAST("t246"."a" - "t246"."ta" AS DOUBLE)) END) ELSE "t246"."a" + ("t246"."t" - "t246"."a") * CASE WHEN "t246"."a" - "t246"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t246"."a" AS DOUBLE) / CAST("t246"."a" - "t246"."ta" AS DOUBLE)) END END WHEN "t246"."interp" = 'LINEAR_ZERO' THEN CASE WHEN "t246"."b" - "t246"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t246"."t" - "t246"."a" AS DOUBLE) / CAST("t246"."b" - "t246"."a" AS DOUBLE)) END * "t246"."t" ELSE "t246"."b" * CASE WHEN "t246"."b" - "t246"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t246"."t" - "t246"."a" AS DOUBLE) / CAST("t246"."b" - "t246"."a" AS DOUBLE)) END END AS "s"
        FROM "__let6" AS "t246"
      ) AS "t247"
    ) UNPIVOT ("__o" FOR "__c" IN ("__d")) AS "t247"
    WHERE ("t247"."s" IS DISTINCT FROM CAST(0.0 AS NUMBER(1,1)))
  ) AS "t248" ON "t244"."w_key" = "t248"."w_k" FIRST("t248")
  UNION ALL
  SELECT "t259"."trade" AS "trade", "t263"."w_cv" AS "cv", "t263"."w_pl" AS "pl", (CAST(0.0 AS NUMBER(1,1)) - "t259"."ae") * "t263"."w_s" AS "d"
  FROM (
    SELECT "t258"."trade" AS "trade", "t258"."ae" AS "ae", "t258"."dcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t258"."de") AS "w_key"
    FROM "__let13" AS "t258"
  ) AS "t259"
  INNER DIRECTED JOIN (
    SELECT "t262"."skey" AS "w_k", "t262"."scv" AS "w_cv", "t262"."sp" AS "w_pl", "t262"."s" AS "w_s"
    FROM (
      SELECT 1 AS "__d", "t262".*
      FROM (
        SELECT "t260"."gkey" AS "skey", "t260"."gc" AS "scv", "t260"."pa" AS "sp", CASE WHEN "t260"."kind" = 'E' THEN CASE WHEN "t260"."extrap" = 'FLAT_ZERO' THEN CAST(0.0 AS NUMBER(1,1)) WHEN "t260"."interp" = 'LINEAR_ZERO' THEN CAST(0.0 AS NUMBER(1,1)) - ("t260"."t" - "t260"."a") * CASE WHEN "t260"."a" - "t260"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t260"."a" AS DOUBLE) / CAST("t260"."a" - "t260"."ta" AS DOUBLE)) END ELSE CAST(0.0 AS NUMBER(1,1)) - ("t260"."t" - "t260"."a") * CASE WHEN "t260"."a" - "t260"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t260"."ta" AS DOUBLE) / CAST("t260"."a" - "t260"."ta" AS DOUBLE)) END END WHEN "t260"."interp" = 'LINEAR_ZERO' THEN (CAST(1.0 AS NUMBER(2,1)) - CASE WHEN "t260"."b" - "t260"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t260"."t" - "t260"."a" AS DOUBLE) / CAST("t260"."b" - "t260"."a" AS DOUBLE)) END) * "t260"."t" ELSE "t260"."a" * (CAST(1.0 AS NUMBER(2,1)) - CASE WHEN "t260"."b" - "t260"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t260"."t" - "t260"."a" AS DOUBLE) / CAST("t260"."b" - "t260"."a" AS DOUBLE)) END) END AS "s"
        FROM "__let6" AS "t260"
        UNION ALL
        SELECT "t261"."gkey" AS "skey", "t261"."gc" AS "scv", "t261"."pb" AS "sp", CASE WHEN "t261"."kind" = 'E' THEN CASE WHEN "t261"."extrap" = 'FLAT_ZERO' THEN "t261"."t" WHEN "t261"."interp" = 'LINEAR_ZERO' THEN "t261"."a" + ("t261"."t" - "t261"."a") * (CAST(1.0 AS NUMBER(2,1)) + CASE WHEN "t261"."a" - "t261"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t261"."a" AS DOUBLE) / CAST("t261"."a" - "t261"."ta" AS DOUBLE)) END) ELSE "t261"."a" + ("t261"."t" - "t261"."a") * CASE WHEN "t261"."a" - "t261"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t261"."a" AS DOUBLE) / CAST("t261"."a" - "t261"."ta" AS DOUBLE)) END END WHEN "t261"."interp" = 'LINEAR_ZERO' THEN CASE WHEN "t261"."b" - "t261"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t261"."t" - "t261"."a" AS DOUBLE) / CAST("t261"."b" - "t261"."a" AS DOUBLE)) END * "t261"."t" ELSE "t261"."b" * CASE WHEN "t261"."b" - "t261"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t261"."t" - "t261"."a" AS DOUBLE) / CAST("t261"."b" - "t261"."a" AS DOUBLE)) END END AS "s"
        FROM "__let6" AS "t261"
      ) AS "t262"
    ) UNPIVOT ("__o" FOR "__c" IN ("__d")) AS "t262"
    WHERE ("t262"."s" IS DISTINCT FROM CAST(0.0 AS NUMBER(1,1)))
  ) AS "t263" ON "t259"."w_key" = "t263"."w_k" FIRST("t263")
  UNION ALL
  SELECT "t265"."trade" AS "trade", "t269"."w_cv" AS "cv", "t269"."w_pl" AS "pl", "t265"."bs" * "t269"."w_s" AS "d"
  FROM (
    SELECT "t264"."trade" AS "trade", "t264"."bs" AS "bs", "t264"."dcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t264"."ds") AS "w_key"
    FROM "__let13" AS "t264"
  ) AS "t265"
  INNER DIRECTED JOIN (
    SELECT "t268"."skey" AS "w_k", "t268"."scv" AS "w_cv", "t268"."sp" AS "w_pl", "t268"."s" AS "w_s"
    FROM (
      SELECT 1 AS "__d", "t268".*
      FROM (
        SELECT "t266"."gkey" AS "skey", "t266"."gc" AS "scv", "t266"."pa" AS "sp", CASE WHEN "t266"."kind" = 'E' THEN CASE WHEN "t266"."extrap" = 'FLAT_ZERO' THEN CAST(0.0 AS NUMBER(1,1)) WHEN "t266"."interp" = 'LINEAR_ZERO' THEN CAST(0.0 AS NUMBER(1,1)) - ("t266"."t" - "t266"."a") * CASE WHEN "t266"."a" - "t266"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t266"."a" AS DOUBLE) / CAST("t266"."a" - "t266"."ta" AS DOUBLE)) END ELSE CAST(0.0 AS NUMBER(1,1)) - ("t266"."t" - "t266"."a") * CASE WHEN "t266"."a" - "t266"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t266"."ta" AS DOUBLE) / CAST("t266"."a" - "t266"."ta" AS DOUBLE)) END END WHEN "t266"."interp" = 'LINEAR_ZERO' THEN (CAST(1.0 AS NUMBER(2,1)) - CASE WHEN "t266"."b" - "t266"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t266"."t" - "t266"."a" AS DOUBLE) / CAST("t266"."b" - "t266"."a" AS DOUBLE)) END) * "t266"."t" ELSE "t266"."a" * (CAST(1.0 AS NUMBER(2,1)) - CASE WHEN "t266"."b" - "t266"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t266"."t" - "t266"."a" AS DOUBLE) / CAST("t266"."b" - "t266"."a" AS DOUBLE)) END) END AS "s"
        FROM "__let6" AS "t266"
        UNION ALL
        SELECT "t267"."gkey" AS "skey", "t267"."gc" AS "scv", "t267"."pb" AS "sp", CASE WHEN "t267"."kind" = 'E' THEN CASE WHEN "t267"."extrap" = 'FLAT_ZERO' THEN "t267"."t" WHEN "t267"."interp" = 'LINEAR_ZERO' THEN "t267"."a" + ("t267"."t" - "t267"."a") * (CAST(1.0 AS NUMBER(2,1)) + CASE WHEN "t267"."a" - "t267"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t267"."a" AS DOUBLE) / CAST("t267"."a" - "t267"."ta" AS DOUBLE)) END) ELSE "t267"."a" + ("t267"."t" - "t267"."a") * CASE WHEN "t267"."a" - "t267"."ta" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t267"."a" AS DOUBLE) / CAST("t267"."a" - "t267"."ta" AS DOUBLE)) END END WHEN "t267"."interp" = 'LINEAR_ZERO' THEN CASE WHEN "t267"."b" - "t267"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t267"."t" - "t267"."a" AS DOUBLE) / CAST("t267"."b" - "t267"."a" AS DOUBLE)) END * "t267"."t" ELSE "t267"."b" * CASE WHEN "t267"."b" - "t267"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t267"."t" - "t267"."a" AS DOUBLE) / CAST("t267"."b" - "t267"."a" AS DOUBLE)) END END AS "s"
        FROM "__let6" AS "t267"
      ) AS "t268"
    ) UNPIVOT ("__o" FOR "__c" IN ("__d")) AS "t268"
    WHERE ("t268"."s" IS DISTINCT FROM CAST(0.0 AS NUMBER(1,1)))
  ) AS "t269" ON "t265"."w_key" = "t269"."w_k" FIRST("t269")
) AS "t270"
GROUP BY "t270"."trade", "t270"."cv", "t270"."pl"
ORDER BY "t270"."trade" NULLS LAST, "t270"."cv" NULLS LAST, "t270"."pl" NULLS LAST