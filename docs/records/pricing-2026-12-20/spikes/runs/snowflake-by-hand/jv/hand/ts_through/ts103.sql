WITH "__let0" AS (SELECT "t12"."key" AS "__ts_line", "t12"."o_16" AS "__ts_at", CASE WHEN "t12"."x" IS NULL THEN NULL ELSE "t12"."o_37" * CASE WHEN "t12"."zs_34" > 0 THEN CAST(0.0 AS NUMBER(1,1)) ELSE power(CAST(-1.0 AS NUMBER(2,1)), "t12"."ng_35") * exp(CASE WHEN "t12"."lg_36" IS NULL THEN CAST(0.0 AS NUMBER(1,1)) ELSE "t12"."lg_36" END) END END AS "__ts_excess_returns_2", "t12"."o_16" AS "__ts_p0", "t12"."__ts_ord" AS "__ts_ord"
  FROM (
    SELECT "t11"."key" AS "key", "t11"."x" AS "x", "t11"."o_16" AS "o_16", COUNT(CASE WHEN 1 + "t11"."rx_30" - "t11"."m_32" = 0 THEN 1 ELSE NULL END) OVER (PARTITION BY "t11"."key" ORDER BY "t11"."o_16" NULLS LAST ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS "zs_34", COUNT(CASE WHEN 1 + "t11"."rx_30" - "t11"."m_32" < 0 THEN 1 ELSE NULL END) OVER (PARTITION BY "t11"."key" ORDER BY "t11"."o_16" NULLS LAST ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS "ng_35", SUM(CASE WHEN 1 + "t11"."rx_30" - "t11"."m_32" = 0 THEN NULL WHEN CAST(abs(1 + "t11"."rx_30" - "t11"."m_32") AS DOUBLE) <= 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE ln(abs(1 + "t11"."rx_30" - "t11"."m_32")) END) OVER (PARTITION BY "t11"."key" ORDER BY "t11"."o_16" NULLS LAST ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS "lg_36", "t11"."o_37" AS "o_37", "t11"."__ts_ord" AS "__ts_ord"
    FROM (
      SELECT "t10"."key" AS "key", "t10"."x" AS "x", "t10"."o_16" AS "o_16", (CAST("t10"."x" AS DOUBLE) / CAST(nullif("t10"."lv_6", 0) AS DOUBLE)) - 1 AS "rx_30", (CAST("t10"."y" AS DOUBLE) / CAST(nullif("t10"."lv_8", 0) AS DOUBLE)) - 1 AS "m_32", MAX(CASE WHEN ("t10"."o_16" IS NOT DISTINCT FROM "t10"."at_38") THEN "t10"."x" ELSE NULL END) OVER (PARTITION BY "t10"."key") AS "o_37", "t10"."__ts_ord" AS "__ts_ord"
      FROM (
        SELECT "t8"."key" AS "key", "t8"."x" AS "x", "t8"."y" AS "y", "t8"."o_16" AS "o_16", LAG("t8"."x", 1) OVER (PARTITION BY "t8"."key" ORDER BY "t8"."o_16" NULLS LAST) AS "lv_6", LAG("t8"."y", 1) OVER (PARTITION BY "t8"."key" ORDER BY "t8"."o_16" NULLS LAST) AS "lv_8", MIN(CASE WHEN "t8"."x" IS NOT NULL THEN "t8"."o_16" ELSE NULL END) OVER (PARTITION BY "t8"."key") AS "at_38", COUNT(*) OVER (PARTITION BY "t8"."key", "t8"."o_16") AS "lv_16", CAST(DATEDIFF(DAY, DATE '1970-01-01', "t8"."o_16") AS BIGINT) * 86400 AS "__ts_ord"
        FROM (
          SELECT "t3"."key" AS "key", "t3"."x" AS "x", "t7"."y" AS "y", CASE WHEN "t3"."date" >= "t7"."yd_12" THEN "t3"."date" ELSE "t7"."yd_12" END AS "o_16"
          FROM (
            SELECT 'all' AS "key", "t0"."DATE" AS "date", "t0"."CLOSE" AS "x", COUNT(*) OVER (PARTITION BY 'all', "t0"."DATE") AS "mx_17"
            FROM "GALLERY_PRICES" AS "t0"
            WHERE "t0"."SYMBOL" IS NOT NULL AND "t0"."SYMBOL" = 'GLD' AND "t0"."DATE" IS NOT NULL AND "t0"."CLOSE" IS NOT NULL
          ) AS "t3"
          JOIN (
            SELECT "t4"."DATE" AS "yd_12", "t4"."INDEX" AS "y", COUNT(*) OVER (PARTITION BY 'all', "t4"."DATE") AS "my_18"
            FROM "GALLERY_CASH" AS "t4"
            WHERE "t4"."CURRENCY" IS NOT NULL AND "t4"."CURRENCY" = 'USD' AND "t4"."DATE" IS NOT NULL AND "t4"."INDEX" IS NOT NULL
          ) AS "t7" ON "t3"."date" = "t7"."yd_12"
          WHERE CASE WHEN "t3"."mx_17" IS NOT NULL AND "t7"."my_18" IS NOT NULL AND "t3"."mx_17" > 1 AND "t7"."my_18" > 1 THEN CAST(CHR(31) || '2165:6' || CHR(30) || ('two lines meet where both have several rows on one date, and no pairing of them is right: name each line''s instrument (BY, or a subscript such as close[''AAA'']), or add SAMPLE BY 1d and say how a date''s rows are taken, such as last(close) (R6; the time model''s D1)') || CHR(31) AS BOOLEAN) ELSE TRUE END
        ) AS "t8"
      ) AS "t10"
      WHERE CASE WHEN "t10"."lv_16" > 1 THEN CAST(CHR(31) || '2737:15' || CHR(30) || ('a word that reads its line in order met a line with several rows on one date, which have no order: add BY or a subscript, or SAMPLE BY 1d with last(x) (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END
    ) AS "t11"
  ) AS "t12")
SELECT "t30"."o_74" AS "date", (CAST("t30"."x" AS DOUBLE) / CAST(nullif("t30"."y", 0) AS DOUBLE)) * 100 AS "ts_value"
FROM (
  SELECT "t18"."x" AS "x", "t29"."y" AS "y", CASE WHEN "t18"."date" >= "t29"."yd_70" THEN "t18"."date" ELSE "t29"."yd_70" END AS "o_74"
  FROM (
    SELECT "t16"."date" AS "date", power(CASE WHEN "t16"."line_e0_47" = 0 THEN CAST(CHR(31) || ('LG#2') || CHR(31) AS DOUBLE) ELSE (CAST("t16"."value" AS DOUBLE) / CAST("t16"."line_e0_47" AS DOUBLE)) END, CASE WHEN "t16"."line_dn_48" - "t16"."line_d0_46" = 0 THEN CAST(CHR(31) || ('LG#2') || CHR(31) AS DOUBLE) ELSE (CAST(365.25 AS DOUBLE) / CAST("t16"."line_dn_48" - "t16"."line_d0_46" AS DOUBLE)) END) - 1 AS "x", COUNT(*) OVER (PARTITION BY "t16"."key", "t16"."date") AS "mx_75"
    FROM (
      SELECT "t14"."__ts_line" AS "key", "t14"."__ts_at" AS "date", "t14"."__ts_excess_returns_2" AS "value", DATEDIFF(DAY, DATE '1970-01-01', "t14"."__ts_at") AS "line_dn_48", LAG("t14"."__ts_excess_returns_2", 251) OVER (PARTITION BY "t14"."__ts_line" ORDER BY "t14"."__ts_at" NULLS LAST) AS "line_e0_47", LAG(DATEDIFF(DAY, DATE '1970-01-01', "t14"."__ts_at"), 251) OVER (PARTITION BY "t14"."__ts_line" ORDER BY "t14"."__ts_at" NULLS LAST) AS "line_d0_46"
      FROM "__let0" AS "t14"
      QUALIFY "t14"."__ts_excess_returns_2" IS NOT NULL AND LAG("t14"."__ts_excess_returns_2", 251) OVER (PARTITION BY "t14"."__ts_line" ORDER BY "t14"."__ts_at" NULLS LAST) IS NOT NULL AND DATEDIFF(DAY, DATE '1970-01-01', "t14"."__ts_at") > LAG(DATEDIFF(DAY, DATE '1970-01-01', "t14"."__ts_at"), 251) OVER (PARTITION BY "t14"."__ts_line" ORDER BY "t14"."__ts_at" NULLS LAST)
    ) AS "t16"
  ) AS "t18"
  JOIN (
    SELECT "t26"."date" AS "yd_70", CASE WHEN ROW_NUMBER() OVER (PARTITION BY "t26"."key" ORDER BY "t26"."date" NULLS LAST) = 1 THEN NULL ELSE "t26"."value" END AS "y", COUNT(*) OVER (PARTITION BY "t26"."key", "t26"."date") AS "my_76"
    FROM (
      SELECT "t25"."key" AS "key", "t25"."date" AS "date", "t25"."value" AS "value"
      FROM (
        SELECT "t24"."key" AS "key", "t24"."date" AS "date", "t24"."sd_62" * sqrt("t24"."py") * 100 AS "value"
        FROM (
          SELECT "t22"."__ts_line" AS "key", "t22"."__ts_at" AS "date", CASE WHEN "t22"."g_54" IS NULL THEN NULL WHEN "t22"."g_54" >= CAST(1.0 AS NUMBER(2,1)) AND "t22"."g_54" < 2.1 THEN 252 WHEN "t22"."g_54" >= CAST(6.0 AS NUMBER(2,1)) AND "t22"."g_54" < CAST(8.0 AS NUMBER(2,1)) THEN 52 WHEN "t22"."g_54" >= CAST(14.0 AS NUMBER(3,1)) AND "t22"."g_54" < CAST(17.0 AS NUMBER(3,1)) THEN 26 WHEN "t22"."g_54" >= CAST(25.0 AS NUMBER(3,1)) AND "t22"."g_54" < CAST(35.0 AS NUMBER(3,1)) THEN 12 WHEN "t22"."g_54" >= CAST(85.0 AS NUMBER(3,1)) AND "t22"."g_54" < CAST(97.0 AS NUMBER(3,1)) THEN 4 WHEN "t22"."g_54" >= CAST(360.0 AS NUMBER(4,1)) AND "t22"."g_54" < CAST(386.0 AS NUMBER(4,1)) THEN 1 ELSE NULL END AS "py", CASE WHEN "t22"."lv_10" < CAST(252 AS BIGINT) THEN NULL ELSE "t22"."lv_11" END AS "sd_62"
          FROM (
            SELECT "t21"."__ts_line" AS "__ts_line", "t21"."__ts_at" AS "__ts_at", CASE WHEN "t21"."n_57" < 2 THEN NULL WHEN "t21"."n_57" - 1 = 0 THEN CAST(CHR(31) || ('LG#2') || CHR(31) AS DOUBLE) ELSE (CAST((CAST("t21"."hi_55" - "t21"."lo_56" AS DOUBLE) / CAST(86400 AS DOUBLE)) AS DOUBLE) / CAST("t21"."n_57" - 1 AS DOUBLE)) END AS "g_54", COUNT((CAST("t21"."__ts_excess_returns_2" AS DOUBLE) / CAST(nullif("t21"."lv_8", 0) AS DOUBLE)) - 1) OVER (PARTITION BY "t21"."__ts_line" ORDER BY "t21"."__ts_at" NULLS LAST ROWS BETWEEN 251 PRECEDING AND CURRENT ROW) AS "lv_10", STDDEV_SAMP((CAST("t21"."__ts_excess_returns_2" AS DOUBLE) / CAST(nullif("t21"."lv_8", 0) AS DOUBLE)) - 1) OVER (PARTITION BY "t21"."__ts_line" ORDER BY "t21"."__ts_at" NULLS LAST ROWS BETWEEN 251 PRECEDING AND CURRENT ROW) AS "lv_11"
            FROM (
              SELECT "t19"."__ts_line" AS "__ts_line", "t19"."__ts_at" AS "__ts_at", "t19"."__ts_excess_returns_2" AS "__ts_excess_returns_2", MAX(CAST(DATEDIFF(DAY, DATE '1970-01-01', "t19"."__ts_at") AS BIGINT) * 86400) OVER (PARTITION BY "t19"."__ts_line") AS "hi_55", MIN(CAST(DATEDIFF(DAY, DATE '1970-01-01', "t19"."__ts_at") AS BIGINT) * 86400) OVER (PARTITION BY "t19"."__ts_line") AS "lo_56", COUNT(CAST(DATEDIFF(DAY, DATE '1970-01-01', "t19"."__ts_at") AS BIGINT) * 86400) OVER (PARTITION BY "t19"."__ts_line") AS "n_57", LAG("t19"."__ts_excess_returns_2", 1) OVER (PARTITION BY "t19"."__ts_line" ORDER BY "t19"."__ts_at" NULLS LAST) AS "lv_8"
              FROM "__let0" AS "t19"
            ) AS "t21"
          ) AS "t22"
        ) AS "t24"
        QUALIFY CASE WHEN CASE WHEN COUNT(*) OVER (PARTITION BY "t24"."key", "t24"."date") > 1 THEN CAST(CHR(31) || '2737:15' || CHR(30) || ('a word that reads its line in order met a line with several rows on one date, which have no order: add BY or a subscript, or SAMPLE BY 1d with last(x) (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END THEN ROW_NUMBER() OVER (PARTITION BY "t24"."key" ORDER BY "t24"."date" NULLS LAST) > 252 ELSE FALSE END
      ) AS "t25"
      QUALIFY CASE WHEN COUNT(*) OVER (PARTITION BY "t25"."key", "t25"."date") > 1 THEN CAST(CHR(31) || '2737:15' || CHR(30) || ('a word that reads its line in order met a line with several rows on one date, which have no order: add BY or a subscript, or SAMPLE BY 1d with last(x) (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END
    ) AS "t26"
  ) AS "t29" ON "t18"."date" = "t29"."yd_70"
  WHERE CASE WHEN "t18"."mx_75" IS NOT NULL AND "t29"."my_76" IS NOT NULL AND "t18"."mx_75" > 1 AND "t29"."my_76" > 1 THEN CAST(CHR(31) || '2165:6' || CHR(30) || ('two lines meet where both have several rows on one date, and no pairing of them is right: name each line''s instrument (BY, or a subscript such as close[''AAA'']), or add SAMPLE BY 1d and say how a date''s rows are taken, such as last(close) (R6; the time model''s D1)') || CHR(31) AS BOOLEAN) ELSE TRUE END
) AS "t30"
WHERE (CAST("t30"."x" AS DOUBLE) / CAST(nullif("t30"."y", 0) AS DOUBLE)) * 100 IS NOT NULL
ORDER BY "t30"."o_74" NULLS LAST