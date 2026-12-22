SELECT "t15"."o_27" AS "date", CASE WHEN "t15"."x" IS NULL THEN NULL ELSE "t15"."o_48" * CASE WHEN "t15"."zs_45" > 0 THEN CAST(0.0 AS NUMBER(1,1)) ELSE power(CAST(-1.0 AS NUMBER(2,1)), "t15"."ng_46") * exp(CASE WHEN "t15"."lg_47" IS NULL THEN CAST(0.0 AS NUMBER(1,1)) ELSE "t15"."lg_47" END) END END AS "ts_value"
FROM (
  SELECT "t14"."x" AS "x", "t14"."o_27" AS "o_27", COUNT(CASE WHEN 1 + "t14"."rx_41" - "t14"."m_43" = 0 THEN 1 ELSE NULL END) OVER (PARTITION BY "t14"."key" ORDER BY "t14"."o_27" NULLS LAST ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS "zs_45", COUNT(CASE WHEN 1 + "t14"."rx_41" - "t14"."m_43" < 0 THEN 1 ELSE NULL END) OVER (PARTITION BY "t14"."key" ORDER BY "t14"."o_27" NULLS LAST ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS "ng_46", SUM(CASE WHEN 1 + "t14"."rx_41" - "t14"."m_43" = 0 THEN NULL WHEN CAST(abs(1 + "t14"."rx_41" - "t14"."m_43") AS DOUBLE) <= 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE ln(abs(1 + "t14"."rx_41" - "t14"."m_43")) END) OVER (PARTITION BY "t14"."key" ORDER BY "t14"."o_27" NULLS LAST ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS "lg_47", "t14"."o_48" AS "o_48"
  FROM (
    SELECT "t13"."key" AS "key", "t13"."x" AS "x", "t13"."o_27" AS "o_27", (CAST("t13"."x" AS DOUBLE) / CAST(nullif("t13"."lv_6", 0) AS DOUBLE)) - 1 AS "rx_41", (CAST("t13"."y" AS DOUBLE) / CAST(nullif("t13"."lv_8", 0) AS DOUBLE)) - 1 AS "m_43", MAX(CASE WHEN ("t13"."o_27" IS NOT DISTINCT FROM "t13"."at_49") THEN "t13"."x" ELSE NULL END) OVER (PARTITION BY "t13"."key") AS "o_48"
    FROM (
      SELECT "t11"."key" AS "key", "t11"."x" AS "x", "t11"."y" AS "y", "t11"."o_27" AS "o_27", LAG("t11"."x", 1) OVER (PARTITION BY "t11"."key" ORDER BY "t11"."o_27" NULLS LAST) AS "lv_6", LAG("t11"."y", 1) OVER (PARTITION BY "t11"."key" ORDER BY "t11"."o_27" NULLS LAST) AS "lv_8", MIN(CASE WHEN "t11"."x" IS NOT NULL THEN "t11"."o_27" ELSE NULL END) OVER (PARTITION BY "t11"."key") AS "at_49", COUNT(*) OVER (PARTITION BY "t11"."key", "t11"."o_27") AS "lv_16"
      FROM (
        SELECT "t3"."key" AS "key", "t3"."x" AS "x", "t10"."y" AS "y", CASE WHEN "t3"."date" >= "t10"."yd_23" THEN "t3"."date" ELSE "t10"."yd_23" END AS "o_27"
        FROM (
          SELECT 'all' AS "key", "t0"."DATE" AS "date", "t0"."CLOSE" AS "x", COUNT(*) OVER (PARTITION BY 'all', "t0"."DATE") AS "mx_28"
          FROM "GALLERY_PRICES" AS "t0"
          WHERE "t0"."SYMBOL" IS NOT NULL AND "t0"."SYMBOL" = 'SPX' AND "t0"."DATE" IS NOT NULL AND "t0"."CLOSE" IS NOT NULL
        ) AS "t3"
        JOIN (
          SELECT "t8"."yd_23" AS "yd_23", "t8"."y" AS "y", COUNT(*) OVER (PARTITION BY "t8"."ck_34", "t8"."cp_35") AS "my_29"
          FROM (
            SELECT "t7"."key" AS "yk_24", "t7"."date" AS "yd_23", 100 * CASE WHEN "t7"."zs_15" > 0 THEN CAST(0.0 AS NUMBER(1,1)) ELSE power(CAST(-1.0 AS NUMBER(2,1)), "t7"."ng_16") * exp(CASE WHEN "t7"."lg_17" IS NULL THEN CAST(0.0 AS NUMBER(1,1)) ELSE "t7"."lg_17" END) END AS "y", "t7"."key" AS "ck_34", "t7"."date" AS "cp_35"
            FROM (
              SELECT "t6"."key" AS "key", "t6"."date" AS "date", COUNT(CASE WHEN "t6"."line_g_12" = 0 THEN 1 ELSE NULL END) OVER (PARTITION BY "t6"."key" ORDER BY "t6"."date" NULLS LAST ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS "zs_15", COUNT(CASE WHEN "t6"."line_g_12" < 0 THEN 1 ELSE NULL END) OVER (PARTITION BY "t6"."key" ORDER BY "t6"."date" NULLS LAST ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS "ng_16", SUM(CASE WHEN "t6"."line_g_12" = 0 THEN NULL WHEN CAST(abs("t6"."line_g_12") AS DOUBLE) <= 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE ln(abs("t6"."line_g_12")) END) OVER (PARTITION BY "t6"."key" ORDER BY "t6"."date" NULLS LAST ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS "lg_17"
              FROM (
                SELECT "t5"."lk_5" AS "key", "t5"."la_8" AS "date", 1 + (CAST(LAG("t5"."lv_9") OVER (PARTITION BY "t5"."lk_5" ORDER BY "t5"."la_8" NULLS LAST) AS DOUBLE) / CAST(100 AS DOUBLE)) * (CAST(DATEDIFF(DAY, DATE '1970-01-01', "t5"."la_8") - LAG(DATEDIFF(DAY, DATE '1970-01-01', "t5"."la_8")) OVER (PARTITION BY "t5"."lk_5" ORDER BY "t5"."la_8" NULLS LAST) AS DOUBLE) / CAST(CAST(360.0 AS NUMBER(4,1)) AS DOUBLE)) AS "line_g_12"
                FROM (
                  SELECT 'all' AS "lk_5", "t4"."DATE" AS "la_8", "t4"."RATE" AS "lv_9"
                  FROM "GALLERY_CASH" AS "t4"
                  WHERE "t4"."CURRENCY" IS NOT NULL AND "t4"."CURRENCY" = 'USD' AND "t4"."DATE" IS NOT NULL AND "t4"."RATE" IS NOT NULL
                ) AS "t5"
                WHERE "t5"."lv_9" IS NOT NULL
              ) AS "t6"
            ) AS "t7"
            QUALIFY CASE WHEN COUNT(*) OVER (PARTITION BY "t7"."key", "t7"."date") > 1 THEN CAST(CHR(31) || '2737:15' || CHR(30) || ('a word that reads its line in order met a line with several rows on one date, which have no order: add BY or a subscript, or SAMPLE BY 1d with last(x) (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END
          ) AS "t8"
        ) AS "t10" ON "t3"."date" = "t10"."yd_23"
        WHERE CASE WHEN "t3"."mx_28" IS NOT NULL AND "t10"."my_29" IS NOT NULL AND "t3"."mx_28" > 1 AND "t10"."my_29" > 1 THEN CAST(CHR(31) || '2165:6' || CHR(30) || ('two lines meet where both have several rows on one date, and no pairing of them is right: name each line''s instrument (BY, or a subscript such as close[''AAA'']), or add SAMPLE BY 1d and say how a date''s rows are taken, such as last(close) (R6; the time model''s D1)') || CHR(31) AS BOOLEAN) ELSE TRUE END
      ) AS "t11"
    ) AS "t13"
    WHERE CASE WHEN "t13"."lv_16" > 1 THEN CAST(CHR(31) || '2737:15' || CHR(30) || ('a word that reads its line in order met a line with several rows on one date, which have no order: add BY or a subscript, or SAMPLE BY 1d with last(x) (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END
  ) AS "t14"
) AS "t15"
WHERE CASE WHEN "t15"."x" IS NULL THEN NULL ELSE "t15"."o_48" * CASE WHEN "t15"."zs_45" > 0 THEN CAST(0.0 AS NUMBER(1,1)) ELSE power(CAST(-1.0 AS NUMBER(2,1)), "t15"."ng_46") * exp(CASE WHEN "t15"."lg_47" IS NULL THEN CAST(0.0 AS NUMBER(1,1)) ELSE "t15"."lg_47" END) END END IS NOT NULL
ORDER BY "t15"."o_27" NULLS LAST