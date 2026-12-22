SELECT "t3"."date" AS "date", (CAST("t3"."close" AS DOUBLE) / CAST(nullif("t3"."o_7", 0) AS DOUBLE)) * CAST(100.0 AS NUMBER(4,1)) AS "ts_value"
FROM (
  SELECT "t2"."date" AS "date", "t2"."close" AS "close", MAX(CASE WHEN ("t2"."date" IS NOT DISTINCT FROM CASE WHEN "t2"."bef_9" IS NULL THEN "t2"."fst_10" ELSE "t2"."bef_9" END) THEN "t2"."close" ELSE NULL END) OVER (PARTITION BY "t2"."key") AS "o_7"
  FROM (
    SELECT 'all' AS "key", "t0"."DATE" AS "date", "t0"."CLOSE" AS "close", MIN(CASE WHEN "t0"."CLOSE" IS NOT NULL THEN "t0"."DATE" ELSE NULL END) OVER (PARTITION BY 'all') AS "fst_10", MAX(CASE WHEN "t0"."CLOSE" IS NOT NULL AND "t0"."DATE" <= DATE '2022-03-15' THEN "t0"."DATE" ELSE NULL END) OVER (PARTITION BY 'all') AS "bef_9", COUNT(*) OVER (PARTITION BY 'all', "t0"."DATE") AS "lv_6"
    FROM "GALLERY_PRICES" AS "t0"
    WHERE "t0"."SYMBOL" IS NOT NULL AND "t0"."SYMBOL" = 'EURUSD' AND "t0"."DATE" IS NOT NULL AND "t0"."CLOSE" IS NOT NULL
  ) AS "t2"
  WHERE CASE WHEN "t2"."lv_6" > 1 THEN CAST(CHR(31) || '2737:15' || CHR(30) || ('a word that reads its line in order met a line with several rows on one date, which have no order: add BY or a subscript, or SAMPLE BY 1d with last(x) (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END
) AS "t3"
WHERE (CAST("t3"."close" AS DOUBLE) / CAST(nullif("t3"."o_7", 0) AS DOUBLE)) * CAST(100.0 AS NUMBER(4,1)) IS NOT NULL
ORDER BY "t3"."date" NULLS LAST