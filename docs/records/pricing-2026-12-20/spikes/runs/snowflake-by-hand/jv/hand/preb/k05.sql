WITH "__let0" AS (SELECT "t12"."ci" AS "ci", "t12"."k" AS "k", "t12"."d" AS "d", CASE WHEN DAYOFWEEKISO("t12"."d") <= 5 AND "t13"."hd" IS NULL THEN 1 ELSE 0 END AS "biz", DATE_PART(YEAR, "t12"."d") * 12 + DATE_PART(MONTH, "t12"."d") AS "ym", "t12"."ci" * 100000 + "t12"."k" AS "dk", "t12"."ci" * 100000 + SUM(CASE WHEN DAYOFWEEKISO("t12"."d") <= 5 AND "t13"."hd" IS NULL THEN 1 ELSE 0 END) OVER (PARTITION BY "t12"."ci" ORDER BY "t12"."k" NULLS LAST) AS "bk"
  FROM (
    SELECT "t9"."cal" AS "cal", "t9"."ci" AS "ci", CAST("t11".VALUE AS BIGINT) AS "k", CAST(CAST(DATEADD(DAY, CAST("t11".VALUE AS BIGINT), DATE '2026-12-01') AS TIMESTAMP_NTZ) AS DATE) AS "d"
    FROM "CALS" AS "t9"
    CROSS JOIN LATERAL FLATTEN(INPUT => ARRAY_GENERATE_RANGE(0, 9000)) AS "t11"
  ) AS "t12"
  LEFT OUTER JOIN "HOLIDAY" AS "t13" ON "t12"."cal" = "t13"."hcal" AND "t12"."d" = "t13"."hd"),  "__let1" AS (SELECT "t17"."bk" AS "bkey", "t17"."d" AS "bt"
  FROM "__let0" AS "t17"
  WHERE "t17"."biz" = 1),  "__let2" AS (SELECT "t24"."dk" AS "akey", "t24"."bk" AS "bk", "t24"."fol" AS "fol", "t24"."pre" AS "pre", CASE WHEN DATE_PART(MONTH, "t24"."fol") = DATE_PART(MONTH, "t24"."d") THEN "t24"."fol" ELSE "t24"."pre" END AS "mf", "t24"."eomb" AS "eomb", CASE WHEN "t24"."nf" IS NULL THEN 0 WHEN DATE_PART(MONTH, "t24"."nf") = DATE_PART(MONTH, "t24"."d") THEN 0 ELSE 1 END AS "beom"
  FROM (
    SELECT "t16"."d", "t16"."dk", "t16"."bk", "t19"."fol", "t21"."pre", "t23"."eomb", LEAD("t19"."fol") OVER (PARTITION BY "t16"."ci" ORDER BY "t16"."k" NULLS LAST) AS "nf"
    FROM (
      SELECT "t15"."ci", "t15"."k", "t15"."d", "t15"."biz", "t15"."dk", "t15"."bk", MAX("t15"."bk") OVER (PARTITION BY "t15"."ci", "t15"."ym") AS "mbk"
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
  ) AS "t24"),  "__let3" AS (SELECT "t27"."trade" AS "trade", "t27"."leg" AS "leg", "t27"."kind" AS "kind", "t27"."start_d" AS "start_d", "t27"."end_d" AS "end_d", "t27"."months" AS "months", "t27"."ci" AS "ci", "t27"."bdc" AS "bdc", "t27"."eom" AS "eom", "t27"."pci" AS "pci", "t27"."paylag" AS "paylag", "t27"."dc" AS "dc", "t27"."idx" AS "idx", CASE WHEN "t27"."bdc" = 'F' THEN "t27"."s_fol" WHEN "t27"."bdc" = 'P' THEN "t27"."s_pre" ELSE "t27"."s_mf" END AS "sa", CASE WHEN "t27"."bdc" = 'F' THEN "t29"."t_fol" WHEN "t27"."bdc" = 'P' THEN "t29"."t_pre" ELSE "t29"."t_mf" END AS "ta", "t29"."t_beom" AS "tbeom", CASE WHEN DATE_PART(MONTH, CAST(CAST(DATEADD(DAY, 1, "t27"."end_d") AS TIMESTAMP_NTZ) AS DATE)) = DATE_PART(MONTH, "t27"."end_d") THEN 0 ELSE 1 END AS "ceom"
  FROM (
    SELECT "t8"."trade", "t8"."leg", "t8"."kind", "t8"."start_d", "t8"."end_d", "t8"."months", "t8"."bdc", "t8"."eom", "t8"."paylag", "t8"."dc", "t8"."idx", "t8"."ci", "t8"."pci", "t26"."s_fol", "t26"."s_pre", "t26"."s_mf", "t8"."ci" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t8"."end_d") AS "t_key"
    FROM (
      SELECT 1 AS "__d8", "t1"."trade", "t1"."leg", "t1"."kind", "t1"."start_d", "t1"."end_d", "t1"."months", "t1"."bdc", "t1"."eom", "t1"."paylag", "t1"."dc", "t1"."idx", "t3"."ci", "t5"."pci", "t3"."ci" * 100000 + DATEDIFF(DAY, DATE '2026-12-01', "t1"."start_d") AS "s_key"
      FROM (
        SELECT "t0"."trade", "t0"."leg", "t0"."kind", "t0"."ccy", "t0"."start_d", "t0"."end_d", "t0"."months", "t0"."cal", "t0"."bdc", "t0"."eom", "t0"."paycal", "t0"."paylag", "t0"."dc", "t0"."idx"
        FROM "LEGS" AS "t0"
        WHERE "t0"."trade" > 1000
      ) AS "t1"
      JOIN (
        SELECT "t2"."cal" AS "lc1", "t2"."ci" AS "ci"
        FROM "CALS" AS "t2"
      ) AS "t3" ON "t1"."cal" = "t3"."lc1"
      JOIN (
        SELECT "t4"."cal" AS "lc2", "t4"."ci" AS "pci"
        FROM "CALS" AS "t4"
      ) AS "t5" ON "t1"."paycal" = "t5"."lc2"
      JOIN (
        SELECT "t6"."curve" AS "dcn"
        FROM "CURVES" AS "t6"
      ) AS "t7" ON "t7"."dcn" = CASE WHEN "t1"."ccy" = 'EUR' THEN 'EUR_D' ELSE 'USD_D' END
    ) UNPIVOT ("__o8" FOR "__c8" IN ("__d8")) AS "t8"
    JOIN (
      SELECT "t25"."akey" AS "s_k", "t25"."fol" AS "s_fol", "t25"."pre" AS "s_pre", "t25"."mf" AS "s_mf"
      FROM "__let2" AS "t25"
    ) AS "t26" ON "t8"."s_key" = "t26"."s_k"
  ) AS "t27"
  JOIN (
    SELECT "t28"."akey" AS "t_k", "t28"."fol" AS "t_fol", "t28"."pre" AS "t_pre", "t28"."mf" AS "t_mf", "t28"."beom" AS "t_beom"
    FROM "__let2" AS "t28"
  ) AS "t29" ON "t27"."t_key" = "t29"."t_k"),  "__let4" AS (SELECT "t53"."curve" AS "icurve", "t53"."k" AS "ik", "t53"."kind" AS "ikind", "t53"."trade" AS "itrade", "t53"."label" AS "ilabel"
  FROM "CINST" AS "t53")
SELECT * FROM "__let4"