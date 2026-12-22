SELECT "t10"."o_16" AS "date", "t10"."o_25" AS "ts_value"
FROM (
  SELECT "t8"."o_16" AS "o_16", SUM(CASE WHEN "t8"."x" - "t8"."lv_6" IS NULL THEN CAST(0.0 AS NUMBER(1,1)) WHEN "t8"."x" - "t8"."lv_6" > 0 THEN "t8"."y" WHEN "t8"."x" - "t8"."lv_6" < 0 THEN CAST(0.0 AS NUMBER(1,1)) - "t8"."y" ELSE CAST(0.0 AS NUMBER(1,1)) END) OVER (PARTITION BY "t8"."key" ORDER BY "t8"."o_16" NULLS LAST ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS "o_25"
  FROM (
    SELECT "t3"."key" AS "key", "t3"."x" AS "x", "t7"."y" AS "y", CASE WHEN "t3"."date" >= "t7"."yd_12" THEN "t3"."date" ELSE "t7"."yd_12" END AS "o_16", LAG("t3"."x") OVER (PARTITION BY "t3"."key" ORDER BY CASE WHEN "t3"."date" >= "t7"."yd_12" THEN "t3"."date" ELSE "t7"."yd_12" END NULLS LAST) AS "lv_6", COUNT(*) OVER (PARTITION BY "t3"."key", CASE WHEN "t3"."date" >= "t7"."yd_12" THEN "t3"."date" ELSE "t7"."yd_12" END) AS "lv_8"
    FROM (
      SELECT 'all' AS "key", "t0"."DATE" AS "date", "t0"."CLOSE" AS "x", COUNT(*) OVER (PARTITION BY 'all', "t0"."DATE") AS "mx_17"
      FROM "GALLERY_PRICES" AS "t0"
      WHERE "t0"."SYMBOL" IS NOT NULL AND "t0"."SYMBOL" = 'AAPL' AND "t0"."DATE" IS NOT NULL AND "t0"."CLOSE" IS NOT NULL
    ) AS "t3"
    JOIN (
      SELECT "t4"."DATE" AS "yd_12", "t4"."VOLUME" AS "y", COUNT(*) OVER (PARTITION BY 'all', "t4"."DATE") AS "my_18"
      FROM "GALLERY_PRICES" AS "t4"
      WHERE "t4"."SYMBOL" IS NOT NULL AND "t4"."SYMBOL" = 'AAPL' AND "t4"."DATE" IS NOT NULL AND "t4"."VOLUME" IS NOT NULL
    ) AS "t7" ON "t3"."date" = "t7"."yd_12"
    WHERE CASE WHEN "t3"."mx_17" IS NOT NULL AND "t7"."my_18" IS NOT NULL AND "t3"."mx_17" > 1 AND "t7"."my_18" > 1 THEN CAST(CHR(31) || '2165:6' || CHR(30) || ('two lines meet where both have several rows on one date, and no pairing of them is right: name each line''s instrument (BY, or a subscript such as close[''AAA'']), or add SAMPLE BY 1d and say how a date''s rows are taken, such as last(close) (R6; the time model''s D1)') || CHR(31) AS BOOLEAN) ELSE TRUE END
  ) AS "t8"
  WHERE CASE WHEN "t8"."lv_8" > 1 THEN CAST(CHR(31) || '2737:15' || CHR(30) || ('a word that reads its line in order met a line with several rows on one date, which have no order: add BY or a subscript, or SAMPLE BY 1d with last(x) (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END
) AS "t10"
WHERE "t10"."o_25" IS NOT NULL
ORDER BY "t10"."o_16" NULLS LAST