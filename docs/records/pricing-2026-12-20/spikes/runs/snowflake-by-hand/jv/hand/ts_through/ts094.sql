WITH "__let0" AS (SELECT 'all' AS "__ts_line", "t0"."DATE" AS "__ts_at", "t0"."CLOSE" AS "__ts_base_0"
  FROM "GALLERY_PRICES" AS "t0"
  WHERE "t0"."SYMBOL" IS NOT NULL AND "t0"."SYMBOL" = 'NVDA' AND "t0"."DATE" IS NOT NULL AND "t0"."CLOSE" IS NOT NULL)
SELECT "t12"."date" AS "date", "t12"."value" AS "ts_value"
FROM (
  SELECT "t11"."date" AS "date", "t11"."value" AS "value", "t11"."line_src_21" AS "line_src_21", SUM(CASE WHEN "t11"."line_src_21" = 0 THEN 1 ELSE 0 END) OVER (PARTITION BY "t11"."key" ORDER BY "t11"."date" NULLS LAST, "t11"."line_src_21" NULLS LAST ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS "line_at_20", SUM(CASE WHEN "t11"."line_src_21" = 0 THEN 1 ELSE 0 END) OVER (PARTITION BY "t11"."key") AS "line_n_19"
  FROM (
    SELECT "t2"."__ts_line" AS "key", "t2"."__ts_at" AS "date", "t2"."__ts_base_0" AS "value", 0 AS "line_src_21"
    FROM "__let0" AS "t2"
    UNION ALL
    SELECT "t6"."__ts_line" AS "key", "t6"."__ts_at" AS "date", CASE WHEN "t6"."n_9" < 0 THEN NULL WHEN "t6"."n_9" = 1 AND "t6"."__ts_base_0" IS NOT NULL THEN CAST(0.0 AS NUMBER(1,1)) ELSE (CAST("t6"."__ts_base_0" - "t6"."m_7" AS DOUBLE) / CAST(nullif("t6"."s_8", 0) AS DOUBLE)) END AS "value", "t6"."line_src_21" AS "line_src_21"
    FROM (
      SELECT "t4"."__ts_line" AS "__ts_line", "t4"."__ts_at" AS "__ts_at", "t4"."__ts_base_0" AS "__ts_base_0", AVG(CAST(1.0 AS NUMBER(2,1)) * "t4"."__ts_base_0") OVER (PARTITION BY "t4"."__ts_line" ORDER BY "t4"."__ts_at" NULLS LAST ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS "m_7", STDDEV_SAMP("t4"."__ts_base_0") OVER (PARTITION BY "t4"."__ts_line" ORDER BY "t4"."__ts_at" NULLS LAST ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS "s_8", COUNT("t4"."__ts_base_0") OVER (PARTITION BY "t4"."__ts_line" ORDER BY "t4"."__ts_at" NULLS LAST ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS "n_9", COUNT(*) OVER (PARTITION BY "t4"."__ts_line", "t4"."__ts_at") AS "lv_6", 1 AS "line_src_21"
      FROM "__let0" AS "t4"
    ) AS "t6"
    WHERE CASE WHEN "t6"."lv_6" > 1 THEN CAST(CHR(31) || '2737:15' || CHR(30) || ('a word that reads its line in order met a line with several rows on one date, which have no order: add BY or a subscript, or SAMPLE BY 1d with last(x) (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END
    UNION ALL
    SELECT "t10"."key" AS "key", "t10"."date" AS "date", "t10"."value" AS "value", 2 AS "line_src_21"
    FROM (
      SELECT "t9"."key" AS "key", "t9"."date" AS "date", CASE WHEN "t9"."n_15" < 63 THEN NULL WHEN "t9"."n_15" = 1 AND "t9"."value" IS NOT NULL THEN CAST(0.0 AS NUMBER(1,1)) ELSE (CAST("t9"."value" - "t9"."m_13" AS DOUBLE) / CAST(nullif("t9"."s_14", 0) AS DOUBLE)) END AS "value"
      FROM (
        SELECT "t7"."__ts_line" AS "key", "t7"."__ts_at" AS "date", "t7"."__ts_base_0" AS "value", AVG(CAST(1.0 AS NUMBER(2,1)) * "t7"."__ts_base_0") OVER (PARTITION BY "t7"."__ts_line" ORDER BY "t7"."__ts_at" NULLS LAST ROWS BETWEEN 62 PRECEDING AND CURRENT ROW) AS "m_13", STDDEV_SAMP("t7"."__ts_base_0") OVER (PARTITION BY "t7"."__ts_line" ORDER BY "t7"."__ts_at" NULLS LAST ROWS BETWEEN 62 PRECEDING AND CURRENT ROW) AS "s_14", COUNT("t7"."__ts_base_0") OVER (PARTITION BY "t7"."__ts_line" ORDER BY "t7"."__ts_at" NULLS LAST ROWS BETWEEN 62 PRECEDING AND CURRENT ROW) AS "n_15"
        FROM "__let0" AS "t7"
      ) AS "t9"
      QUALIFY CASE WHEN CASE WHEN COUNT(*) OVER (PARTITION BY "t9"."key", "t9"."date") > 1 THEN CAST(CHR(31) || '2737:15' || CHR(30) || ('a word that reads its line in order met a line with several rows on one date, which have no order: add BY or a subscript, or SAMPLE BY 1d with last(x) (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END THEN ROW_NUMBER() OVER (PARTITION BY "t9"."key" ORDER BY "t9"."date" NULLS LAST) > 63 ELSE FALSE END
    ) AS "t10"
    QUALIFY CASE WHEN COUNT(*) OVER (PARTITION BY "t10"."key", "t10"."date") > 1 THEN CAST(CHR(31) || '2737:15' || CHR(30) || ('a word that reads its line in order met a line with several rows on one date, which have no order: add BY or a subscript, or SAMPLE BY 1d with last(x) (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END
  ) AS "t11"
) AS "t12"
WHERE CASE WHEN CASE WHEN 0 > "t12"."line_n_19" THEN CAST(CHR(31) || '2594:19' || CHR(30) || ('a window''s ramp, r, is longer than its line: gs-quant raises (Ramp value must be less than the length of the series) -- a smaller r, or a longer line (item 13)') || CHR(31) AS BOOLEAN) ELSE TRUE END THEN "t12"."line_at_20" > 0 AND "t12"."line_n_19" >= 63 AND CASE WHEN "t12"."line_src_21" = 1 THEN "t12"."line_at_20" <= 63 ELSE "t12"."line_src_21" = 2 AND "t12"."line_at_20" > 63 END ELSE FALSE END AND "t12"."value" IS NOT NULL
ORDER BY "t12"."date" NULLS LAST