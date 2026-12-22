WITH "__let0" AS (SELECT 'all' AS "__ts_line", "t0"."DATE" AS "__ts_p0", CAST(DATEDIFF(DAY, DATE '1970-01-01', "t0"."DATE") AS BIGINT) * 86400 AS "__ts_ord", "t0"."DATE" AS "__ts_at", "t0"."CLOSE" AS "__ts_base_0"
  FROM "GALLERY_PRICES" AS "t0"
  WHERE "t0"."SYMBOL" IS NOT NULL AND "t0"."SYMBOL" = 'SPX' AND "t0"."DATE" IS NOT NULL AND "t0"."CLOSE" IS NOT NULL), "__let1" AS (SELECT 'all' AS "__ts_line", "t4"."DATE" AS "__ts_p0", CAST(DATEDIFF(DAY, DATE '1970-01-01', "t4"."DATE") AS BIGINT) * 86400 AS "__ts_ord", "t4"."DATE" AS "__ts_at", "t4"."VALUE" AS "__ts_base_1"
  FROM "GALLERY_MACRO" AS "t4"
  WHERE "t4"."SERIES" IS NOT NULL AND "t4"."SERIES" = 'CPI' AND "t4"."DATE" IS NOT NULL AND "t4"."VALUE" IS NOT NULL)
SELECT "t25"."__ts_sp_at_3" AS "date", (CAST("t25"."__ts_base_0" AS DOUBLE) / CAST(CASE WHEN "t25"."o_115" = 0 THEN NULL ELSE "t25"."o_115" END AS DOUBLE)) * 100 AS "ts_value"
FROM (
  SELECT "t22"."__ts_sp_at_3" AS "__ts_sp_at_3", MAX(CASE WHEN ("t22"."__ts_p0" IS NOT DISTINCT FROM "t22"."o_102") THEN "t22"."__ts_base_0" ELSE NULL END) OVER (PARTITION BY "t22"."__ts_line", "t22"."o_102" ORDER BY "t22"."__ts_p0" NULLS LAST ROWS BETWEEN UNBOUNDED PRECEDING AND UNBOUNDED FOLLOWING) AS "__ts_base_0", MAX(CASE WHEN ("t22"."__ts_p0" IS NOT DISTINCT FROM "t22"."o_114") THEN "t22"."__ts_base_1" ELSE NULL END) OVER (PARTITION BY "t22"."__ts_line", "t22"."o_114" ORDER BY "t22"."__ts_p0" NULLS LAST ROWS BETWEEN UNBOUNDED PRECEDING AND UNBOUNDED FOLLOWING) AS "o_115"
  FROM (
    SELECT "t16"."__ts_line" AS "__ts_line", "t16"."__ts_p0" AS "__ts_p0", "t16"."__ts_sp_at_3" AS "__ts_sp_at_3", "t16"."__ts_base_0" AS "__ts_base_0", "t20"."__ts_base_1" AS "__ts_base_1", MAX(CASE WHEN "t16"."__ts_base_0" IS NOT NULL THEN "t16"."__ts_p0" ELSE NULL END) OVER (PARTITION BY "t16"."__ts_line" ORDER BY "t16"."__ts_p0" NULLS LAST ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS "o_102", MAX(CASE WHEN "t20"."__ts_base_1" IS NOT NULL THEN "t16"."__ts_p0" ELSE NULL END) OVER (PARTITION BY "t16"."__ts_line" ORDER BY "t16"."__ts_p0" NULLS LAST ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS "o_114"
    FROM (
      SELECT "t10"."__ts_line" AS "__ts_line", "t10"."__ts_p0" AS "__ts_p0", "t10"."__ts_sp_at_3" AS "__ts_sp_at_3", "t14"."__ts_base_0" AS "__ts_base_0", CASE WHEN "t14"."ol_85" > "t10"."__ts_sp_seen_5" THEN "t14"."ol_85" ELSE "t10"."__ts_sp_seen_5" END AS "__ts_sp_seen_9"
      FROM (
        SELECT "t9"."sk_80" AS "__ts_line", "t9"."sp_81" AS "__ts_p0", "t9"."ga_78" AS "__ts_sp_at_3", "t9"."gs_77" AS "__ts_sp_seen_5"
        FROM (
          SELECT "t8"."__ts_line" AS "sk_80", "t8"."__ts_p0" AS "sp_81", MAX("t8"."__ts_sp_at_3") AS "ga_78", MAX("t8"."__ts_sp_ord_4") AS "go_79", 1 AS "gs_77"
          FROM (
            SELECT "t2"."__ts_line" AS "__ts_line", "t2"."__ts_p0" AS "__ts_p0", "t2"."__ts_at" AS "__ts_sp_at_3", "t2"."__ts_ord" AS "__ts_sp_ord_4"
            FROM "__let0" AS "t2"
            UNION ALL
            SELECT "t6"."__ts_line" AS "__ts_line", "t6"."__ts_p0" AS "__ts_p0", "t6"."__ts_at" AS "__ts_sp_at_3", "t6"."__ts_ord" AS "__ts_sp_ord_4"
            FROM "__let1" AS "t6"
          ) AS "t8"
          GROUP BY "t8"."__ts_line", "t8"."__ts_p0"
        ) AS "t9"
      ) AS "t10"
      LEFT OUTER JOIN (
        SELECT "t11"."__ts_p0" AS "__ts_sp_per_7", "t11"."__ts_base_0" AS "__ts_base_0", COUNT(*) OVER (PARTITION BY "t11"."__ts_line", "t11"."__ts_p0") AS "ol_85"
        FROM "__let0" AS "t11"
      ) AS "t14" ON "t10"."__ts_p0" = "t14"."__ts_sp_per_7"
      WHERE CASE WHEN "t10"."__ts_sp_seen_5" IS NOT NULL AND "t14"."ol_85" IS NOT NULL AND "t10"."__ts_sp_seen_5" > 1 AND "t14"."ol_85" > 1 THEN CAST(CHR(31) || '2165:6' || CHR(30) || ('two lines meet where both have several rows on one date, and no pairing of them is right: name each line''s instrument (BY, or a subscript such as close[''AAA'']), or add SAMPLE BY 1d and say how a date''s rows are taken, such as last(close) (R6; the time model''s D1)') || CHR(31) AS BOOLEAN) ELSE TRUE END
    ) AS "t16"
    LEFT OUTER JOIN (
      SELECT "t17"."__ts_p0" AS "__ts_sp_per_11", "t17"."__ts_base_1" AS "__ts_base_1", COUNT(*) OVER (PARTITION BY "t17"."__ts_line", "t17"."__ts_p0") AS "ol_90"
      FROM "__let1" AS "t17"
    ) AS "t20" ON "t16"."__ts_p0" = "t20"."__ts_sp_per_11"
    WHERE CASE WHEN "t16"."__ts_sp_seen_9" IS NOT NULL AND "t20"."ol_90" IS NOT NULL AND "t16"."__ts_sp_seen_9" > 1 AND "t20"."ol_90" > 1 THEN CAST(CHR(31) || '2165:6' || CHR(30) || ('two lines meet where both have several rows on one date, and no pairing of them is right: name each line''s instrument (BY, or a subscript such as close[''AAA'']), or add SAMPLE BY 1d and say how a date''s rows are taken, such as last(close) (R6; the time model''s D1)') || CHR(31) AS BOOLEAN) ELSE TRUE END
  ) AS "t22"
) AS "t25"
WHERE (CAST("t25"."__ts_base_0" AS DOUBLE) / CAST(CASE WHEN "t25"."o_115" = 0 THEN NULL ELSE "t25"."o_115" END AS DOUBLE)) * 100 IS NOT NULL
ORDER BY "t25"."__ts_sp_at_3" NULLS LAST