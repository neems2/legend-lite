SELECT "t22"."o_54" AS "date", "t22"."open" AS "ts_value_open", "t22"."high" AS "ts_value_high", "t22"."low" AS "ts_value_low", "t22"."close" AS "ts_value_close"
FROM (
  SELECT "t17"."open" AS "open", "t17"."high" AS "high", "t17"."low" AS "low", "t21"."close" AS "close", CASE WHEN "t17"."d2_25" >= "t21"."dd_33" THEN "t17"."d2_25" ELSE "t21"."dd_33" END AS "o_54"
  FROM (
    SELECT "t10"."open" AS "open", "t10"."p" AS "p", "t10"."high" AS "high", "t14"."low" AS "low", CASE WHEN "t10"."d1_26" >= "t14"."cd_30" THEN "t10"."d1_26" ELSE "t14"."cd_30" END AS "d2_25", COUNT(*) OVER (PARTITION BY "t10"."key", "t10"."p") AS "mx_55"
    FROM (
      SELECT "t3"."key" AS "key", "t3"."open" AS "open", "t3"."p" AS "p", "t7"."high" AS "high", CASE WHEN "t3"."date" >= "t7"."bd_27" THEN "t3"."date" ELSE "t7"."bd_27" END AS "d1_26", COUNT(*) OVER (PARTITION BY "t3"."key", "t3"."p") AS "mx_46"
      FROM (
        SELECT 'all' AS "key", "t0"."DATE" AS "date", "t0"."OPEN" AS "open", "t0"."DATE" AS "p", COUNT(*) OVER (PARTITION BY 'all', "t0"."DATE") AS "mx_37"
        FROM "GALLERY_PRICES" AS "t0"
        WHERE "t0"."SYMBOL" IS NOT NULL AND "t0"."SYMBOL" = 'MSFT' AND "t0"."DATE" IS NOT NULL AND "t0"."OPEN" IS NOT NULL
      ) AS "t3"
      JOIN (
        SELECT "t4"."DATE" AS "bd_27", "t4"."HIGH" AS "high", "t4"."DATE" AS "bp_28", COUNT(*) OVER (PARTITION BY 'all', "t4"."DATE") AS "my_38"
        FROM "GALLERY_PRICES" AS "t4"
        WHERE "t4"."SYMBOL" IS NOT NULL AND "t4"."SYMBOL" = 'MSFT' AND "t4"."DATE" IS NOT NULL AND "t4"."HIGH" IS NOT NULL
      ) AS "t7" ON "t3"."p" = "t7"."bp_28"
      WHERE CASE WHEN "t3"."mx_37" IS NOT NULL AND "t7"."my_38" IS NOT NULL AND "t3"."mx_37" > 1 AND "t7"."my_38" > 1 THEN CAST(CHR(31) || '2165:6' || CHR(30) || ('two lines meet where both have several rows on one date, and no pairing of them is right: name each line''s instrument (BY, or a subscript such as close[''AAA'']), or add SAMPLE BY 1d and say how a date''s rows are taken, such as last(close) (R6; the time model''s D1)') || CHR(31) AS BOOLEAN) ELSE TRUE END
    ) AS "t10"
    JOIN (
      SELECT "t11"."DATE" AS "cd_30", "t11"."LOW" AS "low", "t11"."DATE" AS "cp_31", COUNT(*) OVER (PARTITION BY 'all', "t11"."DATE") AS "my_47"
      FROM "GALLERY_PRICES" AS "t11"
      WHERE "t11"."SYMBOL" IS NOT NULL AND "t11"."SYMBOL" = 'MSFT' AND "t11"."DATE" IS NOT NULL AND "t11"."LOW" IS NOT NULL
    ) AS "t14" ON "t10"."p" = "t14"."cp_31"
    WHERE CASE WHEN "t10"."mx_46" IS NOT NULL AND "t14"."my_47" IS NOT NULL AND "t10"."mx_46" > 1 AND "t14"."my_47" > 1 THEN CAST(CHR(31) || '2165:6' || CHR(30) || ('two lines meet where both have several rows on one date, and no pairing of them is right: name each line''s instrument (BY, or a subscript such as close[''AAA'']), or add SAMPLE BY 1d and say how a date''s rows are taken, such as last(close) (R6; the time model''s D1)') || CHR(31) AS BOOLEAN) ELSE TRUE END
  ) AS "t17"
  JOIN (
    SELECT "t18"."DATE" AS "dd_33", "t18"."CLOSE" AS "close", "t18"."DATE" AS "dp_34", COUNT(*) OVER (PARTITION BY 'all', "t18"."DATE") AS "my_56"
    FROM "GALLERY_PRICES" AS "t18"
    WHERE "t18"."SYMBOL" IS NOT NULL AND "t18"."SYMBOL" = 'MSFT' AND "t18"."DATE" IS NOT NULL AND "t18"."CLOSE" IS NOT NULL
  ) AS "t21" ON "t17"."p" = "t21"."dp_34"
  WHERE CASE WHEN "t17"."mx_55" IS NOT NULL AND "t21"."my_56" IS NOT NULL AND "t17"."mx_55" > 1 AND "t21"."my_56" > 1 THEN CAST(CHR(31) || '2165:6' || CHR(30) || ('two lines meet where both have several rows on one date, and no pairing of them is right: name each line''s instrument (BY, or a subscript such as close[''AAA'']), or add SAMPLE BY 1d and say how a date''s rows are taken, such as last(close) (R6; the time model''s D1)') || CHR(31) AS BOOLEAN) ELSE TRUE END
) AS "t22"
WHERE "t22"."open" IS NOT NULL OR "t22"."high" IS NOT NULL OR "t22"."low" IS NOT NULL OR "t22"."close" IS NOT NULL
ORDER BY "t22"."o_54" NULLS LAST