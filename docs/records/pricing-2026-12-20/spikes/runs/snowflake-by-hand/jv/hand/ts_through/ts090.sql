WITH "__let0" AS (SELECT "t1"."lk_0" AS "key", "t1"."la_3" AS "date", "t1"."lv_4" AS "value", "t1"."lk_0" AS "l_6", "t1"."la_3" AS "d_7", "t1"."lv_4" AS "v_8"
  FROM (
    SELECT 'all' AS "lk_0", "t0"."DATE" AS "la_3", "t0"."CLOSE" AS "lv_4"
    FROM "GALLERY_PRICES" AS "t0"
    WHERE "t0"."SYMBOL" IS NOT NULL AND "t0"."SYMBOL" = 'GLD' AND "t0"."DATE" IS NOT NULL AND "t0"."CLOSE" IS NOT NULL
  ) AS "t1")
SELECT "t10"."date" AS "date", CASE WHEN "t10"."v_8" IS NULL OR "t10"."c_15" = 0 OR "t10"."d_7" < CAST(CAST(DATEADD(YEAR, 1, "t10"."fd_10") AS TIMESTAMP_NTZ) AS DATE) THEN NULL ELSE CASE WHEN 2 * "t10"."c_15" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t10"."lt_13" + "t10"."le_14" AS DOUBLE) / CAST(2 * "t10"."c_15" AS DOUBLE)) END * 100 END AS "ts_value"
FROM (
  SELECT *, MIN("t2"."d_7") OVER (PARTITION BY "t2"."l_6") AS "fd_10"
  FROM "__let0" AS "t2"
  LEFT OUTER JOIN (
    SELECT "t4"."l_6" AS "gl_12", "t4"."d_7" AS "gd_11", COUNT(CASE WHEN "t7"."ov_17" < "t4"."v_8" THEN 1 ELSE NULL END) AS "lt_13", COUNT(CASE WHEN "t7"."ov_17" <= "t4"."v_8" THEN 1 ELSE NULL END) AS "le_14", COUNT("t7"."ov_17") AS "c_15"
    FROM (
      SELECT "t3"."l_6" AS "l_6", "t3"."d_7" AS "d_7", "t3"."v_8" AS "v_8", CAST(CAST(DATEADD(YEAR, -1, "t3"."d_7") AS TIMESTAMP_NTZ) AS DATE) AS "lo_16"
      FROM "__let0" AS "t3"
    ) AS "t4"
    JOIN (
      SELECT "t5"."l_6" AS "ol_19", "t5"."d_7" AS "od_18", "t5"."v_8" AS "ov_17"
      FROM "__let0" AS "t5"
    ) AS "t7" ON "t4"."l_6" = "t7"."ol_19" AND "t7"."od_18" IS NOT NULL AND "t7"."od_18" > "t4"."lo_16" AND "t7"."od_18" IS NOT NULL AND "t4"."d_7" IS NOT NULL AND "t7"."od_18" <= "t4"."d_7"
    GROUP BY "t4"."l_6", "t4"."d_7"
  ) AS "t9" ON "t2"."l_6" = "t9"."gl_12" AND ("t2"."d_7" IS NOT DISTINCT FROM "t9"."gd_11")
) AS "t10"
QUALIFY "t10"."date" >= CAST(CAST(DATEADD(YEAR, 1, MIN("t10"."date") OVER (PARTITION BY "t10"."key")) AS TIMESTAMP_NTZ) AS DATE) AND CASE WHEN "t10"."v_8" IS NULL OR "t10"."c_15" = 0 OR "t10"."d_7" < CAST(CAST(DATEADD(YEAR, 1, "t10"."fd_10") AS TIMESTAMP_NTZ) AS DATE) THEN NULL ELSE CASE WHEN 2 * "t10"."c_15" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t10"."lt_13" + "t10"."le_14" AS DOUBLE) / CAST(2 * "t10"."c_15" AS DOUBLE)) END * 100 END IS NOT NULL
ORDER BY "t10"."date" NULLS LAST