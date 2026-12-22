SELECT "t4"."date" AS "date", CASE WHEN "t4"."rs_13" < 2 * 12 OR "t4"."n_17" < CASE WHEN 12 - 2 * 6 = 1 THEN 12 ELSE 13 END THEN NULL WHEN 12 - 2 * 6 = 1 THEN (CAST("t4"."sm_18" AS DOUBLE) / CAST(12 AS DOUBLE)) ELSE (CAST("t4"."sm_18" - 0.5 * ("t4"."lg_16" + "t4"."ld_15") AS DOUBLE) / CAST(12 AS DOUBLE)) END AS "ts_value"
FROM (
  SELECT "t3"."date" AS "date", "t3"."n_17" AS "n_17", "t3"."sm_18" AS "sm_18", "t3"."lg_16" AS "lg_16", "t3"."ld_15" AS "ld_15", COUNT("t3"."rn_14") OVER (PARTITION BY "t3"."key") AS "rs_13"
  FROM (
    SELECT "t2"."sk_0" AS "key", "t2"."ga_9" AS "date", COUNT("t2"."gv_6") OVER (PARTITION BY "t2"."sk_0" ORDER BY "t2"."ga_9" NULLS LAST ROWS BETWEEN 6 PRECEDING AND 6 FOLLOWING) AS "n_17", SUM("t2"."gv_6") OVER (PARTITION BY "t2"."sk_0" ORDER BY "t2"."ga_9" NULLS LAST ROWS BETWEEN 6 PRECEDING AND 6 FOLLOWING) AS "sm_18", LAG("t2"."gv_6", 6) OVER (PARTITION BY "t2"."sk_0" ORDER BY "t2"."ga_9" NULLS LAST) AS "lg_16", LEAD("t2"."gv_6", 6) OVER (PARTITION BY "t2"."sk_0" ORDER BY "t2"."ga_9" NULLS LAST) AS "ld_15", ROW_NUMBER() OVER (PARTITION BY "t2"."sk_0" ORDER BY "t2"."ga_9" NULLS LAST) AS "rn_14"
    FROM (
      SELECT "t1"."sk_0" AS "sk_0", "t1"."sp_1" AS "sp_1", MAX_BY("t1"."sv_4", "t1"."so_2") AS "gv_6", MAX("t1"."so_2") AS "go_8", MAX("t1"."sa_3") AS "ga_9"
      FROM (
        SELECT 'all' AS "sk_0", CAST(DATE_TRUNC('month', CAST("t0"."DATE" AS DATE)) AS DATE) AS "sp_1", CAST(DATEDIFF(DAY, DATE '1970-01-01', "t0"."DATE") AS BIGINT) * 86400 AS "so_2", CAST("t0"."DATE" AS DATE) AS "sa_3", "t0"."VALUE" AS "sv_4", COUNT(*) OVER (PARTITION BY 'all', CAST(DATEDIFF(DAY, DATE '1970-01-01', "t0"."DATE") AS BIGINT) * 86400) AS "st_10"
        FROM "GALLERY_MACRO" AS "t0"
        WHERE "t0"."SERIES" IS NOT NULL AND "t0"."SERIES" = 'RETAIL' AND "t0"."DATE" IS NOT NULL AND "t0"."VALUE" IS NOT NULL
      ) AS "t1"
      GROUP BY "t1"."sk_0", "t1"."sp_1"
      HAVING CASE WHEN CASE WHEN MAX_BY("t1"."st_10", "t1"."so_2") > 1 THEN CAST(CHR(31) || '2746:15' || CHR(30) || ('last(x) or first(x) under SAMPLE BY met a line with several rows at one moment -- a corrected print, or two observations of one date -- which have no order: add BY or a subscript, or keep each date''s last print before #TS (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END THEN TRUE ELSE FALSE END AND MAX_BY("t1"."sv_4", "t1"."so_2") IS NOT NULL
    ) AS "t2"
  ) AS "t3"
) AS "t4"
WHERE CASE WHEN "t4"."rs_13" < 2 * 12 OR "t4"."n_17" < CASE WHEN 12 - 2 * 6 = 1 THEN 12 ELSE 13 END THEN NULL WHEN 12 - 2 * 6 = 1 THEN (CAST("t4"."sm_18" AS DOUBLE) / CAST(12 AS DOUBLE)) ELSE (CAST("t4"."sm_18" - 0.5 * ("t4"."lg_16" + "t4"."ld_15") AS DOUBLE) / CAST(12 AS DOUBLE)) END IS NOT NULL
ORDER BY "t4"."date" NULLS LAST