WITH "__let0" AS (SELECT "t12"."ci" AS "ci", "t12"."k" AS "k", "t12"."d" AS "d", CASE WHEN DAYOFWEEKISO("t12"."d") <= 5 AND "t13"."hd" IS NULL THEN 1 ELSE 0 END AS "biz", DATE_PART(YEAR, "t12"."d") * 12 + DATE_PART(MONTH, "t12"."d") AS "ym", "t12"."ci" * 100000 + "t12"."k" AS "dk", "t12"."ci" * 100000 + SUM(CASE WHEN DAYOFWEEKISO("t12"."d") <= 5 AND "t13"."hd" IS NULL THEN 1 ELSE 0 END) OVER (PARTITION BY "t12"."ci" ORDER BY "t12"."k" NULLS LAST) AS "bk"
  FROM (
    SELECT "t9"."cal" AS "cal", "t9"."ci" AS "ci", CAST("t11".VALUE AS BIGINT) AS "k", CAST(CAST(DATEADD(DAY, CAST("t11".VALUE AS BIGINT), DATE '2026-12-01') AS TIMESTAMP_NTZ) AS DATE) AS "d"
    FROM "CALS" AS "t9"
    CROSS JOIN LATERAL FLATTEN(INPUT => ARRAY_GENERATE_RANGE(0, 9000)) AS "t11"
  ) AS "t12"
  LEFT OUTER JOIN "HOLIDAY" AS "t13" ON "t12"."cal" = "t13"."hcal" AND "t12"."d" = "t13"."hd"), 
"__let1" AS (SELECT "t17"."bk" AS "bkey", "t17"."d" AS "bt"
  FROM "__let0" AS "t17"
  WHERE "t17"."biz" = 1)
SELECT * FROM "__let1"