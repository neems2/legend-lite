SELECT "t4"."__ts_at" AS "date", CASE WHEN CASE WHEN "t4"."__ts_ord" IS NOT NULL THEN 1 ELSE NULL END IS NOT NULL THEN CASE WHEN "t4"."n_14" < 0 THEN NULL ELSE "t4"."md_13" END ELSE NULL END AS "ts_value"
FROM (
  SELECT "t2"."__ts_ord" AS "__ts_ord", "t2"."date" AS "__ts_at", MIN((CAST("t2"."close" AS DOUBLE) / CAST(nullif("t2"."pk_16", 0) AS DOUBLE)) - 1) OVER (PARTITION BY "t2"."__ts_line" ORDER BY "t2"."date" NULLS LAST ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS "md_13", "t2"."n_14" AS "n_14"
  FROM (
    SELECT 'all' AS "__ts_line", "t0"."DATE" AS "date", CAST(DATEDIFF(DAY, DATE '1970-01-01', "t0"."DATE") AS BIGINT) * 86400 AS "__ts_ord", "t0"."CLOSE" AS "close", COUNT(*) OVER (PARTITION BY 'all', "t0"."DATE") AS "cn_9", MAX("t0"."CLOSE") OVER (PARTITION BY 'all' ORDER BY "t0"."DATE" NULLS LAST ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS "pk_16", COUNT("t0"."CLOSE") OVER (PARTITION BY 'all' ORDER BY "t0"."DATE" NULLS LAST ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS "n_14"
    FROM "GALLERY_PRICES" AS "t0"
    WHERE "t0"."SYMBOL" IS NOT NULL AND "t0"."SYMBOL" = 'NVDA' AND "t0"."DATE" IS NOT NULL AND "t0"."CLOSE" IS NOT NULL
  ) AS "t2"
  WHERE CASE WHEN "t2"."cn_9" > 1 THEN CAST(CHR(31) || '2737:15' || CHR(30) || ('a word that reads its line in order met a line with several rows on one date, which have no order: add BY or a subscript, or SAMPLE BY 1d with last(x) (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END
) AS "t4"
WHERE CASE WHEN CASE WHEN "t4"."__ts_ord" IS NOT NULL THEN 1 ELSE NULL END IS NOT NULL THEN CASE WHEN "t4"."n_14" < 0 THEN NULL ELSE "t4"."md_13" END ELSE NULL END IS NOT NULL
ORDER BY "t4"."__ts_at" NULLS LAST