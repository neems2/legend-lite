WITH "__let0" AS (SELECT 'all' AS "__ts_line", "t0"."DATE" AS "__ts_at", "t0"."VALUE" AS "__ts_base_0"
  FROM "GALLERY_MACRO" AS "t0"
  WHERE "t0"."SERIES" IS NOT NULL AND "t0"."SERIES" = 'CPI' AND "t0"."DATE" IS NOT NULL AND "t0"."VALUE" IS NOT NULL), "__let1" AS (SELECT 'all' AS "key", "t4"."DATE" AS "date", "t4"."DATE" AS "p"
  FROM "GALLERY_PRICES" AS "t4"
  WHERE "t4"."SYMBOL" IS NOT NULL AND "t4"."SYMBOL" = 'SPX' AND "t4"."DATE" IS NOT NULL AND "t4"."CLOSE" IS NOT NULL)
SELECT "t20"."date" AS "date", "t20"."o_38" AS "ts_value"
FROM (
  SELECT "t19"."date" AS "date", MAX(CASE WHEN ("t19"."date" IS NOT DISTINCT FROM "t19"."o_37") THEN "t19"."v1_25" ELSE NULL END) OVER (PARTITION BY "t19"."key", "t19"."o_37" ORDER BY "t19"."date" NULLS LAST ROWS BETWEEN UNBOUNDED PRECEDING AND UNBOUNDED FOLLOWING) AS "o_38"
  FROM (
    SELECT "t18"."key" AS "key", "t18"."date" AS "date", CASE WHEN "t18"."x" IS NOT NULL THEN "t18"."x" WHEN ("t18"."date" IS NOT DISTINCT FROM "t18"."o_34") THEN "t18"."asof_27" ELSE NULL END AS "v1_25", MAX(CASE WHEN CASE WHEN "t18"."x" IS NOT NULL THEN "t18"."x" WHEN ("t18"."date" IS NOT DISTINCT FROM "t18"."o_34") THEN "t18"."asof_27" ELSE NULL END IS NOT NULL THEN "t18"."date" ELSE NULL END) OVER (PARTITION BY "t18"."key" ORDER BY "t18"."date" NULLS LAST ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS "o_37"
    FROM (
      SELECT "t16"."key" AS "key", "t16"."date" AS "date", "t16"."x" AS "x", "t16"."yo" AS "yo", MAX(CASE WHEN ("t16"."date" IS NOT DISTINCT FROM "t16"."o_30") THEN "t16"."x" ELSE NULL END) OVER (PARTITION BY "t16"."key", "t16"."o_30" ORDER BY "t16"."date" NULLS LAST ROWS BETWEEN UNBOUNDED PRECEDING AND UNBOUNDED FOLLOWING) AS "asof_27", MIN(CASE WHEN "t16"."yo" IS NOT NULL THEN "t16"."date" ELSE NULL END) OVER (PARTITION BY "t16"."key" ORDER BY "t16"."date" NULLS LAST ROWS BETWEEN UNBOUNDED PRECEDING AND UNBOUNDED FOLLOWING) AS "o_34"
      FROM (
        SELECT "t8"."key" AS "key", "t8"."sd_13" AS "date", CASE WHEN CASE WHEN "t8"."an_15" IS NOT NULL AND "t8"."bn_16" IS NOT NULL AND "t8"."an_15" > 1 AND "t8"."bn_16" > 1 THEN CAST(CHR(31) || '2165:6' || CHR(30) || ('two lines meet where both have several rows on one date, and no pairing of them is right: name each line''s instrument (BY, or a subscript such as close[''AAA'']), or add SAMPLE BY 1d and say how a date''s rows are taken, such as last(close) (R6; the time model''s D1)') || CHR(31) AS BOOLEAN) ELSE TRUE END THEN "t11"."x" ELSE NULL END AS "x", "t14"."yo" AS "yo", MAX(CASE WHEN CASE WHEN CASE WHEN "t8"."an_15" IS NOT NULL AND "t8"."bn_16" IS NOT NULL AND "t8"."an_15" > 1 AND "t8"."bn_16" > 1 THEN CAST(CHR(31) || '2165:6' || CHR(30) || ('two lines meet where both have several rows on one date, and no pairing of them is right: name each line''s instrument (BY, or a subscript such as close[''AAA'']), or add SAMPLE BY 1d and say how a date''s rows are taken, such as last(close) (R6; the time model''s D1)') || CHR(31) AS BOOLEAN) ELSE TRUE END THEN "t11"."x" ELSE NULL END IS NOT NULL THEN "t8"."sd_13" ELSE NULL END) OVER (PARTITION BY "t8"."key" ORDER BY "t8"."sd_13" NULLS LAST ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS "o_30"
        FROM (
          SELECT "t7"."key" AS "key", "t7"."p" AS "p", MAX("t7"."date") AS "sd_13", MAX("t7"."to_17") AS "so_14", SUM("t7"."ia_18") AS "an_15", SUM("t7"."ib_19") AS "bn_16"
          FROM (
            SELECT "t2"."__ts_line" AS "key", "t2"."__ts_at" AS "p", "t2"."__ts_at" AS "date", CAST(DATEDIFF(DAY, DATE '1970-01-01', "t2"."__ts_at") AS BIGINT) * 86400 AS "to_17", 1 AS "ia_18", 0 AS "ib_19"
            FROM "__let0" AS "t2"
            QUALIFY CASE WHEN COUNT(*) OVER (PARTITION BY "t2"."__ts_line", "t2"."__ts_at") > 1 THEN CAST(CHR(31) || '2737:15' || CHR(30) || ('a word that reads its line in order met a line with several rows on one date, which have no order: add BY or a subscript, or SAMPLE BY 1d with last(x) (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END
            UNION ALL
            SELECT "t6"."key" AS "key", "t6"."p" AS "p", "t6"."date" AS "date", CAST(DATEDIFF(DAY, DATE '1970-01-01', "t6"."date") AS BIGINT) * 86400 AS "to_17", 0 AS "ia_18", 1 AS "ib_19"
            FROM "__let1" AS "t6"
          ) AS "t7"
          GROUP BY "t7"."key", "t7"."p"
        ) AS "t8"
        LEFT OUTER JOIN (
          SELECT "t9"."__ts_line" AS "ak_21", "t9"."__ts_at" AS "ap_20", "t9"."__ts_base_0" AS "x", CAST(DATEDIFF(DAY, DATE '1970-01-01', "t9"."__ts_at") AS BIGINT) * 86400 AS "xo"
          FROM "__let0" AS "t9"
          QUALIFY CASE WHEN COUNT(*) OVER (PARTITION BY "t9"."__ts_line", "t9"."__ts_at") > 1 THEN CAST(CHR(31) || '2737:15' || CHR(30) || ('a word that reads its line in order met a line with several rows on one date, which have no order: add BY or a subscript, or SAMPLE BY 1d with last(x) (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END
        ) AS "t11" ON "t8"."key" = "t11"."ak_21" AND "t8"."p" = "t11"."ap_20"
        LEFT OUTER JOIN (
          SELECT "t12"."key" AS "bk_23", "t12"."p" AS "bp_22", CAST(DATEDIFF(DAY, DATE '1970-01-01', "t12"."date") AS BIGINT) * 86400 AS "yo"
          FROM "__let1" AS "t12"
        ) AS "t14" ON "t8"."key" = "t14"."bk_23" AND "t8"."p" = "t14"."bp_22"
      ) AS "t16"
    ) AS "t18"
    WHERE "t18"."yo" IS NOT NULL
  ) AS "t19"
) AS "t20"
WHERE "t20"."o_38" IS NOT NULL
ORDER BY "t20"."date" NULLS LAST