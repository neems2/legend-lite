SELECT "t8"."o_29" AS "date", (CAST("t8"."__ts_base_0" AS DOUBLE) / CAST(CASE WHEN "t8"."__ts_base_1" = 0 THEN NULL ELSE "t8"."__ts_base_1" END AS DOUBLE)) AS "ts_value"
FROM (
  SELECT "t3"."__ts_base_0" AS "__ts_base_0", "t7"."__ts_base_1" AS "__ts_base_1", CASE WHEN "t3"."__ts_at" >= "t7"."__ts_ja_4" THEN "t3"."__ts_at" ELSE "t7"."__ts_ja_4" END AS "o_29"
  FROM (
    SELECT "t0"."DATE" AS "__ts_p0", "t0"."DATE" AS "__ts_at", "t0"."CLOSE" AS "__ts_base_0", COUNT(*) OVER (PARTITION BY 'all', "t0"."DATE") AS "mx_30"
    FROM "GALLERY_PRICES" AS "t0"
    WHERE "t0"."SYMBOL" IS NOT NULL AND "t0"."SYMBOL" = 'AAPL' AND "t0"."DATE" IS NOT NULL AND "t0"."CLOSE" IS NOT NULL
  ) AS "t3"
  JOIN (
    SELECT "t4"."DATE" AS "__ts_jp_3", "t4"."DATE" AS "__ts_ja_4", "t4"."CLOSE" AS "__ts_base_1", COUNT(*) OVER (PARTITION BY 'all', "t4"."DATE") AS "my_31"
    FROM "GALLERY_PRICES" AS "t4"
    WHERE "t4"."SYMBOL" IS NOT NULL AND "t4"."SYMBOL" = 'MSFT' AND "t4"."DATE" IS NOT NULL AND "t4"."CLOSE" IS NOT NULL
  ) AS "t7" ON "t3"."__ts_p0" = "t7"."__ts_jp_3"
  WHERE CASE WHEN "t3"."mx_30" IS NOT NULL AND "t7"."my_31" IS NOT NULL AND "t3"."mx_30" > 1 AND "t7"."my_31" > 1 THEN CAST(CHR(31) || '2165:6' || CHR(30) || ('two lines meet where both have several rows on one date, and no pairing of them is right: name each line''s instrument (BY, or a subscript such as close[''AAA'']), or add SAMPLE BY 1d and say how a date''s rows are taken, such as last(close) (R6; the time model''s D1)') || CHR(31) AS BOOLEAN) ELSE TRUE END
) AS "t8"
WHERE (CAST("t8"."__ts_base_0" AS DOUBLE) / CAST(CASE WHEN "t8"."__ts_base_1" = 0 THEN NULL ELSE "t8"."__ts_base_1" END AS DOUBLE)) IS NOT NULL
ORDER BY "t8"."o_29" NULLS LAST