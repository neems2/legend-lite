WITH "__let0" AS (SELECT 'all' AS "__ts_line", "t0"."DATE" AS "__ts_at", "t0"."CLOSE" AS "__ts_base_0"
  FROM "GALLERY_PRICES" AS "t0"
  WHERE "t0"."SYMBOL" IS NOT NULL AND "t0"."SYMBOL" = 'GLD' AND "t0"."DATE" IS NOT NULL AND "t0"."CLOSE" IS NOT NULL), "__let1" AS (SELECT 'all' AS "__ts_line", "t4"."DATE" AS "__ts_at", "t4"."CLOSE" AS "__ts_base_1"
  FROM "GALLERY_PRICES" AS "t4"
  WHERE "t4"."SYMBOL" IS NOT NULL AND "t4"."SYMBOL" = 'TLT' AND "t4"."DATE" IS NOT NULL AND "t4"."CLOSE" IS NOT NULL), "__let2" AS (SELECT "t9"."__ts_line" AS "__ts_line", CASE WHEN "t9"."__ts_at" >= "t13"."__ts_ja_6" THEN "t9"."__ts_at" ELSE "t13"."__ts_ja_6" END AS "__ts_at_8", CASE WHEN "t9"."__ts_year_2" IS NULL THEN NULL WHEN "t13"."__ts_year_3" >= 2023 THEN 1 ELSE 0 END AS "__ts_pt_4"
  FROM (
    SELECT "t6"."__ts_line" AS "__ts_line", "t6"."__ts_at" AS "__ts_at", DATE_PART(YEAR, "t6"."__ts_at") AS "__ts_year_2", "t6"."__ts_at" AS "__ts_p0", COUNT(*) OVER (PARTITION BY "t6"."__ts_line", "t6"."__ts_at") AS "mx_41"
    FROM "__let1" AS "t6"
  ) AS "t9"
  JOIN (
    SELECT "t10"."__ts_at" AS "__ts_jp_5", "t10"."__ts_at" AS "__ts_ja_6", DATE_PART(YEAR, "t10"."__ts_at") AS "__ts_year_3", COUNT(*) OVER (PARTITION BY "t10"."__ts_line", "t10"."__ts_at") AS "my_42"
    FROM "__let1" AS "t10"
  ) AS "t13" ON "t9"."__ts_p0" = "t13"."__ts_jp_5"
  WHERE CASE WHEN "t9"."mx_41" IS NOT NULL AND "t13"."my_42" IS NOT NULL AND "t9"."mx_41" > 1 AND "t13"."my_42" > 1 THEN CAST(CHR(31) || '2165:6' || CHR(30) || ('two lines meet where both have several rows on one date, and no pairing of them is right: name each line''s instrument (BY, or a subscript such as close[''AAA'']), or add SAMPLE BY 1d and say how a date''s rows are taken, such as last(close) (R6; the time model''s D1)') || CHR(31) AS BOOLEAN) ELSE TRUE END), "__let3" AS (SELECT "t27"."key" AS "__ts_line", "t27"."sd_52" AS "__ts_at_8", CASE WHEN "t27"."xd_51" IS NULL THEN NULL WHEN ("t27"."xd_51" IS DISTINCT FROM 0) THEN "t27"."y" ELSE CAST(0.0 AS NUMBER(1,1)) END AS "__ts_if_9"
  FROM (
    SELECT "t20"."key" AS "key", "t20"."sd_52" AS "sd_52", CASE WHEN CASE WHEN "t20"."an_54" IS NOT NULL AND "t20"."bn_55" IS NOT NULL AND "t20"."an_54" > 1 AND "t20"."bn_55" > 1 THEN CAST(CHR(31) || '2165:6' || CHR(30) || ('two lines meet where both have several rows on one date, and no pairing of them is right: name each line''s instrument (BY, or a subscript such as close[''AAA'']), or add SAMPLE BY 1d and say how a date''s rows are taken, such as last(close) (R6; the time model''s D1)') || CHR(31) AS BOOLEAN) ELSE TRUE END THEN "t23"."x" ELSE NULL END AS "xd_51", "t23"."xo" AS "xo", "t26"."y" AS "y"
    FROM (
      SELECT "t19"."key" AS "key", "t19"."p" AS "p", MAX("t19"."date") AS "sd_52", MAX("t19"."to_56") AS "so_53", SUM("t19"."ia_57") AS "an_54", SUM("t19"."ib_58") AS "bn_55"
      FROM (
        SELECT "t15"."__ts_line" AS "key", "t15"."__ts_at_8" AS "p", "t15"."__ts_at_8" AS "date", CAST(DATEDIFF(DAY, DATE '1970-01-01', "t15"."__ts_at_8") AS BIGINT) * 86400 AS "to_56", 1 AS "ia_57", 0 AS "ib_58"
        FROM "__let2" AS "t15"
        UNION ALL
        SELECT "t17"."__ts_line" AS "key", "t17"."__ts_at" AS "p", "t17"."__ts_at" AS "date", CAST(DATEDIFF(DAY, DATE '1970-01-01', "t17"."__ts_at") AS BIGINT) * 86400 AS "to_56", 0 AS "ia_57", 1 AS "ib_58"
        FROM "__let1" AS "t17"
      ) AS "t19"
      GROUP BY "t19"."key", "t19"."p"
    ) AS "t20"
    LEFT OUTER JOIN (
      SELECT "t21"."__ts_line" AS "ak_60", "t21"."__ts_at_8" AS "ap_59", "t21"."__ts_pt_4" AS "x", CAST(DATEDIFF(DAY, DATE '1970-01-01', "t21"."__ts_at_8") AS BIGINT) * 86400 AS "xo"
      FROM "__let2" AS "t21"
    ) AS "t23" ON "t20"."key" = "t23"."ak_60" AND "t20"."p" = "t23"."ap_59"
    LEFT OUTER JOIN (
      SELECT "t24"."__ts_line" AS "bk_62", "t24"."__ts_at" AS "bp_61", "t24"."__ts_base_1" AS "y"
      FROM "__let1" AS "t24"
    ) AS "t26" ON "t20"."key" = "t26"."bk_62" AND "t20"."p" = "t26"."bp_61"
  ) AS "t27"
  WHERE "t27"."xo" IS NOT NULL)
SELECT "t38"."sd_70" AS "date", CASE WHEN "t38"."yo" IS NOT NULL THEN "t38"."y" ELSE "t38"."xd_69" END AS "ts_value"
FROM (
  SELECT "t31"."key" AS "key", "t31"."sd_70" AS "sd_70", CASE WHEN CASE WHEN "t31"."an_72" IS NOT NULL AND "t31"."bn_73" IS NOT NULL AND "t31"."an_72" > 1 AND "t31"."bn_73" > 1 THEN CAST(CHR(31) || '2165:6' || CHR(30) || ('two lines meet where both have several rows on one date, and no pairing of them is right: name each line''s instrument (BY, or a subscript such as close[''AAA'']), or add SAMPLE BY 1d and say how a date''s rows are taken, such as last(close) (R6; the time model''s D1)') || CHR(31) AS BOOLEAN) ELSE TRUE END THEN "t34"."x" ELSE NULL END AS "xd_69", "t34"."xo" AS "xo", "t37"."y" AS "y", "t37"."yo" AS "yo"
  FROM (
    SELECT "t30"."key" AS "key", "t30"."p" AS "p", MAX("t30"."date") AS "sd_70", MAX("t30"."to_74") AS "so_71", SUM("t30"."ia_75") AS "an_72", SUM("t30"."ib_76") AS "bn_73"
    FROM (
      SELECT "t2"."__ts_line" AS "key", "t2"."__ts_at" AS "p", "t2"."__ts_at" AS "date", CAST(DATEDIFF(DAY, DATE '1970-01-01', "t2"."__ts_at") AS BIGINT) * 86400 AS "to_74", 1 AS "ia_75", 0 AS "ib_76"
      FROM "__let0" AS "t2"
      UNION ALL
      SELECT "t28"."__ts_line" AS "key", "t28"."__ts_at_8" AS "p", "t28"."__ts_at_8" AS "date", CAST(DATEDIFF(DAY, DATE '1970-01-01', "t28"."__ts_at_8") AS BIGINT) * 86400 AS "to_74", 0 AS "ia_75", 1 AS "ib_76"
      FROM "__let3" AS "t28"
      WHERE "t28"."__ts_if_9" IS NULL OR ("t28"."__ts_if_9" IS DISTINCT FROM CAST(0.0 AS NUMBER(1,1)))
    ) AS "t30"
    GROUP BY "t30"."key", "t30"."p"
  ) AS "t31"
  LEFT OUTER JOIN (
    SELECT "t32"."__ts_line" AS "ak_78", "t32"."__ts_at" AS "ap_77", "t32"."__ts_base_0" AS "x", CAST(DATEDIFF(DAY, DATE '1970-01-01', "t32"."__ts_at") AS BIGINT) * 86400 AS "xo"
    FROM "__let0" AS "t32"
  ) AS "t34" ON "t31"."key" = "t34"."ak_78" AND "t31"."p" = "t34"."ap_77"
  LEFT OUTER JOIN (
    SELECT "t35"."__ts_line" AS "bk_80", "t35"."__ts_at_8" AS "bp_79", "t35"."__ts_if_9" AS "y", CAST(DATEDIFF(DAY, DATE '1970-01-01', "t35"."__ts_at_8") AS BIGINT) * 86400 AS "yo"
    FROM "__let3" AS "t35"
    WHERE "t35"."__ts_if_9" IS NULL OR ("t35"."__ts_if_9" IS DISTINCT FROM CAST(0.0 AS NUMBER(1,1)))
  ) AS "t37" ON "t31"."key" = "t37"."bk_80" AND "t31"."p" = "t37"."bp_79"
) AS "t38"
QUALIFY ("t38"."yo" IS NOT NULL OR "t38"."xo" IS NOT NULL AND (MIN(CASE WHEN "t38"."yo" IS NOT NULL THEN "t38"."sd_70" ELSE NULL END) OVER (PARTITION BY "t38"."key") IS NULL OR "t38"."sd_70" < MIN(CASE WHEN "t38"."yo" IS NOT NULL THEN "t38"."sd_70" ELSE NULL END) OVER (PARTITION BY "t38"."key"))) AND CASE WHEN "t38"."yo" IS NOT NULL THEN "t38"."y" ELSE "t38"."xd_69" END IS NOT NULL
ORDER BY "t38"."sd_70" NULLS LAST