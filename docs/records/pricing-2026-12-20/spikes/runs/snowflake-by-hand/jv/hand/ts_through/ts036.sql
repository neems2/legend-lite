SELECT "t3"."date" AS "date", "t3"."close" - 0.05 * CASE WHEN "t3"."tot_7" IS NULL THEN CAST(0.0 AS NUMBER(1,1)) ELSE "t3"."tot_7" END AS "ts_value"
FROM (
  SELECT "t1"."date" AS "date", "t1"."close" AS "close", SUM("t1"."lv_4_1" * (CAST((CAST("t1"."lo_2" - "t1"."lv_5" AS DOUBLE) / CAST(86400 AS DOUBLE)) AS DOUBLE) / CAST(360 AS DOUBLE))) OVER (PARTITION BY "t1"."lk_0" ORDER BY "t1"."date" NULLS LAST ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS "tot_7"
  FROM (
    SELECT 'all' AS "lk_0", "t0"."DATE" AS "date", CAST(DATEDIFF(DAY, DATE '1970-01-01', "t0"."DATE") AS BIGINT) * 86400 AS "lo_2", "t0"."CLOSE" AS "close", LAG("t0"."CLOSE") OVER (PARTITION BY 'all' ORDER BY "t0"."DATE" NULLS LAST) AS "lv_4_1", LAG(CAST(DATEDIFF(DAY, DATE '1970-01-01', "t0"."DATE") AS BIGINT) * 86400) OVER (PARTITION BY 'all' ORDER BY "t0"."DATE" NULLS LAST) AS "lv_5", COUNT(*) OVER (PARTITION BY 'all', "t0"."DATE") AS "lv_7"
    FROM "GALLERY_PRICES" AS "t0"
    WHERE "t0"."SYMBOL" IS NOT NULL AND "t0"."SYMBOL" = 'SPX' AND "t0"."DATE" IS NOT NULL AND "t0"."CLOSE" IS NOT NULL
  ) AS "t1"
  WHERE CASE WHEN "t1"."lv_7" > 1 THEN CAST(CHR(31) || '2737:15' || CHR(30) || ('a word that reads its line in order met a line with several rows on one date, which have no order: add BY or a subscript, or SAMPLE BY 1d with last(x) (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END
) AS "t3"
WHERE "t3"."close" - 0.05 * CASE WHEN "t3"."tot_7" IS NULL THEN CAST(0.0 AS NUMBER(1,1)) ELSE "t3"."tot_7" END IS NOT NULL
ORDER BY "t3"."date" NULLS LAST