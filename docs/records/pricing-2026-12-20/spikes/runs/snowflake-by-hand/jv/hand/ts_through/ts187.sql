SELECT "t2"."date" AS "date", "t2"."o_6" AS "ts_value"
FROM (
  SELECT "t0"."DATE" AS "date", COUNT("t0"."CLOSE") OVER (PARTITION BY 'all' ORDER BY "t0"."DATE" NULLS LAST ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS "o_6", COUNT(*) OVER (PARTITION BY 'all', "t0"."DATE") AS "lv_4"
  FROM "GALLERY_PRICES" AS "t0"
  WHERE "t0"."SYMBOL" IS NOT NULL AND "t0"."SYMBOL" = 'SPX' AND "t0"."DATE" IS NOT NULL AND "t0"."CLOSE" IS NOT NULL
) AS "t2"
WHERE CASE WHEN "t2"."lv_4" > 1 THEN CAST(CHR(31) || '2737:15' || CHR(30) || ('a word that reads its line in order met a line with several rows on one date, which have no order: add BY or a subscript, or SAMPLE BY 1d with last(x) (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END AND "t2"."o_6" IS NOT NULL
ORDER BY "t2"."date" NULLS LAST