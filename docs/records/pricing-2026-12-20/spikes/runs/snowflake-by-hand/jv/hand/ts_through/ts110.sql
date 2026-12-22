SELECT "t4"."date" AS "date", "t4"."value" AS "ts_value"
FROM (
  SELECT "t3"."key" AS "key", "t3"."date" AS "date", CASE WHEN "t3"."n_8" < 21 THEN NULL ELSE CASE WHEN CAST("t3"."ms_7" AS DOUBLE) < 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE sqrt("t3"."ms_7") END * sqrt(252) * 100 END AS "value"
  FROM (
    SELECT "t2"."key" AS "key", "t2"."date" AS "date", AVG(CAST(1.0 AS NUMBER(2,1)) * ("t2"."m_11" * "t2"."m_11")) OVER (PARTITION BY "t2"."key" ORDER BY "t2"."date" NULLS LAST ROWS BETWEEN 20 PRECEDING AND CURRENT ROW) AS "ms_7", COUNT("t2"."value") OVER (PARTITION BY "t2"."key" ORDER BY "t2"."date" NULLS LAST ROWS BETWEEN 20 PRECEDING AND CURRENT ROW) AS "n_8"
    FROM (
      SELECT "t1"."lk_0" AS "key", "t1"."la_3" AS "date", "t1"."lv_4" AS "value", CASE WHEN "t1"."lv_4" <= 0 OR LAG("t1"."lv_4", 1) OVER (PARTITION BY "t1"."lk_0" ORDER BY "t1"."la_3" NULLS LAST) <= 0 THEN NULL ELSE CASE WHEN CAST("t1"."lv_4" AS DOUBLE) <= 0 THEN CAST(CHR(31) || ('LG#2') || CHR(31) AS DOUBLE) ELSE ln("t1"."lv_4") END - CASE WHEN CAST(LAG("t1"."lv_4", 1) OVER (PARTITION BY "t1"."lk_0" ORDER BY "t1"."la_3" NULLS LAST) AS DOUBLE) <= 0 THEN CAST(CHR(31) || ('LG#2') || CHR(31) AS DOUBLE) ELSE ln(LAG("t1"."lv_4", 1) OVER (PARTITION BY "t1"."lk_0" ORDER BY "t1"."la_3" NULLS LAST)) END END AS "m_11"
      FROM (
        SELECT 'all' AS "lk_0", "t0"."DATE" AS "la_3", "t0"."CLOSE" AS "lv_4"
        FROM "GALLERY_PRICES" AS "t0"
        WHERE "t0"."SYMBOL" IS NOT NULL AND "t0"."SYMBOL" = 'SPX' AND "t0"."DATE" IS NOT NULL AND "t0"."CLOSE" IS NOT NULL
      ) AS "t1"
    ) AS "t2"
  ) AS "t3"
  QUALIFY CASE WHEN CASE WHEN COUNT(*) OVER (PARTITION BY "t3"."key", "t3"."date") > 1 THEN CAST(CHR(31) || '2737:15' || CHR(30) || ('a word that reads its line in order met a line with several rows on one date, which have no order: add BY or a subscript, or SAMPLE BY 1d with last(x) (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END THEN ROW_NUMBER() OVER (PARTITION BY "t3"."key" ORDER BY "t3"."date" NULLS LAST) > 20 ELSE FALSE END
) AS "t4"
QUALIFY CASE WHEN COUNT(*) OVER (PARTITION BY "t4"."key", "t4"."date") > 1 THEN CAST(CHR(31) || '2737:15' || CHR(30) || ('a word that reads its line in order met a line with several rows on one date, which have no order: add BY or a subscript, or SAMPLE BY 1d with last(x) (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END AND "t4"."value" IS NOT NULL
ORDER BY "t4"."date" NULLS LAST