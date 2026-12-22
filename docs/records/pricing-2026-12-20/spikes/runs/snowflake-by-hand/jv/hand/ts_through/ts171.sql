SELECT "t22"."d_38" AS "date", CASE WHEN "t22"."gp_21" > 0 THEN NULL ELSE CAST(100.0 AS NUMBER(4,1)) * ("t22"."pr_22" * (1 + "t22"."wi_24")) END AS "ts_value"
FROM (
  SELECT "t21"."d_38" AS "d_38", "t21"."wi_24" AS "wi_24", CASE WHEN "t21"."zs_45" > 0 THEN CAST(0.0 AS NUMBER(1,1)) ELSE power(CAST(-1.0 AS NUMBER(2,1)), "t21"."ng_46") * exp(CASE WHEN "t21"."lg_47" IS NULL THEN CAST(0.0 AS NUMBER(1,1)) ELSE "t21"."lg_47" END) END AS "pr_22", COUNT(CASE WHEN "t21"."n_28" < "t21"."nm_29" THEN 1 ELSE NULL END) OVER (PARTITION BY "t21"."l_37" ORDER BY "t21"."d_38" NULLS LAST ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS "gp_21"
  FROM (
    SELECT "t20"."l_37" AS "l_37", "t20"."d_38" AS "d_38", "t20"."wi_24" AS "wi_24", "t20"."n_28" AS "n_28", "t20"."nm_29" AS "nm_29", COUNT(CASE WHEN CASE WHEN "t20"."af_26" = 1 AND "t20"."nb_27" > 0 THEN 1 + "t20"."wo_25" ELSE NULL END = 0 THEN 1 ELSE NULL END) OVER (PARTITION BY "t20"."l_37" ORDER BY "t20"."d_38" NULLS LAST ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS "zs_45", COUNT(CASE WHEN CASE WHEN "t20"."af_26" = 1 AND "t20"."nb_27" > 0 THEN 1 + "t20"."wo_25" ELSE NULL END < 0 THEN 1 ELSE NULL END) OVER (PARTITION BY "t20"."l_37" ORDER BY "t20"."d_38" NULLS LAST ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS "ng_46", SUM(CASE WHEN CASE WHEN "t20"."af_26" = 1 AND "t20"."nb_27" > 0 THEN 1 + "t20"."wo_25" ELSE NULL END = 0 THEN NULL WHEN CAST(abs(CASE WHEN "t20"."af_26" = 1 AND "t20"."nb_27" > 0 THEN 1 + "t20"."wo_25" ELSE NULL END) AS DOUBLE) <= 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE ln(abs(CASE WHEN "t20"."af_26" = 1 AND "t20"."nb_27" > 0 THEN 1 + "t20"."wo_25" ELSE NULL END)) END) OVER (PARTITION BY "t20"."l_37" ORDER BY "t20"."d_38" NULLS LAST ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS "lg_47"
    FROM (
      SELECT "t19"."l_37" AS "l_37", "t19"."d_38" AS "d_38", SUM("t19"."wt_42" * (CASE WHEN "t19"."bs_31" = 0 THEN CAST(CHR(31) || ('LG#2') || CHR(31) AS DOUBLE) ELSE (CAST("t19"."px_41" AS DOUBLE) / CAST("t19"."bs_31" AS DOUBLE)) END - 1)) AS "wi_24", SUM("t19"."wt_42" * (CASE WHEN "t19"."bf_30" = 0 THEN CAST(CHR(31) || ('LG#2') || CHR(31) AS DOUBLE) ELSE (CAST("t19"."px_41" AS DOUBLE) / CAST("t19"."bf_30" AS DOUBLE)) END - 1)) AS "wo_25", MAX(CASE WHEN ("t19"."d_38" IS NOT DISTINCT FROM "t19"."fd_32") THEN 1 ELSE 0 END) AS "af_26", COUNT("t19"."bf_30") AS "nb_27", COUNT("t19"."px_41") AS "n_28", MAX("t19"."mc_43") AS "nm_29"
      FROM (
        SELECT "t18"."l_37" AS "l_37", "t18"."d_38" AS "d_38", "t18"."px_41" AS "px_41", "t18"."wt_42" AS "wt_42", "t18"."mc_43" AS "mc_43", "t18"."fd_32" AS "fd_32", "t18"."bs_31" AS "bs_31", LAG("t18"."bs_31") OVER (PARTITION BY "t18"."l_37", "t18"."m_40" ORDER BY "t18"."d_38" NULLS LAST) AS "bf_30"
        FROM (
          SELECT "t17"."l_37" AS "l_37", "t17"."d_38" AS "d_38", "t17"."m_40" AS "m_40", "t17"."px_41" AS "px_41", "t17"."wt_42" AS "wt_42", "t17"."mc_43" AS "mc_43", "t17"."fd_32" AS "fd_32", MAX(CASE WHEN ("t17"."d_38" IS NOT DISTINCT FROM "t17"."fd_32") THEN "t17"."px_41" ELSE NULL END) OVER (PARTITION BY "t17"."l_37", "t17"."m_40", "t17"."k_33") AS "bs_31"
          FROM (
            SELECT "t16"."l_37" AS "l_37", "t16"."d_38" AS "d_38", "t16"."m_40" AS "m_40", "t16"."px_41" AS "px_41", "t16"."wt_42" AS "wt_42", "t16"."mc_43" AS "mc_43", "t16"."k_33" AS "k_33", MIN("t16"."d_38") OVER (PARTITION BY "t16"."l_37", "t16"."k_33") AS "fd_32"
            FROM (
              SELECT "t15"."l_37" AS "l_37", "t15"."d_38" AS "d_38", "t15"."m_40" AS "m_40", "t15"."px_41" AS "px_41", "t15"."wt_42" AS "wt_42", "t15"."mc_43" AS "mc_43", (DATE_PART(YEAR, "t15"."d_38") - DATE_PART(YEAR, "t15"."d0_35")) * 12 + (DATE_PART(MONTH, "t15"."d_38") - DATE_PART(MONTH, "t15"."d0_35")) - CASE WHEN "t15"."d_38" < CAST(CAST(DATEADD(MONTH, (DATE_PART(YEAR, "t15"."d_38") - DATE_PART(YEAR, "t15"."d0_35")) * 12 + (DATE_PART(MONTH, "t15"."d_38") - DATE_PART(MONTH, "t15"."d0_35")), "t15"."d0_35") AS TIMESTAMP_NTZ) AS DATE) THEN 1 ELSE 0 END AS "k_33"
              FROM (
                SELECT "t5"."key" AS "l_37", "t13"."md_16" AS "d_38", "t5"."member" AS "m_40", "t5"."value" AS "px_41", "t5"."weight" AS "wt_42", "t5"."members" AS "mc_43", MIN("t13"."md_16") OVER (PARTITION BY "t5"."key") AS "d0_35"
                FROM (
                  SELECT "t4"."key" AS "key", "t4"."member" AS "member", "t4"."weight" AS "weight", "t4"."members" AS "members", "t4"."value" AS "value", "t4"."date" AS "p"
                  FROM (
                    SELECT 'all' AS "key", "t0"."DATE" AS "date", 0 AS "member", 0.6 AS "weight", 2 AS "members", "t0"."CLOSE" AS "value"
                    FROM "GALLERY_PRICES" AS "t0"
                    WHERE "t0"."SYMBOL" IS NOT NULL AND "t0"."SYMBOL" = 'SPX' AND "t0"."DATE" IS NOT NULL AND "t0"."CLOSE" IS NOT NULL
                    UNION ALL
                    SELECT 'all' AS "key", "t2"."DATE" AS "date", 1 AS "member", 0.4 AS "weight", 2 AS "members", "t2"."CLOSE" AS "value"
                    FROM "GALLERY_PRICES" AS "t2"
                    WHERE "t2"."SYMBOL" IS NOT NULL AND "t2"."SYMBOL" = 'TLT' AND "t2"."DATE" IS NOT NULL AND "t2"."CLOSE" IS NOT NULL
                  ) AS "t4"
                ) AS "t5"
                JOIN (
                  SELECT "t12"."key" AS "gk_12", "t12"."p" AS "gp_11", "t12"."md_16" AS "md_16"
                  FROM (
                    SELECT "t11"."key" AS "key", "t11"."p" AS "p", COUNT("t11"."member") AS "c_13", MAX("t11"."mc_17") AS "dup_14", MAX("t11"."mm_18") AS "nm_15", MAX("t11"."mx_19") AS "md_16"
                    FROM (
                      SELECT "t10"."key" AS "key", "t10"."date" AS "p", "t10"."member" AS "member", COUNT("t10"."member") AS "mc_17", MAX("t10"."members") AS "mm_18", MAX("t10"."date") AS "mx_19"
                      FROM (
                        SELECT 'all' AS "key", "t6"."DATE" AS "date", 0 AS "member", 2 AS "members"
                        FROM "GALLERY_PRICES" AS "t6"
                        WHERE "t6"."SYMBOL" IS NOT NULL AND "t6"."SYMBOL" = 'SPX' AND "t6"."DATE" IS NOT NULL AND "t6"."CLOSE" IS NOT NULL
                        UNION ALL
                        SELECT 'all' AS "key", "t8"."DATE" AS "date", 1 AS "member", 2 AS "members"
                        FROM "GALLERY_PRICES" AS "t8"
                        WHERE "t8"."SYMBOL" IS NOT NULL AND "t8"."SYMBOL" = 'TLT' AND "t8"."DATE" IS NOT NULL AND "t8"."CLOSE" IS NOT NULL
                      ) AS "t10"
                      GROUP BY "t10"."key", "t10"."date", "t10"."member"
                    ) AS "t11"
                    GROUP BY "t11"."key", "t11"."p"
                    HAVING CASE WHEN CASE WHEN MAX("t11"."mc_17") > 1 THEN CAST(CHR(31) || '4876:15' || CHR(30) || ('a basket or a weighted sum met a member line with several rows on one date, which no weight is its own: name each member''s instrument (BY, or a subscript such as close[''AAA'']), or add SAMPLE BY 1d and say how a date''s rows are taken, such as last(close) (D1)') || CHR(31) AS BOOLEAN) ELSE TRUE END THEN coalesce(COUNT("t11"."member") = MAX("t11"."mm_18"), FALSE) ELSE FALSE END
                  ) AS "t12"
                ) AS "t13" ON "t5"."key" = "t13"."gk_12" AND "t5"."p" = "t13"."gp_11"
              ) AS "t15"
            ) AS "t16"
          ) AS "t17"
        ) AS "t18"
      ) AS "t19"
      GROUP BY "t19"."l_37", "t19"."d_38"
    ) AS "t20"
  ) AS "t21"
) AS "t22"
WHERE CASE WHEN "t22"."gp_21" > 0 THEN NULL ELSE CAST(100.0 AS NUMBER(4,1)) * ("t22"."pr_22" * (1 + "t22"."wi_24")) END IS NOT NULL
ORDER BY "t22"."d_38" NULLS LAST