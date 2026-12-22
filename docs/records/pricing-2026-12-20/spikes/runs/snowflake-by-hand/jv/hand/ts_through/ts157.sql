SELECT "t3"."__ts_at" AS "date", CASE WHEN CASE WHEN "t3"."__ts_ord" IS NOT NULL AND "t3"."rows_n_20" > 63 THEN 1 ELSE NULL END IS NOT NULL THEN CASE WHEN "t3"."rows_m_21" IS NULL THEN NULL WHEN CAST("t3"."rows_m_21" AS DOUBLE) < 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE sqrt("t3"."rows_m_21") END ELSE NULL END AS "ts_value"
FROM (
  SELECT "t2"."__ts_ord" AS "__ts_ord", "t2"."__ts_at" AS "__ts_at", CASE WHEN COUNT("t2"."__ts_base_0") OVER (PARTITION BY "t2"."__ts_line" ORDER BY "t2"."__ts_at" NULLS LAST ROWS BETWEEN 62 PRECEDING AND CURRENT ROW) < CAST(63 AS BIGINT) THEN NULL ELSE VAR_SAMP("t2"."__ts_base_0") OVER (PARTITION BY "t2"."__ts_line" ORDER BY "t2"."__ts_at" NULLS LAST ROWS BETWEEN 62 PRECEDING AND CURRENT ROW) END AS "rows_m_21", COUNT("t2"."__ts_ord") OVER (PARTITION BY "t2"."__ts_line" ORDER BY "t2"."__ts_at" NULLS LAST ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS "rows_n_20"
  FROM (
    SELECT 'all' AS "__ts_line", CAST(DATEDIFF(DAY, DATE '1970-01-01', "t0"."DATE") AS BIGINT) * 86400 AS "__ts_ord", "t0"."DATE" AS "__ts_at", "t0"."CLOSE" AS "__ts_base_0", COUNT(*) OVER (PARTITION BY 'all', "t0"."DATE") AS "cn_23"
    FROM "GALLERY_PRICES" AS "t0"
    WHERE "t0"."SYMBOL" IS NOT NULL AND "t0"."SYMBOL" = 'GLD' AND "t0"."DATE" IS NOT NULL AND "t0"."CLOSE" IS NOT NULL
  ) AS "t2"
  WHERE CASE WHEN "t2"."cn_23" > 1 THEN CAST(CHR(31) || '2737:15' || CHR(30) || ('a word that reads its line in order met a line with several rows on one date, which have no order: add BY or a subscript, or SAMPLE BY 1d with last(x) (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END
) AS "t3"
WHERE CASE WHEN CASE WHEN "t3"."__ts_ord" IS NOT NULL AND "t3"."rows_n_20" > 63 THEN 1 ELSE NULL END IS NOT NULL THEN CASE WHEN "t3"."rows_m_21" IS NULL THEN NULL WHEN CAST("t3"."rows_m_21" AS DOUBLE) < 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE sqrt("t3"."rows_m_21") END ELSE NULL END IS NOT NULL
ORDER BY "t3"."__ts_at" NULLS LAST