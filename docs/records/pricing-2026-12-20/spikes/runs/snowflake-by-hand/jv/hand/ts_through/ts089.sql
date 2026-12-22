WITH "__let0" AS (SELECT "t1"."lk_0" AS "key", "t1"."la_3" AS "date", "t1"."lv_4" AS "value", "t1"."lk_0" AS "l_6", "t1"."la_3" AS "d_7", "t1"."lv_4" AS "v_8"
  FROM (
    SELECT 'all' AS "lk_0", "t0"."DATE" AS "la_3", "t0"."CLOSE" AS "lv_4"
    FROM "GALLERY_PRICES" AS "t0"
    WHERE "t0"."SYMBOL" IS NOT NULL AND "t0"."SYMBOL" = 'GLD' AND "t0"."DATE" IS NOT NULL AND "t0"."CLOSE" IS NOT NULL
  ) AS "t1"
  WHERE "t1"."lv_4" IS NOT NULL)
SELECT "t10"."date" AS "date", CASE WHEN "t10"."d_7" < CAST(CAST(DATEADD(YEAR, 1, "t10"."fd_10") AS TIMESTAMP_NTZ) AS DATE) THEN NULL ELSE "t10"."qv_13" END AS "ts_value"
FROM (
  SELECT *, MIN("t2"."d_7") OVER (PARTITION BY "t2"."l_6") AS "fd_10"
  FROM "__let0" AS "t2"
  LEFT OUTER JOIN (
    SELECT "t4"."l_6" AS "gl_12", "t4"."d_7" AS "gd_11", CAST(GET(TRANSFORM(ARRAY_CONSTRUCT(OBJECT_CONSTRUCT_KEEP_NULL('s', ARRAY_SORT(ARRAY_COMPACT(ARRAY_AGG("t7"."ov_15")), TRUE), 'q', CAST((CAST(CAST(90.0 AS NUMBER(3,1)) AS DOUBLE) / CAST(100 AS DOUBLE)) AS DOUBLE))), "__q0" OBJECT -> CASE WHEN ARRAY_SIZE(CAST(GET("__q0", 's') AS ARRAY)) = 0 THEN NULL ELSE CAST(GET(CAST(GET("__q0", 's') AS ARRAY), CAST(FLOOR((CAST(ARRAY_SIZE(CAST(GET("__q0", 's') AS ARRAY)) - 1 AS DOUBLE) * CAST(GET("__q0", 'q') AS DOUBLE))) AS INTEGER)) AS DOUBLE) + (CAST(GET(CAST(GET("__q0", 's') AS ARRAY), CAST(CEIL((CAST(ARRAY_SIZE(CAST(GET("__q0", 's') AS ARRAY)) - 1 AS DOUBLE) * CAST(GET("__q0", 'q') AS DOUBLE))) AS INTEGER)) AS DOUBLE) - CAST(GET(CAST(GET("__q0", 's') AS ARRAY), CAST(FLOOR((CAST(ARRAY_SIZE(CAST(GET("__q0", 's') AS ARRAY)) - 1 AS DOUBLE) * CAST(GET("__q0", 'q') AS DOUBLE))) AS INTEGER)) AS DOUBLE)) * ((CAST(ARRAY_SIZE(CAST(GET("__q0", 's') AS ARRAY)) - 1 AS DOUBLE) * CAST(GET("__q0", 'q') AS DOUBLE)) - FLOOR((CAST(ARRAY_SIZE(CAST(GET("__q0", 's') AS ARRAY)) - 1 AS DOUBLE) * CAST(GET("__q0", 'q') AS DOUBLE)))) END), 0) AS DOUBLE) AS "qv_13"
    FROM (
      SELECT "t3"."l_6" AS "l_6", "t3"."d_7" AS "d_7", CAST(CAST(DATEADD(YEAR, -1, "t3"."d_7") AS TIMESTAMP_NTZ) AS DATE) AS "lo_14"
      FROM "__let0" AS "t3"
    ) AS "t4"
    JOIN (
      SELECT "t5"."l_6" AS "ol_17", "t5"."d_7" AS "od_16", "t5"."v_8" AS "ov_15"
      FROM "__let0" AS "t5"
    ) AS "t7" ON "t4"."l_6" = "t7"."ol_17" AND "t7"."od_16" IS NOT NULL AND "t7"."od_16" > "t4"."lo_14" AND "t7"."od_16" IS NOT NULL AND "t4"."d_7" IS NOT NULL AND "t7"."od_16" <= "t4"."d_7"
    GROUP BY "t4"."l_6", "t4"."d_7"
  ) AS "t9" ON "t2"."l_6" = "t9"."gl_12" AND ("t2"."d_7" IS NOT DISTINCT FROM "t9"."gd_11")
) AS "t10"
QUALIFY "t10"."date" >= CAST(CAST(DATEADD(YEAR, 1, MIN("t10"."date") OVER (PARTITION BY "t10"."key")) AS TIMESTAMP_NTZ) AS DATE) AND CASE WHEN "t10"."d_7" < CAST(CAST(DATEADD(YEAR, 1, "t10"."fd_10") AS TIMESTAMP_NTZ) AS DATE) THEN NULL ELSE "t10"."qv_13" END IS NOT NULL
ORDER BY "t10"."date" NULLS LAST