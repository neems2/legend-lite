WITH "__let0" AS (SELECT 'all' AS "__ts_line", "t0"."DATE" AS "__ts_at", "t0"."CLOSE" AS "__ts_base_0"
  FROM "GALLERY_PRICES" AS "t0"
  WHERE "t0"."SYMBOL" IS NOT NULL AND "t0"."SYMBOL" = 'GLD' AND "t0"."DATE" IS NOT NULL AND "t0"."CLOSE" IS NOT NULL), "__let1" AS (SELECT "t5"."__ts_line" AS "__ts_line", CASE WHEN "t5"."__ts_at" >= "t9"."__ts_ja_5" THEN "t5"."__ts_at" ELSE "t9"."__ts_ja_5" END AS "__ts_at_7", CASE WHEN "t5"."__ts_year_1" IS NULL THEN NULL WHEN "t9"."__ts_year_2" < 2023 THEN 1 ELSE 0 END AS "__ts_pt_3"
  FROM (
    SELECT "t2"."__ts_line" AS "__ts_line", "t2"."__ts_at" AS "__ts_at", DATE_PART(YEAR, "t2"."__ts_at") AS "__ts_year_1", "t2"."__ts_at" AS "__ts_p0", COUNT(*) OVER (PARTITION BY "t2"."__ts_line", "t2"."__ts_at") AS "mx_36"
    FROM "__let0" AS "t2"
  ) AS "t5"
  JOIN (
    SELECT "t6"."__ts_at" AS "__ts_jp_4", "t6"."__ts_at" AS "__ts_ja_5", DATE_PART(YEAR, "t6"."__ts_at") AS "__ts_year_2", COUNT(*) OVER (PARTITION BY "t6"."__ts_line", "t6"."__ts_at") AS "my_37"
    FROM "__let0" AS "t6"
  ) AS "t9" ON "t5"."__ts_p0" = "t9"."__ts_jp_4"
  WHERE CASE WHEN "t5"."mx_36" IS NOT NULL AND "t9"."my_37" IS NOT NULL AND "t5"."mx_36" > 1 AND "t9"."my_37" > 1 THEN CAST(CHR(31) || '2165:6' || CHR(30) || ('two lines meet where both have several rows on one date, and no pairing of them is right: name each line''s instrument (BY, or a subscript such as close[''AAA'']), or add SAMPLE BY 1d and say how a date''s rows are taken, such as last(close) (R6; the time model''s D1)') || CHR(31) AS BOOLEAN) ELSE TRUE END), "__let2" AS (SELECT "t23"."key" AS "__ts_line", "t23"."sd_47" AS "__ts_at_7", CASE WHEN "t23"."xd_46" IS NULL THEN NULL WHEN ("t23"."xd_46" IS DISTINCT FROM 0) THEN "t23"."y" ELSE CAST(0.0 AS NUMBER(1,1)) END AS "__ts_filter_9"
  FROM (
    SELECT "t16"."key" AS "key", "t16"."sd_47" AS "sd_47", CASE WHEN CASE WHEN "t16"."an_49" IS NOT NULL AND "t16"."bn_50" IS NOT NULL AND "t16"."an_49" > 1 AND "t16"."bn_50" > 1 THEN CAST(CHR(31) || '2165:6' || CHR(30) || ('two lines meet where both have several rows on one date, and no pairing of them is right: name each line''s instrument (BY, or a subscript such as close[''AAA'']), or add SAMPLE BY 1d and say how a date''s rows are taken, such as last(close) (R6; the time model''s D1)') || CHR(31) AS BOOLEAN) ELSE TRUE END THEN "t19"."x" ELSE NULL END AS "xd_46", "t19"."xo" AS "xo", "t22"."y" AS "y"
    FROM (
      SELECT "t15"."key" AS "key", "t15"."p" AS "p", MAX("t15"."date") AS "sd_47", MAX("t15"."to_51") AS "so_48", SUM("t15"."ia_52") AS "an_49", SUM("t15"."ib_53") AS "bn_50"
      FROM (
        SELECT "t11"."__ts_line" AS "key", "t11"."__ts_at_7" AS "p", "t11"."__ts_at_7" AS "date", CAST(DATEDIFF(DAY, DATE '1970-01-01', "t11"."__ts_at_7") AS BIGINT) * 86400 AS "to_51", 1 AS "ia_52", 0 AS "ib_53"
        FROM "__let1" AS "t11"
        UNION ALL
        SELECT "t13"."__ts_line" AS "key", "t13"."__ts_at" AS "p", "t13"."__ts_at" AS "date", CAST(DATEDIFF(DAY, DATE '1970-01-01', "t13"."__ts_at") AS BIGINT) * 86400 AS "to_51", 0 AS "ia_52", 1 AS "ib_53"
        FROM "__let0" AS "t13"
      ) AS "t15"
      GROUP BY "t15"."key", "t15"."p"
    ) AS "t16"
    LEFT OUTER JOIN (
      SELECT "t17"."__ts_line" AS "ak_55", "t17"."__ts_at_7" AS "ap_54", "t17"."__ts_pt_3" AS "x", CAST(DATEDIFF(DAY, DATE '1970-01-01', "t17"."__ts_at_7") AS BIGINT) * 86400 AS "xo"
      FROM "__let1" AS "t17"
    ) AS "t19" ON "t16"."key" = "t19"."ak_55" AND "t16"."p" = "t19"."ap_54"
    LEFT OUTER JOIN (
      SELECT "t20"."__ts_line" AS "bk_57", "t20"."__ts_at" AS "bp_56", "t20"."__ts_base_0" AS "y"
      FROM "__let0" AS "t20"
    ) AS "t22" ON "t16"."key" = "t22"."bk_57" AND "t16"."p" = "t22"."bp_56"
  ) AS "t23"
  WHERE "t23"."xo" IS NOT NULL AND (CASE WHEN "t23"."xd_46" IS NULL THEN NULL WHEN ("t23"."xd_46" IS DISTINCT FROM 0) THEN "t23"."y" ELSE CAST(0.0 AS NUMBER(1,1)) END IS NULL OR (CASE WHEN "t23"."xd_46" IS NULL THEN NULL WHEN ("t23"."xd_46" IS DISTINCT FROM 0) THEN "t23"."y" ELSE CAST(0.0 AS NUMBER(1,1)) END IS DISTINCT FROM CAST(0.0 AS NUMBER(1,1)))))
SELECT "t36"."sd_70" AS "date", CASE WHEN "t36"."xo" IS NOT NULL THEN "t36"."xd_69" ELSE "t36"."y" END AS "ts_value"
FROM (
  SELECT "t29"."key" AS "key", "t29"."sd_70" AS "sd_70", CASE WHEN CASE WHEN "t29"."an_72" IS NOT NULL AND "t29"."bn_73" IS NOT NULL AND "t29"."an_72" > 1 AND "t29"."bn_73" > 1 THEN CAST(CHR(31) || '2165:6' || CHR(30) || ('two lines meet where both have several rows on one date, and no pairing of them is right: name each line''s instrument (BY, or a subscript such as close[''AAA'']), or add SAMPLE BY 1d and say how a date''s rows are taken, such as last(close) (R6; the time model''s D1)') || CHR(31) AS BOOLEAN) ELSE TRUE END THEN "t32"."x" ELSE NULL END AS "xd_69", "t32"."xo" AS "xo", "t35"."y" AS "y", "t35"."yo" AS "yo"
  FROM (
    SELECT "t28"."key" AS "key", "t28"."p" AS "p", MAX("t28"."date") AS "sd_70", MAX("t28"."to_74") AS "so_71", SUM("t28"."ia_75") AS "an_72", SUM("t28"."ib_76") AS "bn_73"
    FROM (
      SELECT "t24"."__ts_line" AS "key", "t24"."__ts_at_7" AS "p", "t24"."__ts_at_7" AS "date", CAST(DATEDIFF(DAY, DATE '1970-01-01', "t24"."__ts_at_7") AS BIGINT) * 86400 AS "to_74", 1 AS "ia_75", 0 AS "ib_76"
      FROM "__let2" AS "t24"
      UNION ALL
      SELECT 'all' AS "key", "t26"."DATE" AS "p", "t26"."DATE" AS "date", CAST(DATEDIFF(DAY, DATE '1970-01-01', "t26"."DATE") AS BIGINT) * 86400 AS "to_74", 0 AS "ia_75", 1 AS "ib_76"
      FROM "GALLERY_PRICES" AS "t26"
      WHERE "t26"."SYMBOL" IS NOT NULL AND "t26"."SYMBOL" = 'TLT' AND "t26"."DATE" IS NOT NULL AND "t26"."CLOSE" IS NOT NULL
    ) AS "t28"
    GROUP BY "t28"."key", "t28"."p"
  ) AS "t29"
  LEFT OUTER JOIN (
    SELECT "t30"."__ts_line" AS "ak_78", "t30"."__ts_at_7" AS "ap_77", "t30"."__ts_filter_9" AS "x", CAST(DATEDIFF(DAY, DATE '1970-01-01', "t30"."__ts_at_7") AS BIGINT) * 86400 AS "xo"
    FROM "__let2" AS "t30"
  ) AS "t32" ON "t29"."key" = "t32"."ak_78" AND "t29"."p" = "t32"."ap_77"
  LEFT OUTER JOIN (
    SELECT 'all' AS "bk_80", "t33"."DATE" AS "bp_79", "t33"."CLOSE" AS "y", CAST(DATEDIFF(DAY, DATE '1970-01-01', "t33"."DATE") AS BIGINT) * 86400 AS "yo"
    FROM "GALLERY_PRICES" AS "t33"
    WHERE "t33"."SYMBOL" IS NOT NULL AND "t33"."SYMBOL" = 'TLT' AND "t33"."DATE" IS NOT NULL AND "t33"."CLOSE" IS NOT NULL
  ) AS "t35" ON "t29"."key" = "t35"."bk_80" AND "t29"."p" = "t35"."bp_79"
) AS "t36"
QUALIFY ("t36"."xo" IS NOT NULL OR "t36"."yo" IS NOT NULL AND (MAX(CASE WHEN "t36"."xo" IS NOT NULL THEN "t36"."sd_70" ELSE NULL END) OVER (PARTITION BY "t36"."key") IS NULL OR "t36"."sd_70" > MAX(CASE WHEN "t36"."xo" IS NOT NULL THEN "t36"."sd_70" ELSE NULL END) OVER (PARTITION BY "t36"."key"))) AND CASE WHEN "t36"."xo" IS NOT NULL THEN "t36"."xd_69" ELSE "t36"."y" END IS NOT NULL
ORDER BY "t36"."sd_70" NULLS LAST