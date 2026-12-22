SELECT "t4"."__ts_at" AS "date", CASE WHEN CASE WHEN "t4"."__ts_ord" IS NOT NULL THEN 1 ELSE NULL END IS NOT NULL THEN "t4"."m_18" ELSE NULL END AS "ts_value"
FROM (
  SELECT "t3"."__ts_ord" AS "__ts_ord", "t3"."__ts_at" AS "__ts_at", (CAST("t3"."__ts_base_0" AS DOUBLE) / CAST(nullif(LAG("t3"."__ts_base_0", 12) OVER (PARTITION BY "t3"."__ts_line" ORDER BY "t3"."__ts_at" NULLS LAST), 0) AS DOUBLE)) - 1 AS "m_18"
  FROM (
    SELECT "t2"."sk_0" AS "__ts_line", "t2"."go_8" AS "__ts_ord", "t2"."ga_9" AS "__ts_at", "t2"."gv_6" AS "__ts_base_0", COUNT(*) OVER (PARTITION BY "t2"."sk_0", "t2"."ga_9") AS "cn_15"
    FROM (
      SELECT "t1"."sk_0" AS "sk_0", "t1"."sp_1" AS "sp_1", MAX_BY("t1"."sv_4", "t1"."so_2") AS "gv_6", MAX("t1"."so_2") AS "go_8", MAX("t1"."sa_3") AS "ga_9"
      FROM (
        SELECT 'all' AS "sk_0", CAST(DATE_TRUNC('month', CAST("t0"."DATE" AS DATE)) AS DATE) AS "sp_1", CAST(DATEDIFF(DAY, DATE '1970-01-01', "t0"."DATE") AS BIGINT) * 86400 AS "so_2", CAST("t0"."DATE" AS DATE) AS "sa_3", "t0"."CLOSE" AS "sv_4", COUNT(*) OVER (PARTITION BY 'all', CAST(DATEDIFF(DAY, DATE '1970-01-01', "t0"."DATE") AS BIGINT) * 86400) AS "st_10"
        FROM "GALLERY_PRICES" AS "t0"
        WHERE "t0"."SYMBOL" IS NOT NULL AND "t0"."SYMBOL" = 'SPX' AND "t0"."DATE" IS NOT NULL AND "t0"."CLOSE" IS NOT NULL
      ) AS "t1"
      GROUP BY "t1"."sk_0", "t1"."sp_1"
      HAVING CASE WHEN CASE WHEN MAX_BY("t1"."st_10", "t1"."so_2") > 1 THEN CAST(CHR(31) || '2746:15' || CHR(30) || ('last(x) or first(x) under SAMPLE BY met a line with several rows at one moment -- a corrected print, or two observations of one date -- which have no order: add BY or a subscript, or keep each date''s last print before #TS (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END THEN TRUE ELSE FALSE END AND MAX_BY("t1"."sv_4", "t1"."so_2") IS NOT NULL
    ) AS "t2"
  ) AS "t3"
  WHERE CASE WHEN "t3"."cn_15" > 1 THEN CAST(CHR(31) || '2737:15' || CHR(30) || ('a word that reads its line in order met a line with several rows on one date, which have no order: add BY or a subscript, or SAMPLE BY 1d with last(x) (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END
) AS "t4"
WHERE CASE WHEN CASE WHEN "t4"."__ts_ord" IS NOT NULL THEN 1 ELSE NULL END IS NOT NULL THEN "t4"."m_18" ELSE NULL END IS NOT NULL
ORDER BY "t4"."__ts_at" NULLS LAST