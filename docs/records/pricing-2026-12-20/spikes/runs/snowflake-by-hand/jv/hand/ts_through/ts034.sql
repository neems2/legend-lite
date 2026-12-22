SELECT "t5"."__ts_at" AS "date", CASE WHEN CASE WHEN "t5"."__ts_returns_pts_2" IS NOT NULL AND "t5"."rows_n_15" > 21 THEN 1 ELSE NULL END IS NOT NULL THEN "t5"."rows_m_16" ELSE NULL END AS "ts_value"
FROM (
  SELECT "t4"."__ts_at" AS "__ts_at", "t4"."__ts_returns_pts_2" AS "__ts_returns_pts_2", CASE WHEN COUNT("t4"."__ts_returns_1") OVER (PARTITION BY "t4"."__ts_line" ORDER BY "t4"."__ts_at" NULLS LAST ROWS BETWEEN 20 PRECEDING AND CURRENT ROW) < CAST(21 AS BIGINT) THEN NULL ELSE STDDEV_SAMP("t4"."__ts_returns_1") OVER (PARTITION BY "t4"."__ts_line" ORDER BY "t4"."__ts_at" NULLS LAST ROWS BETWEEN 20 PRECEDING AND CURRENT ROW) END AS "rows_m_16", COUNT("t4"."__ts_returns_pts_2") OVER (PARTITION BY "t4"."__ts_line" ORDER BY "t4"."__ts_at" NULLS LAST ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS "rows_n_15"
  FROM (
    SELECT "t2"."__ts_line" AS "__ts_line", "t2"."__ts_at" AS "__ts_at", CASE WHEN "t2"."__ts_ord" IS NOT NULL THEN 1 ELSE NULL END AS "__ts_returns_pts_2", CASE WHEN CASE WHEN "t2"."__ts_ord" IS NOT NULL THEN 1 ELSE NULL END IS NOT NULL THEN (CAST("t2"."__ts_base_0" AS DOUBLE) / CAST(nullif(LAG("t2"."__ts_base_0", 1) OVER (PARTITION BY "t2"."__ts_line" ORDER BY "t2"."__ts_at" NULLS LAST), 0) AS DOUBLE)) - 1 ELSE NULL END AS "__ts_returns_1", COUNT(*) OVER (PARTITION BY "t2"."__ts_line", "t2"."__ts_at") AS "cn_18"
    FROM (
      SELECT 'all' AS "__ts_line", CAST(DATEDIFF(DAY, DATE '1970-01-01', "t0"."DATE") AS BIGINT) * 86400 AS "__ts_ord", "t0"."DATE" AS "__ts_at", "t0"."CLOSE" AS "__ts_base_0", COUNT(*) OVER (PARTITION BY 'all', "t0"."DATE") AS "cn_9"
      FROM "GALLERY_PRICES" AS "t0"
      WHERE "t0"."SYMBOL" IS NOT NULL AND "t0"."SYMBOL" = 'SPX' AND "t0"."DATE" IS NOT NULL AND "t0"."CLOSE" IS NOT NULL
    ) AS "t2"
    WHERE CASE WHEN "t2"."cn_9" > 1 THEN CAST(CHR(31) || '2737:15' || CHR(30) || ('a word that reads its line in order met a line with several rows on one date, which have no order: add BY or a subscript, or SAMPLE BY 1d with last(x) (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END
  ) AS "t4"
  WHERE CASE WHEN "t4"."cn_18" > 1 THEN CAST(CHR(31) || '2737:15' || CHR(30) || ('a word that reads its line in order met a line with several rows on one date, which have no order: add BY or a subscript, or SAMPLE BY 1d with last(x) (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END
) AS "t5"
WHERE CASE WHEN CASE WHEN "t5"."__ts_returns_pts_2" IS NOT NULL AND "t5"."rows_n_15" > 21 THEN 1 ELSE NULL END IS NOT NULL THEN "t5"."rows_m_16" ELSE NULL END IS NOT NULL
ORDER BY "t5"."__ts_at" NULLS LAST