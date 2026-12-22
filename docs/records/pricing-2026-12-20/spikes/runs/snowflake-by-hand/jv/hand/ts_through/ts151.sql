SELECT "t10"."date" AS "date", "t10"."value" AS "ts_value"
FROM (
  SELECT "t9"."key" AS "key", "t9"."date" AS "date", CASE WHEN "t9"."n_30" < 20 OR "t9"."vs_29" = 0 THEN NULL ELSE (CAST("t9"."pv_28" AS DOUBLE) / CAST("t9"."vs_29" AS DOUBLE)) END AS "value", "t9"."n_30" AS "nn0_n_30", "t9"."vs_29" AS "nn0_vs_29", "t9"."pv_28" AS "nn0_pv_28"
  FROM (
    SELECT "t3"."key" AS "key", CASE WHEN "t3"."date" >= "t7"."yd_13" THEN "t3"."date" ELSE "t7"."yd_13" END AS "date", SUM("t3"."x" * "t7"."y") OVER (PARTITION BY "t3"."key" ORDER BY CASE WHEN "t3"."date" >= "t7"."yd_13" THEN "t3"."date" ELSE "t7"."yd_13" END NULLS LAST ROWS BETWEEN 19 PRECEDING AND CURRENT ROW) AS "pv_28", SUM("t7"."y") OVER (PARTITION BY "t3"."key" ORDER BY CASE WHEN "t3"."date" >= "t7"."yd_13" THEN "t3"."date" ELSE "t7"."yd_13" END NULLS LAST ROWS BETWEEN 19 PRECEDING AND CURRENT ROW) AS "vs_29", COUNT("t3"."x") OVER (PARTITION BY "t3"."key" ORDER BY CASE WHEN "t3"."date" >= "t7"."yd_13" THEN "t3"."date" ELSE "t7"."yd_13" END NULLS LAST ROWS BETWEEN 19 PRECEDING AND CURRENT ROW) AS "n_30"
    FROM (
      SELECT 'all' AS "key", "t0"."DATE" AS "date", "t0"."CLOSE" AS "x", COUNT(*) OVER (PARTITION BY 'all', "t0"."DATE") AS "mx_18"
      FROM "GALLERY_PRICES" AS "t0"
      WHERE "t0"."SYMBOL" IS NOT NULL AND "t0"."SYMBOL" = 'AAPL' AND "t0"."DATE" IS NOT NULL AND "t0"."CLOSE" IS NOT NULL
    ) AS "t3"
    JOIN (
      SELECT "t4"."DATE" AS "yd_13", "t4"."VOLUME" AS "y", COUNT(*) OVER (PARTITION BY 'all', "t4"."DATE") AS "my_19"
      FROM "GALLERY_PRICES" AS "t4"
      WHERE "t4"."SYMBOL" IS NOT NULL AND "t4"."SYMBOL" = 'AAPL' AND "t4"."DATE" IS NOT NULL AND "t4"."VOLUME" IS NOT NULL
    ) AS "t7" ON "t3"."date" = "t7"."yd_13"
    WHERE CASE WHEN "t3"."mx_18" IS NOT NULL AND "t7"."my_19" IS NOT NULL AND "t3"."mx_18" > 1 AND "t7"."my_19" > 1 THEN CAST(CHR(31) || '2165:6' || CHR(30) || ('two lines meet where both have several rows on one date, and no pairing of them is right: name each line''s instrument (BY, or a subscript such as close[''AAA'']), or add SAMPLE BY 1d and say how a date''s rows are taken, such as last(close) (R6; the time model''s D1)') || CHR(31) AS BOOLEAN) ELSE TRUE END
  ) AS "t9"
  QUALIFY CASE WHEN CASE WHEN COUNT(*) OVER (PARTITION BY "t9"."key", "t9"."date") > 1 THEN CAST(CHR(31) || '2737:15' || CHR(30) || ('a word that reads its line in order met a line with several rows on one date, which have no order: add BY or a subscript, or SAMPLE BY 1d with last(x) (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END THEN ROW_NUMBER() OVER (PARTITION BY "t9"."key" ORDER BY "t9"."date" NULLS LAST) > 19 ELSE FALSE END
) AS "t10"
QUALIFY CASE WHEN COUNT(*) OVER (PARTITION BY "t10"."key", "t10"."date") > 1 THEN CAST(CHR(31) || '2737:15' || CHR(30) || ('a word that reads its line in order met a line with several rows on one date, which have no order: add BY or a subscript, or SAMPLE BY 1d with last(x) (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END AND NOT ("t10"."nn0_n_30" < 20 OR "t10"."nn0_vs_29" = 0) AND "t10"."nn0_pv_28" IS NOT NULL
ORDER BY "t10"."date" NULLS LAST