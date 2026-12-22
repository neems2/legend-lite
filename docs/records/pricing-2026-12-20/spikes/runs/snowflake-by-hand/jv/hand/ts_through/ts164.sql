WITH "__let0" AS (SELECT 'all' AS "__ts_line", CAST(DATEDIFF(DAY, DATE '1970-01-01', "t0"."DATE") AS BIGINT) * 86400 AS "__ts_ord", "t0"."DATE" AS "__ts_at", "t0"."CLOSE" AS "__ts_base_0"
  FROM "GALLERY_PRICES" AS "t0"
  WHERE "t0"."SYMBOL" IS NOT NULL AND "t0"."SYMBOL" = 'SPX' AND "t0"."DATE" IS NOT NULL AND "t0"."CLOSE" IS NOT NULL)
SELECT "t20"."date" AS "date", CASE WHEN "t20"."xf_16" > "t20"."o_50" THEN 1 WHEN "t20"."xf_16" < "t20"."o_50" THEN -1 ELSE 0 END AS "ts_value"
FROM (
  SELECT "t17"."sd_18" AS "date", MAX(CASE WHEN ("t17"."sd_18" IS NOT DISTINCT FROM "t17"."o_37") THEN "t17"."x" ELSE NULL END) OVER (PARTITION BY "t17"."key", "t17"."o_37" ORDER BY "t17"."sd_18" NULLS LAST ROWS BETWEEN UNBOUNDED PRECEDING AND UNBOUNDED FOLLOWING) AS "xf_16", MAX(CASE WHEN ("t17"."sd_18" IS NOT DISTINCT FROM "t17"."o_49") THEN "t17"."y" ELSE NULL END) OVER (PARTITION BY "t17"."key", "t17"."o_49" ORDER BY "t17"."sd_18" NULLS LAST ROWS BETWEEN UNBOUNDED PRECEDING AND UNBOUNDED FOLLOWING) AS "o_50"
  FROM (
    SELECT "t8"."key" AS "key", "t8"."sd_18" AS "sd_18", CASE WHEN CASE WHEN "t8"."an_20" IS NOT NULL AND "t8"."bn_21" IS NOT NULL AND "t8"."an_20" > 1 AND "t8"."bn_21" > 1 THEN CAST(CHR(31) || '2165:6' || CHR(30) || ('two lines meet where both have several rows on one date, and no pairing of them is right: name each line''s instrument (BY, or a subscript such as close[''AAA'']), or add SAMPLE BY 1d and say how a date''s rows are taken, such as last(close) (R6; the time model''s D1)') || CHR(31) AS BOOLEAN) ELSE TRUE END THEN "t11"."x" ELSE NULL END AS "x", "t15"."y" AS "y", MAX(CASE WHEN CASE WHEN CASE WHEN "t8"."an_20" IS NOT NULL AND "t8"."bn_21" IS NOT NULL AND "t8"."an_20" > 1 AND "t8"."bn_21" > 1 THEN CAST(CHR(31) || '2165:6' || CHR(30) || ('two lines meet where both have several rows on one date, and no pairing of them is right: name each line''s instrument (BY, or a subscript such as close[''AAA'']), or add SAMPLE BY 1d and say how a date''s rows are taken, such as last(close) (R6; the time model''s D1)') || CHR(31) AS BOOLEAN) ELSE TRUE END THEN "t11"."x" ELSE NULL END IS NOT NULL THEN "t8"."sd_18" ELSE NULL END) OVER (PARTITION BY "t8"."key" ORDER BY "t8"."sd_18" NULLS LAST ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS "o_37", MAX(CASE WHEN "t15"."y" IS NOT NULL THEN "t8"."sd_18" ELSE NULL END) OVER (PARTITION BY "t8"."key" ORDER BY "t8"."sd_18" NULLS LAST ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS "o_49"
    FROM (
      SELECT "t7"."key" AS "key", "t7"."p" AS "p", MAX("t7"."date") AS "sd_18", MAX("t7"."to_22") AS "so_19", SUM("t7"."ia_23") AS "an_20", SUM("t7"."ib_24") AS "bn_21"
      FROM (
        SELECT "t2"."__ts_line" AS "key", "t2"."__ts_at" AS "p", "t2"."__ts_at" AS "date", CAST(DATEDIFF(DAY, DATE '1970-01-01', "t2"."__ts_at") AS BIGINT) * 86400 AS "to_22", 1 AS "ia_23", 0 AS "ib_24"
        FROM "__let0" AS "t2"
        UNION ALL
        SELECT "t6"."__ts_line" AS "key", "t6"."__ts_at" AS "p", "t6"."__ts_at" AS "date", CAST(DATEDIFF(DAY, DATE '1970-01-01', "t6"."__ts_at") AS BIGINT) * 86400 AS "to_22", 0 AS "ia_23", 1 AS "ib_24"
        FROM (
          SELECT "t5"."__ts_line" AS "__ts_line", "t5"."__ts_ord" AS "__ts_ord", "t5"."__ts_at" AS "__ts_at", COUNT("t5"."__ts_ord") OVER (PARTITION BY "t5"."__ts_line" ORDER BY "t5"."__ts_at" NULLS LAST ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS "rows_n_7"
          FROM (
            SELECT "t4"."__ts_line" AS "__ts_line", "t4"."__ts_ord" AS "__ts_ord", "t4"."__ts_at" AS "__ts_at", COUNT(*) OVER (PARTITION BY "t4"."__ts_line", "t4"."__ts_at") AS "cn_10"
            FROM "__let0" AS "t4"
          ) AS "t5"
          WHERE CASE WHEN "t5"."cn_10" > 1 THEN CAST(CHR(31) || '2737:15' || CHR(30) || ('a word that reads its line in order met a line with several rows on one date, which have no order: add BY or a subscript, or SAMPLE BY 1d with last(x) (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END
        ) AS "t6"
        WHERE CASE WHEN "t6"."__ts_ord" IS NOT NULL AND "t6"."rows_n_7" > 200 THEN 1 ELSE NULL END IS NOT NULL
      ) AS "t7"
      GROUP BY "t7"."key", "t7"."p"
    ) AS "t8"
    LEFT OUTER JOIN (
      SELECT "t9"."__ts_line" AS "ak_26", "t9"."__ts_at" AS "ap_25", "t9"."__ts_base_0" AS "x"
      FROM "__let0" AS "t9"
    ) AS "t11" ON "t8"."key" = "t11"."ak_26" AND "t8"."p" = "t11"."ap_25"
    LEFT OUTER JOIN (
      SELECT "t14"."__ts_line" AS "bk_28", "t14"."__ts_at" AS "bp_27", CASE WHEN CASE WHEN "t14"."__ts_ord" IS NOT NULL AND "t14"."rows_n_7" > 200 THEN 1 ELSE NULL END IS NOT NULL THEN "t14"."rows_m_8" ELSE NULL END AS "y"
      FROM (
        SELECT "t13"."__ts_line" AS "__ts_line", "t13"."__ts_ord" AS "__ts_ord", "t13"."__ts_at" AS "__ts_at", CASE WHEN COUNT("t13"."__ts_base_0") OVER (PARTITION BY "t13"."__ts_line" ORDER BY "t13"."__ts_at" NULLS LAST ROWS BETWEEN 199 PRECEDING AND CURRENT ROW) < 200 THEN NULL ELSE AVG(CAST(1.0 AS NUMBER(2,1)) * "t13"."__ts_base_0") OVER (PARTITION BY "t13"."__ts_line" ORDER BY "t13"."__ts_at" NULLS LAST ROWS BETWEEN 199 PRECEDING AND CURRENT ROW) END AS "rows_m_8", COUNT("t13"."__ts_ord") OVER (PARTITION BY "t13"."__ts_line" ORDER BY "t13"."__ts_at" NULLS LAST ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS "rows_n_7"
        FROM (
          SELECT "t12"."__ts_line" AS "__ts_line", "t12"."__ts_ord" AS "__ts_ord", "t12"."__ts_at" AS "__ts_at", "t12"."__ts_base_0" AS "__ts_base_0", COUNT(*) OVER (PARTITION BY "t12"."__ts_line", "t12"."__ts_at") AS "cn_10"
          FROM "__let0" AS "t12"
        ) AS "t13"
        WHERE CASE WHEN "t13"."cn_10" > 1 THEN CAST(CHR(31) || '2737:15' || CHR(30) || ('a word that reads its line in order met a line with several rows on one date, which have no order: add BY or a subscript, or SAMPLE BY 1d with last(x) (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END
      ) AS "t14"
      WHERE CASE WHEN "t14"."__ts_ord" IS NOT NULL AND "t14"."rows_n_7" > 200 THEN 1 ELSE NULL END IS NOT NULL
    ) AS "t15" ON "t8"."key" = "t15"."bk_28" AND "t8"."p" = "t15"."bp_27"
  ) AS "t17"
) AS "t20"
WHERE CASE WHEN "t20"."xf_16" > "t20"."o_50" THEN 1 WHEN "t20"."xf_16" < "t20"."o_50" THEN -1 ELSE 0 END IS NOT NULL
ORDER BY "t20"."date" NULLS LAST