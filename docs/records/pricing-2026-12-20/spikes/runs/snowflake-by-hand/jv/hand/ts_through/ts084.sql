WITH "__let0" AS (SELECT "t4"."date" AS "date", "t4"."l_14" AS "l_14", "t4"."ok_11" AS "ok_11", "t4"."blk_10" AS "blk_10", "t4"."pos_9" AS "pos_9", "t4"."u_8" AS "u_8", SUM("t4"."u_8") OVER (PARTITION BY "t4"."l_14", "t4"."blk_10" ORDER BY "t4"."d_15" NULLS LAST ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS "s_7"
  FROM (
    SELECT "t3"."date" AS "date", "t3"."l_14" AS "l_14", "t3"."d_15" AS "d_15", CASE WHEN "t3"."v_16" IS NULL OR "t3"."n_13" - 1 < 0 THEN 0 ELSE 1 END AS "ok_11", CAST(floor(CASE WHEN CAST(ceil(CASE WHEN ln(0.9) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CAST(-60.0 AS NUMBER(3,1)) * ln(CAST(2.0 AS NUMBER(2,1))) AS DOUBLE) / CAST(ln(0.9) AS DOUBLE)) END) AS BIGINT) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t3"."n_13" - 1 AS DOUBLE) / CAST(CAST(ceil(CASE WHEN ln(0.9) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CAST(-60.0 AS NUMBER(3,1)) * ln(CAST(2.0 AS NUMBER(2,1))) AS DOUBLE) / CAST(ln(0.9) AS DOUBLE)) END) AS BIGINT) AS DOUBLE)) END) AS BIGINT) AS "blk_10", CASE WHEN CAST(ceil(CASE WHEN ln(0.9) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CAST(-60.0 AS NUMBER(3,1)) * ln(CAST(2.0 AS NUMBER(2,1))) AS DOUBLE) / CAST(ln(0.9) AS DOUBLE)) END) AS BIGINT) = 0 THEN CAST(CHR(31) || ('LG#2') || CHR(31) AS BIGINT) ELSE MOD("t3"."n_13" - 1, CAST(ceil(CASE WHEN ln(0.9) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CAST(-60.0 AS NUMBER(3,1)) * ln(CAST(2.0 AS NUMBER(2,1))) AS DOUBLE) / CAST(ln(0.9) AS DOUBLE)) END) AS BIGINT)) END AS "pos_9", CASE WHEN CASE WHEN "t3"."v_16" IS NULL OR "t3"."n_13" - 1 < 0 THEN 0 ELSE 1 END = 0 THEN NULL ELSE CASE WHEN "t3"."n_13" - 1 = 0 THEN CASE WHEN CAST(1.0 AS NUMBER(2,1)) - 0.9 = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t3"."sv_17" AS DOUBLE) / CAST(CAST(1.0 AS NUMBER(2,1)) - 0.9 AS DOUBLE)) END ELSE "t3"."v_16" END * power(0.9, 0 - CASE WHEN CAST(ceil(CASE WHEN ln(0.9) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CAST(-60.0 AS NUMBER(3,1)) * ln(CAST(2.0 AS NUMBER(2,1))) AS DOUBLE) / CAST(ln(0.9) AS DOUBLE)) END) AS BIGINT) = 0 THEN CAST(CHR(31) || ('LG#2') || CHR(31) AS BIGINT) ELSE MOD("t3"."n_13" - 1, CAST(ceil(CASE WHEN ln(0.9) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CAST(-60.0 AS NUMBER(3,1)) * ln(CAST(2.0 AS NUMBER(2,1))) AS DOUBLE) / CAST(ln(0.9) AS DOUBLE)) END) AS BIGINT)) END) END AS "u_8"
    FROM (
      SELECT "t2"."date" AS "date", "t2"."l_14" AS "l_14", "t2"."d_15" AS "d_15", "t2"."v_16" AS "v_16", "t2"."sv_17" AS "sv_17", COUNT("t2"."v_16") OVER (PARTITION BY "t2"."l_14" ORDER BY "t2"."d_15" NULLS LAST ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS "n_13"
      FROM (
        SELECT "t1"."lk_0" AS "key", "t1"."la_3" AS "date", "t1"."lv_4" AS "value", "t1"."lk_0" AS "l_14", "t1"."la_3" AS "d_15", "t1"."lv_4" AS "v_16", "t1"."lv_4" AS "sv_17"
        FROM (
          SELECT 'all' AS "lk_0", "t0"."DATE" AS "la_3", "t0"."CLOSE" AS "lv_4"
          FROM "GALLERY_PRICES" AS "t0"
          WHERE "t0"."SYMBOL" IS NOT NULL AND "t0"."SYMBOL" = 'SPX' AND "t0"."DATE" IS NOT NULL AND "t0"."CLOSE" IS NOT NULL
        ) AS "t1"
        QUALIFY CASE WHEN COUNT(*) OVER (PARTITION BY "t1"."lk_0", "t1"."la_3") > 1 THEN CAST(CHR(31) || '2737:15' || CHR(30) || ('a word that reads its line in order met a line with several rows on one date, which have no order: add BY or a subscript, or SAMPLE BY 1d with last(x) (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END
      ) AS "t2"
    ) AS "t3"
  ) AS "t4")
SELECT "t9"."date" AS "date", "t9"."o_18" AS "ts_value"
FROM (
  SELECT "t5"."date" AS "date", CASE WHEN "t5"."ok_11" = 0 THEN NULL ELSE (CAST(1.0 AS NUMBER(2,1)) - 0.9) * power(0.9, "t5"."pos_9") * ("t5"."s_7" + power(0.9, CAST(ceil(CASE WHEN ln(0.9) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CAST(-60.0 AS NUMBER(3,1)) * ln(CAST(2.0 AS NUMBER(2,1))) AS DOUBLE) / CAST(ln(0.9) AS DOUBLE)) END) AS BIGINT)) * coalesce("t8"."tt_21", CAST(0.0 AS NUMBER(1,1)))) END AS "o_18"
  FROM "__let0" AS "t5"
  LEFT OUTER JOIN (
    SELECT "t6"."l_14" AS "tl_19", "t6"."blk_10" + 1 AS "nb_20", SUM("t6"."u_8") AS "tt_21"
    FROM "__let0" AS "t6"
    GROUP BY "t6"."l_14", "t6"."blk_10"
  ) AS "t8" ON "t5"."l_14" = "t8"."tl_19" AND "t5"."blk_10" = "t8"."nb_20"
) AS "t9"
WHERE "t9"."o_18" IS NOT NULL
ORDER BY "t9"."date" NULLS LAST