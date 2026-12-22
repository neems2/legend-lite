SELECT "t3"."date" AS "date", CASE WHEN "t3"."rn_9" = 1 OR "t3"."rn_9" = "t3"."rs_8" THEN NULL WHEN "t3"."sp_7" THEN (CAST("t3"."pv_11" + "t3"."nx_10" AS DOUBLE) / CAST(2 AS DOUBLE)) ELSE "t3"."close" END AS "ts_value"
FROM (
  SELECT "t2"."date" AS "date", "t2"."close" AS "close", "t2"."pv_11" AS "pv_11", "t2"."nx_10" AS "nx_10", "t2"."rn_9" AS "rn_9", COUNT("t2"."rn_9") OVER (PARTITION BY "t2"."key") AS "rs_8", "t2"."pv_11" IS NOT NULL AND "t2"."nx_10" IS NOT NULL AND "t2"."close" IS NOT NULL AND ("t2"."close" > "t2"."pv_11" * (1 + 0.02) AND "t2"."close" > "t2"."nx_10" * (1 + 0.02) OR "t2"."pv_11" > "t2"."close" * (1 + 0.02) AND "t2"."nx_10" > "t2"."close" * (1 + 0.02)) AS "sp_7"
  FROM (
    SELECT 'all' AS "key", "t0"."DATE" AS "date", "t0"."CLOSE" AS "close", LAG("t0"."CLOSE") OVER (PARTITION BY 'all' ORDER BY "t0"."DATE" NULLS LAST) AS "pv_11", LEAD("t0"."CLOSE") OVER (PARTITION BY 'all' ORDER BY "t0"."DATE" NULLS LAST) AS "nx_10", ROW_NUMBER() OVER (PARTITION BY 'all' ORDER BY "t0"."DATE" NULLS LAST) AS "rn_9", COUNT(*) OVER (PARTITION BY 'all', "t0"."DATE") AS "lv_8"
    FROM "GALLERY_PRICES" AS "t0"
    WHERE "t0"."SYMBOL" IS NOT NULL AND "t0"."SYMBOL" = 'GLD' AND "t0"."DATE" IS NOT NULL AND "t0"."CLOSE" IS NOT NULL
  ) AS "t2"
  WHERE CASE WHEN "t2"."lv_8" > 1 THEN CAST(CHR(31) || '2737:15' || CHR(30) || ('a word that reads its line in order met a line with several rows on one date, which have no order: add BY or a subscript, or SAMPLE BY 1d with last(x) (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END
) AS "t3"
WHERE CASE WHEN "t3"."rn_9" = 1 OR "t3"."rn_9" = "t3"."rs_8" THEN NULL WHEN "t3"."sp_7" THEN (CAST("t3"."pv_11" + "t3"."nx_10" AS DOUBLE) / CAST(2 AS DOUBLE)) ELSE "t3"."close" END IS NOT NULL
ORDER BY "t3"."date" NULLS LAST