WITH "__let0" AS (SELECT 'all' AS "__ts_line", CAST(DATEDIFF(DAY, DATE '1970-01-01', "t0"."DATE") AS BIGINT) * 86400 AS "__ts_ord", "t0"."DATE" AS "__ts_at", "t0"."CLOSE" AS "__ts_base_0"
  FROM "GALLERY_PRICES" AS "t0"
  WHERE "t0"."SYMBOL" IS NOT NULL AND "t0"."SYMBOL" = 'SPX' AND "t0"."DATE" IS NOT NULL AND "t0"."CLOSE" IS NOT NULL), "__let1" AS (SELECT "t3"."__ts_line" AS "__ts_line", "t3"."__ts_ord" AS "__ts_ord", "t3"."__ts_at" AS "__ts_at", "t3"."__ts_base_0" AS "__ts_base_0", CASE WHEN CASE WHEN "t3"."__ts_ord" IS NOT NULL AND "t3"."rows_n_28" > 200 THEN 1 ELSE NULL END IS NOT NULL AND CASE WHEN "t3"."__ts_ord" IS NOT NULL AND "t3"."rows_n_28" > 200 THEN 1 ELSE NULL END IS NOT NULL THEN 1 ELSE NULL END AS "__ts_pts_6", CASE WHEN CASE WHEN CASE WHEN "t3"."__ts_ord" IS NOT NULL AND "t3"."rows_n_28" > 200 THEN 1 ELSE NULL END IS NOT NULL AND CASE WHEN "t3"."__ts_ord" IS NOT NULL AND "t3"."rows_n_28" > 200 THEN 1 ELSE NULL END IS NOT NULL THEN 1 ELSE NULL END IS NOT NULL THEN CASE WHEN "t3"."__ts_base_0" IS NULL OR CASE WHEN CASE WHEN "t3"."__ts_ord" IS NOT NULL AND "t3"."rows_n_28" > 200 THEN 1 ELSE NULL END IS NOT NULL THEN CASE WHEN "t3"."lv_6" < 200 THEN NULL ELSE "t3"."lv_7" END ELSE NULL END IS NULL THEN NULL WHEN "t3"."__ts_base_0" < CASE WHEN CASE WHEN "t3"."__ts_ord" IS NOT NULL AND "t3"."rows_n_28" > 200 THEN 1 ELSE NULL END IS NOT NULL THEN CASE WHEN "t3"."lv_6" < 200 THEN NULL ELSE "t3"."lv_7" END ELSE NULL END THEN 1 ELSE 0 END ELSE NULL END AS "__ts_pt_7"
  FROM (
    SELECT "t2"."__ts_line" AS "__ts_line", "t2"."__ts_ord" AS "__ts_ord", "t2"."__ts_at" AS "__ts_at", "t2"."__ts_base_0" AS "__ts_base_0", COUNT(*) OVER (PARTITION BY "t2"."__ts_line", "t2"."__ts_at") AS "cn_31", COUNT("t2"."__ts_base_0") OVER (PARTITION BY "t2"."__ts_line" ORDER BY "t2"."__ts_at" NULLS LAST ROWS BETWEEN 199 PRECEDING AND CURRENT ROW) AS "lv_6", AVG(CAST(1.0 AS NUMBER(2,1)) * "t2"."__ts_base_0") OVER (PARTITION BY "t2"."__ts_line" ORDER BY "t2"."__ts_at" NULLS LAST ROWS BETWEEN 199 PRECEDING AND CURRENT ROW) AS "lv_7", COUNT("t2"."__ts_ord") OVER (PARTITION BY "t2"."__ts_line" ORDER BY "t2"."__ts_at" NULLS LAST ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS "rows_n_28"
    FROM "__let0" AS "t2"
  ) AS "t3"
  WHERE CASE WHEN "t3"."cn_31" > 1 THEN CAST(CHR(31) || '2737:15' || CHR(30) || ('a word that reads its line in order met a line with several rows on one date, which have no order: add BY or a subscript, or SAMPLE BY 1d with last(x) (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END), "__let2" AS (SELECT "t7"."__ts_line" AS "__ts_line", "t7"."__ts_at" AS "__ts_at", "t7"."__ts_pt_7" AS "__ts_pt_7"
  FROM "__let1" AS "t7"
  WHERE "t7"."__ts_pts_6" IS NOT NULL)
SELECT "t27"."sd_54" AS "date", CASE WHEN "t27"."xd_53" IS NULL THEN NULL WHEN ("t27"."xd_53" IS DISTINCT FROM 0) THEN "t27"."y" ELSE "t27"."z" END AS "ts_value"
FROM (
  SELECT "t16"."sd_54" AS "sd_54", CASE WHEN CASE WHEN "t16"."an_56" IS NOT NULL AND "t16"."bn_57" IS NOT NULL AND "t16"."an_56" > 1 AND "t16"."bn_57" > 1 THEN CAST(CHR(31) || '2165:6' || CHR(30) || ('two lines meet where both have several rows on one date, and no pairing of them is right: name each line''s instrument (BY, or a subscript such as close[''AAA'']), or add SAMPLE BY 1d and say how a date''s rows are taken, such as last(close) (R6; the time model''s D1)') || CHR(31) AS BOOLEAN) ELSE TRUE END AND CASE WHEN "t16"."an_56" IS NOT NULL AND "t16"."cn_58" IS NOT NULL AND "t16"."an_56" > 1 AND "t16"."cn_58" > 1 THEN CAST(CHR(31) || '2165:6' || CHR(30) || ('two lines meet where both have several rows on one date, and no pairing of them is right: name each line''s instrument (BY, or a subscript such as close[''AAA'']), or add SAMPLE BY 1d and say how a date''s rows are taken, such as last(close) (R6; the time model''s D1)') || CHR(31) AS BOOLEAN) ELSE TRUE END AND CASE WHEN "t16"."bn_57" IS NOT NULL AND "t16"."cn_58" IS NOT NULL AND "t16"."bn_57" > 1 AND "t16"."cn_58" > 1 THEN CAST(CHR(31) || '2165:6' || CHR(30) || ('two lines meet where both have several rows on one date, and no pairing of them is right: name each line''s instrument (BY, or a subscript such as close[''AAA'']), or add SAMPLE BY 1d and say how a date''s rows are taken, such as last(close) (R6; the time model''s D1)') || CHR(31) AS BOOLEAN) ELSE TRUE END THEN "t19"."x" ELSE NULL END AS "xd_53", "t19"."xo" AS "xo", "t22"."y" AS "y", "t26"."z" AS "z"
  FROM (
    SELECT "t15"."key" AS "key", "t15"."p" AS "p", MAX("t15"."date") AS "sd_54", MAX("t15"."to_59") AS "so_55", SUM("t15"."ia_60") AS "an_56", SUM("t15"."ib_61") AS "bn_57", SUM("t15"."ic_62") AS "cn_58"
    FROM (
      SELECT "t8"."__ts_line" AS "key", "t8"."__ts_at" AS "p", "t8"."__ts_at" AS "date", CAST(DATEDIFF(DAY, DATE '1970-01-01', "t8"."__ts_at") AS BIGINT) * 86400 AS "to_59", 1 AS "ia_60", 0 AS "ib_61", 0 AS "ic_62"
      FROM "__let2" AS "t8"
      UNION ALL
      SELECT "t10"."__ts_line" AS "key", "t10"."__ts_at" AS "p", "t10"."__ts_at" AS "date", CAST(DATEDIFF(DAY, DATE '1970-01-01', "t10"."__ts_at") AS BIGINT) * 86400 AS "to_59", 0 AS "ia_60", 1 AS "ib_61", 0 AS "ic_62"
      FROM "__let0" AS "t10"
      UNION ALL
      SELECT "t14"."__ts_line" AS "key", "t14"."__ts_at" AS "p", "t14"."__ts_at" AS "date", CAST(DATEDIFF(DAY, DATE '1970-01-01', "t14"."__ts_at") AS BIGINT) * 86400 AS "to_59", 0 AS "ia_60", 0 AS "ib_61", 1 AS "ic_62"
      FROM (
        SELECT "t13"."__ts_line" AS "__ts_line", "t13"."__ts_ord" AS "__ts_ord", "t13"."__ts_at" AS "__ts_at", COUNT("t13"."__ts_ord") OVER (PARTITION BY "t13"."__ts_line" ORDER BY "t13"."__ts_at" NULLS LAST ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS "rows_n_46"
        FROM (
          SELECT "t12"."__ts_line" AS "__ts_line", "t12"."__ts_ord" AS "__ts_ord", "t12"."__ts_at" AS "__ts_at", COUNT(*) OVER (PARTITION BY "t12"."__ts_line", "t12"."__ts_at") AS "cn_49"
          FROM "__let1" AS "t12"
        ) AS "t13"
        WHERE CASE WHEN "t13"."cn_49" > 1 THEN CAST(CHR(31) || '2737:15' || CHR(30) || ('a word that reads its line in order met a line with several rows on one date, which have no order: add BY or a subscript, or SAMPLE BY 1d with last(x) (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END
      ) AS "t14"
      WHERE CASE WHEN "t14"."__ts_ord" IS NOT NULL AND "t14"."rows_n_46" > 200 THEN 1 ELSE NULL END IS NOT NULL
    ) AS "t15"
    GROUP BY "t15"."key", "t15"."p"
  ) AS "t16"
  LEFT OUTER JOIN (
    SELECT "t17"."__ts_line" AS "ak_64", "t17"."__ts_at" AS "ap_63", "t17"."__ts_pt_7" AS "x", CAST(DATEDIFF(DAY, DATE '1970-01-01', "t17"."__ts_at") AS BIGINT) * 86400 AS "xo"
    FROM "__let2" AS "t17"
  ) AS "t19" ON "t16"."key" = "t19"."ak_64" AND "t16"."p" = "t19"."ap_63"
  LEFT OUTER JOIN (
    SELECT "t20"."__ts_line" AS "bk_66", "t20"."__ts_at" AS "bp_65", "t20"."__ts_base_0" AS "y"
    FROM "__let0" AS "t20"
  ) AS "t22" ON "t16"."key" = "t22"."bk_66" AND "t16"."p" = "t22"."bp_65"
  LEFT OUTER JOIN (
    SELECT "t25"."__ts_line" AS "ck_68", "t25"."__ts_at" AS "cp_67", CASE WHEN CASE WHEN "t25"."__ts_ord" IS NOT NULL AND "t25"."rows_n_46" > 200 THEN 1 ELSE NULL END IS NOT NULL THEN "t25"."rows_m_47" ELSE NULL END AS "z"
    FROM (
      SELECT "t24"."__ts_line" AS "__ts_line", "t24"."__ts_ord" AS "__ts_ord", "t24"."__ts_at" AS "__ts_at", CASE WHEN COUNT("t24"."__ts_base_0") OVER (PARTITION BY "t24"."__ts_line" ORDER BY "t24"."__ts_at" NULLS LAST ROWS BETWEEN 199 PRECEDING AND CURRENT ROW) < 200 THEN NULL ELSE AVG(CAST(1.0 AS NUMBER(2,1)) * "t24"."__ts_base_0") OVER (PARTITION BY "t24"."__ts_line" ORDER BY "t24"."__ts_at" NULLS LAST ROWS BETWEEN 199 PRECEDING AND CURRENT ROW) END AS "rows_m_47", COUNT("t24"."__ts_ord") OVER (PARTITION BY "t24"."__ts_line" ORDER BY "t24"."__ts_at" NULLS LAST ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS "rows_n_46"
      FROM (
        SELECT "t23"."__ts_line" AS "__ts_line", "t23"."__ts_ord" AS "__ts_ord", "t23"."__ts_at" AS "__ts_at", "t23"."__ts_base_0" AS "__ts_base_0", COUNT(*) OVER (PARTITION BY "t23"."__ts_line", "t23"."__ts_at") AS "cn_49"
        FROM "__let1" AS "t23"
      ) AS "t24"
      WHERE CASE WHEN "t24"."cn_49" > 1 THEN CAST(CHR(31) || '2737:15' || CHR(30) || ('a word that reads its line in order met a line with several rows on one date, which have no order: add BY or a subscript, or SAMPLE BY 1d with last(x) (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END
    ) AS "t25"
    WHERE CASE WHEN "t25"."__ts_ord" IS NOT NULL AND "t25"."rows_n_46" > 200 THEN 1 ELSE NULL END IS NOT NULL
  ) AS "t26" ON "t16"."key" = "t26"."ck_68" AND "t16"."p" = "t26"."cp_67"
) AS "t27"
WHERE "t27"."xo" IS NOT NULL AND CASE WHEN "t27"."xd_53" IS NULL THEN NULL WHEN ("t27"."xd_53" IS DISTINCT FROM 0) THEN "t27"."y" ELSE "t27"."z" END IS NOT NULL
ORDER BY "t27"."sd_54" NULLS LAST