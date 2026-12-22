SELECT "t3"."date" AS "date", CASE WHEN "t3"."n_12" < 20 OR "t3"."n_12" < 2 THEN NULL ELSE "t3"."m_10" - CAST(2.0 AS NUMBER(2,1)) * "t3"."s_11" END AS "ts_value_lower", CASE WHEN "t3"."n_12" < 20 OR "t3"."n_12" < 2 THEN NULL ELSE "t3"."m_10" + CAST(2.0 AS NUMBER(2,1)) * "t3"."s_11" END AS "ts_value_upper", CASE WHEN "t3"."n_12" < 20 OR "t3"."n_12" < 2 THEN NULL ELSE 2 * CAST(2.0 AS NUMBER(2,1)) * "t3"."s_11" END AS "ts_value_width"
FROM (
  SELECT "t2"."key" AS "key", "t2"."date" AS "date", AVG(CAST(1.0 AS NUMBER(2,1)) * "t2"."value") OVER (PARTITION BY "t2"."key" ORDER BY "t2"."date" NULLS LAST ROWS BETWEEN 19 PRECEDING AND CURRENT ROW) AS "m_10", STDDEV_SAMP("t2"."value") OVER (PARTITION BY "t2"."key" ORDER BY "t2"."date" NULLS LAST ROWS BETWEEN 19 PRECEDING AND CURRENT ROW) AS "s_11", COUNT("t2"."value") OVER (PARTITION BY "t2"."key" ORDER BY "t2"."date" NULLS LAST ROWS BETWEEN 19 PRECEDING AND CURRENT ROW) AS "n_12"
  FROM (
    SELECT "t1"."lk_0" AS "key", "t1"."la_3" AS "date", "t1"."lv_4" AS "value"
    FROM (
      SELECT 'all' AS "lk_0", "t0"."DATE" AS "la_3", "t0"."CLOSE" AS "lv_4"
      FROM "MARKETS_PRICES" AS "t0"
      WHERE "t0"."SYMBOL" IS NOT NULL AND "t0"."SYMBOL" = 'AAPL' AND "t0"."DATE" IS NOT NULL AND "t0"."CLOSE" IS NOT NULL
    ) AS "t1"
    QUALIFY CASE WHEN COUNT(*) OVER (PARTITION BY "t1"."lk_0", "t1"."la_3") > 1 THEN CAST(CHR(31) || '2737:15' || CHR(30) || ('a word that reads its line in order met a line with several rows on one date, which have no order: add BY or a subscript, or SAMPLE BY 1d with last(x) (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END
  ) AS "t2"
) AS "t3"
QUALIFY ROW_NUMBER() OVER (PARTITION BY "t3"."key" ORDER BY "t3"."date" NULLS LAST) > 20 AND (CASE WHEN "t3"."n_12" < 20 OR "t3"."n_12" < 2 THEN NULL ELSE "t3"."m_10" - CAST(2.0 AS NUMBER(2,1)) * "t3"."s_11" END IS NOT NULL OR CASE WHEN "t3"."n_12" < 20 OR "t3"."n_12" < 2 THEN NULL ELSE "t3"."m_10" + CAST(2.0 AS NUMBER(2,1)) * "t3"."s_11" END IS NOT NULL OR CASE WHEN "t3"."n_12" < 20 OR "t3"."n_12" < 2 THEN NULL ELSE 2 * CAST(2.0 AS NUMBER(2,1)) * "t3"."s_11" END IS NOT NULL)
ORDER BY "t3"."date" NULLS LAST