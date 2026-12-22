SELECT "t4"."date" AS "date", "t4"."key" AS "symbol", CASE WHEN "t4"."n_17" < 2 THEN NULL WHEN "t4"."n_17" = 1 AND "t4"."value" IS NOT NULL THEN CAST(0.0 AS NUMBER(1,1)) ELSE (CAST("t4"."value" - "t4"."m_15" AS DOUBLE) / CAST(nullif("t4"."s_16", 0) AS DOUBLE)) END AS "ts_value"
FROM (
  SELECT "t3"."symbol" AS "key", "t3"."__ts_at" AS "date", CASE WHEN CASE WHEN "t3"."__ts_ord" IS NOT NULL THEN 1 ELSE NULL END IS NOT NULL THEN "t3"."m_12" ELSE NULL END AS "value", AVG(CAST(1.0 AS NUMBER(2,1)) * CASE WHEN CASE WHEN "t3"."__ts_ord" IS NOT NULL THEN 1 ELSE NULL END IS NOT NULL THEN "t3"."m_12" ELSE NULL END) OVER (PARTITION BY "t3"."__ts_at") AS "m_15", STDDEV_SAMP(CASE WHEN CASE WHEN "t3"."__ts_ord" IS NOT NULL THEN 1 ELSE NULL END IS NOT NULL THEN "t3"."m_12" ELSE NULL END) OVER (PARTITION BY "t3"."__ts_at") AS "s_16", COUNT(CASE WHEN CASE WHEN "t3"."__ts_ord" IS NOT NULL THEN 1 ELSE NULL END IS NOT NULL THEN "t3"."m_12" ELSE NULL END) OVER (PARTITION BY "t3"."__ts_at") AS "n_17"
  FROM (
    SELECT "t2"."symbol" AS "symbol", "t2"."__ts_ord" AS "__ts_ord", "t2"."__ts_at" AS "__ts_at", (CAST("t2"."__ts_base_0" AS DOUBLE) / CAST(nullif(LAG("t2"."__ts_base_0", 63) OVER (PARTITION BY "t2"."symbol" ORDER BY "t2"."__ts_at" NULLS LAST), 0) AS DOUBLE)) - 1 AS "m_12"
    FROM (
      SELECT "t0"."SYMBOL" AS "symbol", CAST(DATEDIFF(DAY, DATE '1970-01-01', "t0"."DATE") AS BIGINT) * 86400 AS "__ts_ord", "t0"."DATE" AS "__ts_at", "t0"."CLOSE" AS "__ts_base_0", COUNT(*) OVER (PARTITION BY "t0"."SYMBOL", "t0"."DATE") AS "cn_9"
      FROM "GALLERY_PRICES" AS "t0"
      WHERE "t0"."ASSET_CLASS" IS NOT NULL AND "t0"."ASSET_CLASS" = 'Equity' AND "t0"."DATE" IS NOT NULL AND "t0"."CLOSE" IS NOT NULL
    ) AS "t2"
    WHERE CASE WHEN "t2"."cn_9" > 1 THEN CAST(CHR(31) || '2737:15' || CHR(30) || ('a word that reads its line in order met a line with several rows on one date, which have no order: add BY or a subscript, or SAMPLE BY 1d with last(x) (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END
  ) AS "t3"
  WHERE CASE WHEN "t3"."__ts_ord" IS NOT NULL THEN 1 ELSE NULL END IS NOT NULL AND CASE WHEN CASE WHEN "t3"."__ts_ord" IS NOT NULL THEN 1 ELSE NULL END IS NOT NULL THEN "t3"."m_12" ELSE NULL END IS NOT NULL
) AS "t4"
WHERE CASE WHEN "t4"."n_17" < 2 THEN NULL WHEN "t4"."n_17" = 1 AND "t4"."value" IS NOT NULL THEN CAST(0.0 AS NUMBER(1,1)) ELSE (CAST("t4"."value" - "t4"."m_15" AS DOUBLE) / CAST(nullif("t4"."s_16", 0) AS DOUBLE)) END IS NOT NULL
ORDER BY "t4"."date" NULLS LAST, "t4"."key" NULLS LAST