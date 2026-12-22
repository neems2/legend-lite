SELECT "t6"."date" AS "date", "t6"."key" AS "symbol", "t6"."value" AS "ts_value"
FROM (
  SELECT "t5"."key" AS "key", "t5"."date" AS "date", "t5"."sd_18" * sqrt("t5"."py") * 100 AS "value"
  FROM (
    SELECT "t3"."symbol" AS "key", "t3"."date" AS "date", CASE WHEN "t3"."g_10" IS NULL THEN NULL WHEN "t3"."g_10" >= CAST(1.0 AS NUMBER(2,1)) AND "t3"."g_10" < 2.1 THEN 252 WHEN "t3"."g_10" >= CAST(6.0 AS NUMBER(2,1)) AND "t3"."g_10" < CAST(8.0 AS NUMBER(2,1)) THEN 52 WHEN "t3"."g_10" >= CAST(14.0 AS NUMBER(3,1)) AND "t3"."g_10" < CAST(17.0 AS NUMBER(3,1)) THEN 26 WHEN "t3"."g_10" >= CAST(25.0 AS NUMBER(3,1)) AND "t3"."g_10" < CAST(35.0 AS NUMBER(3,1)) THEN 12 WHEN "t3"."g_10" >= CAST(85.0 AS NUMBER(3,1)) AND "t3"."g_10" < CAST(97.0 AS NUMBER(3,1)) THEN 4 WHEN "t3"."g_10" >= CAST(360.0 AS NUMBER(4,1)) AND "t3"."g_10" < CAST(386.0 AS NUMBER(4,1)) THEN 1 ELSE NULL END AS "py", CASE WHEN "t3"."lv_10" < CAST(63 AS BIGINT) THEN NULL ELSE "t3"."lv_11" END AS "sd_18"
    FROM (
      SELECT "t2"."symbol" AS "symbol", "t2"."date" AS "date", CASE WHEN "t2"."n_13" < 2 THEN NULL WHEN "t2"."n_13" - 1 = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST((CAST("t2"."hi_11" - "t2"."lo_12" AS DOUBLE) / CAST(86400 AS DOUBLE)) AS DOUBLE) / CAST("t2"."n_13" - 1 AS DOUBLE)) END AS "g_10", COUNT((CAST("t2"."close" AS DOUBLE) / CAST(nullif("t2"."lv_8", 0) AS DOUBLE)) - 1) OVER (PARTITION BY "t2"."symbol" ORDER BY "t2"."date" NULLS LAST ROWS BETWEEN 62 PRECEDING AND CURRENT ROW) AS "lv_10", STDDEV_SAMP((CAST("t2"."close" AS DOUBLE) / CAST(nullif("t2"."lv_8", 0) AS DOUBLE)) - 1) OVER (PARTITION BY "t2"."symbol" ORDER BY "t2"."date" NULLS LAST ROWS BETWEEN 62 PRECEDING AND CURRENT ROW) AS "lv_11"
      FROM (
        SELECT "t0"."SYMBOL" AS "symbol", "t0"."DATE" AS "date", "t0"."CLOSE" AS "close", MAX(CAST(DATEDIFF(DAY, DATE '1970-01-01', "t0"."DATE") AS BIGINT) * 86400) OVER (PARTITION BY "t0"."SYMBOL") AS "hi_11", MIN(CAST(DATEDIFF(DAY, DATE '1970-01-01', "t0"."DATE") AS BIGINT) * 86400) OVER (PARTITION BY "t0"."SYMBOL") AS "lo_12", COUNT(CAST(DATEDIFF(DAY, DATE '1970-01-01', "t0"."DATE") AS BIGINT) * 86400) OVER (PARTITION BY "t0"."SYMBOL") AS "n_13", LAG("t0"."CLOSE", 1) OVER (PARTITION BY "t0"."SYMBOL" ORDER BY "t0"."DATE" NULLS LAST) AS "lv_8"
        FROM "GALLERY_PRICES" AS "t0"
        WHERE "t0"."ASSET_CLASS" IS NOT NULL AND "t0"."ASSET_CLASS" = 'Equity' AND "t0"."DATE" IS NOT NULL AND "t0"."CLOSE" IS NOT NULL
      ) AS "t2"
    ) AS "t3"
  ) AS "t5"
  QUALIFY CASE WHEN CASE WHEN COUNT(*) OVER (PARTITION BY "t5"."key", "t5"."date") > 1 THEN CAST(CHR(31) || '2737:15' || CHR(30) || ('a word that reads its line in order met a line with several rows on one date, which have no order: add BY or a subscript, or SAMPLE BY 1d with last(x) (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END THEN ROW_NUMBER() OVER (PARTITION BY "t5"."key" ORDER BY "t5"."date" NULLS LAST) > 63 ELSE FALSE END
) AS "t6"
QUALIFY CASE WHEN COUNT(*) OVER (PARTITION BY "t6"."key", "t6"."date") > 1 THEN CAST(CHR(31) || '2737:15' || CHR(30) || ('a word that reads its line in order met a line with several rows on one date, which have no order: add BY or a subscript, or SAMPLE BY 1d with last(x) (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END AND "t6"."value" IS NOT NULL
ORDER BY "t6"."date" NULLS LAST, "t6"."key" NULLS LAST