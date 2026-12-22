WITH "__let0" AS (SELECT 'all' AS "__ts_line", "t0"."DATE" AS "__ts_at", "t0"."CLOSE" AS "__ts_filter_1"
  FROM "GALLERY_PRICES" AS "t0"
  WHERE "t0"."SYMBOL" IS NOT NULL AND "t0"."SYMBOL" = 'GLD' AND "t0"."DATE" IS NOT NULL AND "t0"."CLOSE" IS NOT NULL AND ("t0"."CLOSE" IS NULL OR NOT "t0"."CLOSE" > CAST(190.0 AS NUMBER(4,1))))
SELECT "t14"."sd_14" AS "date", CASE WHEN "t14"."xd_13" IS NOT NULL THEN "t14"."xd_13" ELSE "t14"."y" END AS "ts_value"
FROM (
  SELECT "t7"."sd_14" AS "sd_14", CASE WHEN CASE WHEN "t7"."an_16" IS NOT NULL AND "t7"."bn_17" IS NOT NULL AND "t7"."an_16" > 1 AND "t7"."bn_17" > 1 THEN CAST(CHR(31) || '2165:6' || CHR(30) || ('two lines meet where both have several rows on one date, and no pairing of them is right: name each line''s instrument (BY, or a subscript such as close[''AAA'']), or add SAMPLE BY 1d and say how a date''s rows are taken, such as last(close) (R6; the time model''s D1)') || CHR(31) AS BOOLEAN) ELSE TRUE END THEN "t10"."x" ELSE NULL END AS "xd_13", "t13"."y" AS "y"
  FROM (
    SELECT "t6"."key" AS "key", "t6"."p" AS "p", MAX("t6"."date") AS "sd_14", MAX("t6"."to_18") AS "so_15", SUM("t6"."ia_19") AS "an_16", SUM("t6"."ib_20") AS "bn_17"
    FROM (
      SELECT "t2"."__ts_line" AS "key", "t2"."__ts_at" AS "p", "t2"."__ts_at" AS "date", CAST(DATEDIFF(DAY, DATE '1970-01-01', "t2"."__ts_at") AS BIGINT) * 86400 AS "to_18", 1 AS "ia_19", 0 AS "ib_20"
      FROM "__let0" AS "t2"
      UNION ALL
      SELECT 'all' AS "key", "t4"."DATE" AS "p", "t4"."DATE" AS "date", CAST(DATEDIFF(DAY, DATE '1970-01-01', "t4"."DATE") AS BIGINT) * 86400 AS "to_18", 0 AS "ia_19", 1 AS "ib_20"
      FROM "GALLERY_PRICES" AS "t4"
      WHERE "t4"."SYMBOL" IS NOT NULL AND "t4"."SYMBOL" = 'TLT' AND "t4"."DATE" IS NOT NULL AND "t4"."CLOSE" IS NOT NULL
    ) AS "t6"
    GROUP BY "t6"."key", "t6"."p"
  ) AS "t7"
  LEFT OUTER JOIN (
    SELECT "t8"."__ts_line" AS "ak_22", "t8"."__ts_at" AS "ap_21", "t8"."__ts_filter_1" AS "x"
    FROM "__let0" AS "t8"
  ) AS "t10" ON "t7"."key" = "t10"."ak_22" AND "t7"."p" = "t10"."ap_21"
  LEFT OUTER JOIN (
    SELECT 'all' AS "bk_24", "t11"."DATE" AS "bp_23", "t11"."CLOSE" AS "y"
    FROM "GALLERY_PRICES" AS "t11"
    WHERE "t11"."SYMBOL" IS NOT NULL AND "t11"."SYMBOL" = 'TLT' AND "t11"."DATE" IS NOT NULL AND "t11"."CLOSE" IS NOT NULL
  ) AS "t13" ON "t7"."key" = "t13"."bk_24" AND "t7"."p" = "t13"."bp_23"
) AS "t14"
WHERE CASE WHEN "t14"."xd_13" IS NOT NULL THEN "t14"."xd_13" ELSE "t14"."y" END IS NOT NULL
ORDER BY "t14"."sd_14" NULLS LAST