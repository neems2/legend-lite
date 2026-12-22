SELECT "t11"."date" AS "date", CASE WHEN "t11"."nl_32" < 20 THEN NULL ELSE "t11"."ll_31" END AS "ts_value_lower", CASE WHEN "t11"."nh_30" < 20 THEN NULL ELSE "t11"."hh_29" END AS "ts_value_upper", CASE WHEN "t11"."nh_30" < 20 THEN NULL ELSE "t11"."hh_29" END - CASE WHEN "t11"."nl_32" < 20 THEN NULL ELSE "t11"."ll_31" END AS "ts_value_width"
FROM (
  SELECT CASE WHEN "t4"."date" >= "t9"."yd_13" THEN "t4"."date" ELSE "t9"."yd_13" END AS "date", MAX("t4"."x") OVER (PARTITION BY "t4"."key" ORDER BY CASE WHEN "t4"."date" >= "t9"."yd_13" THEN "t4"."date" ELSE "t9"."yd_13" END NULLS LAST ROWS BETWEEN 19 PRECEDING AND CURRENT ROW) AS "hh_29", COUNT("t4"."x") OVER (PARTITION BY "t4"."key" ORDER BY CASE WHEN "t4"."date" >= "t9"."yd_13" THEN "t4"."date" ELSE "t9"."yd_13" END NULLS LAST ROWS BETWEEN 19 PRECEDING AND CURRENT ROW) AS "nh_30", MIN("t9"."y") OVER (PARTITION BY "t4"."key" ORDER BY CASE WHEN "t4"."date" >= "t9"."yd_13" THEN "t4"."date" ELSE "t9"."yd_13" END NULLS LAST ROWS BETWEEN 19 PRECEDING AND CURRENT ROW) AS "ll_31", COUNT("t9"."y") OVER (PARTITION BY "t4"."key" ORDER BY CASE WHEN "t4"."date" >= "t9"."yd_13" THEN "t4"."date" ELSE "t9"."yd_13" END NULLS LAST ROWS BETWEEN 19 PRECEDING AND CURRENT ROW) AS "nl_32"
  FROM (
    SELECT "t2"."key" AS "key", "t2"."date" AS "date", "t2"."x" AS "x", COUNT(*) OVER (PARTITION BY "t2"."ck_21", "t2"."cp_22") AS "mx_18"
    FROM (
      SELECT "t1"."lk_0" AS "key", "t1"."la_3" AS "date", "t1"."lv_4" AS "x", "t1"."lk_0" AS "ck_21", "t1"."la_3" AS "cp_22"
      FROM (
        SELECT 'all' AS "lk_0", "t0"."DATE" AS "la_3", "t0"."HIGH" AS "lv_4"
        FROM "GALLERY_PRICES" AS "t0"
        WHERE "t0"."SYMBOL" IS NOT NULL AND "t0"."SYMBOL" = 'SPX' AND "t0"."DATE" IS NOT NULL AND "t0"."HIGH" IS NOT NULL
      ) AS "t1"
      QUALIFY CASE WHEN COUNT(*) OVER (PARTITION BY "t1"."lk_0", "t1"."la_3") > 1 THEN CAST(CHR(31) || '2737:15' || CHR(30) || ('a word that reads its line in order met a line with several rows on one date, which have no order: add BY or a subscript, or SAMPLE BY 1d with last(x) (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END
    ) AS "t2"
  ) AS "t4"
  JOIN (
    SELECT "t7"."yd_13" AS "yd_13", "t7"."y" AS "y", COUNT(*) OVER (PARTITION BY "t7"."ck_24", "t7"."cp_25") AS "my_19"
    FROM (
      SELECT "t6"."lk_5" AS "yk_14", "t6"."la_8" AS "yd_13", "t6"."lv_9" AS "y", "t6"."lk_5" AS "ck_24", "t6"."la_8" AS "cp_25"
      FROM (
        SELECT 'all' AS "lk_5", "t5"."DATE" AS "la_8", "t5"."LOW" AS "lv_9"
        FROM "GALLERY_PRICES" AS "t5"
        WHERE "t5"."SYMBOL" IS NOT NULL AND "t5"."SYMBOL" = 'SPX' AND "t5"."DATE" IS NOT NULL AND "t5"."LOW" IS NOT NULL
      ) AS "t6"
      QUALIFY CASE WHEN COUNT(*) OVER (PARTITION BY "t6"."lk_5", "t6"."la_8") > 1 THEN CAST(CHR(31) || '2737:15' || CHR(30) || ('a word that reads its line in order met a line with several rows on one date, which have no order: add BY or a subscript, or SAMPLE BY 1d with last(x) (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END
    ) AS "t7"
  ) AS "t9" ON "t4"."date" = "t9"."yd_13"
  WHERE CASE WHEN "t4"."mx_18" IS NOT NULL AND "t9"."my_19" IS NOT NULL AND "t4"."mx_18" > 1 AND "t9"."my_19" > 1 THEN CAST(CHR(31) || '2165:6' || CHR(30) || ('two lines meet where both have several rows on one date, and no pairing of them is right: name each line''s instrument (BY, or a subscript such as close[''AAA'']), or add SAMPLE BY 1d and say how a date''s rows are taken, such as last(close) (R6; the time model''s D1)') || CHR(31) AS BOOLEAN) ELSE TRUE END
) AS "t11"
WHERE CASE WHEN "t11"."nl_32" < 20 THEN NULL ELSE "t11"."ll_31" END IS NOT NULL OR CASE WHEN "t11"."nh_30" < 20 THEN NULL ELSE "t11"."hh_29" END IS NOT NULL OR CASE WHEN "t11"."nh_30" < 20 THEN NULL ELSE "t11"."hh_29" END - CASE WHEN "t11"."nl_32" < 20 THEN NULL ELSE "t11"."ll_31" END IS NOT NULL
ORDER BY "t11"."date" NULLS LAST