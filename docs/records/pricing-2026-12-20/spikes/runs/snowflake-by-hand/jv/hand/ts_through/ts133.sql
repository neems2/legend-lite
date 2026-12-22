SELECT "t24"."o_78" AS "date", "t24"."open" AS "ts_value_open", "t24"."high" AS "ts_value_high", "t24"."low" AS "ts_value_low", "t24"."close" AS "ts_value_close"
FROM (
  SELECT "t18"."open" AS "open", "t18"."high" AS "high", "t18"."low" AS "low", "t23"."close" AS "close", CASE WHEN "t18"."d2_49" >= "t23"."dd_57" THEN "t18"."d2_49" ELSE "t23"."dd_57" END AS "o_78"
  FROM (
    SELECT "t11"."open" AS "open", "t11"."p" AS "p", "t11"."high" AS "high", "t15"."low" AS "low", CASE WHEN "t11"."d1_50" >= "t15"."cd_54" THEN "t11"."d1_50" ELSE "t15"."cd_54" END AS "d2_49", COUNT(*) OVER (PARTITION BY "t11"."key", "t11"."p") AS "mx_79"
    FROM (
      SELECT "t4"."key" AS "key", "t4"."open" AS "open", "t4"."p" AS "p", "t8"."high" AS "high", CASE WHEN "t4"."date" >= "t8"."bd_51" THEN "t4"."date" ELSE "t8"."bd_51" END AS "d1_50", COUNT(*) OVER (PARTITION BY "t4"."key", "t4"."p") AS "mx_70"
      FROM (
        SELECT "t2"."sk_0" AS "key", "t2"."ga_9" AS "date", "t2"."gv_6" AS "open", CAST(DATE_TRUNC('week', "t2"."ga_9") AS DATE) AS "p", COUNT(*) OVER (PARTITION BY "t2"."sk_0", CAST(DATE_TRUNC('week', "t2"."ga_9") AS DATE)) AS "mx_61"
        FROM (
          SELECT "t1"."sk_0" AS "sk_0", "t1"."sp_1" AS "sp_1", MIN_BY("t1"."sv_4", "t1"."so_2") AS "gv_6", MAX("t1"."so_2") AS "go_8", MAX("t1"."sa_3") AS "ga_9"
          FROM (
            SELECT 'all' AS "sk_0", CAST(DATE_TRUNC('week', CAST("t0"."DATE" AS DATE)) AS DATE) AS "sp_1", CAST(DATEDIFF(DAY, DATE '1970-01-01', "t0"."DATE") AS BIGINT) * 86400 AS "so_2", CAST("t0"."DATE" AS DATE) AS "sa_3", "t0"."OPEN" AS "sv_4", COUNT(*) OVER (PARTITION BY 'all', CAST(DATEDIFF(DAY, DATE '1970-01-01', "t0"."DATE") AS BIGINT) * 86400) AS "st_10"
            FROM "GALLERY_PRICES" AS "t0"
            WHERE "t0"."SYMBOL" IS NOT NULL AND "t0"."SYMBOL" = 'SPX' AND "t0"."DATE" IS NOT NULL AND "t0"."OPEN" IS NOT NULL
          ) AS "t1"
          GROUP BY "t1"."sk_0", "t1"."sp_1"
          HAVING CASE WHEN CASE WHEN MIN_BY("t1"."st_10", "t1"."so_2") > 1 THEN CAST(CHR(31) || '2746:15' || CHR(30) || ('last(x) or first(x) under SAMPLE BY met a line with several rows at one moment -- a corrected print, or two observations of one date -- which have no order: add BY or a subscript, or keep each date''s last print before #TS (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END THEN TRUE ELSE FALSE END AND MIN_BY("t1"."sv_4", "t1"."so_2") IS NOT NULL
        ) AS "t2"
      ) AS "t4"
      JOIN (
        SELECT "t6"."ga_20" AS "bd_51", "t6"."gv_17" AS "high", CAST(DATE_TRUNC('week', "t6"."ga_20") AS DATE) AS "bp_52", COUNT(*) OVER (PARTITION BY "t6"."sk_11", CAST(DATE_TRUNC('week', "t6"."ga_20") AS DATE)) AS "my_62"
        FROM (
          SELECT 'all' AS "sk_11", CAST(DATE_TRUNC('week', CAST("t5"."DATE" AS DATE)) AS DATE) AS "sp_12", MAX("t5"."HIGH") AS "gv_17", MAX(CAST(DATEDIFF(DAY, DATE '1970-01-01', "t5"."DATE") AS BIGINT) * 86400) AS "go_19", MAX(CAST("t5"."DATE" AS DATE)) AS "ga_20"
          FROM "GALLERY_PRICES" AS "t5"
          WHERE "t5"."SYMBOL" IS NOT NULL AND "t5"."SYMBOL" = 'SPX' AND "t5"."DATE" IS NOT NULL AND "t5"."HIGH" IS NOT NULL
          GROUP BY CAST('all' AS VARCHAR), CAST(DATE_TRUNC('week', CAST("t5"."DATE" AS DATE)) AS DATE)
          HAVING MAX("t5"."HIGH") IS NOT NULL
        ) AS "t6"
      ) AS "t8" ON "t4"."p" = "t8"."bp_52"
      WHERE CASE WHEN "t4"."mx_61" IS NOT NULL AND "t8"."my_62" IS NOT NULL AND "t4"."mx_61" > 1 AND "t8"."my_62" > 1 THEN CAST(CHR(31) || '2165:6' || CHR(30) || ('two lines meet where both have several rows on one date, and no pairing of them is right: name each line''s instrument (BY, or a subscript such as close[''AAA'']), or add SAMPLE BY 1d and say how a date''s rows are taken, such as last(close) (R6; the time model''s D1)') || CHR(31) AS BOOLEAN) ELSE TRUE END
    ) AS "t11"
    JOIN (
      SELECT "t13"."ga_31" AS "cd_54", "t13"."gv_28" AS "low", CAST(DATE_TRUNC('week', "t13"."ga_31") AS DATE) AS "cp_55", COUNT(*) OVER (PARTITION BY "t13"."sk_22", CAST(DATE_TRUNC('week', "t13"."ga_31") AS DATE)) AS "my_71"
      FROM (
        SELECT 'all' AS "sk_22", CAST(DATE_TRUNC('week', CAST("t12"."DATE" AS DATE)) AS DATE) AS "sp_23", MIN("t12"."LOW") AS "gv_28", MAX(CAST(DATEDIFF(DAY, DATE '1970-01-01', "t12"."DATE") AS BIGINT) * 86400) AS "go_30", MAX(CAST("t12"."DATE" AS DATE)) AS "ga_31"
        FROM "GALLERY_PRICES" AS "t12"
        WHERE "t12"."SYMBOL" IS NOT NULL AND "t12"."SYMBOL" = 'SPX' AND "t12"."DATE" IS NOT NULL AND "t12"."LOW" IS NOT NULL
        GROUP BY CAST('all' AS VARCHAR), CAST(DATE_TRUNC('week', CAST("t12"."DATE" AS DATE)) AS DATE)
        HAVING MIN("t12"."LOW") IS NOT NULL
      ) AS "t13"
    ) AS "t15" ON "t11"."p" = "t15"."cp_55"
    WHERE CASE WHEN "t11"."mx_70" IS NOT NULL AND "t15"."my_71" IS NOT NULL AND "t11"."mx_70" > 1 AND "t15"."my_71" > 1 THEN CAST(CHR(31) || '2165:6' || CHR(30) || ('two lines meet where both have several rows on one date, and no pairing of them is right: name each line''s instrument (BY, or a subscript such as close[''AAA'']), or add SAMPLE BY 1d and say how a date''s rows are taken, such as last(close) (R6; the time model''s D1)') || CHR(31) AS BOOLEAN) ELSE TRUE END
  ) AS "t18"
  JOIN (
    SELECT "t21"."ga_42" AS "dd_57", "t21"."gv_39" AS "close", CAST(DATE_TRUNC('week', "t21"."ga_42") AS DATE) AS "dp_58", COUNT(*) OVER (PARTITION BY "t21"."sk_33", CAST(DATE_TRUNC('week', "t21"."ga_42") AS DATE)) AS "my_80"
    FROM (
      SELECT "t20"."sk_33" AS "sk_33", "t20"."sp_34" AS "sp_34", MAX_BY("t20"."sv_37", "t20"."so_35") AS "gv_39", MAX("t20"."so_35") AS "go_41", MAX("t20"."sa_36") AS "ga_42"
      FROM (
        SELECT 'all' AS "sk_33", CAST(DATE_TRUNC('week', CAST("t19"."DATE" AS DATE)) AS DATE) AS "sp_34", CAST(DATEDIFF(DAY, DATE '1970-01-01', "t19"."DATE") AS BIGINT) * 86400 AS "so_35", CAST("t19"."DATE" AS DATE) AS "sa_36", "t19"."CLOSE" AS "sv_37", COUNT(*) OVER (PARTITION BY 'all', CAST(DATEDIFF(DAY, DATE '1970-01-01', "t19"."DATE") AS BIGINT) * 86400) AS "st_43"
        FROM "GALLERY_PRICES" AS "t19"
        WHERE "t19"."SYMBOL" IS NOT NULL AND "t19"."SYMBOL" = 'SPX' AND "t19"."DATE" IS NOT NULL AND "t19"."CLOSE" IS NOT NULL
      ) AS "t20"
      GROUP BY "t20"."sk_33", "t20"."sp_34"
      HAVING CASE WHEN CASE WHEN MAX_BY("t20"."st_43", "t20"."so_35") > 1 THEN CAST(CHR(31) || '2746:15' || CHR(30) || ('last(x) or first(x) under SAMPLE BY met a line with several rows at one moment -- a corrected print, or two observations of one date -- which have no order: add BY or a subscript, or keep each date''s last print before #TS (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END THEN TRUE ELSE FALSE END AND MAX_BY("t20"."sv_37", "t20"."so_35") IS NOT NULL
    ) AS "t21"
  ) AS "t23" ON "t18"."p" = "t23"."dp_58"
  WHERE CASE WHEN "t18"."mx_79" IS NOT NULL AND "t23"."my_80" IS NOT NULL AND "t18"."mx_79" > 1 AND "t23"."my_80" > 1 THEN CAST(CHR(31) || '2165:6' || CHR(30) || ('two lines meet where both have several rows on one date, and no pairing of them is right: name each line''s instrument (BY, or a subscript such as close[''AAA'']), or add SAMPLE BY 1d and say how a date''s rows are taken, such as last(close) (R6; the time model''s D1)') || CHR(31) AS BOOLEAN) ELSE TRUE END
) AS "t24"
WHERE "t24"."open" IS NOT NULL OR "t24"."high" IS NOT NULL OR "t24"."low" IS NOT NULL OR "t24"."close" IS NOT NULL
ORDER BY "t24"."o_78" NULLS LAST