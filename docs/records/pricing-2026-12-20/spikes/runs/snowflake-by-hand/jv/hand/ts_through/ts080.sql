SELECT "t4"."__ts_at" AS "date", CASE WHEN "t4"."value" > "t4"."m_17" + 1.5 * "t4"."s_18" THEN "t4"."m_17" + 1.5 * "t4"."s_18" WHEN "t4"."value" < "t4"."m_17" - 1.5 * "t4"."s_18" THEN "t4"."m_17" - 1.5 * "t4"."s_18" ELSE "t4"."value" END AS "ts_value"
FROM (
  SELECT "t3"."__ts_at" AS "__ts_at", CASE WHEN CASE WHEN "t3"."__ts_ord" IS NOT NULL THEN 1 ELSE NULL END IS NOT NULL THEN "t3"."m_12" ELSE NULL END AS "value", AVG(CAST(1.0 AS NUMBER(2,1)) * CASE WHEN CASE WHEN "t3"."__ts_ord" IS NOT NULL THEN 1 ELSE NULL END IS NOT NULL THEN "t3"."m_12" ELSE NULL END) OVER (PARTITION BY "t3"."__ts_line" ORDER BY "t3"."__ts_at" NULLS LAST ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS "m_17", STDDEV_SAMP(CASE WHEN CASE WHEN "t3"."__ts_ord" IS NOT NULL THEN 1 ELSE NULL END IS NOT NULL THEN "t3"."m_12" ELSE NULL END) OVER (PARTITION BY "t3"."__ts_line" ORDER BY "t3"."__ts_at" NULLS LAST ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS "s_18", COUNT(*) OVER (PARTITION BY "t3"."__ts_line", "t3"."__ts_at") AS "lv_7"
  FROM (
    SELECT "t2"."__ts_line" AS "__ts_line", "t2"."__ts_ord" AS "__ts_ord", "t2"."__ts_at" AS "__ts_at", (CAST("t2"."__ts_base_0" AS DOUBLE) / CAST(nullif(LAG("t2"."__ts_base_0", 1) OVER (PARTITION BY "t2"."__ts_line" ORDER BY "t2"."__ts_at" NULLS LAST), 0) AS DOUBLE)) - 1 AS "m_12"
    FROM (
      SELECT 'all' AS "__ts_line", CAST(DATEDIFF(DAY, DATE '1970-01-01', "t0"."DATE") AS BIGINT) * 86400 AS "__ts_ord", "t0"."DATE" AS "__ts_at", "t0"."CLOSE" AS "__ts_base_0", COUNT(*) OVER (PARTITION BY 'all', "t0"."DATE") AS "cn_9"
      FROM "GALLERY_PRICES" AS "t0"
      WHERE "t0"."SYMBOL" IS NOT NULL AND "t0"."SYMBOL" = 'EURUSD' AND "t0"."DATE" IS NOT NULL AND "t0"."CLOSE" IS NOT NULL
    ) AS "t2"
    WHERE CASE WHEN "t2"."cn_9" > 1 THEN CAST(CHR(31) || '2737:15' || CHR(30) || ('a word that reads its line in order met a line with several rows on one date, which have no order: add BY or a subscript, or SAMPLE BY 1d with last(x) (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END
  ) AS "t3"
  WHERE CASE WHEN "t3"."__ts_ord" IS NOT NULL THEN 1 ELSE NULL END IS NOT NULL
) AS "t4"
WHERE CASE WHEN "t4"."lv_7" > 1 THEN CAST(CHR(31) || '2737:15' || CHR(30) || ('a word that reads its line in order met a line with several rows on one date, which have no order: add BY or a subscript, or SAMPLE BY 1d with last(x) (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END AND CASE WHEN "t4"."value" > "t4"."m_17" + 1.5 * "t4"."s_18" THEN "t4"."m_17" + 1.5 * "t4"."s_18" WHEN "t4"."value" < "t4"."m_17" - 1.5 * "t4"."s_18" THEN "t4"."m_17" - 1.5 * "t4"."s_18" ELSE "t4"."value" END IS NOT NULL
ORDER BY "t4"."__ts_at" NULLS LAST