SELECT "t8"."o_29" AS "date", CASE WHEN "t8"."__ts_base_0" - "t8"."__ts_base_1" IS NULL THEN NULL WHEN NOT ("t8"."__ts_base_0" IS NULL OR "t8"."__ts_base_1" IS NULL) AND "t8"."__ts_base_0" - "t8"."__ts_base_1" < 0 THEN 1 ELSE 0 END AS "ts_value"
FROM (
  SELECT "t3"."__ts_base_0" AS "__ts_base_0", "t7"."__ts_base_1" AS "__ts_base_1", CASE WHEN "t3"."__ts_at" >= "t7"."__ts_ja_4" THEN "t3"."__ts_at" ELSE "t7"."__ts_ja_4" END AS "o_29"
  FROM (
    SELECT "t0"."DATE" AS "__ts_p0", "t0"."DATE" AS "__ts_at", "t0"."YIELD" AS "__ts_base_0", COUNT(*) OVER (PARTITION BY 'all', "t0"."DATE") AS "mx_30"
    FROM "GALLERY_RATES" AS "t0"
    WHERE "t0"."TENOR" IS NOT NULL AND "t0"."TENOR" = '10Y' AND "t0"."DATE" IS NOT NULL AND "t0"."YIELD" IS NOT NULL
  ) AS "t3"
  JOIN (
    SELECT "t4"."DATE" AS "__ts_jp_3", "t4"."DATE" AS "__ts_ja_4", "t4"."YIELD" AS "__ts_base_1", COUNT(*) OVER (PARTITION BY 'all', "t4"."DATE") AS "my_31"
    FROM "GALLERY_RATES" AS "t4"
    WHERE "t4"."TENOR" IS NOT NULL AND "t4"."TENOR" = '2Y' AND "t4"."DATE" IS NOT NULL AND "t4"."YIELD" IS NOT NULL
  ) AS "t7" ON "t3"."__ts_p0" = "t7"."__ts_jp_3"
  WHERE CASE WHEN "t3"."mx_30" IS NOT NULL AND "t7"."my_31" IS NOT NULL AND "t3"."mx_30" > 1 AND "t7"."my_31" > 1 THEN CAST(CHR(31) || '2165:6' || CHR(30) || ('two lines meet where both have several rows on one date, and no pairing of them is right: name each line''s instrument (BY, or a subscript such as close[''AAA'']), or add SAMPLE BY 1d and say how a date''s rows are taken, such as last(close) (R6; the time model''s D1)') || CHR(31) AS BOOLEAN) ELSE TRUE END
) AS "t8"
WHERE CASE WHEN "t8"."__ts_base_0" - "t8"."__ts_base_1" IS NULL THEN NULL WHEN NOT ("t8"."__ts_base_0" IS NULL OR "t8"."__ts_base_1" IS NULL) AND "t8"."__ts_base_0" - "t8"."__ts_base_1" < 0 THEN 1 ELSE 0 END IS NOT NULL
ORDER BY "t8"."o_29" NULLS LAST