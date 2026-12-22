SELECT "t2"."ga_9" AS "date", "t2"."gv_6" AS "ts_value"
FROM (
  SELECT "t1"."sk_0" AS "sk_0", "t1"."sp_1" AS "sp_1", MAX_BY("t1"."sv_4", "t1"."so_2") AS "gv_6", MAX("t1"."so_2") AS "go_8", MAX("t1"."sa_3") AS "ga_9"
  FROM (
    SELECT 'all' AS "sk_0", CAST(DATE_TRUNC('month', CAST("t0"."DATE" AS DATE)) AS DATE) AS "sp_1", CAST(DATEDIFF(DAY, DATE '1970-01-01', "t0"."DATE") AS BIGINT) * 86400 AS "so_2", CAST("t0"."DATE" AS DATE) AS "sa_3", "t0"."VALUE" AS "sv_4", COUNT(*) OVER (PARTITION BY 'all', CAST(DATEDIFF(DAY, DATE '1970-01-01', "t0"."DATE") AS BIGINT) * 86400) AS "st_10"
    FROM "GALLERY_MACRO" AS "t0"
    WHERE "t0"."SERIES" IS NOT NULL AND "t0"."SERIES" = 'RETAIL' AND "t0"."DATE" IS NOT NULL AND "t0"."VALUE" IS NOT NULL
  ) AS "t1"
  GROUP BY "t1"."sk_0", "t1"."sp_1"
  HAVING CASE WHEN CASE WHEN MAX_BY("t1"."st_10", "t1"."so_2") > 1 THEN CAST(CHR(31) || '2746:15' || CHR(30) || ('last(x) or first(x) under SAMPLE BY met a line with several rows at one moment -- a corrected print, or two observations of one date -- which have no order: add BY or a subscript, or keep each date''s last print before #TS (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END THEN TRUE ELSE FALSE END AND MAX_BY("t1"."sv_4", "t1"."so_2") IS NOT NULL
) AS "t2"
WHERE "t2"."gv_6" IS NOT NULL
ORDER BY "t2"."ga_9" NULLS LAST