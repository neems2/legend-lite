SELECT "t17"."date" AS "date", "t17"."value" AS "ts_value"
FROM (
  SELECT "t16"."key" AS "key", "t16"."date" AS "date", CASE WHEN "t16"."n_47" < 14 OR "t16"."hh_45" = "t16"."ll_46" THEN NULL ELSE 100 * CASE WHEN "t16"."hh_45" - "t16"."ll_46" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t16"."z" - "t16"."ll_46" AS DOUBLE) / CAST("t16"."hh_45" - "t16"."ll_46" AS DOUBLE)) END END AS "value"
  FROM (
    SELECT "t10"."key" AS "key", CASE WHEN "t10"."date" >= "t14"."zd_17" THEN "t10"."date" ELSE "t14"."zd_17" END AS "date", "t14"."z" AS "z", MAX("t10"."x") OVER (PARTITION BY "t10"."key" ORDER BY CASE WHEN "t10"."date" >= "t14"."zd_17" THEN "t10"."date" ELSE "t14"."zd_17" END NULLS LAST ROWS BETWEEN 13 PRECEDING AND CURRENT ROW) AS "hh_45", MIN("t10"."y") OVER (PARTITION BY "t10"."key" ORDER BY CASE WHEN "t10"."date" >= "t14"."zd_17" THEN "t10"."date" ELSE "t14"."zd_17" END NULLS LAST ROWS BETWEEN 13 PRECEDING AND CURRENT ROW) AS "ll_46", COUNT("t14"."z") OVER (PARTITION BY "t10"."key" ORDER BY CASE WHEN "t10"."date" >= "t14"."zd_17" THEN "t10"."date" ELSE "t14"."zd_17" END NULLS LAST ROWS BETWEEN 13 PRECEDING AND CURRENT ROW) AS "n_47"
    FROM (
      SELECT "t3"."key" AS "key", CASE WHEN "t3"."date" >= "t7"."yd_22" THEN "t3"."date" ELSE "t7"."yd_22" END AS "date", "t3"."x" AS "x", "t7"."y" AS "y", COUNT(*) OVER (PARTITION BY "t3"."key", CASE WHEN "t3"."date" >= "t7"."yd_22" THEN "t3"."date" ELSE "t7"."yd_22" END) AS "mx_36"
      FROM (
        SELECT 'all' AS "key", "t0"."DATE" AS "date", "t0"."HIGH" AS "x", COUNT(*) OVER (PARTITION BY 'all', "t0"."DATE") AS "mx_27"
        FROM "GALLERY_PRICES" AS "t0"
        WHERE "t0"."SYMBOL" IS NOT NULL AND "t0"."SYMBOL" = 'NVDA' AND "t0"."DATE" IS NOT NULL AND "t0"."HIGH" IS NOT NULL
      ) AS "t3"
      JOIN (
        SELECT "t4"."DATE" AS "yd_22", "t4"."LOW" AS "y", COUNT(*) OVER (PARTITION BY 'all', "t4"."DATE") AS "my_28"
        FROM "GALLERY_PRICES" AS "t4"
        WHERE "t4"."SYMBOL" IS NOT NULL AND "t4"."SYMBOL" = 'NVDA' AND "t4"."DATE" IS NOT NULL AND "t4"."LOW" IS NOT NULL
      ) AS "t7" ON "t3"."date" = "t7"."yd_22"
      WHERE CASE WHEN "t3"."mx_27" IS NOT NULL AND "t7"."my_28" IS NOT NULL AND "t3"."mx_27" > 1 AND "t7"."my_28" > 1 THEN CAST(CHR(31) || '2165:6' || CHR(30) || ('two lines meet where both have several rows on one date, and no pairing of them is right: name each line''s instrument (BY, or a subscript such as close[''AAA'']), or add SAMPLE BY 1d and say how a date''s rows are taken, such as last(close) (R6; the time model''s D1)') || CHR(31) AS BOOLEAN) ELSE TRUE END
    ) AS "t10"
    JOIN (
      SELECT "t11"."DATE" AS "zd_17", "t11"."CLOSE" AS "z", COUNT(*) OVER (PARTITION BY 'all', "t11"."DATE") AS "my_37"
      FROM "GALLERY_PRICES" AS "t11"
      WHERE "t11"."SYMBOL" IS NOT NULL AND "t11"."SYMBOL" = 'NVDA' AND "t11"."DATE" IS NOT NULL AND "t11"."CLOSE" IS NOT NULL
    ) AS "t14" ON "t10"."date" = "t14"."zd_17"
    WHERE CASE WHEN "t10"."mx_36" IS NOT NULL AND "t14"."my_37" IS NOT NULL AND "t10"."mx_36" > 1 AND "t14"."my_37" > 1 THEN CAST(CHR(31) || '2165:6' || CHR(30) || ('two lines meet where both have several rows on one date, and no pairing of them is right: name each line''s instrument (BY, or a subscript such as close[''AAA'']), or add SAMPLE BY 1d and say how a date''s rows are taken, such as last(close) (R6; the time model''s D1)') || CHR(31) AS BOOLEAN) ELSE TRUE END
  ) AS "t16"
  QUALIFY CASE WHEN CASE WHEN COUNT(*) OVER (PARTITION BY "t16"."key", "t16"."date") > 1 THEN CAST(CHR(31) || '2737:15' || CHR(30) || ('a word that reads its line in order met a line with several rows on one date, which have no order: add BY or a subscript, or SAMPLE BY 1d with last(x) (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END THEN ROW_NUMBER() OVER (PARTITION BY "t16"."key" ORDER BY "t16"."date" NULLS LAST) > 13 ELSE FALSE END
) AS "t17"
QUALIFY CASE WHEN COUNT(*) OVER (PARTITION BY "t17"."key", "t17"."date") > 1 THEN CAST(CHR(31) || '2737:15' || CHR(30) || ('a word that reads its line in order met a line with several rows on one date, which have no order: add BY or a subscript, or SAMPLE BY 1d with last(x) (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END AND "t17"."value" IS NOT NULL
ORDER BY "t17"."date" NULLS LAST