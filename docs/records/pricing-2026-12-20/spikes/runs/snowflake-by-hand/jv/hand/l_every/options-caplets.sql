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
  ) AS "t23"), "__let3" AS (SELECT "t26"."trade" AS "trade", "t26"."leg" AS "leg", "t26"."kind" AS "kind", "t26"."start_d" AS "start_d", "t26"."end_d" AS "end_d", "t26"."months" AS "months", "t26"."ci" AS "ci", "t26"."bdc" AS "bdc", "t26"."eom" AS "eom", "t26"."pci" AS "pci", "t26"."paylag" AS "paylag", "t26"."dc" AS "dc", "t26"."idx" AS "idx", "t26"."dcid" AS "dcid", CASE WHEN "t26"."bdc" = 'F' THEN "t26"."s_fol" WHEN "t26"."bdc" = 'P' THEN "t26"."s_pre" ELSE "t26"."s_mf" END AS "sa", CASE WHEN "t26"."bdc" = 'F' THEN "t28"."t_fol" WHEN "t26"."bdc" = 'P' THEN "t28"."t_pre" ELSE "t28"."t_mf" END AS "ta", "t28"."t_beom" AS "tbeom", CASE WHEN DATE_PART(MONTH, CAST(CAST(DATEADD(DAY, 1, "t26"."end_d") AS TIMESTAMP_NTZ) AS DATE)) = DATE_PART(MONTH, "t26"."end_d") THEN 0 ELSE 1 END AS "ceom"
  FROM (
    SELECT "t7"."trade", "t7"."leg", "t7"."kind", "t7"."start_d", "t7"."end_d", "t7"."months", "t7"."bdc", "t7"."eom", "t7"."paylag", "t7"."dc", "t7"."idx", "t7"."ci", "t7"."pci", "t7"."dcid", "t25"."s_fol", "t25"."s_pre", "t25"."s_mf", "t7"."ci" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t7"."end_d") AS "t_key"
    FROM (
      SELECT "t0"."trade", "t0"."leg", "t0"."kind", "t0"."start_d", "t0"."end_d", "t0"."months", "t0"."bdc", "t0"."eom", "t0"."paylag", "t0"."dc", "t0"."idx", "t2"."ci", "t4"."pci", "t6"."dcid", "t2"."ci" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t0"."start_d") AS "s_key"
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
  ) AS "t28" ON "t26"."t_key" = "t28"."t_k" FIRST("t28")), "__let4" AS (SELECT "t77"."curve", "t77"."z", "t79"."interp", "t79"."extrap", (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t77"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) AS "t", "t77"."z" * (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t77"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) AS "y", LAG((CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t77"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE))) OVER (PARTITION BY "t77"."curve" ORDER BY (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t77"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) NULLS LAST) AS "t0", LAG("t77"."z") OVER (PARTITION BY "t77"."curve" ORDER BY (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t77"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) NULLS LAST) AS "z0", LAG("t77"."z" * (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t77"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE))) OVER (PARTITION BY "t77"."curve" ORDER BY (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t77"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) NULLS LAST) AS "y0", LEAD((CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t77"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE))) OVER (PARTITION BY "t77"."curve" ORDER BY (CAST(CAST(DATEDIFF(DAY, DATE '2026-12-21', "t77"."kd") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) NULLS LAST) AS "tn"
  FROM (
    SELECT "t75"."curve" AS "curve", "t75"."kd" AS "kd", "t75"."z" AS "z"
    FROM "KNOTS" AS "t75"
    UNION ALL
    SELECT "t76"."curve" AS "curve", DATE '2026-12-21' AS "kd", "t76"."z" AS "z"
    FROM "KNOTS" AS "t76"
    WHERE "t76"."pillar" = '1W'
  ) AS "t77"
  INNER DIRECTED JOIN (
    SELECT "t78"."curve" AS "cc", "t78"."interp" AS "interp", "t78"."extrap" AS "extrap"
    FROM "CURVES" AS "t78"
  ) AS "t79" ON "t77"."curve" = "t79"."cc" FIRST("t79")), "__let5" AS (SELECT "t74"."gkey" AS "gkey", exp(CAST(0.0 AS NUMBER(1,1)) - CASE WHEN "t82"."kind" = 'E' THEN "t82"."ya" + "t82"."sl" * ("t74"."t" - "t82"."a") WHEN "t82"."interp" = 'LINEAR_ZERO' THEN ("t82"."za" + ("t82"."zb" - "t82"."za") * CASE WHEN "t82"."b" - "t82"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t74"."t" - "t82"."a" AS DOUBLE) / CAST("t82"."b" - "t82"."a" AS DOUBLE)) END) * "t74"."t" ELSE "t82"."ya" + ("t82"."yb" - "t82"."ya") * CASE WHEN "t82"."b" - "t82"."a" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t74"."t" - "t82"."a" AS DOUBLE) / CAST("t82"."b" - "t82"."a" AS DOUBLE)) END END) AS "df"
  FROM (
    SELECT "t71"."curve" AS "gc", "t71"."cid" * 100000 + CAST("t73".VALUE AS BIGINT) AS "gkey", (CAST(CAST(CAST("t73".VALUE AS BIGINT) AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) AS "t"
    FROM "CURVES" AS "t71"
    CROSS JOIN LATERAL FLATTEN(INPUT => ARRAY_GENERATE_RANGE(0, 8600)) AS "t73"
  ) AS "t74"
  INNER DIRECTED JOIN (
    SELECT "t80"."curve" AS "sc", "t80"."interp" AS "interp", 'I' AS "kind", "t80"."t0" AS "a", "t80"."t" AS "b", "t80"."z0" AS "za", "t80"."z" AS "zb", "t80"."y0" AS "ya", "t80"."y" AS "yb", CAST(0.0 AS NUMBER(1,1)) AS "sl"
    FROM "__let4" AS "t80"
    WHERE "t80"."t0" IS NOT NULL
    UNION ALL
    SELECT "t81"."curve" AS "sc", "t81"."interp" AS "interp", 'E' AS "kind", "t81"."t" AS "a", CAST(1000000.0 AS NUMBER(8,1)) AS "b", "t81"."z" AS "za", "t81"."z" AS "zb", "t81"."y" AS "ya", "t81"."y" AS "yb", CASE WHEN "t81"."extrap" = 'FLAT_ZERO' THEN "t81"."z" WHEN "t81"."interp" = 'LINEAR_ZERO' THEN "t81"."z" + "t81"."t" * CASE WHEN "t81"."t" - "t81"."t0" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t81"."z" - "t81"."z0" AS DOUBLE) / CAST("t81"."t" - "t81"."t0" AS DOUBLE)) END WHEN "t81"."t" - "t81"."t0" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t81"."y" - "t81"."y0" AS DOUBLE) / CAST("t81"."t" - "t81"."t0" AS DOUBLE)) END AS "sl"
    FROM "__let4" AS "t81"
    WHERE "t81"."tn" IS NULL
  ) AS "t82" ON "t74"."gc" = "t82"."sc" AND "t74"."t" >= "t82"."a" AND "t74"."t" <= "t82"."b" AND ("t74"."t" > "t82"."a" OR "t82"."a" = CAST(0.0 AS NUMBER(1,1))) FIRST("t82"))
SELECT "t91"."trade" AS "trade", "t91"."fixd" AS "fixd", "t91"."s" AS "s", "t91"."e" AS "e", "t91"."pay" AS "pay", "t91"."fwd" AS "fwd"
FROM (
  SELECT "t88"."st" AS "trade", "t88"."s" AS "s", "t88"."e" AS "e", "t88"."pay" AS "pay", "t88"."fixd" AS "fixd", CASE WHEN (CAST(CAST(DATEDIFF(DAY, "t88"."v", "t88"."mat") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CASE WHEN "t88"."qm" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t88"."qv" AS DOUBLE) / CAST("t88"."qm" AS DOUBLE)) END - CAST(1.0 AS NUMBER(2,1)) AS DOUBLE) / CAST((CAST(CAST(DATEDIFF(DAY, "t88"."v", "t88"."mat") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS DOUBLE)) END AS "fwd"
  FROM (
    SELECT "t85"."st", "t85"."s", "t85"."e", "t85"."pay", "t85"."v", "t85"."mat", "t85"."fixd", "t85"."qv", "t87"."qm", "t85"."dcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t85"."pay") AS "qp_key"
    FROM (
      SELECT "t70"."st", "t70"."s", "t70"."e", "t70"."dcid", "t70"."pay", "t70"."v", "t70"."mat", "t70"."fixd", "t84"."qv", "t70"."pcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t70"."mat") AS "qm_key"
      FROM (
        SELECT "t67"."st", "t67"."s", "t67"."e", "t67"."dcid", "t67"."pay", "t67"."pcid", "t67"."v", "t67"."mat", "t69"."fixd", "t67"."pcid" * 100000 + DATEDIFF(DAY, DATE '2026-12-21', "t67"."v") AS "qv_key"
        FROM (
          SELECT "t64"."st", "t64"."s", "t64"."e", "t64"."dcid", "t64"."pay", "t64"."pcid", "t64"."i_bk", "t64"."i_biz", "t64"."v", CASE WHEN "t64"."ieom" = 1 AND "t64"."j_beom" = 1 THEN "t66"."m_eomb" WHEN "t64"."ibdc" = 'F' THEN "t66"."m_fol" WHEN "t64"."ibdc" = 'P' THEN "t66"."m_pre" ELSE "t66"."m_mf" END AS "mat"
          FROM (
            SELECT "t61"."st", "t61"."s", "t61"."e", "t61"."dcid", "t61"."pay", "t61"."ibdc", "t61"."ieom", "t61"."pcid", "t61"."i_bk", "t61"."i_biz", "t61"."v", "t63"."j_beom", "t61"."ici" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t61"."v3") AS "m_key"
            FROM (
              SELECT "t58"."st", "t58"."s", "t58"."e", "t58"."dcid", "t58"."pay", "t58"."ici", "t58"."ibdc", "t58"."ieom", "t58"."pcid", "t60"."i_bk", "t60"."i_biz", "t60"."i_fol" AS "v", CAST(CAST(DATEADD(MONTH, "t58"."tenor", "t60"."i_fol") AS TIMESTAMP_NTZ) AS DATE) AS "v3", "t58"."ici" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t60"."i_fol") AS "j_key"
              FROM (
                SELECT "t51"."st", "t51"."s", "t51"."e", "t51"."dcid", "t51"."pay", "t57"."tenor", "t57"."ici", "t57"."ibdc", "t57"."ieom", "t57"."pcid", "t57"."ici" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t51"."s") AS "i_key"
                FROM (
                  SELECT "t46"."st", "t46"."s", "t46"."e", "t46"."idx", "t46"."dcid", CASE WHEN "t46"."paylag" = 0 THEN CASE WHEN "t46"."bdc" = 'F' THEN "t48"."p_fol" WHEN "t46"."bdc" = 'P' THEN "t48"."p_pre" ELSE "t48"."p_mf" END ELSE "t50"."pl" END AS "pay", CASE WHEN "t46"."dc" = 'ACT_360' THEN (CAST(CAST(DATEDIFF(DAY, "t46"."s", "t46"."e") AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) WHEN "t46"."dc" = 'ACT_365F' THEN (CAST(CAST(DATEDIFF(DAY, "t46"."s", "t46"."e") AS DOUBLE) AS DOUBLE) / CAST(CAST(365.0 AS NUMBER(4,1)) AS DOUBLE)) WHEN "t46"."dc" = '30_360' THEN (CAST(CAST(360 * (DATE_PART(YEAR, "t46"."e") - DATE_PART(YEAR, "t46"."s")) + 30 * (DATE_PART(MONTH, "t46"."e") - DATE_PART(MONTH, "t46"."s")) + (CASE WHEN DATE_PART(DAY, "t46"."e") = 31 AND CASE WHEN DATE_PART(DAY, "t46"."s") = 31 THEN 30 ELSE DATE_PART(DAY, "t46"."s") END = 30 THEN 30 ELSE DATE_PART(DAY, "t46"."e") END - CASE WHEN DATE_PART(DAY, "t46"."s") = 31 THEN 30 ELSE DATE_PART(DAY, "t46"."s") END) AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) WHEN "t46"."dc" = '30E_360' THEN (CAST(CAST(360 * (DATE_PART(YEAR, "t46"."e") - DATE_PART(YEAR, "t46"."s")) + 30 * (DATE_PART(MONTH, "t46"."e") - DATE_PART(MONTH, "t46"."s")) + (CASE WHEN DATE_PART(DAY, "t46"."e") = 31 THEN 30 ELSE DATE_PART(DAY, "t46"."e") END - CASE WHEN DATE_PART(DAY, "t46"."s") = 31 THEN 30 ELSE DATE_PART(DAY, "t46"."s") END) AS DOUBLE) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) ELSE CAST(DATE_PART(YEAR, "t46"."e") - DATE_PART(YEAR, "t46"."s") - 1 AS DOUBLE) + CASE WHEN CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "t46"."s"), 1, 1), date_from_parts(DATE_PART(YEAR, "t46"."s") + 1, 1, 1)) AS DOUBLE) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CAST(DATEDIFF(DAY, "t46"."s", date_from_parts(DATE_PART(YEAR, "t46"."s") + 1, 1, 1)) AS DOUBLE) AS DOUBLE) / CAST(CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "t46"."s"), 1, 1), date_from_parts(DATE_PART(YEAR, "t46"."s") + 1, 1, 1)) AS DOUBLE) AS DOUBLE)) END + CASE WHEN CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "t46"."e"), 1, 1), date_from_parts(DATE_PART(YEAR, "t46"."e") + 1, 1, 1)) AS DOUBLE) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "t46"."e"), 1, 1), "t46"."e") AS DOUBLE) AS DOUBLE) / CAST(CAST(DATEDIFF(DAY, date_from_parts(DATE_PART(YEAR, "t46"."e"), 1, 1), date_from_parts(DATE_PART(YEAR, "t46"."e") + 1, 1, 1)) AS DOUBLE) AS DOUBLE)) END END AS "yf"
                  FROM (
                    SELECT "t44"."st", "t44"."s", "t44"."e", "t45"."kind", "t45"."bdc", "t45"."paylag", "t45"."dc", "t45"."idx", "t45"."dcid", "t45"."pci" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t44"."e") AS "p_key"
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
                  ) AS "t50" ON "t50"."pl_n" = "t48"."p_bk" + "t46"."paylag" FIRST("t50")
                  WHERE "t46"."kind" = 'IBOR'
                ) AS "t51"
                INNER DIRECTED JOIN (
                  SELECT "t52"."idx" AS "ix", "t52"."tenor" AS "tenor", "t54"."ici" AS "ici", "t52"."ibdc" AS "ibdc", "t52"."ieom" AS "ieom", "t56"."pcid" AS "pcid"
                  FROM "INDICES" AS "t52"
                  INNER DIRECTED JOIN (
                    SELECT "t53"."cal" AS "ixc", "t53"."ci" AS "ici"
                    FROM "CALS" AS "t53"
                  ) AS "t54" ON "t52"."icl" = "t54"."ixc" FIRST("t54")
                  INNER DIRECTED JOIN (
                    SELECT "t55"."curve" AS "ixp", "t55"."cid" AS "pcid"
                    FROM "CURVES" AS "t55"
                  ) AS "t56" ON "t52"."pcurve" = "t56"."ixp" FIRST("t56")
                ) AS "t57" ON "t51"."idx" = "t57"."ix" FIRST("t57")
              ) AS "t58"
              INNER DIRECTED JOIN (
                SELECT "t59"."akey" AS "i_k", "t59"."fol" AS "i_fol", "t59"."bk" AS "i_bk", "t59"."biz" AS "i_biz"
                FROM "__let2" AS "t59"
              ) AS "t60" ON "t58"."i_key" = "t60"."i_k" FIRST("t60")
            ) AS "t61"
            INNER DIRECTED JOIN (
              SELECT "t62"."akey" AS "j_k", "t62"."beom" AS "j_beom"
              FROM "__let2" AS "t62"
            ) AS "t63" ON "t61"."j_key" = "t63"."j_k" FIRST("t63")
          ) AS "t64"
          INNER DIRECTED JOIN (
            SELECT "t65"."akey" AS "m_k", "t65"."fol" AS "m_fol", "t65"."pre" AS "m_pre", "t65"."mf" AS "m_mf", "t65"."eomb" AS "m_eomb"
            FROM "__let2" AS "t65"
          ) AS "t66" ON "t64"."m_key" = "t66"."m_k" FIRST("t66")
        ) AS "t67"
        INNER DIRECTED JOIN (
          SELECT "t68"."bkey" AS "fixd_n", "t68"."bt" AS "fixd"
          FROM "__let1" AS "t68"
        ) AS "t69" ON "t69"."fixd_n" = "t67"."i_bk" - 1 - "t67"."i_biz" FIRST("t69")
      ) AS "t70"
      INNER DIRECTED JOIN (
        SELECT "t83"."gkey" AS "qv_k", "t83"."df" AS "qv"
        FROM "__let5" AS "t83"
      ) AS "t84" ON "t70"."qv_key" = "t84"."qv_k" FIRST("t84")
    ) AS "t85"
    INNER DIRECTED JOIN (
      SELECT "t86"."gkey" AS "qm_k", "t86"."df" AS "qm"
      FROM "__let5" AS "t86"
    ) AS "t87" ON "t85"."qm_key" = "t87"."qm_k" FIRST("t87")
  ) AS "t88"
  INNER DIRECTED JOIN (
    SELECT "t89"."gkey" AS "qp_k"
    FROM "__let5" AS "t89"
  ) AS "t90" ON "t88"."qp_key" = "t90"."qp_k" FIRST("t90")
  WHERE "t88"."pay" > DATE '2026-12-21'
) AS "t91"
INNER DIRECTED JOIN (
  SELECT "t92"."trade" AS "ct"
  FROM "CAPS" AS "t92"
) AS "t93" ON "t91"."trade" = "t93"."ct" FIRST("t93")
ORDER BY "t91"."trade" NULLS LAST, "t91"."s" NULLS LAST