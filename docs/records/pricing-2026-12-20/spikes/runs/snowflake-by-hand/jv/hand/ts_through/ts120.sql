SELECT "t14"."__ts_at_9" AS "date", CASE WHEN "t14"."n_44" < CAST(126 AS BIGINT) OR "t14"."vb_43" = 0 THEN NULL ELSE (CAST("t14"."cv_42" AS DOUBLE) / CAST("t14"."vb_43" AS DOUBLE)) END AS "ts_value"
FROM (
  SELECT "t13"."__ts_at_9" AS "__ts_at_9", (CASE WHEN COUNT(CASE WHEN ("t13"."__ts_returns_4") IS NULL THEN NULL ELSE ("t13"."__ts_returns_2") END) OVER (PARTITION BY "t13"."__ts_line" ORDER BY "t13"."__ts_at_9" NULLS LAST ROWS BETWEEN 125 PRECEDING AND CURRENT ROW) < 2 THEN NULL ELSE (SUM((CASE WHEN ("t13"."__ts_returns_4") IS NULL THEN NULL ELSE ("t13"."__ts_returns_2") END) * (CASE WHEN ("t13"."__ts_returns_2") IS NULL THEN NULL ELSE ("t13"."__ts_returns_4") END)) OVER (PARTITION BY "t13"."__ts_line" ORDER BY "t13"."__ts_at_9" NULLS LAST ROWS BETWEEN 125 PRECEDING AND CURRENT ROW) - SUM(CASE WHEN ("t13"."__ts_returns_4") IS NULL THEN NULL ELSE ("t13"."__ts_returns_2") END) OVER (PARTITION BY "t13"."__ts_line" ORDER BY "t13"."__ts_at_9" NULLS LAST ROWS BETWEEN 125 PRECEDING AND CURRENT ROW) * SUM(CASE WHEN ("t13"."__ts_returns_2") IS NULL THEN NULL ELSE ("t13"."__ts_returns_4") END) OVER (PARTITION BY "t13"."__ts_line" ORDER BY "t13"."__ts_at_9" NULLS LAST ROWS BETWEEN 125 PRECEDING AND CURRENT ROW) / COUNT(CASE WHEN ("t13"."__ts_returns_4") IS NULL THEN NULL ELSE ("t13"."__ts_returns_2") END) OVER (PARTITION BY "t13"."__ts_line" ORDER BY "t13"."__ts_at_9" NULLS LAST ROWS BETWEEN 125 PRECEDING AND CURRENT ROW)) / (COUNT(CASE WHEN ("t13"."__ts_returns_4") IS NULL THEN NULL ELSE ("t13"."__ts_returns_2") END) OVER (PARTITION BY "t13"."__ts_line" ORDER BY "t13"."__ts_at_9" NULLS LAST ROWS BETWEEN 125 PRECEDING AND CURRENT ROW) - 1) END) AS "cv_42", VAR_SAMP(CASE WHEN "t13"."__ts_returns_2" IS NULL THEN NULL ELSE "t13"."__ts_returns_4" END) OVER (PARTITION BY "t13"."__ts_line" ORDER BY "t13"."__ts_at_9" NULLS LAST ROWS BETWEEN 125 PRECEDING AND CURRENT ROW) AS "vb_43", COUNT(CASE WHEN "t13"."__ts_returns_4" IS NULL THEN NULL ELSE "t13"."__ts_returns_2" END) OVER (PARTITION BY "t13"."__ts_line" ORDER BY "t13"."__ts_at_9" NULLS LAST ROWS BETWEEN 125 PRECEDING AND CURRENT ROW) AS "n_44"
  FROM (
    SELECT "t5"."__ts_line" AS "__ts_line", "t5"."__ts_returns_2" AS "__ts_returns_2", "t11"."__ts_returns_4" AS "__ts_returns_4", CASE WHEN "t5"."__ts_at" >= "t11"."__ts_ja_7" THEN "t5"."__ts_at" ELSE "t11"."__ts_ja_7" END AS "__ts_at_9", COUNT(*) OVER (PARTITION BY "t5"."__ts_line", CASE WHEN "t5"."__ts_at" >= "t11"."__ts_ja_7" THEN "t5"."__ts_at" ELSE "t11"."__ts_ja_7" END) AS "cn_38"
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
  WHERE CASE WHEN "t13"."cn_38" > 1 THEN CAST(CHR(31) || '2737:15' || CHR(30) || ('a word that reads its line in order met a line with several rows on one date, which have no order: add BY or a subscript, or SAMPLE BY 1d with last(x) (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END
) AS "t14"
WHERE NOT ("t14"."n_44" < CAST(126 AS BIGINT) OR "t14"."vb_43" = 0) AND "t14"."cv_42" IS NOT NULL
ORDER BY "t14"."__ts_at_9" NULLS LAST