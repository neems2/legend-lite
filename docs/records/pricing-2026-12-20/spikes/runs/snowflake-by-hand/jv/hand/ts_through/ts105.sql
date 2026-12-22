SELECT "t4"."__ts_at" AS "date", CASE WHEN CASE WHEN "t4"."__ts_ord" IS NOT NULL AND "t4"."rows_n_7" > 252 THEN 1 ELSE NULL END IS NULL OR "t4"."rows_c_9" < 252 THEN NULL ELSE "t4"."rows_md_8" END AS "ts_value"
FROM (
  SELECT "t2"."__ts_ord" AS "__ts_ord", "t2"."date" AS "__ts_at", MIN((CAST("t2"."close" AS DOUBLE) / CAST(nullif("t2"."rows_pk_11", 0) AS DOUBLE)) - 1) OVER (PARTITION BY "t2"."__ts_line" ORDER BY "t2"."date" NULLS LAST ROWS BETWEEN 251 PRECEDING AND CURRENT ROW) AS "rows_md_8", "t2"."rows_c_9" AS "rows_c_9", "t2"."rows_n_7" AS "rows_n_7"
  FROM (
    SELECT 'all' AS "__ts_line", "t0"."DATE" AS "date", CAST(DATEDIFF(DAY, DATE '1970-01-01', "t0"."DATE") AS BIGINT) * 86400 AS "__ts_ord", "t0"."CLOSE" AS "close", COUNT(*) OVER (PARTITION BY 'all', "t0"."DATE") AS "cn_13", MAX("t0"."CLOSE") OVER (PARTITION BY 'all' ORDER BY "t0"."DATE" NULLS LAST ROWS BETWEEN 251 PRECEDING AND CURRENT ROW) AS "rows_pk_11", COUNT("t0"."CLOSE") OVER (PARTITION BY 'all' ORDER BY "t0"."DATE" NULLS LAST ROWS BETWEEN 251 PRECEDING AND CURRENT ROW) AS "rows_c_9", COUNT(CAST(DATEDIFF(DAY, DATE '1970-01-01', "t0"."DATE") AS BIGINT) * 86400) OVER (PARTITION BY 'all' ORDER BY "t0"."DATE" NULLS LAST ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS "rows_n_7"
    FROM "GALLERY_PRICES" AS "t0"
    WHERE "t0"."SYMBOL" IS NOT NULL AND "t0"."SYMBOL" = 'SPX' AND "t0"."DATE" IS NOT NULL AND "t0"."CLOSE" IS NOT NULL
  ) AS "t2"
  WHERE CASE WHEN "t2"."cn_13" > 1 THEN CAST(CHR(31) || '2737:15' || CHR(30) || ('a word that reads its line in order met a line with several rows on one date, which have no order: add BY or a subscript, or SAMPLE BY 1d with last(x) (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END
) AS "t4"
WHERE CASE WHEN CASE WHEN "t4"."__ts_ord" IS NOT NULL AND "t4"."rows_n_7" > 252 THEN 1 ELSE NULL END IS NULL OR "t4"."rows_c_9" < 252 THEN NULL ELSE "t4"."rows_md_8" END IS NOT NULL
ORDER BY "t4"."__ts_at" NULLS LAST