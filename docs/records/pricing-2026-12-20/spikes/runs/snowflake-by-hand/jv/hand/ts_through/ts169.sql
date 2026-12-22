WITH "__let0" AS (SELECT "t3"."key" AS "__ts_line", "t3"."date" AS "__ts_at", (CAST("t3"."close" AS DOUBLE) / CAST(nullif("t3"."o_7", 0) AS DOUBLE)) * CAST(100.0 AS NUMBER(4,1)) AS "__ts_rebase_1", "t3"."date" AS "__ts_p0", "t3"."__ts_ord" AS "__ts_ord"
  FROM (
    SELECT "t2"."key" AS "key", "t2"."date" AS "date", "t2"."close" AS "close", MAX(CASE WHEN ("t2"."date" IS NOT DISTINCT FROM CASE WHEN "t2"."bef_9" IS NULL THEN "t2"."fst_10" ELSE "t2"."bef_9" END) THEN "t2"."close" ELSE NULL END) OVER (PARTITION BY "t2"."key") AS "o_7", "t2"."__ts_ord" AS "__ts_ord"
    FROM (
      SELECT 'all' AS "key", "t0"."DATE" AS "date", "t0"."CLOSE" AS "close", MIN(CASE WHEN "t0"."CLOSE" IS NOT NULL THEN "t0"."DATE" ELSE NULL END) OVER (PARTITION BY 'all') AS "fst_10", MAX(CASE WHEN "t0"."CLOSE" IS NOT NULL AND "t0"."DATE" <= DATE '2022-03-15' THEN "t0"."DATE" ELSE NULL END) OVER (PARTITION BY 'all') AS "bef_9", COUNT(*) OVER (PARTITION BY 'all', "t0"."DATE") AS "lv_6", CAST(DATEDIFF(DAY, DATE '1970-01-01', "t0"."DATE") AS BIGINT) * 86400 AS "__ts_ord"
      FROM "GALLERY_PRICES" AS "t0"
      WHERE "t0"."SYMBOL" IS NOT NULL AND "t0"."SYMBOL" = 'SPX' AND "t0"."DATE" IS NOT NULL AND "t0"."CLOSE" IS NOT NULL
    ) AS "t2"
    WHERE CASE WHEN "t2"."lv_6" > 1 THEN CAST(CHR(31) || '2737:15' || CHR(30) || ('a word that reads its line in order met a line with several rows on one date, which have no order: add BY or a subscript, or SAMPLE BY 1d with last(x) (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END
  ) AS "t3"), "__let1" AS (SELECT 'all' AS "__ts_line", "t6"."DATE" AS "__ts_at", "t6"."CLOSE" AS "__ts_base_2"
  FROM "GALLERY_PRICES" AS "t6"
  WHERE "t6"."SYMBOL" IS NOT NULL AND "t6"."SYMBOL" = 'TLT' AND "t6"."DATE" IS NOT NULL AND "t6"."CLOSE" IS NOT NULL)
SELECT "t25"."date" AS "date", CASE WHEN "t25"."ws_46" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t25"."s_45" AS DOUBLE) / CAST("t25"."ws_46" AS DOUBLE)) END AS "ts_value"
FROM (
  SELECT "t13"."key" AS "key", "t23"."md_40" AS "date", SUM("t13"."weight" * "t13"."value") AS "s_45", SUM("t13"."weight") AS "ws_46", COUNT("t13"."value") AS "n_47", MAX("t13"."members") AS "nm_48"
  FROM (
    SELECT "t12"."key" AS "key", "t12"."weight" AS "weight", "t12"."members" AS "members", "t12"."value" AS "value", "t12"."date" AS "p"
    FROM (
      SELECT "t4"."__ts_line" AS "key", "t4"."__ts_at" AS "date", 0 AS "member", 0.6 AS "weight", 2 AS "members", "t4"."__ts_rebase_1" AS "value"
      FROM "__let0" AS "t4"
      UNION ALL
      SELECT "t11"."__ts_line" AS "key", "t11"."__ts_at" AS "date", "t11"."member" AS "member", "t11"."weight" AS "weight", "t11"."members" AS "members", (CAST("t11"."__ts_base_2" AS DOUBLE) / CAST(nullif("t11"."o_24", 0) AS DOUBLE)) * CAST(100.0 AS NUMBER(4,1)) AS "value"
      FROM (
        SELECT "t10"."__ts_line" AS "__ts_line", "t10"."__ts_at" AS "__ts_at", "t10"."__ts_base_2" AS "__ts_base_2", MAX(CASE WHEN ("t10"."__ts_at" IS NOT DISTINCT FROM CASE WHEN "t10"."bef_26" IS NULL THEN "t10"."fst_27" ELSE "t10"."bef_26" END) THEN "t10"."__ts_base_2" ELSE NULL END) OVER (PARTITION BY "t10"."__ts_line") AS "o_24", "t10"."member" AS "member", "t10"."weight" AS "weight", "t10"."members" AS "members"
        FROM (
          SELECT "t8"."__ts_line" AS "__ts_line", "t8"."__ts_at" AS "__ts_at", "t8"."__ts_base_2" AS "__ts_base_2", MIN(CASE WHEN "t8"."__ts_base_2" IS NOT NULL THEN "t8"."__ts_at" ELSE NULL END) OVER (PARTITION BY "t8"."__ts_line") AS "fst_27", MAX(CASE WHEN "t8"."__ts_base_2" IS NOT NULL AND "t8"."__ts_at" <= DATE '2022-03-15' THEN "t8"."__ts_at" ELSE NULL END) OVER (PARTITION BY "t8"."__ts_line") AS "bef_26", COUNT(*) OVER (PARTITION BY "t8"."__ts_line", "t8"."__ts_at") AS "lv_6", 1 AS "member", 0.4 AS "weight", 2 AS "members"
          FROM "__let1" AS "t8"
        ) AS "t10"
        WHERE CASE WHEN "t10"."lv_6" > 1 THEN CAST(CHR(31) || '2737:15' || CHR(30) || ('a word that reads its line in order met a line with several rows on one date, which have no order: add BY or a subscript, or SAMPLE BY 1d with last(x) (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END
      ) AS "t11"
    ) AS "t12"
  ) AS "t13"
  JOIN (
    SELECT "t22"."key" AS "gk_36", "t22"."p" AS "gp_35", "t22"."md_40" AS "md_40"
    FROM (
      SELECT "t21"."key" AS "key", "t21"."p" AS "p", COUNT("t21"."member") AS "c_37", MAX("t21"."mc_41") AS "dup_38", MAX("t21"."mm_42") AS "nm_39", MAX("t21"."mx_43") AS "md_40"
      FROM (
        SELECT "t20"."key" AS "key", "t20"."date" AS "p", "t20"."member" AS "member", COUNT("t20"."member") AS "mc_41", MAX("t20"."members") AS "mm_42", MAX("t20"."date") AS "mx_43"
        FROM (
          SELECT "t14"."__ts_line" AS "key", "t14"."__ts_at" AS "date", 0 AS "member", 0.6 AS "weight", 2 AS "members", "t14"."__ts_rebase_1" AS "value"
          FROM "__let0" AS "t14"
          UNION ALL
          SELECT "t19"."__ts_line" AS "key", "t19"."__ts_at" AS "date", "t19"."member" AS "member", "t19"."weight" AS "weight", "t19"."members" AS "members", (CAST("t19"."__ts_base_2" AS DOUBLE) / CAST(nullif("t19"."o_24", 0) AS DOUBLE)) * CAST(100.0 AS NUMBER(4,1)) AS "value"
          FROM (
            SELECT "t18"."__ts_line" AS "__ts_line", "t18"."__ts_at" AS "__ts_at", "t18"."__ts_base_2" AS "__ts_base_2", MAX(CASE WHEN ("t18"."__ts_at" IS NOT DISTINCT FROM CASE WHEN "t18"."bef_26" IS NULL THEN "t18"."fst_27" ELSE "t18"."bef_26" END) THEN "t18"."__ts_base_2" ELSE NULL END) OVER (PARTITION BY "t18"."__ts_line") AS "o_24", "t18"."member" AS "member", "t18"."weight" AS "weight", "t18"."members" AS "members"
            FROM (
              SELECT "t16"."__ts_line" AS "__ts_line", "t16"."__ts_at" AS "__ts_at", "t16"."__ts_base_2" AS "__ts_base_2", MIN(CASE WHEN "t16"."__ts_base_2" IS NOT NULL THEN "t16"."__ts_at" ELSE NULL END) OVER (PARTITION BY "t16"."__ts_line") AS "fst_27", MAX(CASE WHEN "t16"."__ts_base_2" IS NOT NULL AND "t16"."__ts_at" <= DATE '2022-03-15' THEN "t16"."__ts_at" ELSE NULL END) OVER (PARTITION BY "t16"."__ts_line") AS "bef_26", COUNT(*) OVER (PARTITION BY "t16"."__ts_line", "t16"."__ts_at") AS "lv_6", 1 AS "member", 0.4 AS "weight", 2 AS "members"
              FROM "__let1" AS "t16"
            ) AS "t18"
            WHERE CASE WHEN "t18"."lv_6" > 1 THEN CAST(CHR(31) || '2737:15' || CHR(30) || ('a word that reads its line in order met a line with several rows on one date, which have no order: add BY or a subscript, or SAMPLE BY 1d with last(x) (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END
          ) AS "t19"
        ) AS "t20"
        GROUP BY "t20"."key", "t20"."date", "t20"."member"
      ) AS "t21"
      GROUP BY "t21"."key", "t21"."p"
      HAVING CASE WHEN CASE WHEN MAX("t21"."mc_41") > 1 THEN CAST(CHR(31) || '4876:15' || CHR(30) || ('a basket or a weighted sum met a member line with several rows on one date, which no weight is its own: name each member''s instrument (BY, or a subscript such as close[''AAA'']), or add SAMPLE BY 1d and say how a date''s rows are taken, such as last(close) (D1)') || CHR(31) AS BOOLEAN) ELSE TRUE END THEN coalesce(COUNT("t21"."member") = MAX("t21"."mm_42"), FALSE) ELSE FALSE END
    ) AS "t22"
  ) AS "t23" ON "t13"."key" = "t23"."gk_36" AND "t13"."p" = "t23"."gp_35"
  WHERE "t13"."value" IS NOT NULL
  GROUP BY "t13"."key", "t23"."md_40"
  HAVING COUNT("t13"."value") = MAX("t13"."members")
) AS "t25"
WHERE CASE WHEN "t25"."ws_46" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t25"."s_45" AS DOUBLE) / CAST("t25"."ws_46" AS DOUBLE)) END IS NOT NULL
ORDER BY "t25"."date" NULLS LAST