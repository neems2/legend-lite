SELECT "t6"."date" AS "date", "t6"."value" - 1 AS "ts_value"
FROM (
  SELECT "t5"."key" AS "key", "t5"."date" AS "date", CASE WHEN "t5"."value" IS NULL OR "t5"."n_56" < 5 THEN NULL ELSE "t5"."pr_57" END AS "value"
  FROM (
    SELECT "t4"."key" AS "key", "t4"."date" AS "date", "t4"."value" AS "value", CASE WHEN "t4"."zs_59" > 0 THEN CAST(0.0 AS NUMBER(1,1)) ELSE power(CAST(-1.0 AS NUMBER(2,1)), "t4"."ng_60") * exp(CASE WHEN "t4"."lg_61" IS NULL THEN CAST(0.0 AS NUMBER(1,1)) ELSE "t4"."lg_61" END) END AS "pr_57", COUNT("t4"."value") OVER (PARTITION BY "t4"."key" ORDER BY "t4"."date" NULLS LAST ROWS BETWEEN 4 PRECEDING AND CURRENT ROW) AS "n_56"
    FROM (
      SELECT "t3"."__ts_line" AS "key", "t3"."__ts_at" AS "date", CASE WHEN CASE WHEN "t3"."__ts_ord" IS NOT NULL THEN 1 ELSE NULL END IS NOT NULL THEN 1 + "t3"."m_52" ELSE NULL END AS "value", COUNT(CASE WHEN CASE WHEN CASE WHEN "t3"."__ts_ord" IS NOT NULL THEN 1 ELSE NULL END IS NOT NULL THEN 1 + "t3"."m_52" ELSE NULL END = 0 THEN 1 ELSE NULL END) OVER (PARTITION BY "t3"."__ts_line" ORDER BY "t3"."__ts_at" NULLS LAST ROWS BETWEEN 4 PRECEDING AND CURRENT ROW) AS "zs_59", COUNT(CASE WHEN CASE WHEN CASE WHEN "t3"."__ts_ord" IS NOT NULL THEN 1 ELSE NULL END IS NOT NULL THEN 1 + "t3"."m_52" ELSE NULL END < 0 THEN 1 ELSE NULL END) OVER (PARTITION BY "t3"."__ts_line" ORDER BY "t3"."__ts_at" NULLS LAST ROWS BETWEEN 4 PRECEDING AND CURRENT ROW) AS "ng_60", SUM(CASE WHEN CASE WHEN CASE WHEN "t3"."__ts_ord" IS NOT NULL THEN 1 ELSE NULL END IS NOT NULL THEN 1 + "t3"."m_52" ELSE NULL END = 0 THEN NULL WHEN CAST(abs(CASE WHEN CASE WHEN "t3"."__ts_ord" IS NOT NULL THEN 1 ELSE NULL END IS NOT NULL THEN 1 + "t3"."m_52" ELSE NULL END) AS DOUBLE) <= 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE ln(abs(CASE WHEN CASE WHEN "t3"."__ts_ord" IS NOT NULL THEN 1 ELSE NULL END IS NOT NULL THEN 1 + "t3"."m_52" ELSE NULL END)) END) OVER (PARTITION BY "t3"."__ts_line" ORDER BY "t3"."__ts_at" NULLS LAST ROWS BETWEEN 4 PRECEDING AND CURRENT ROW) AS "lg_61"
      FROM (
        SELECT "t2"."__ts_line" AS "__ts_line", "t2"."__ts_ord" AS "__ts_ord", "t2"."__ts_at" AS "__ts_at", (CAST("t2"."__ts_base_0" AS DOUBLE) / CAST(nullif(LAG("t2"."__ts_base_0", 1) OVER (PARTITION BY "t2"."__ts_line" ORDER BY "t2"."__ts_at" NULLS LAST), 0) AS DOUBLE)) - 1 AS "m_52"
        FROM (
          SELECT 'all' AS "__ts_line", CAST(DATEDIFF(DAY, DATE '1970-01-01', "t0"."DATE") AS BIGINT) * 86400 AS "__ts_ord", "t0"."DATE" AS "__ts_at", "t0"."CLOSE" AS "__ts_base_0", COUNT(*) OVER (PARTITION BY 'all', "t0"."DATE") AS "cn_49"
          FROM "GALLERY_PRICES" AS "t0"
          WHERE "t0"."SYMBOL" IS NOT NULL AND "t0"."SYMBOL" = 'EURUSD' AND "t0"."DATE" IS NOT NULL AND "t0"."CLOSE" IS NOT NULL
        ) AS "t2"
        WHERE CASE WHEN "t2"."cn_49" > 1 THEN CAST(CHR(31) || '2737:15' || CHR(30) || ('a word that reads its line in order met a line with several rows on one date, which have no order: add BY or a subscript, or SAMPLE BY 1d with last(x) (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END
      ) AS "t3"
      WHERE CASE WHEN "t3"."__ts_ord" IS NOT NULL THEN 1 ELSE NULL END IS NOT NULL
    ) AS "t4"
  ) AS "t5"
  QUALIFY CASE WHEN CASE WHEN COUNT(*) OVER (PARTITION BY "t5"."key", "t5"."date") > 1 THEN CAST(CHR(31) || '2737:15' || CHR(30) || ('a word that reads its line in order met a line with several rows on one date, which have no order: add BY or a subscript, or SAMPLE BY 1d with last(x) (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END THEN ROW_NUMBER() OVER (PARTITION BY "t5"."key" ORDER BY "t5"."date" NULLS LAST) > 5 ELSE FALSE END
) AS "t6"
QUALIFY CASE WHEN COUNT(*) OVER (PARTITION BY "t6"."key", "t6"."date") > 1 THEN CAST(CHR(31) || '2737:15' || CHR(30) || ('a word that reads its line in order met a line with several rows on one date, which have no order: add BY or a subscript, or SAMPLE BY 1d with last(x) (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END AND "t6"."value" - 1 IS NOT NULL
ORDER BY "t6"."date" NULLS LAST