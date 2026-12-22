SELECT "t17"."__ts_at_9" AS "date", "t17"."__ts_information_ratio_10" AS "ts_value"
FROM (
  SELECT "t15"."__ts_at_9" AS "__ts_at_9", CASE WHEN "t15"."n_59" < CAST(63 AS BIGINT) OR "t15"."sd_58" = 0 THEN NULL ELSE (CAST("t15"."m_57" AS DOUBLE) / CAST("t15"."sd_58" AS DOUBLE)) * sqrt(CASE WHEN "t15"."g_48" IS NULL THEN NULL WHEN "t15"."g_48" >= CAST(1.0 AS NUMBER(2,1)) AND "t15"."g_48" < 2.1 THEN 252 WHEN "t15"."g_48" >= CAST(6.0 AS NUMBER(2,1)) AND "t15"."g_48" < CAST(8.0 AS NUMBER(2,1)) THEN 52 WHEN "t15"."g_48" >= CAST(14.0 AS NUMBER(3,1)) AND "t15"."g_48" < CAST(17.0 AS NUMBER(3,1)) THEN 26 WHEN "t15"."g_48" >= CAST(25.0 AS NUMBER(3,1)) AND "t15"."g_48" < CAST(35.0 AS NUMBER(3,1)) THEN 12 WHEN "t15"."g_48" >= CAST(85.0 AS NUMBER(3,1)) AND "t15"."g_48" < CAST(97.0 AS NUMBER(3,1)) THEN 4 WHEN "t15"."g_48" >= CAST(360.0 AS NUMBER(4,1)) AND "t15"."g_48" < CAST(386.0 AS NUMBER(4,1)) THEN 1 ELSE NULL END) END AS "__ts_information_ratio_10"
  FROM (
    SELECT "t13"."__ts_at_9" AS "__ts_at_9", CASE WHEN "t13"."n_51" < 2 THEN NULL WHEN "t13"."n_51" - 1 = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST((CAST("t13"."hi_49" - "t13"."lo_50" AS DOUBLE) / CAST(86400 AS DOUBLE)) AS DOUBLE) / CAST("t13"."n_51" - 1 AS DOUBLE)) END AS "g_48", "t13"."m_57" AS "m_57", "t13"."sd_58" AS "sd_58", "t13"."n_59" AS "n_59"
    FROM (
      SELECT CASE WHEN "t5"."__ts_at" >= "t11"."__ts_ja_7" THEN "t5"."__ts_at" ELSE "t11"."__ts_ja_7" END AS "__ts_at_9", COUNT(*) OVER (PARTITION BY "t5"."__ts_line", CASE WHEN "t5"."__ts_at" >= "t11"."__ts_ja_7" THEN "t5"."__ts_at" ELSE "t11"."__ts_ja_7" END) AS "cn_41", MAX(CAST(DATEDIFF(DAY, DATE '1970-01-01', CASE WHEN "t5"."__ts_at" >= "t11"."__ts_ja_7" THEN "t5"."__ts_at" ELSE "t11"."__ts_ja_7" END) AS BIGINT) * 86400) OVER (PARTITION BY "t5"."__ts_line") AS "hi_49", MIN(CAST(DATEDIFF(DAY, DATE '1970-01-01', CASE WHEN "t5"."__ts_at" >= "t11"."__ts_ja_7" THEN "t5"."__ts_at" ELSE "t11"."__ts_ja_7" END) AS BIGINT) * 86400) OVER (PARTITION BY "t5"."__ts_line") AS "lo_50", COUNT(CAST(DATEDIFF(DAY, DATE '1970-01-01', CASE WHEN "t5"."__ts_at" >= "t11"."__ts_ja_7" THEN "t5"."__ts_at" ELSE "t11"."__ts_ja_7" END) AS BIGINT) * 86400) OVER (PARTITION BY "t5"."__ts_line") AS "n_51", AVG(CAST(1.0 AS NUMBER(2,1)) * (CASE WHEN "t11"."__ts_returns_4" IS NULL THEN NULL ELSE "t5"."__ts_returns_2" END - CASE WHEN "t5"."__ts_returns_2" IS NULL THEN NULL ELSE "t11"."__ts_returns_4" END)) OVER (PARTITION BY "t5"."__ts_line" ORDER BY CASE WHEN "t5"."__ts_at" >= "t11"."__ts_ja_7" THEN "t5"."__ts_at" ELSE "t11"."__ts_ja_7" END NULLS LAST ROWS BETWEEN 62 PRECEDING AND CURRENT ROW) AS "m_57", STDDEV_SAMP(CASE WHEN "t11"."__ts_returns_4" IS NULL THEN NULL ELSE "t5"."__ts_returns_2" END - CASE WHEN "t5"."__ts_returns_2" IS NULL THEN NULL ELSE "t11"."__ts_returns_4" END) OVER (PARTITION BY "t5"."__ts_line" ORDER BY CASE WHEN "t5"."__ts_at" >= "t11"."__ts_ja_7" THEN "t5"."__ts_at" ELSE "t11"."__ts_ja_7" END NULLS LAST ROWS BETWEEN 62 PRECEDING AND CURRENT ROW) AS "sd_58", COUNT(CASE WHEN "t11"."__ts_returns_4" IS NULL THEN NULL ELSE "t5"."__ts_returns_2" END - CASE WHEN "t5"."__ts_returns_2" IS NULL THEN NULL ELSE "t11"."__ts_returns_4" END) OVER (PARTITION BY "t5"."__ts_line" ORDER BY CASE WHEN "t5"."__ts_at" >= "t11"."__ts_ja_7" THEN "t5"."__ts_at" ELSE "t11"."__ts_ja_7" END NULLS LAST ROWS BETWEEN 62 PRECEDING AND CURRENT ROW) AS "n_59"
      FROM (
        SELECT "t3"."__ts_line" AS "__ts_line", "t3"."__ts_p0" AS "__ts_p0", "t3"."__ts_at" AS "__ts_at", CASE WHEN CASE WHEN "t3"."__ts_ord" IS NOT NULL THEN 1 ELSE NULL END IS NOT NULL THEN "t3"."m_12" ELSE NULL END AS "__ts_returns_2", COUNT(*) OVER (PARTITION BY "t3"."__ts_line", "t3"."__ts_p0") AS "mx_27"
        FROM (
          SELECT "t2"."__ts_line" AS "__ts_line", "t2"."__ts_p0" AS "__ts_p0", "t2"."__ts_ord" AS "__ts_ord", "t2"."__ts_at" AS "__ts_at", (CAST("t2"."__ts_base_0" AS DOUBLE) / CAST(nullif(LAG("t2"."__ts_base_0", 1) OVER (PARTITION BY "t2"."__ts_line" ORDER BY "t2"."__ts_at" NULLS LAST), 0) AS DOUBLE)) - 1 AS "m_12"
          FROM (
            SELECT 'all' AS "__ts_line", "t0"."DATE" AS "__ts_p0", CAST(DATEDIFF(DAY, DATE '1970-01-01', "t0"."DATE") AS BIGINT) * 86400 AS "__ts_ord", "t0"."DATE" AS "__ts_at", "t0"."CLOSE" AS "__ts_base_0", COUNT(*) OVER (PARTITION BY 'all', "t0"."DATE") AS "cn_9"
            FROM "GALLERY_PRICES" AS "t0"
            WHERE "t0"."SYMBOL" IS NOT NULL AND "t0"."SYMBOL" = 'NVDA' AND "t0"."DATE" IS NOT NULL AND "t0"."CLOSE" IS NOT NULL
          ) AS "t2"
          WHERE CASE WHEN "t2"."cn_9" > 1 THEN CAST(CHR(31) || '2737:15' || CHR(30) || ('a word that reads its line in order met a line with several rows on one date, which have no order: add BY or a subscript, or SAMPLE BY 1d with last(x) (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END
        ) AS "t3"
        WHERE CASE WHEN "t3"."__ts_ord" IS NOT NULL THEN 1 ELSE NULL END IS NOT NULL
      ) AS "t5"
      JOIN (
        SELECT "t9"."__ts_p0" AS "__ts_jp_6", "t9"."__ts_at" AS "__ts_ja_7", CASE WHEN CASE WHEN "t9"."__ts_ord" IS NOT NULL THEN 1 ELSE NULL END IS NOT NULL THEN "t9"."m_25" ELSE NULL END AS "__ts_returns_4", COUNT(*) OVER (PARTITION BY "t9"."__ts_line", "t9"."__ts_p0") AS "my_28"
        FROM (
          SELECT "t8"."__ts_line" AS "__ts_line", "t8"."__ts_p0" AS "__ts_p0", "t8"."__ts_ord" AS "__ts_ord", "t8"."__ts_at" AS "__ts_at", (CAST("t8"."__ts_base_1" AS DOUBLE) / CAST(nullif(LAG("t8"."__ts_base_1", 1) OVER (PARTITION BY "t8"."__ts_line" ORDER BY "t8"."__ts_at" NULLS LAST), 0) AS DOUBLE)) - 1 AS "m_25"
          FROM (
            SELECT 'all' AS "__ts_line", "t6"."DATE" AS "__ts_p0", CAST(DATEDIFF(DAY, DATE '1970-01-01', "t6"."DATE") AS BIGINT) * 86400 AS "__ts_ord", "t6"."DATE" AS "__ts_at", "t6"."CLOSE" AS "__ts_base_1", COUNT(*) OVER (PARTITION BY 'all', "t6"."DATE") AS "cn_22"
            FROM "GALLERY_PRICES" AS "t6"
            WHERE "t6"."SYMBOL" IS NOT NULL AND "t6"."SYMBOL" = 'SPX' AND "t6"."DATE" IS NOT NULL AND "t6"."CLOSE" IS NOT NULL
          ) AS "t8"
          WHERE CASE WHEN "t8"."cn_22" > 1 THEN CAST(CHR(31) || '2737:15' || CHR(30) || ('a word that reads its line in order met a line with several rows on one date, which have no order: add BY or a subscript, or SAMPLE BY 1d with last(x) (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END
        ) AS "t9"
        WHERE CASE WHEN "t9"."__ts_ord" IS NOT NULL THEN 1 ELSE NULL END IS NOT NULL
      ) AS "t11" ON "t5"."__ts_p0" = "t11"."__ts_jp_6"
      WHERE CASE WHEN "t5"."mx_27" IS NOT NULL AND "t11"."my_28" IS NOT NULL AND "t5"."mx_27" > 1 AND "t11"."my_28" > 1 THEN CAST(CHR(31) || '2165:6' || CHR(30) || ('two lines meet where both have several rows on one date, and no pairing of them is right: name each line''s instrument (BY, or a subscript such as close[''AAA'']), or add SAMPLE BY 1d and say how a date''s rows are taken, such as last(close) (R6; the time model''s D1)') || CHR(31) AS BOOLEAN) ELSE TRUE END
    ) AS "t13"
    WHERE CASE WHEN "t13"."cn_41" > 1 THEN CAST(CHR(31) || '2737:15' || CHR(30) || ('a word that reads its line in order met a line with several rows on one date, which have no order: add BY or a subscript, or SAMPLE BY 1d with last(x) (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END
  ) AS "t15"
) AS "t17"
WHERE "t17"."__ts_information_ratio_10" IS NOT NULL
ORDER BY "t17"."__ts_at_9" NULLS LAST