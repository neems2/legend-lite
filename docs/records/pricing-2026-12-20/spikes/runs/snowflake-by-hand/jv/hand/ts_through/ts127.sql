SELECT "t10"."__ts_at_6" AS "date", CASE WHEN CASE WHEN "t10"."__ts_ord" IS NOT NULL AND "t10"."rows_n_40" > 126 THEN 1 ELSE NULL END IS NULL OR "t10"."rows_c_43" < 126 OR "t10"."rows_s_42" = 0 THEN NULL ELSE (CAST("t10"."__ts_pt_2" - "t10"."rows_m_41" AS DOUBLE) / CAST("t10"."rows_s_42" AS DOUBLE)) END AS "ts_value"
FROM (
  SELECT "t9"."__ts_ord" AS "__ts_ord", "t9"."__ts_base_0" AS "__ts_base_0", "t9"."__ts_base_1" AS "__ts_base_1", "t9"."__ts_at_6" AS "__ts_at_6", "t9"."__ts_pt_2" AS "__ts_pt_2", AVG(CAST(1.0 AS NUMBER(2,1)) * "t9"."__ts_pt_2") OVER (PARTITION BY "t9"."__ts_line" ORDER BY "t9"."__ts_at_6" NULLS LAST ROWS BETWEEN 125 PRECEDING AND CURRENT ROW) AS "rows_m_41", STDDEV_SAMP("t9"."__ts_pt_2") OVER (PARTITION BY "t9"."__ts_line" ORDER BY "t9"."__ts_at_6" NULLS LAST ROWS BETWEEN 125 PRECEDING AND CURRENT ROW) AS "rows_s_42", COUNT("t9"."__ts_pt_2") OVER (PARTITION BY "t9"."__ts_line" ORDER BY "t9"."__ts_at_6" NULLS LAST ROWS BETWEEN 125 PRECEDING AND CURRENT ROW) AS "rows_c_43", COUNT("t9"."__ts_ord") OVER (PARTITION BY "t9"."__ts_line" ORDER BY "t9"."__ts_at_6" NULLS LAST ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS "rows_n_40"
  FROM (
    SELECT "t3"."__ts_line" AS "__ts_line", "t3"."__ts_ord" AS "__ts_ord", "t3"."__ts_base_0" AS "__ts_base_0", "t7"."__ts_base_1" AS "__ts_base_1", CASE WHEN "t3"."__ts_at" >= "t7"."__ts_ja_4" THEN "t3"."__ts_at" ELSE "t7"."__ts_ja_4" END AS "__ts_at_6", (CAST("t3"."__ts_base_0" AS DOUBLE) / CAST(CASE WHEN "t7"."__ts_base_1" = 0 THEN NULL ELSE "t7"."__ts_base_1" END AS DOUBLE)) AS "__ts_pt_2", COUNT(*) OVER (PARTITION BY "t3"."__ts_line", CASE WHEN "t3"."__ts_at" >= "t7"."__ts_ja_4" THEN "t3"."__ts_at" ELSE "t7"."__ts_ja_4" END) AS "cn_45"
    FROM (
      SELECT 'all' AS "__ts_line", "t0"."DATE" AS "__ts_p0", CAST(DATEDIFF(DAY, DATE '1970-01-01', "t0"."DATE") AS BIGINT) * 86400 AS "__ts_ord", "t0"."DATE" AS "__ts_at", "t0"."CLOSE" AS "__ts_base_0", COUNT(*) OVER (PARTITION BY 'all', "t0"."DATE") AS "mx_30"
      FROM "GALLERY_PRICES" AS "t0"
      WHERE "t0"."SYMBOL" IS NOT NULL AND "t0"."SYMBOL" = 'AAPL' AND "t0"."DATE" IS NOT NULL AND "t0"."CLOSE" IS NOT NULL
    ) AS "t3"
    JOIN (
      SELECT "t4"."DATE" AS "__ts_jp_3", "t4"."DATE" AS "__ts_ja_4", "t4"."CLOSE" AS "__ts_base_1", COUNT(*) OVER (PARTITION BY 'all', "t4"."DATE") AS "my_31"
      FROM "GALLERY_PRICES" AS "t4"
      WHERE "t4"."SYMBOL" IS NOT NULL AND "t4"."SYMBOL" = 'MSFT' AND "t4"."DATE" IS NOT NULL AND "t4"."CLOSE" IS NOT NULL
    ) AS "t7" ON "t3"."__ts_p0" = "t7"."__ts_jp_3"
    WHERE CASE WHEN "t3"."mx_30" IS NOT NULL AND "t7"."my_31" IS NOT NULL AND "t3"."mx_30" > 1 AND "t7"."my_31" > 1 THEN CAST(CHR(31) || '2165:6' || CHR(30) || ('two lines meet where both have several rows on one date, and no pairing of them is right: name each line''s instrument (BY, or a subscript such as close[''AAA'']), or add SAMPLE BY 1d and say how a date''s rows are taken, such as last(close) (R6; the time model''s D1)') || CHR(31) AS BOOLEAN) ELSE TRUE END
  ) AS "t9"
  WHERE CASE WHEN "t9"."cn_45" > 1 THEN CAST(CHR(31) || '2737:15' || CHR(30) || ('a word that reads its line in order met a line with several rows on one date, which have no order: add BY or a subscript, or SAMPLE BY 1d with last(x) (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END
) AS "t10"
WHERE CASE WHEN CASE WHEN "t10"."__ts_ord" IS NOT NULL AND "t10"."rows_n_40" > 126 THEN 1 ELSE NULL END IS NULL OR "t10"."rows_c_43" < 126 OR "t10"."rows_s_42" = 0 THEN FALSE ELSE "t10"."__ts_base_0" IS NOT NULL AND NOT "t10"."__ts_base_1" = 0 AND "t10"."rows_m_41" IS NOT NULL AND "t10"."rows_s_42" IS NOT NULL END
ORDER BY "t10"."__ts_at_6" NULLS LAST