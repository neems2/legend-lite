WITH "__let0" AS (SELECT "t11"."ci" AS "ci", "t11"."k" AS "k", "t11"."d" AS "d", CASE WHEN DAYOFWEEKISO("t11"."d") <= 5 AND "t12"."hd" IS NULL THEN 1 ELSE 0 END AS "biz", DATE_PART(YEAR, "t11"."d") * 12 + DATE_PART(MONTH, "t11"."d") AS "ym", "t11"."ci" * 100000 + "t11"."k" AS "dk", "t11"."ci" * 100000 + SUM(CASE WHEN DAYOFWEEKISO("t11"."d") <= 5 AND "t12"."hd" IS NULL THEN 1 ELSE 0 END) OVER (PARTITION BY "t11"."ci" ORDER BY "t11"."k" NULLS LAST) AS "bk"
  FROM (
    SELECT "t8"."cal" AS "cal", "t8"."ci" AS "ci", CAST("t10".VALUE AS BIGINT) AS "k", CAST(CAST(DATEADD(DAY, CAST("t10".VALUE AS BIGINT), DATE '2026-12-01') AS TIMESTAMP_NTZ) AS DATE) AS "d"
    FROM "CALS" AS "t8"
    CROSS JOIN (SELECT ROW_NUMBER() OVER (ORDER BY NULL) - 1 AS VALUE FROM TABLE(GENERATOR(ROWCOUNT => 9000))) AS "t10"
  ) AS "t11"
  LEFT OUTER JOIN "HOLIDAY" AS "t12" ON "t11"."cal" = "t12"."hcal" AND "t11"."d" = "t12"."hd"),  "__let1" AS (SELECT "t16"."bk" AS "bkey", "t16"."d" AS "bt"
  FROM "__let0" AS "t16"
  WHERE "t16"."biz" = 1),  "__let2" AS (SELECT "t23"."dk" AS "akey", "t23"."biz" AS "biz", "t23"."bk" AS "bk", "t23"."fol" AS "fol", "t23"."pre" AS "pre", CASE WHEN DATE_PART(MONTH, "t23"."fol") = DATE_PART(MONTH, "t23"."d") THEN "t23"."fol" ELSE "t23"."pre" END AS "mf", "t23"."eomb" AS "eomb", CASE WHEN "t23"."nf" IS NULL THEN 0 WHEN DATE_PART(MONTH, "t23"."nf") = DATE_PART(MONTH, "t23"."d") THEN 0 ELSE 1 END AS "beom"
  FROM (
    SELECT *, LEAD("t18"."fol") OVER (PARTITION BY "t15"."ci" ORDER BY "t15"."k" NULLS LAST) AS "nf"
    FROM (
      SELECT "t14".*, MAX("t14"."bk") OVER (PARTITION BY "t14"."ci", "t14"."ym") AS "mbk"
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
  ) AS "t23"),  "__let3" AS (SELECT "t26"."trade" AS "trade", "t26"."leg" AS "leg", "t26"."dir" AS "dir", "t26"."kind" AS "kind", "t26"."ccy" AS "ccy", "t26"."notional" AS "notional", "t26"."start_d" AS "start_d", "t26"."end_d" AS "end_d", "t26"."months" AS "months", "t26"."ci" AS "ci", "t26"."bdc" AS "bdc", "t26"."eom" AS "eom", "t26"."pci" AS "pci", "t26"."paylag" AS "paylag", "t26"."dc" AS "dc", "t26"."rate" AS "rate", "t26"."idx" AS "idx", "t26"."lookback" AS "lookback", "t26"."lockout" AS "lockout", "t26"."dcid" AS "dcid", CASE WHEN "t26"."bdc" = 'F' THEN "t26"."s_fol" WHEN "t26"."bdc" = 'P' THEN "t26"."s_pre" ELSE "t26"."s_mf" END AS "sa", CASE WHEN "t26"."bdc" = 'F' THEN "t28"."t_fol" WHEN "t26"."bdc" = 'P' THEN "t28"."t_pre" ELSE "t28"."t_mf" END AS "ta", "t28"."t_beom" AS "tbeom", CASE WHEN DATE_PART(MONTH, CAST(CAST(DATEADD(DAY, 1, "t26"."end_d") AS TIMESTAMP_NTZ) AS DATE)) = DATE_PART(MONTH, "t26"."end_d") THEN 0 ELSE 1 END AS "ceom"
  FROM (
    SELECT *, "t7"."ci" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t7"."end_d") AS "t_key"
    FROM (
      SELECT *, "t2"."ci" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t0"."start_d") AS "s_key"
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
  ) AS "t28" ON "t26"."t_key" = "t28"."t_k" FIRST("t28"))
SELECT * FROM "__let3"