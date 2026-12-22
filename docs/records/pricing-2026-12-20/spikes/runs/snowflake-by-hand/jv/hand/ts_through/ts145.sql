WITH "__let0" AS (SELECT "t19"."key" AS "key", "t19"."date" AS "date", "t19"."l_57" AS "l_57", "t19"."ok_54" AS "ok_54", "t19"."blk_53" AS "blk_53", "t19"."pos_52" AS "pos_52", "t19"."u_51" AS "u_51", SUM("t19"."u_51") OVER (PARTITION BY "t19"."l_57", "t19"."blk_53" ORDER BY "t19"."d_58" NULLS LAST ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS "s_50"
  FROM (
    SELECT "t18"."key" AS "key", "t18"."date" AS "date", "t18"."l_57" AS "l_57", "t18"."d_58" AS "d_58", CASE WHEN "t18"."v_59" IS NULL OR "t18"."n_56" - 15 < 0 THEN 0 ELSE 1 END AS "ok_54", CAST(floor(CASE WHEN CAST(ceil(CASE WHEN ln((CAST(13 AS DOUBLE) / CAST(14 AS DOUBLE))) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CAST(-60.0 AS NUMBER(3,1)) * ln(CAST(2.0 AS NUMBER(2,1))) AS DOUBLE) / CAST(ln((CAST(13 AS DOUBLE) / CAST(14 AS DOUBLE))) AS DOUBLE)) END) AS BIGINT) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t18"."n_56" - 15 AS DOUBLE) / CAST(CAST(ceil(CASE WHEN ln((CAST(13 AS DOUBLE) / CAST(14 AS DOUBLE))) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CAST(-60.0 AS NUMBER(3,1)) * ln(CAST(2.0 AS NUMBER(2,1))) AS DOUBLE) / CAST(ln((CAST(13 AS DOUBLE) / CAST(14 AS DOUBLE))) AS DOUBLE)) END) AS BIGINT) AS DOUBLE)) END) AS BIGINT) AS "blk_53", CASE WHEN CAST(ceil(CASE WHEN ln((CAST(13 AS DOUBLE) / CAST(14 AS DOUBLE))) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CAST(-60.0 AS NUMBER(3,1)) * ln(CAST(2.0 AS NUMBER(2,1))) AS DOUBLE) / CAST(ln((CAST(13 AS DOUBLE) / CAST(14 AS DOUBLE))) AS DOUBLE)) END) AS BIGINT) = 0 THEN CAST(CHR(31) || ('LG#2') || CHR(31) AS BIGINT) ELSE MOD("t18"."n_56" - 15, CAST(ceil(CASE WHEN ln((CAST(13 AS DOUBLE) / CAST(14 AS DOUBLE))) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CAST(-60.0 AS NUMBER(3,1)) * ln(CAST(2.0 AS NUMBER(2,1))) AS DOUBLE) / CAST(ln((CAST(13 AS DOUBLE) / CAST(14 AS DOUBLE))) AS DOUBLE)) END) AS BIGINT)) END AS "pos_52", CASE WHEN CASE WHEN "t18"."v_59" IS NULL OR "t18"."n_56" - 15 < 0 THEN 0 ELSE 1 END = 0 THEN NULL ELSE CASE WHEN "t18"."n_56" - 15 = 0 THEN CASE WHEN CAST(1.0 AS NUMBER(2,1)) - (CAST(13 AS DOUBLE) / CAST(14 AS DOUBLE)) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t18"."sv_60" AS DOUBLE) / CAST(CAST(1.0 AS NUMBER(2,1)) - (CAST(13 AS DOUBLE) / CAST(14 AS DOUBLE)) AS DOUBLE)) END ELSE "t18"."v_59" END * power((CAST(13 AS DOUBLE) / CAST(14 AS DOUBLE)), 0 - CASE WHEN CAST(ceil(CASE WHEN ln((CAST(13 AS DOUBLE) / CAST(14 AS DOUBLE))) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CAST(-60.0 AS NUMBER(3,1)) * ln(CAST(2.0 AS NUMBER(2,1))) AS DOUBLE) / CAST(ln((CAST(13 AS DOUBLE) / CAST(14 AS DOUBLE))) AS DOUBLE)) END) AS BIGINT) = 0 THEN CAST(CHR(31) || ('LG#2') || CHR(31) AS BIGINT) ELSE MOD("t18"."n_56" - 15, CAST(ceil(CASE WHEN ln((CAST(13 AS DOUBLE) / CAST(14 AS DOUBLE))) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CAST(-60.0 AS NUMBER(3,1)) * ln(CAST(2.0 AS NUMBER(2,1))) AS DOUBLE) / CAST(ln((CAST(13 AS DOUBLE) / CAST(14 AS DOUBLE))) AS DOUBLE)) END) AS BIGINT)) END) END AS "u_51"
    FROM (
      SELECT "t16"."key" AS "key", "t16"."date" AS "date", "t16"."key" AS "l_57", "t16"."date" AS "d_58", CASE WHEN "t16"."pc_46" IS NULL THEN "t16"."x" - "t16"."y" ELSE greatest_ignore_nulls(greatest_ignore_nulls("t16"."x" - "t16"."y", abs("t16"."x" - "t16"."pc_46")), abs("t16"."pc_46" - "t16"."y")) END AS "v_59", AVG(CAST(1.0 AS NUMBER(2,1)) * CASE WHEN "t16"."pc_46" IS NULL THEN "t16"."x" - "t16"."y" ELSE greatest_ignore_nulls(greatest_ignore_nulls("t16"."x" - "t16"."y", abs("t16"."x" - "t16"."pc_46")), abs("t16"."pc_46" - "t16"."y")) END) OVER (PARTITION BY "t16"."key" ORDER BY "t16"."date" NULLS LAST ROWS BETWEEN 13 PRECEDING AND CURRENT ROW) AS "sv_60", COUNT(CASE WHEN "t16"."pc_46" IS NULL THEN "t16"."x" - "t16"."y" ELSE greatest_ignore_nulls(greatest_ignore_nulls("t16"."x" - "t16"."y", abs("t16"."x" - "t16"."pc_46")), abs("t16"."pc_46" - "t16"."y")) END) OVER (PARTITION BY "t16"."key" ORDER BY "t16"."date" NULLS LAST ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS "n_56"
      FROM (
        SELECT "t10"."key" AS "key", CASE WHEN "t10"."date" >= "t14"."zd_17" THEN "t10"."date" ELSE "t14"."zd_17" END AS "date", "t10"."x" AS "x", "t10"."y" AS "y", LAG("t14"."z") OVER (PARTITION BY "t10"."key" ORDER BY CASE WHEN "t10"."date" >= "t14"."zd_17" THEN "t10"."date" ELSE "t14"."zd_17" END NULLS LAST) AS "pc_46"
        FROM (
          SELECT "t3"."key" AS "key", CASE WHEN "t3"."date" >= "t7"."yd_22" THEN "t3"."date" ELSE "t7"."yd_22" END AS "date", "t3"."x" AS "x", "t7"."y" AS "y", COUNT(*) OVER (PARTITION BY "t3"."key", CASE WHEN "t3"."date" >= "t7"."yd_22" THEN "t3"."date" ELSE "t7"."yd_22" END) AS "mx_36"
          FROM (
            SELECT 'all' AS "key", "t0"."DATE" AS "date", "t0"."HIGH" AS "x", COUNT(*) OVER (PARTITION BY 'all', "t0"."DATE") AS "mx_27"
            FROM "GALLERY_PRICES" AS "t0"
            WHERE "t0"."SYMBOL" IS NOT NULL AND "t0"."SYMBOL" = 'NVDA' AND "t0"."DATE" IS NOT NULL AND "t0"."HIGH" IS NOT NULL
          ) AS "t3"
          JOIN (
            SELECT "t4"."DATE" AS "yd_22", "t4"."LOW" AS "y", COUNT(*) OVER (PARTITION BY 'all', "t4"."DATE") AS "my_28"
            FROM "GALLERY_PRICES" AS "t4"
            WHERE "t4"."SYMBOL" IS NOT NULL AND "t4"."SYMBOL" = 'NVDA' AND "t4"."DATE" IS NOT NULL AND "t4"."LOW" IS NOT NULL
          ) AS "t7" ON "t3"."date" = "t7"."yd_22"
          WHERE CASE WHEN "t3"."mx_27" IS NOT NULL AND "t7"."my_28" IS NOT NULL AND "t3"."mx_27" > 1 AND "t7"."my_28" > 1 THEN CAST(CHR(31) || '2165:6' || CHR(30) || ('two lines meet where both have several rows on one date, and no pairing of them is right: name each line''s instrument (BY, or a subscript such as close[''AAA'']), or add SAMPLE BY 1d and say how a date''s rows are taken, such as last(close) (R6; the time model''s D1)') || CHR(31) AS BOOLEAN) ELSE TRUE END
        ) AS "t10"
        JOIN (
          SELECT "t11"."DATE" AS "zd_17", "t11"."CLOSE" AS "z", COUNT(*) OVER (PARTITION BY 'all', "t11"."DATE") AS "my_37"
          FROM "GALLERY_PRICES" AS "t11"
          WHERE "t11"."SYMBOL" IS NOT NULL AND "t11"."SYMBOL" = 'NVDA' AND "t11"."DATE" IS NOT NULL AND "t11"."CLOSE" IS NOT NULL
        ) AS "t14" ON "t10"."date" = "t14"."zd_17"
        WHERE CASE WHEN "t10"."mx_36" IS NOT NULL AND "t14"."my_37" IS NOT NULL AND "t10"."mx_36" > 1 AND "t14"."my_37" > 1 THEN CAST(CHR(31) || '2165:6' || CHR(30) || ('two lines meet where both have several rows on one date, and no pairing of them is right: name each line''s instrument (BY, or a subscript such as close[''AAA'']), or add SAMPLE BY 1d and say how a date''s rows are taken, such as last(close) (R6; the time model''s D1)') || CHR(31) AS BOOLEAN) ELSE TRUE END
      ) AS "t16"
    ) AS "t18"
  ) AS "t19")
SELECT "t25"."date" AS "date", "t25"."value" AS "ts_value"
FROM (
  SELECT "t24"."key" AS "key", "t24"."date" AS "date", "t24"."o_61" AS "value"
  FROM (
    SELECT "t20"."key" AS "key", "t20"."date" AS "date", CASE WHEN "t20"."ok_54" = 0 THEN NULL ELSE (CAST(1.0 AS NUMBER(2,1)) - (CAST(13 AS DOUBLE) / CAST(14 AS DOUBLE))) * power((CAST(13 AS DOUBLE) / CAST(14 AS DOUBLE)), "t20"."pos_52") * ("t20"."s_50" + power((CAST(13 AS DOUBLE) / CAST(14 AS DOUBLE)), CAST(ceil(CASE WHEN ln((CAST(13 AS DOUBLE) / CAST(14 AS DOUBLE))) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(CAST(-60.0 AS NUMBER(3,1)) * ln(CAST(2.0 AS NUMBER(2,1))) AS DOUBLE) / CAST(ln((CAST(13 AS DOUBLE) / CAST(14 AS DOUBLE))) AS DOUBLE)) END) AS BIGINT)) * coalesce("t23"."tt_64", CAST(0.0 AS NUMBER(1,1)))) END AS "o_61"
    FROM "__let0" AS "t20"
    LEFT OUTER JOIN (
      SELECT "t21"."l_57" AS "tl_62", "t21"."blk_53" + 1 AS "nb_63", SUM("t21"."u_51") AS "tt_64"
      FROM "__let0" AS "t21"
      GROUP BY "t21"."l_57", "t21"."blk_53"
    ) AS "t23" ON "t20"."l_57" = "t23"."tl_62" AND "t20"."blk_53" = "t23"."nb_63"
  ) AS "t24"
  QUALIFY CASE WHEN CASE WHEN COUNT(*) OVER (PARTITION BY "t24"."key", "t24"."date") > 1 THEN CAST(CHR(31) || '2737:15' || CHR(30) || ('a word that reads its line in order met a line with several rows on one date, which have no order: add BY or a subscript, or SAMPLE BY 1d with last(x) (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END THEN ROW_NUMBER() OVER (PARTITION BY "t24"."key" ORDER BY "t24"."date" NULLS LAST) > 14 ELSE FALSE END
) AS "t25"
QUALIFY CASE WHEN COUNT(*) OVER (PARTITION BY "t25"."key", "t25"."date") > 1 THEN CAST(CHR(31) || '2737:15' || CHR(30) || ('a word that reads its line in order met a line with several rows on one date, which have no order: add BY or a subscript, or SAMPLE BY 1d with last(x) (D8)') || CHR(31) AS BOOLEAN) ELSE TRUE END AND "t25"."value" IS NOT NULL
ORDER BY "t25"."date" NULLS LAST